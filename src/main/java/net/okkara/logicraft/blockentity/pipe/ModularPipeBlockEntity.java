package net.okkara.logicraft.blockentity.pipe;

import net.minecraft.core.BlockPos;
import net.okkara.logicraft.item.EnergyCellItem;
import net.okkara.logicraft.item.FluidCapsuleItem;
import net.okkara.logicraft.item.ChemicalContent;
import net.okkara.logicraft.item.ChemicalCapsuleItem;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Block;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.Containers;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.okkara.logicraft.block.pipe.ModularPipeBlock;
import net.okkara.logicraft.block.pipe.PipeBlock;
import net.okkara.logicraft.blockentity.NetworkCraftable;
import net.okkara.logicraft.blockentity.redstone.SignalBroadcaster;
import net.okkara.logicraft.blockentity.redstone.SignalReceiver;
import net.okkara.logicraft.item.module.ModuleConfig;
import net.okkara.logicraft.item.module.ExtensionLink;
import net.okkara.logicraft.item.module.ModuleType;
import net.okkara.logicraft.item.module.PipeModuleItem;
import net.okkara.logicraft.item.module.PowerLink;
import net.okkara.logicraft.item.module.LogicCardConfig;
import net.okkara.logicraft.item.module.RedstoneModuleConfig;
import net.okkara.logicraft.logistics.LogisticsNetwork;
import net.okkara.logicraft.logistics.CraftTrace;
import net.okkara.logicraft.logistics.LogisticsNetworkManager;
import net.okkara.logicraft.menu.ModularPipeMenu;
import net.okkara.logicraft.registry.ModBlockEntities;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.UUID;

/**
 * One Modular Pipe of any tier. {@link #moduleSlotCount} comes from the block itself (each tier
 * is a distinct {@link ModularPipeBlock} instance), not from this class, since every tier shares
 * the same behavior and only differs in how many module slots it has.
 *
 * <p>Every filled module slot runs independently every tick ({@link #tick()}) — that's the whole
 * point of "modular" over a fixed pipe type. A Request
 * module's own settings (filters, toggles, crafting recipe) are stored on the module item itself
 * (see {@link ModuleConfig}), so they travel with it and can be edited from the module's cog
 * button here or by right-clicking the module in hand; this pipe only reads them back off
 * whatever stacks sit in its slots.
 */
public class ModularPipeBlockEntity extends RoutingPipeBlockEntity implements MenuProvider, SignalReceiver {

    private static final int TICK_INTERVAL = 10;
    /** Most items one active Supply Mod module sends per run. */
    private static final int ACTIVE_MOD_PULL_ITEMS = 64;

    private final ItemStackHandler moduleSlots;
    /** Pre-module-config saves kept a slot's filter here; moved onto the module stack on the first tick, see {@link #migrateLegacyFilters}. */
    private final ItemStackHandler legacyFilters;
    /** Fractional items an Extractor module has earned but not yet sent, so slow tiers can run below one item per cycle. */
    private final double[] extractBudget;
    private int tickCooldown;
    /** A Redstone module's input silent for this long counts as level 0, matching the Output Link's timeout. */
    private static final int SIGNAL_TIMEOUT_TICKS = 25;
    /** Per module slot: the Redstone module's settings and live state; rebuilt when the module or its settings change. */
    private final RedstoneRuntime[] redstone;
    /** Per module slot: the Redstone Logic Card's settings and live state. */
    private final LogicRuntime[] logic;
    private boolean redstoneDirty = true;
    /** The redstone level this pipe powers its neighbour on each side with, from Redstone modules that pass a signal on. */
    private final int[] emitted = new int[6];
    private final FurnaceNetworkCraftable.Orders furnaceOrders = new FurnaceNetworkCraftable.Orders();

    @Override
    public void onItemsDelivered(ItemStack stack, int count) {
        boolean ordered = ingredientOrder(stack.getItem()) > 0;
        super.onItemsDelivered(stack, count);
        if (ordered) {
            furnaceOrders.noteInserted(stack.getItem(), count);
            for (ModularPipeBlockEntity crafting : linkedCraftingPipes()) {
                crafting.furnaceOrders.noteInserted(stack.getItem(), count);
            }
        }
    }

    public ModularPipeBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.MODULAR_PIPE.get(), pos, state);
        int slots = ((ModularPipeBlock) state.getBlock()).moduleSlotCount();
        this.redstone = new RedstoneRuntime[slots];
        this.logic = new LogicRuntime[slots];
        this.moduleSlots = new ItemStackHandler(slots) {
            @Override
            public boolean isItemValid(int slot, ItemStack stack) {
                return stack.getItem() instanceof PipeModuleItem;
            }

            @Override
            protected void onContentsChanged(int slot) {
                redstoneDirty = true;
                setChanged();
                syncToClients();
                if (level instanceof ServerLevel serverLevel) {
                    LogisticsNetworkManager.get(serverLevel).onTopologyChanged(worldPosition);
                }
            }
        };
        this.legacyFilters = new ItemStackHandler(slots) {
            @Override
            protected void onContentsChanged(int slot) {
                setChanged();
            }
        };
        this.extractBudget = new double[slots];
    }

    private List<ItemStack> filtersAt(int slot) {
        return level == null ? List.of() : ModuleConfig.read(moduleSlots.getStackInSlot(slot), ModuleConfig.FILTERS, ModuleConfig.FILTER_SLOTS, level.registryAccess());
    }

    private boolean flagAt(int slot, String key) {
        return ModuleConfig.flag(moduleSlots.getStackInSlot(slot), key);
    }

    /** Whether any Supply module is set to drop what it receives into the world when nothing is attached. */
    private boolean requestDropsToWorld() {
        for (int i = 0; i < moduleSlots.getSlots(); i++) {
            if (moduleTypeAt(i) == ModuleType.SUPPLY && flagAt(i, ModuleConfig.TOGGLE)) {
                return true;
            }
        }
        return false;
    }

    private boolean dropsWhenUnattached() {
        return hasModule(ModuleType.BASIC) || requestDropsToWorld();
    }

    /** Same whitelist/blacklist rule as the Extractor pipe: an empty filter lets everything through either way. */
    private boolean extractorAllows(int slot, ItemStack stack) {
        boolean blacklist = flagAt(slot, ModuleConfig.TOGGLE);
        boolean anySet = false;
        for (ItemStack filter : filtersAt(slot)) {
            if (filter.isEmpty()) {
                continue;
            }
            anySet = true;
            if (ItemStack.isSameItemSameComponents(filter, stack)) {
                return !blacklist;
            }
        }
        return !anySet || blacklist;
    }

    /** Capsules or cells a fluid or energy module may move per run: 1, 2, 4 or 8 for Mk. I to IV. */
    private int fluidBatch() {
        return 1 << Math.max(0, moduleSlots.getSlots() - 2);
    }

    private void tickExtractorModule(int slot, @Nullable IItemHandler inventory, LogisticsNetwork network) {
        if (!(moduleSlots.getStackInSlot(slot).getItem() instanceof PipeModuleItem module) || module.extractorTier() == null) {
            return;
        }
        double perRun = module.extractorTier().itemsPerSecond() * TICK_INTERVAL / 20.0;
        extractBudget[slot] = Math.min(extractBudget[slot] + perRun, Math.max(1.0, perRun));
        int allowed = (int) extractBudget[slot];
        if (allowed <= 0 || inventory == null) {
            return;
        }
        extractBudget[slot] -= PipeTransferLogic.pushUpTo(inventory, worldPosition, network, allowed, stack -> extractorAllows(slot, stack));
    }

    public int moduleSlotCount() {
        return moduleSlots.getSlots();
    }

    public ItemStackHandler moduleSlots() {
        return moduleSlots;
    }

    @Nullable
    private ModuleType moduleTypeAt(int slot) {
        return moduleSlots.getStackInSlot(slot).getItem() instanceof PipeModuleItem module ? module.type() : null;
    }

    public boolean hasModule(ModuleType type) {
        for (int i = 0; i < moduleSlots.getSlots(); i++) {
            if (moduleTypeAt(i) == type) {
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean isPowerConductor() {
        return true;
    }

    /** What a Modular pipe delivers is limited by its Power modules, not by an upgrade slot. */
    @Override
    public int powerThroughputCap() {
        return Integer.MAX_VALUE;
    }

    /** Whether this pipe holds a Power module paired with the Power Converter owning {@code linkId}. */
    public boolean hasPowerModuleLinkedTo(UUID linkId) {
        for (int i = 0; i < moduleSlots.getSlots(); i++) {
            ItemStack stack = moduleSlots.getStackInSlot(i);
            if (moduleTypeAt(i) == ModuleType.POWER && PowerLink.isLinkedTo(stack, linkId)) {
                return true;
            }
        }
        return false;
    }

    /** Total RF per tick this pipe's Power modules paired with {@code linkId} can deliver. */
    public int powerRateFor(UUID linkId) {
        int rate = 0;
        for (int i = 0; i < moduleSlots.getSlots(); i++) {
            ItemStack stack = moduleSlots.getStackInSlot(i);
            if (stack.getItem() instanceof PipeModuleItem module && module.type() == ModuleType.POWER
                    && PowerLink.isLinkedTo(stack, linkId)) {
                rate += ModuleConfig.powerRate(stack, level.registryAccess());
            }
        }
        return rate;
    }

    @Override
    public void dropContents(Level level, BlockPos pos) {
        super.dropContents(level, pos);
        for (int i = 0; i < redstone.length; i++) {
            if (redstone[i] != null) {
                redstone[i].broadcaster.release();
                redstone[i] = null;
            }
        }
        for (int i = 0; i < logic.length; i++) {
            if (logic[i] != null) {
                logic[i].releaseAll();
                logic[i] = null;
            }
        }
        for (int i = 0; i < moduleSlots.getSlots(); i++) {
            Containers.dropItemStack(level, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, moduleSlots.getStackInSlot(i));
        }
    }

    /** Plugs {@code moduleStack} (1 copy) into the first empty slot; returns false if the pipe is full. */
    public boolean insertModule(ItemStack moduleStack) {
        for (int i = 0; i < moduleSlots.getSlots(); i++) {
            if (moduleSlots.getStackInSlot(i).isEmpty()) {
                moduleSlots.setStackInSlot(i, moduleStack.copyWithCount(1));
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean actsAsSupplyEndpoint() {
        return hasModule(ModuleType.SUPPLY) || hasModule(ModuleType.CRAFTING);
    }

    @Override
    public boolean actsAsFluidProviderEndpoint() {
        return hasModule(ModuleType.FLUID_PROVIDER);
    }

    @Override
    public boolean actsAsProviderEndpoint() {
        return hasModule(ModuleType.PROVIDER) || hasModule(ModuleType.CRAFTING);
    }

    @Nullable
    private BlockEntity attachedCraftable() {
        Direction side = inventorySide();
        return level == null || side == null ? null : level.getBlockEntity(worldPosition.relative(side));
    }

    /** First module slot actually holding a Crafting module, or -1 if none does. */
    private int craftingModuleSlot() {
        for (int i = 0; i < moduleSlots.getSlots(); i++) {
            if (moduleTypeAt(i) == ModuleType.CRAFTING) {
                return i;
            }
        }
        return -1;
    }

    /**
     * {@code target} resolved to a {@link NetworkCraftable} — directly, if it's already one of our
     * own blocks, or adapted on the fly via {@link FurnaceNetworkCraftable} if it's a vanilla
     * Furnace/Smoker/Blast Furnace or other smelting machine instead, fed from the Crafting
     * module's ingredient setting. Which of the two applies is the Crafting module's own mode, as
     * on the Crafting pipe. {@code null} if the attached block doesn't fit the mode.
     */
    @Nullable
    private NetworkCraftable networkCraftableFor(@Nullable BlockEntity target) {
        int slot = craftingModuleSlot();
        if (slot < 0) {
            return null;
        }
        if (!flagAt(slot, ModuleConfig.FURNACE_MODE)) {
            if (target instanceof NetworkCraftable craftable) {
                return craftable.isIdleAndEmpty() ? null : craftable;
            }
            Direction machineSide = inventorySide();
            if (level == null || machineSide == null) {
                return null;
            }
            ItemStack module = moduleSlots.getStackInSlot(slot);
            List<ItemStack> pattern = ModuleConfig.read(module, ModuleConfig.PATTERN, ModuleConfig.PATTERN_SLOTS, level.registryAccess());
            ItemStack product = ModuleConfig.read(module, ModuleConfig.TARGET, 1, level.registryAccess()).get(0);
            MachineNetworkCraftable machineCraftable = MachineNetworkCraftable.ofRecipe(target, machineSide.getOpposite(), pattern, product, furnaceOrders);
            return machineCraftable == null || linkedExtensions().isEmpty() ? machineCraftable : machineCraftable.withPartner(this::linkedExtensionsHeldCrafts);
        }
        ItemStack ingredient = level == null ? ItemStack.EMPTY
                : ModuleConfig.read(moduleSlots.getStackInSlot(slot), ModuleConfig.INGREDIENT, 1, level.registryAccess()).get(0);
        if (target instanceof AbstractFurnaceBlockEntity furnace) {
            return new FurnaceNetworkCraftable(furnace, ingredient, furnaceOrders);
        }
        Direction side = inventorySide();
        return side == null ? null : MachineNetworkCraftable.of(target, side.getOpposite(), ingredient, furnaceOrders);
    }

    /** The machine this pipe feeds, or null when nothing is attached. */
    @Nullable
    public BlockPos machinePos() {
        Direction side = inventorySide();
        return side == null ? null : worldPosition.relative(side);
    }

    /** How many crafts this pipe's Crafting module still has to make on its machine; 0 for anything else. */
    public int machineCraftsRemaining(long gameTime) {
        return hasModule(ModuleType.CRAFTING) && networkCraftableFor(attachedCraftable()) instanceof MachineNetworkCraftable machine
                ? machine.craftsRemaining(gameTime) : 0;
    }

    /** Crafts' worth of this pipe's Extension items that are in the machine, by the Crafting module's ledger; the least of its items. */
    private int ownExtensionHeldCrafts() {
        Map<Item, Integer> perCraft = new LinkedHashMap<>();
        for (ItemStack stack : extensionItems()) {
            perCraft.merge(stack.getItem(), stack.getCount(), Integer::sum);
        }
        List<MachineNetworkCraftable> crafting = linkedCraftingMachines();
        if (perCraft.isEmpty() || crafting.isEmpty()) {
            return Integer.MAX_VALUE;
        }
        return ledgerHeldCrafts(crafting.get(0), perCraft);
    }

    private static int ledgerHeldCrafts(MachineNetworkCraftable crafting, Map<Item, Integer> perCraft) {
        int crafts = Integer.MAX_VALUE;
        for (Map.Entry<Item, Integer> entry : perCraft.entrySet()) {
            long held = Math.max(0, crafting.orders().inserted(entry.getKey()) - (long) crafting.consumedCrafts() * entry.getValue());
            crafts = (int) Math.min(crafts, held / entry.getValue());
        }
        return crafts;
    }

    /** The least crafts' worth of Extension items any linked extension pipe has in the machine. */
    private int linkedExtensionsHeldCrafts() {
        int crafts = Integer.MAX_VALUE;
        for (BlockPos pos : linkedExtensions()) {
            if (level != null && level.getBlockEntity(pos) instanceof ModularPipeBlockEntity other) {
                crafts = Math.min(crafts, other.ownExtensionHeldCrafts());
            }
        }
        return crafts;
    }

    /** The other pipes on this pipe's machine whose Crafting module has linked this pipe's Extension module. */
    private List<ModularPipeBlockEntity> linkedCraftingPipes() {
        BlockPos machine = machinePos();
        UUID id = extensionId();
        List<ModularPipeBlockEntity> found = new ArrayList<>();
        if (level == null || machine == null || id == null) {
            return found;
        }
        for (Direction dir : Direction.values()) {
            if (level.getBlockEntity(machine.relative(dir)) instanceof ModularPipeBlockEntity other
                    && other != this && machine.equals(other.machinePos()) && other.linkedIds().contains(id) && other.hasModule(ModuleType.CRAFTING)) {
                found.add(other);
            }
        }
        return found;
    }

    private List<MachineNetworkCraftable> linkedCraftingMachines() {
        List<MachineNetworkCraftable> machines = new ArrayList<>();
        for (ModularPipeBlockEntity other : linkedCraftingPipes()) {
            if (other.networkCraftableFor(other.attachedCraftable()) instanceof MachineNetworkCraftable machine) {
                machines.add(machine);
            }
        }
        return machines;
    }

    /** Crafts still to make by the Crafting modules of the other pipes touching the machine this pipe feeds. */
    private int linkedCraftsRemaining(long gameTime) {
        BlockPos machine = machinePos();
        UUID id = extensionId();
        if (level == null || machine == null || id == null) {
            return 0;
        }
        int crafts = 0;
        for (Direction dir : Direction.values()) {
            if (level.getBlockEntity(machine.relative(dir)) instanceof ModularPipeBlockEntity other && other != this
                    && machine.equals(other.machinePos()) && other.linkedIds().contains(id)) {
                crafts += other.machineCraftsRemaining(gameTime);
            }
        }
        return crafts;
    }

    /**
     * An Extension module orders its items, times the crafts the linked Crafting module has coming, and feeds them to the
     * machine through this pipe's own face. Only newly arrived crafts add to the standing order, so items the machine has
     * already taken in aren't asked for twice.
     */
    private void tickExtensionModule(int slot) {
        if (level == null || !(level instanceof ServerLevel serverLevel)) {
            return;
        }
        LogisticsNetwork network = LogisticsNetworkManager.get(serverLevel).networkAt(worldPosition);
        List<ItemStack> wanted = ModuleConfig.read(moduleSlots.getStackInSlot(slot), ModuleConfig.EXTENSION, ModuleConfig.EXTENSION_SLOTS, level.registryAccess());
        Map<Item, Integer> perCraft = new LinkedHashMap<>();
        for (ItemStack stack : wanted) {
            if (!stack.isEmpty()) {
                perCraft.merge(stack.getItem(), stack.getCount(), Integer::sum);
            }
        }
        int crafts = linkedCraftsRemaining(serverLevel.getGameTime());
        int stocked = Math.min(crafts, EXTENSION_WINDOW);
        IItemHandler machine = currentInventory();
        if (machine != null) {
            // Never send more crafts' worth than the machine has room for, so the set goes in whole.
            for (Map.Entry<Item, Integer> entry : perCraft.entrySet()) {
                ItemStack probe = new ItemStack(entry.getKey(), entry.getKey().getDefaultMaxStackSize());
                int space = probe.getCount() - ItemHandlerHelper.insertItemStacked(machine, probe, true).getCount();
                List<MachineNetworkCraftable> crafting = linkedCraftingMachines();
                long inMachine = crafting.isEmpty() ? 0 : Math.max(0, crafting.get(0).orders().inserted(entry.getKey()) - (long) crafting.get(0).consumedCrafts() * entry.getValue());
                stocked = (int) Math.min(stocked, (inMachine + space) / entry.getValue());
            }
        }
        UUID linkId = extensionId();
        CraftTrace.logOnChange(worldPosition + "/extension", linkId + ":" + crafts + ":" + (machine != null) + ":" + perCraft,
                "extension pipe {}: link id {}, linked crafts to make {}, machine inventory {}, items per craft {}, network {}",
                worldPosition, linkId, crafts, machine != null ? "reachable" : "NOT reachable", perCraft, network != null ? "ok" : "none");
        for (Map.Entry<Item, Integer> entry : perCraft.entrySet()) {
            // The linked Crafting module keeps the ledger, so both pipes count what's in the machine the same way and this one never runs ahead of it.
            List<MachineNetworkCraftable> crafting = linkedCraftingMachines();
            int held = crafting.isEmpty() ? 0 : (int) Math.max(0, crafting.get(0).orders().inserted(entry.getKey()) - (long) crafting.get(0).consumedCrafts() * entry.getValue());
            int order = Math.max(0, stocked * entry.getValue() - held);
            if (!crafting.isEmpty()) {
                // Only ingredients the Crafting module has already taken in are matched, so both halves of a craft enter the machine together.
                int craftingHeld = crafting.get(0).heldCrafts();
                order = Math.max(0, Math.min(order, (craftingHeld + MachineNetworkCraftable.PARTNER_LEAD) * entry.getValue() - held));
            }
            setIngredientOrder(entry.getKey(), order);
            if (order > 0 && machine != null && network != null) {
                PipeTransferLogic.pullOrdered(this, entry.getKey(), order, machine, worldPosition, network);
            }
        }
    }

    /** The id carried by this pipe's Extension module, or null when it has none or isn't one. */
    @Nullable
    private UUID extensionId() {
        for (int i = 0; i < moduleSlots.getSlots(); i++) {
            if (moduleTypeAt(i) == ModuleType.EXTENSION) {
                UUID id = ExtensionLink.get(moduleSlots.getStackInSlot(i));
                if (id != null) {
                    return id;
                }
            }
        }
        return null;
    }

    /** The ids of the Extension modules this pipe's Crafting module has linked. */
    private Set<UUID> linkedIds() {
        Set<UUID> ids = new HashSet<>();
        int slot = craftingModuleSlot();
        if (level == null || slot < 0) {
            return ids;
        }
        for (ItemStack linked : ModuleConfig.read(moduleSlots.getStackInSlot(slot), ModuleConfig.EXTENSION_LINKS, ModuleConfig.EXTENSION_LINK_SLOTS, level.registryAccess())) {
            UUID id = linked.isEmpty() ? null : ExtensionLink.get(linked);
            if (id != null) {
                ids.add(id);
            }
        }
        return ids;
    }

    /** For each linked Extension pipe, the chain of connected pipes leading to it; synced so the client can draw the link. */
    private List<List<BlockPos>> extensionPaths = List.of();

    public List<List<BlockPos>> extensionPaths() {
        return extensionPaths;
    }

    private void syncExtensionLinks(long gameTime) {
        if (gameTime % 20 != 0) {
            return;
        }
        List<List<BlockPos>> now = new ArrayList<>();
        if (hasModule(ModuleType.CRAFTING)) {
            for (BlockPos other : linkedExtensions()) {
                List<BlockPos> path = pipePathTo(other);
                if (path.size() > 1) {
                    now.add(path);
                }
            }
        }
        if (!now.equals(extensionPaths)) {
            extensionPaths = now;
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    /** The shortest chain of directly connected pipes from this pipe to the target, or empty when they aren't connected. */
    private List<BlockPos> pipePathTo(BlockPos target) {
        java.util.Map<BlockPos, BlockPos> cameFrom = new java.util.HashMap<>();
        java.util.ArrayDeque<BlockPos> queue = new java.util.ArrayDeque<>();
        cameFrom.put(worldPosition, worldPosition);
        queue.add(worldPosition);
        while (!queue.isEmpty() && cameFrom.size() < 256) {
            BlockPos at = queue.poll();
            if (at.equals(target)) {
                List<BlockPos> path = new ArrayList<>();
                for (BlockPos step = at; !step.equals(worldPosition); step = cameFrom.get(step)) {
                    path.add(0, step);
                }
                path.add(0, worldPosition);
                return path;
            }
            BlockState state = level.getBlockState(at);
            if (!(state.getBlock() instanceof net.okkara.logicraft.block.pipe.PipeBlock)) {
                continue;
            }
            for (Direction dir : Direction.values()) {
                BlockPos next = at.relative(dir);
                if (!cameFrom.containsKey(next) && state.getValue(net.okkara.logicraft.block.pipe.PipeBlock.propertyFor(dir))
                        && level.getBlockEntity(next) instanceof PipeBlockEntity) {
                    cameFrom.put(next, at);
                    queue.add(next);
                }
            }
        }
        return List.of();
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = super.getUpdateTag(registries);
        net.minecraft.nbt.ListTag paths = new net.minecraft.nbt.ListTag();
        for (List<BlockPos> path : extensionPaths) {
            paths.add(new net.minecraft.nbt.LongArrayTag(path.stream().mapToLong(BlockPos::asLong).toArray()));
        }
        tag.put("ExtensionPaths", paths);
        return tag;
    }

    /** Pipes touching this pipe's machine whose Extension module this pipe's Crafting module has linked. */
    public List<BlockPos> linkedExtensions() {
        BlockPos machine = machinePos();
        Set<UUID> ids = linkedIds();
        List<BlockPos> found = new ArrayList<>();
        if (level == null || machine == null || ids.isEmpty()) {
            return found;
        }
        for (Direction dir : Direction.values()) {
            BlockPos pos = machine.relative(dir);
            if (!pos.equals(worldPosition) && level.getBlockEntity(pos) instanceof ModularPipeBlockEntity other
                    && machine.equals(other.machinePos()) && ids.contains(other.extensionId())) {
                found.add(pos);
            }
        }
        return found;
    }

    /** What this pipe's Extension module adds per craft, for showing on the Crafting module's Extensions tab. */
    public List<ItemStack> extensionItems() {
        List<ItemStack> items = new ArrayList<>();
        for (int i = 0; i < moduleSlots.getSlots(); i++) {
            if (moduleTypeAt(i) == ModuleType.EXTENSION && level != null) {
                for (ItemStack stack : ModuleConfig.read(moduleSlots.getStackInSlot(i), ModuleConfig.EXTENSION, ModuleConfig.EXTENSION_SLOTS, level.registryAccess())) {
                    if (!stack.isEmpty()) {
                        items.add(stack);
                    }
                }
            }
        }
        return items;
    }

    /** The Extension module sends the same batch as the Crafting module. */
    private static final int EXTENSION_WINDOW = MachineNetworkCraftable.BATCH_CRAFTS;

    /**
     * True while the Crafting module has an order out on a machine that hasn't produced all of it yet. The
     * pipe's other modules sit idle for that time so nothing else pulls the machine's output or feeds it
     * something else mid-craft; the order ends when the target has come out, or on a reset.
     */
    public boolean machineCraftInProgress(long gameTime) {
        return hasModule(ModuleType.CRAFTING) && networkCraftableFor(attachedCraftable()) instanceof MachineNetworkCraftable machine
                && machine.plannedOutput(gameTime) > 0;
    }

    /** The module slot of the Crafting module while it is mid-craft on a machine, else -1; what the pipe's GUI highlights. */
    public int craftInProgressSlot() {
        return level != null && machineCraftInProgress(level.getGameTime()) ? craftingModuleSlot() : -1;
    }

    @Nullable
    @Override
    public NetworkCraftable networkCraftable() {
        return hasModule(ModuleType.CRAFTING) ? networkCraftableFor(attachedCraftable()) : null;
    }

    /**
     * Overridden, same reasoning as {@code CraftingPipeBlockEntity#currentInventory}, only while a
     * Crafting module is actually present: a vanilla furnace's input and result slots both need to
     * be reachable here regardless of which single face this pipe is attached on, bypassing the
     * furnace's own vanilla side restrictions. Without a Crafting module, left as the generic
     * face-restricted lookup, so a Request/Supply/Extractor module can still reach the furnace's
     * fuel slot from the side exactly as it always could.
     */
    /** Every inventory this pipe touches while it has a Provider module, which — like a Provider pipe — reaches all of them, not just one. */
    private final Set<Direction> providerSides = EnumSet.noneOf(Direction.class);

    /** Which side a Power Controller feeds this pipe from; only meaningful while a Provider module is present, and rebuilt by every network scan. */
    @Nullable
    private Direction powerSide;
    private boolean hadProviderModule;

    @Nullable
    public Direction powerSide() {
        return powerSide;
    }

    public void setPowerSide(ServerLevel serverLevel, @Nullable Direction side) {
        if (side == powerSide) {
            return;
        }
        Direction previous = powerSide;
        powerSide = side;
        refreshControllerCollar(previous);
        refreshControllerCollar(side);
    }

    /** Lets the controller redraw its port collar towards (or away from) this pipe. */
    private void refreshControllerCollar(@Nullable Direction side) {
        if (side == null || level == null) {
            return;
        }
        BlockPos controllerPos = worldPosition.relative(side);
        BlockState controller = level.getBlockState(controllerPos);
        BlockState updated = controller.updateShape(side.getOpposite(), getBlockState(), level, controllerPos, worldPosition);
        if (updated != controller) {
            level.setBlock(controllerPos, updated, Block.UPDATE_ALL);
        }
    }

    /** Adding or removing a Provider module changes whether a Power Controller can feed this pipe, so links and the network are re-derived. */
    private void onProviderModuleChanged(boolean hasProvider) {
        hadProviderModule = hasProvider;
        Direction previous = powerSide;
        if (!hasProvider) {
            powerSide = null;
            refreshControllerCollar(previous);
        }
        PipeBlock.refreshLinks(level, worldPosition);
        if (level instanceof ServerLevel serverLevel) {
            LogisticsNetworkManager.get(serverLevel).onTopologyChanged(worldPosition);
        }
    }

    @Override
    public void recomputeInventoryAttachment() {
        if (level == null) {
            return;
        }
        boolean hasProvider = hasModule(ModuleType.PROVIDER);
        if (hasProvider != hadProviderModule) {
            onProviderModuleChanged(hasProvider);
        }
        if (!hasProvider) {
            if (!providerSides.isEmpty()) {
                providerSides.clear();
                inventorySide = null;
                if (level instanceof ServerLevel serverLevel) {
                    LogisticsNetworkManager.get(serverLevel).onTopologyChanged(worldPosition);
                }
            }
            super.recomputeInventoryAttachment();
            return;
        }
        Set<Direction> found = EnumSet.noneOf(Direction.class);
        for (Direction dir : Direction.values()) {
            if (hasInventory(dir)) {
                found.add(dir);
            }
        }
        if (found.equals(providerSides)) {
            return;
        }
        providerSides.clear();
        providerSides.addAll(found);

        Direction facade = found.isEmpty() ? null : found.iterator().next();
        boolean extended = facade != null && PipeBlock.neighborIsInset(level, worldPosition.relative(facade), facade.getOpposite());
        if (inventorySide != facade || extended != socketExtended) {
            inventorySide = facade;
            socketExtended = extended;
            setChanged();
            syncToClients();
        }
        if (level instanceof ServerLevel serverLevel) {
            LogisticsNetworkManager.get(serverLevel).onTopologyChanged(worldPosition);
        }
    }

    @Override
    public List<Direction> attachedInventorySides() {
        return providerSides.isEmpty() ? super.attachedInventorySides() : List.copyOf(providerSides);
    }

    @Nullable
    @Override
    public IItemHandler currentInventory() {
        if (hasModule(ModuleType.CRAFTING) && !craftingFurnaceMode() && networkCraftable() instanceof MachineNetworkCraftable machine) {
            return machine.ingredientInputHandler();
        }
        if (!providerSides.isEmpty() && level != null && !(hasModule(ModuleType.CRAFTING) && craftingFurnaceMode())) {
            List<IItemHandler> handlers = new ArrayList<>();
            for (Direction dir : providerSides) {
                IItemHandler handler = level.getCapability(Capabilities.ItemHandler.BLOCK, worldPosition.relative(dir), dir.getOpposite());
                if (handler != null) {
                    handlers.add(handler);
                }
            }
            return handlers.isEmpty() ? null : new CombinedItemHandler(handlers);
        }
        if (hasModule(ModuleType.CRAFTING) && craftingFurnaceMode()) {
            NetworkCraftable cooking = networkCraftableFor(attachedCraftable());
            if (cooking != null) {
                return cooking.ingredientInputHandler();
            }
        }
        if (hasFluidModule()) {
            // Fluid wins even when the block also has an item handler (Mekanism tanks and pumps have bucket slots).
            Direction face = deliveryFace();
            IFluidHandler tank = currentFluidHandler(face);
            ChemicalPort chemicals = currentChemicalPort(face);
            if (tank == null && chemicals == null) {
                return hasModule(ModuleType.FLUID_SUPPLY) ? super.currentInventory() : null;
            }
            return new FluidCapsuleInventory(tank, this::acceptsFluid, chemicals, this::acceptsChemical);
        }
        if (hasModule(ModuleType.ENERGY_DISCHARGER)) {
            IEnergyStorage energy = currentEnergyStorage();
            return energy == null ? null : FluidCapsuleInventory.forEnergy(energy);
        }
        if (hasModule(ModuleType.ENERGY_SUPPLY)) {
            IItemHandler chest = super.currentInventory();
            return chest == null ? null : new EnergyCellOnlyInventory(chest);
        }
        return super.currentInventory();
    }

    /** Whether the Fluid Outlet module (if any) is set to take {@code fluid}; a pipe without one takes anything. */
    @Override
    public boolean acceptsFluid(FluidStack fluid) {
        return fluidModuleAllows(ModuleType.FLUID_OUTLET, fluid);
    }

    @Override
    public boolean acceptsChemical(ResourceLocation chemical) {
        return moduleAllows(ModuleType.FLUID_OUTLET, module -> ModuleConfig.chemicalAllowed(module, chemical));
    }

    private boolean fluidModuleAllows(ModuleType type, FluidStack fluid) {
        return moduleAllows(type, module -> ModuleConfig.fluidAllowed(module, fluid));
    }

    private boolean chemicalModuleAllows(ModuleType type, ResourceLocation chemical) {
        return moduleAllows(type, module -> ModuleConfig.chemicalAllowed(module, chemical));
    }

    /** True when no module of {@code type} is installed, or when any installed one passes {@code check}. */
    private boolean moduleAllows(ModuleType type, Predicate<ItemStack> check) {
        boolean present = false;
        for (int i = 0; i < moduleSlots.getSlots(); i++) {
            if (moduleTypeAt(i) != type) {
                continue;
            }
            present = true;
            if (level != null && check.test(moduleSlots.getStackInSlot(i))) {
                return true;
            }
        }
        return !present;
    }

    private boolean hasEnergyModule() {
        return hasModule(ModuleType.ENERGY_CHARGER) || hasModule(ModuleType.ENERGY_DISCHARGER);
    }

    private boolean hasFluidModule() {
        return hasModule(ModuleType.FLUID_EXTRACTOR) || hasModule(ModuleType.FLUID_OUTLET) || hasModule(ModuleType.FLUID_PROVIDER)
                || hasModule(ModuleType.FLUID_SUPPLY);
    }

    @Override
    protected boolean hasInventory(Direction dir) {
        if (!hasFluidModule() && !hasEnergyModule()) {
            return super.hasInventory(dir);
        }
        if (level == null || blocksLink(dir)) {
            return false;
        }
        BlockPos neighborPos = worldPosition.relative(dir);
        if (level.getBlockState(neighborPos).getBlock() instanceof PipeBlock) {
            return false;
        }
        for (int i = 0; i < moduleSlots.getSlots(); i++) {
            ModuleType type = moduleTypeAt(i);
            if ((type == ModuleType.ENERGY_CHARGER || type == ModuleType.ENERGY_DISCHARGER) && hasEnergyStorage(neighborPos, dir.getOpposite())) {
                return true;
            }
            if ((type == ModuleType.FLUID_EXTRACTOR || type == ModuleType.FLUID_OUTLET || type == ModuleType.FLUID_PROVIDER || type == ModuleType.FLUID_SUPPLY)
                    && hasTank(neighborPos, dir.getOpposite(), ModuleConfig.face(moduleSlots.getStackInSlot(i)))) {
                return true;
            }
            if (type == ModuleType.FLUID_SUPPLY && level.getCapability(Capabilities.ItemHandler.BLOCK, neighborPos, dir.getOpposite()) != null) {
                return true;
            }
        }
        return false;
    }

    @Nullable
    private Direction faceAt(int slot) {
        return ModuleConfig.face(moduleSlots.getStackInSlot(slot));
    }

    /** The face chosen on the Fluid Outlet module, else on any other fluid module; null means Auto. */
    @Nullable
    private Direction deliveryFace() {
        Direction any = null;
        boolean found = false;
        for (int i = 0; i < moduleSlots.getSlots(); i++) {
            ModuleType type = moduleTypeAt(i);
            if (type == ModuleType.FLUID_OUTLET) {
                return faceAt(i);
            }
            if (!found && (type == ModuleType.FLUID_EXTRACTOR || type == ModuleType.FLUID_PROVIDER || type == ModuleType.FLUID_SUPPLY)) {
                any = faceAt(i);
                found = true;
            }
        }
        return any;
    }

    @Nullable
    @Override
    public IItemHandler capsuleChest() {
        if (!hasModule(ModuleType.FLUID_SUPPLY)) {
            return null;
        }
        return currentFluidHandler(deliveryFace()) == null && currentChemicalPort(deliveryFace()) == null ? super.currentInventory() : null;
    }

    /** Keeps the attached tank, or the capsules in the attached inventory, at each target of a Fluid Supply module. */
    private boolean tickFluidSupply(int slot, LogisticsNetwork network) {
        ItemStack module = moduleSlots.getStackInSlot(slot);
        Direction face = faceAt(slot);
        IFluidHandler tank = currentFluidHandler(face);
        ChemicalPort chemicals = currentChemicalPort(face);
        IItemHandler chest = tank == null && chemicals == null ? super.currentInventory() : null;
        if (tank == null && chemicals == null && chest == null) {
            return false;
        }
        for (String id : ModuleConfig.fluidFilter(module)) {
            ResourceLocation key = ResourceLocation.tryParse(id);
            if (key == null) {
                continue;
            }
            int target = ModuleConfig.fluidTarget(module, id);
            if (BuiltInRegistries.FLUID.containsKey(key)) {
                Fluid fluid = BuiltInRegistries.FLUID.get(key);
                int held = chest != null ? FluidCapsuleItem.CAPACITY * capsulesIn(chest, stack -> FluidCapsuleItem.contents(stack).getFluid() == fluid)
                        : tank == null ? Integer.MAX_VALUE : fluidIn(tank, fluid);
                ItemStack template = FluidCapsuleItem.filled(new FluidStack(fluid, FluidCapsuleItem.CAPACITY));
                if (missingCapsules(target, held, network, template) > 0
                        && PipeTransferLogic.tryPullFluid(worldPosition, tank != null ? tank : new FluidTank(0), network, stack -> stack.getFluid() == fluid)) {
                    return true;
                }
            }
            // An id can be both a fluid and a gas (Mekanism hydrogen), so the chemical side is tried as well.
            if (chemicals != null || chest != null) {
                long held = chest != null ? (long) FluidCapsuleItem.CAPACITY * capsulesIn(chest, stack -> {
                    ChemicalContent content = ChemicalCapsuleItem.chemical(stack);
                    return content != null && content.id().equals(key);
                }) : chemicalIn(chemicals, key);
                ItemStack template = ChemicalCapsuleItem.filled(new ChemicalContent(key, FluidCapsuleItem.CAPACITY));
                if (missingCapsules(target, (int) Math.min(held, Integer.MAX_VALUE), network, template) > 0
                        && PipeTransferLogic.tryPullChemical(worldPosition, chemicals != null ? chemicals : ChemicalPort.NONE, network, key::equals)) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Whole capsules still to order: what is short of {@code target} mB, less those already on their way. */
    private int missingCapsules(int target, int heldMb, LogisticsNetwork network, ItemStack template) {
        return (target - heldMb) / FluidCapsuleItem.CAPACITY - network.countInFlightTo(worldPosition, template);
    }

    private static int capsulesIn(IItemHandler inventory, Predicate<ItemStack> matches) {
        int count = 0;
        for (int i = 0; i < inventory.getSlots(); i++) {
            ItemStack stack = inventory.getStackInSlot(i);
            if (!stack.isEmpty() && matches.test(stack)) {
                count += stack.getCount();
            }
        }
        return count;
    }

    private static int fluidIn(IFluidHandler tank, Fluid fluid) {
        int total = 0;
        for (int i = 0; i < tank.getTanks(); i++) {
            FluidStack inTank = tank.getFluidInTank(i);
            if (inTank.getFluid() == fluid) {
                total += inTank.getAmount();
            }
        }
        return total;
    }

    private static long chemicalIn(ChemicalPort port, ResourceLocation id) {
        long total = 0;
        for (ChemicalContent content : port.contents()) {
            if (content.id().equals(id)) {
                total += content.amount();
            }
        }
        return total;
    }

    @Nullable
    @Override
    public IItemHandler cellChest() {
        return hasModule(ModuleType.ENERGY_SUPPLY) && !hasModule(ModuleType.ENERGY_DISCHARGER) ? currentInventory() : null;
    }

    @Override
    public int cellTargetRf() {
        for (int i = 0; i < moduleSlots.getSlots(); i++) {
            if (moduleTypeAt(i) == ModuleType.ENERGY_SUPPLY) {
                return ModuleConfig.getInt(moduleSlots.getStackInSlot(i), ModuleConfig.LEVEL, 0) * ModuleConfig.SUPPLY_LEVEL_UNIT_RF;
            }
        }
        return 0;
    }

    @Override
    public boolean handlesFluidCapsules() {
        return hasModule(ModuleType.FLUID_OUTLET) || hasModule(ModuleType.ENERGY_DISCHARGER) || hasModule(ModuleType.ENERGY_SUPPLY);
    }

    private boolean craftingFurnaceMode() {
        int slot = craftingModuleSlot();
        return slot >= 0 && flagAt(slot, ModuleConfig.FURNACE_MODE);
    }

    @Nullable
    @Override
    public IItemHandler deliveryInventory() {
        IItemHandler inventory = currentInventory();
        NetworkCraftable craftable = networkCraftable();
        if (craftable != null && craftable.usesPipeBuffer()) {
            return withCraftBuffer(inventory, false);
        }
        inventory = perSlotView(inventory);
        if (inventory != null && reservesLastItem()) {
            return new ReserveLastHandler(inventory);
        }
        return inventory == null && level != null && dropsWhenUnattached() ? new WorldDropHandler(level, worldPosition) : inventory;
    }

    /** Caps each slot at the filter amount of every Supply module set to "per slot", so deliveries spread over the cells. */
    @Nullable
    private IItemHandler perSlotView(@Nullable IItemHandler inventory) {
        if (inventory == null) {
            return null;
        }
        List<ItemStack> targets = new ArrayList<>();
        for (int i = 0; i < moduleSlots.getSlots(); i++) {
            if (moduleTypeAt(i) == ModuleType.SUPPLY && flagAt(i, ModuleConfig.PER_SLOT)) {
                targets.addAll(filtersAt(i));
            }
        }
        return targets.isEmpty() ? inventory : new PerSlotLimitHandler(inventory, targets);
    }

    /** A Polymorph module keeps one item of each kind in the chest unless its "extract last item" setting is on. */
    private boolean reservesLastItem() {
        boolean polymorph = false;
        for (int i = 0; i < moduleSlots.getSlots(); i++) {
            if (moduleTypeAt(i) == ModuleType.POLYMORPH) {
                if (flagAt(i, ModuleConfig.TOGGLE)) {
                    return false;
                }
                polymorph = true;
            }
        }
        return polymorph;
    }

    @Override
    public boolean dropsDeliveriesIntoWorld() {
        return currentInventory() == null && dropsWhenUnattached();
    }

    @Override
    public boolean actsAsBasicEndpoint() {
        return hasModule(ModuleType.BASIC) || hasModule(ModuleType.POLYMORPH) || hasModule(ModuleType.SUPPLY_MOD)
                || hasModule(ModuleType.FLUID_OUTLET) || hasModule(ModuleType.ENERGY_DISCHARGER) || hasModule(ModuleType.ENERGY_SUPPLY);
    }

    @Override
    public boolean isBasicDestinationFor(ItemStack stack) {
        if (hasModule(ModuleType.POLYMORPH)) {
            IItemHandler attached = currentInventory();
            if (attached != null && PipeTransferLogic.countMatching(attached, stack) > 0) {
                return true;
            }
        }
        for (int i = 0; i < moduleSlots.getSlots(); i++) {
            if (moduleTypeAt(i) == ModuleType.BASIC && level != null
                    && ModuleConfig.contains(moduleSlots.getStackInSlot(i), ModuleConfig.FILTERS, ModuleConfig.FILTER_SLOTS, level.registryAccess(), stack)) {
                return true;
            }
        }
        return false;
    }

    /** A passive Supply Mod module takes every item of the mods on its list. */
    @Override
    public boolean isModDestinationFor(ItemStack stack) {
        String namespace = ModuleConfig.namespaceOf(stack);
        for (int i = 0; i < moduleSlots.getSlots(); i++) {
            if (moduleTypeAt(i) == ModuleType.SUPPLY_MOD && !flagAt(i, ModuleConfig.TOGGLE)
                    && ModuleConfig.mods(moduleSlots.getStackInSlot(i)).contains(namespace)) {
                return true;
            }
        }
        return false;
    }

    /** Called after a module's settings were edited in place, which the module slots themselves can't notice. */
    public void moduleConfigChanged() {
        redstoneDirty = true;
        setChanged();
        syncToClients();
    }

    @Override
    public boolean isBasicCatchAll() {
        for (int i = 0; i < moduleSlots.getSlots(); i++) {
            if (moduleTypeAt(i) == ModuleType.BASIC && flagAt(i, ModuleConfig.TOGGLE)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Returns the largest deficit across this pipe's Supply modules' filters (and a Crafting
     * module's pending ingredients), so {@link PipeTransferLogic#findDestination} can treat this
     * pipe as one request destination however many such modules it holds.
     */
    @Override
    public int deficitFor(ItemStack template, LogisticsNetwork network) {
        return deficit(template, network);
    }

    /** Neither Supply modules nor a Crafting module accept pushes; a Crafting module only receives what it ordered for a craft. */
    @Override
    public int pushDeficitFor(ItemStack template, LogisticsNetwork network) {
        return 0;
    }

    private int deficit(ItemStack template, LogisticsNetwork network) {
        if (template.isEmpty()) {
            return 0;
        }
        NetworkCraftable craftable = hasModule(ModuleType.CRAFTING) ? networkCraftableFor(attachedCraftable()) : null;
        if (craftable != null) {
            int need = missingIngredientNet(craftable, template, network);
            if (need > 0) {
                return need;
            }
        }
        IItemHandler attached = currentInventory();
        int best = 0;
        for (int i = 0; i < moduleSlots.getSlots(); i++) {
            ModuleType type = moduleTypeAt(i);
            IItemHandler inventory = attached;
            int missing;
            if (type == ModuleType.SUPPLY) {
                inventory = requestTarget(attached, i);
                if (inventory == null) {
                    continue;
                }
                ItemStack filter = matchingFilter(i, template);
                if (filter.isEmpty()) {
                    continue;
                }
                missing = PipeTransferLogic.stockDeficit(filter, inventory, flagAt(i, ModuleConfig.PER_SLOT) && attached != null);
            } else {
                continue;
            }
            int deficit = missing - network.countInFlightTo(worldPosition, template);
            best = Math.max(best, deficit);
        }
        return Math.max(best, 0);
    }

    private ItemStack matchingFilter(int slot, ItemStack template) {
        for (ItemStack filter : filtersAt(slot)) {
            if (!filter.isEmpty() && ItemStack.isSameItemSameComponents(filter, template)) {
                return filter;
            }
        }
        return ItemStack.EMPTY;
    }

    /** Where a Supply module's items go: the attached inventory, or the world if it's set to drop and nothing is attached. */
    @Nullable
    private IItemHandler requestTarget(@Nullable IItemHandler attached, int slot) {
        if (attached != null || level == null || !flagAt(slot, ModuleConfig.TOGGLE)) {
            return attached;
        }
        return new WorldDropHandler(level, worldPosition);
    }

    /** Moves a pre-module-config filter (saved per pipe slot) onto the module sitting in that slot. */
    private void migrateLegacyFilters() {
        if (level == null) {
            return;
        }
        for (int i = 0; i < legacyFilters.getSlots(); i++) {
            ItemStack legacy = legacyFilters.getStackInSlot(i);
            ModuleType type = moduleTypeAt(i);
            if (legacy.isEmpty() || (type != ModuleType.SUPPLY && type != ModuleType.CRAFTING)) {
                continue;
            }
            ItemStack module = moduleSlots.getStackInSlot(i);
            String key = type == ModuleType.SUPPLY ? ModuleConfig.FILTERS : ModuleConfig.INGREDIENT;
            ModuleConfig.handler(module, key, type == ModuleType.SUPPLY ? ModuleConfig.FILTER_SLOTS : 1, level.registryAccess(), () -> { })
                    .setStackInSlot(0, legacy);
            if (type == ModuleType.CRAFTING) {
                ModuleConfig.setFlag(module, ModuleConfig.FURNACE_MODE, true);
            }
            legacyFilters.setStackInSlot(i, ItemStack.EMPTY);
        }
    }

    public void tick() {
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }
        syncExtensionLinks(serverLevel.getGameTime());
        migrateLegacyFilters();
        ensureNetworkMembership();
        recomputeInventoryAttachment();
        updateConnectionStatus();
        syncLitProperty(ModularPipeBlock.POWERED, connectionStatus() == 2);
        tickInfoSnapshot(serverLevel);
        tickRedstoneModules(serverLevel.getGameTime());

        if (--tickCooldown > 0) {
            return;
        }
        tickCooldown = TICK_INTERVAL;

        LogisticsNetwork network = LogisticsNetworkManager.get(serverLevel).networkAt(worldPosition);
        if (network == null) {
            return;
        }
        IItemHandler inventory = currentInventory();

        boolean craftingHandled = false;
        boolean machineBusy = machineCraftInProgress(serverLevel.getGameTime());
        for (int i = 0; i < moduleSlots.getSlots(); i++) {
            ModuleType type = moduleTypeAt(i);
            if (type == null || machineBusy && type != ModuleType.CRAFTING) {
                continue;
            }
            switch (type) {
                case SUPPLY -> {
                    IItemHandler target = requestTarget(inventory, i);
                    if (target != null) {
                        for (ItemStack filter : filtersAt(i)) {
                            if (!filter.isEmpty()) {
                                PipeTransferLogic.tryPullMatching(filter, target, worldPosition, network, !flagAt(i, ModuleConfig.WAIT_FULL),
                                        inventory != null && flagAt(i, ModuleConfig.PER_SLOT));
                            }
                        }
                    }
                }
                case EXTRACTOR -> tickExtractorModule(i, inventory, network);
                case CRAFTING -> {
                    if (!craftingHandled) {
                        NetworkCraftable craftable = networkCraftableFor(attachedCraftable());
                        if (craftable != null && !flagAt(i, ModuleConfig.FURNACE_MODE)) {
                            applyCraftingPattern(i, craftable);
                        }
                        PipeTransferLogic.tryCraftOnDemand(worldPosition, craftable, network);
                        craftingHandled = true;
                    }
                }
                case EXTENSION -> tickExtensionModule(i);
                case SUPPLY_MOD -> {
                    if (inventory != null && flagAt(i, ModuleConfig.TOGGLE)) {
                        Set<String> mods = new HashSet<>(ModuleConfig.mods(moduleSlots.getStackInSlot(i)));
                        if (!mods.isEmpty()) {
                            PipeTransferLogic.pullWanted(stack -> mods.contains(ModuleConfig.namespaceOf(stack)), inventory, worldPosition, network, ACTIVE_MOD_PULL_ITEMS);
                        }
                    }
                }
                case FLUID_EXTRACTOR -> {
                    for (int n = 0; n < fluidBatch(); n++) {
                        IFluidHandler tank = currentFluidHandler(faceAt(i));
                        boolean moved = tank != null
                                && PipeTransferLogic.tryExtractFluid(worldPosition, tank, network, fluid -> fluidModuleAllows(ModuleType.FLUID_EXTRACTOR, fluid));
                        ChemicalPort chemicals = moved ? null : currentChemicalPort(faceAt(i));
                        if (!moved && (chemicals == null
                                || !PipeTransferLogic.tryExtractChemical(worldPosition, chemicals, network, id -> chemicalModuleAllows(ModuleType.FLUID_EXTRACTOR, id)))) {
                            break;
                        }
                    }
                }
                case FLUID_OUTLET -> {
                    for (int n = 0; n < fluidBatch(); n++) {
                        IFluidHandler tank = currentFluidHandler(faceAt(i));
                        boolean moved = tank != null && PipeTransferLogic.tryPullFluid(worldPosition, tank, network, this::acceptsFluid);
                        ChemicalPort chemicals = moved ? null : currentChemicalPort(faceAt(i));
                        if (!moved && (chemicals == null || !PipeTransferLogic.tryPullChemical(worldPosition, chemicals, network, this::acceptsChemical))) {
                            break;
                        }
                    }
                }
                case FLUID_SUPPLY -> {
                    for (int n = 0; n < fluidBatch() && tickFluidSupply(i, network); n++) {
                        // One capsule ordered per round, up to the pipe's batch.
                    }
                }
                case ENERGY_CHARGER -> {
                    int drain = EnergyCellItem.drainFor(moduleSlots.getSlots());
                    int keepPercent = ModuleConfig.getInt(moduleSlots.getStackInSlot(i), ModuleConfig.LEVEL, 0);
                    for (int n = 0; n < fluidBatch(); n++) {
                        IEnergyStorage source = currentEnergyStorage();
                        if (source == null || !PipeTransferLogic.tryChargeCell(worldPosition, source, drain, keepPercent, network)) {
                            break;
                        }
                    }
                }
                case PROVIDER, BASIC, POWER, REDSTONE, LOGIC, FLUID_PROVIDER, ENERGY_DISCHARGER, ENERGY_SUPPLY -> {
                    // Passive: handled by the endpoint-role flags, the paired Power Converter (Power), or every tick in tickRedstoneModules.
                }
            }
        }
    }

    /** The live state of one Redstone module: its settings, the levels last heard on its inputs, and the sender for its output. */
    private final class RedstoneRuntime {
        final RedstoneModuleConfig.Snapshot config;
        final int[] levels = new int[RedstoneModuleConfig.INPUTS];
        final long[] lastReceived = new long[RedstoneModuleConfig.INPUTS];
        final SignalBroadcaster broadcaster;
        int passLevel;
        long passReceived = Long.MIN_VALUE / 2;
        boolean on;

        RedstoneRuntime(RedstoneModuleConfig.Snapshot config, SignalBroadcaster broadcaster) {
            this.config = config;
            this.broadcaster = broadcaster;
            Arrays.fill(lastReceived, Long.MIN_VALUE / 2);
        }

        int levelOf(int input, long now) {
            return now - lastReceived[input] > SIGNAL_TIMEOUT_TICKS ? 0 : levels[input];
        }
    }

    /** Whether the Redstone module in {@code slot} is currently sending, for the GUI. */
    public boolean redstoneOutputOn(int slot) {
        return slot >= 0 && slot < redstone.length && redstone[slot] != null && redstone[slot].on;
    }

    /** The redstone level this pipe powers its neighbour on {@code side} with. */
    public int emittedTo(Direction side) {
        return emitted[side.get3DDataValue()];
    }

    /** The level last heard on the simple tab's key of the Redstone module in {@code slot} (0 when silent), for the GUI. */
    public int redstonePassLevel(int slot) {
        if (slot < 0 || slot >= redstone.length || redstone[slot] == null || level == null) {
            return 0;
        }
        RedstoneRuntime runtime = redstone[slot];
        return level.getGameTime() - runtime.passReceived > SIGNAL_TIMEOUT_TICKS ? 0 : runtime.passLevel;
    }

    /** The level last heard on one input of the Redstone module in {@code slot} (0 when silent), for the GUI. */
    public int redstoneInputLevel(int slot, int input) {
        if (slot < 0 || slot >= redstone.length || redstone[slot] == null || level == null) {
            return 0;
        }
        return redstone[slot].levelOf(input, level.getGameTime());
    }

    private void rebuildRedstoneModules() {
        redstoneDirty = false;
        for (int i = 0; i < redstone.length; i++) {
            ItemStack module = moduleSlots.getStackInSlot(i);
            RedstoneRuntime old = redstone[i];
            if (moduleTypeAt(i) != ModuleType.REDSTONE || level == null) {
                if (old != null) {
                    old.broadcaster.release();
                    redstone[i] = null;
                }
                continue;
            }
            UUID channel = RedstoneModuleConfig.channel(module);
            RedstoneModuleConfig.Snapshot config = RedstoneModuleConfig.read(module, level.registryAccess());
            boolean sameChannel = old != null && channel.equals(old.config.output());
            if (old != null && !sameChannel) {
                old.broadcaster.release();
            }
            SignalBroadcaster broadcaster = sameChannel ? old.broadcaster
                    : new SignalBroadcaster(this, () -> channel, () -> { }, true);
            RedstoneRuntime fresh = new RedstoneRuntime(config, broadcaster);
            if (sameChannel) {
                // Keep what was heard so editing a setting doesn't blank the gate for a moment.
                System.arraycopy(old.levels, 0, fresh.levels, 0, fresh.levels.length);
                System.arraycopy(old.lastReceived, 0, fresh.lastReceived, 0, fresh.lastReceived.length);
                fresh.passLevel = old.passLevel;
                fresh.passReceived = old.passReceived;
            }
            redstone[i] = fresh;
        }
    }

    /** The live state of one Redstone Logic Card: its settings, the levels last heard on its row keys, which rows and outputs are on, and one sender per output key. */
    private final class LogicRuntime {
        final LogicCardConfig.Snapshot config;
        final int[] levels = new int[LogicCardConfig.ROWS];
        final long[] lastReceived = new long[LogicCardConfig.ROWS];
        final SignalBroadcaster[] broadcasters = new SignalBroadcaster[LogicCardConfig.OUTPUTS];
        boolean[] rowsOn = new boolean[LogicCardConfig.ROWS];
        boolean combinedOn;

        LogicRuntime(LogicCardConfig.Snapshot config) {
            this.config = config;
            Arrays.fill(lastReceived, Long.MIN_VALUE / 2);
        }

        int levelOf(int row, long now) {
            return now - lastReceived[row] > SIGNAL_TIMEOUT_TICKS ? 0 : levels[row];
        }

        void releaseAll() {
            for (int j = 0; j < broadcasters.length; j++) {
                if (broadcasters[j] != null) {
                    broadcasters[j].release();
                    broadcasters[j] = null;
                }
            }
        }
    }

    /** Whether row {@code row} of the Logic Card in {@code slot} is on, for the GUI. */
    public boolean logicRowOn(int slot, int row) {
        return slot >= 0 && slot < logic.length && logic[slot] != null && logic[slot].rowsOn[row];
    }

    /** Whether the Logic Card's combined output is on, for the GUI. */
    public boolean logicCombinedOn(int slot) {
        return slot >= 0 && slot < logic.length && logic[slot] != null && logic[slot].combinedOn;
    }

    /** The level last heard on one row key of the Logic Card in {@code slot} (0 when silent), for the GUI. */
    public int logicInputLevel(int slot, int row) {
        if (slot < 0 || slot >= logic.length || logic[slot] == null || level == null) {
            return 0;
        }
        return logic[slot].levelOf(row, level.getGameTime());
    }

    private void rebuildLogicCards() {
        for (int i = 0; i < logic.length; i++) {
            ItemStack module = moduleSlots.getStackInSlot(i);
            LogicRuntime old = logic[i];
            if (moduleTypeAt(i) != ModuleType.LOGIC || level == null) {
                if (old != null) {
                    old.releaseAll();
                    logic[i] = null;
                }
                continue;
            }
            LogicCardConfig.ensureChannels(module);
            LogicRuntime fresh = new LogicRuntime(LogicCardConfig.read(module, level.registryAccess()));
            for (int j = 0; j < LogicCardConfig.OUTPUTS; j++) {
                UUID channel = fresh.config.outputs()[j];
                SignalBroadcaster kept = old == null ? null : old.broadcasters[j];
                UUID keptChannel = old == null ? null : old.config.outputs()[j];
                if (channel != null && kept != null && channel.equals(keptChannel)) {
                    fresh.broadcasters[j] = kept;
                } else {
                    if (kept != null) {
                        kept.release();
                    }
                    if (channel != null) {
                        fresh.broadcasters[j] = new SignalBroadcaster(this, () -> channel, () -> { }, true);
                    }
                }
            }
            if (old != null) {
                System.arraycopy(old.levels, 0, fresh.levels, 0, fresh.levels.length);
                System.arraycopy(old.lastReceived, 0, fresh.lastReceived, 0, fresh.lastReceived.length);
            }
            logic[i] = fresh;
        }
    }

    private void tickLogicCards(long now) {
        for (LogicRuntime runtime : logic) {
            if (runtime == null) {
                continue;
            }
            LogicCardConfig.Snapshot config = runtime.config;
            boolean[] keyed = new boolean[LogicCardConfig.ROWS];
            int[] levels = new int[LogicCardConfig.ROWS];
            for (int i = 0; i < keyed.length; i++) {
                keyed[i] = config.inputs()[i] != null;
                levels[i] = runtime.levelOf(i, now);
            }
            runtime.rowsOn = LogicCardConfig.rowsOn(config.mode(), keyed, config.masks(), levels);
            boolean split = config.mode() == LogicCardConfig.MODE_SPLIT;
            runtime.combinedOn = !split && LogicCardConfig.combine(config.gate(), config.invertOutput(), keyed, runtime.rowsOn);
            for (int j = 0; j < LogicCardConfig.OUTPUTS; j++) {
                SignalBroadcaster broadcaster = runtime.broadcasters[j];
                if (broadcaster == null) {
                    continue;
                }
                boolean on = j == LogicCardConfig.ROWS ? runtime.combinedOn : split && runtime.rowsOn[j];
                broadcaster.setColor(config.colors()[j]);
                broadcaster.update(on ? config.outputLevel() : 0);
            }
        }
    }

    private void tickRedstoneModules(long now) {
        if (redstoneDirty) {
            rebuildRedstoneModules();
            rebuildLogicCards();
            setChanged();
        }
        tickLogicCards(now);
        for (RedstoneRuntime runtime : redstone) {
            if (runtime == null) {
                continue;
            }
            RedstoneModuleConfig.Snapshot config = runtime.config;
            boolean[] keyed = new boolean[RedstoneModuleConfig.INPUTS];
            boolean[] satisfied = new boolean[RedstoneModuleConfig.INPUTS];
            for (int i = 0; i < keyed.length; i++) {
                keyed[i] = config.inputs()[i] != null;
                satisfied[i] = RedstoneModuleConfig.isSatisfied(runtime.levelOf(i, now), config.thresholds()[i], config.inverted()[i]);
            }
            runtime.on = RedstoneModuleConfig.evaluate(config.gate(), config.invertOutput(), keyed, satisfied);
            runtime.broadcaster.setColor(config.color());
            runtime.broadcaster.update(runtime.on ? config.outputLevel() : 0);
        }
        updateEmitted(now);
    }

    private void updateEmitted(long now) {
        int[] wanted = new int[6];
        for (RedstoneRuntime runtime : redstone) {
            if (runtime == null || runtime.config.passInput() == null) {
                continue;
            }
            int heard = now - runtime.passReceived > SIGNAL_TIMEOUT_TICKS ? 0 : runtime.passLevel;
            for (int side = 0; side < 6; side++) {
                if ((runtime.config.passSides() & (1 << side)) != 0) {
                    wanted[side] = Math.max(wanted[side], heard);
                }
            }
        }
        for (int side = 0; side < 6; side++) {
            if (emitted[side] != wanted[side]) {
                emitted[side] = wanted[side];
                level.updateNeighborsAt(worldPosition, getBlockState().getBlock());
                level.updateNeighborsAt(worldPosition.relative(Direction.from3DDataValue(side)), getBlockState().getBlock());
            }
        }
    }

    @Override
    public boolean listensTo(UUID channel) {
        for (RedstoneRuntime runtime : redstone) {
            if (runtime != null && (Arrays.asList(runtime.config.inputs()).contains(channel) || channel.equals(runtime.config.passInput()))) {
                return true;
            }
        }
        for (LogicRuntime runtime : logic) {
            if (runtime != null && Arrays.asList(runtime.config.inputs()).contains(channel)) {
                return true;
            }
        }
        return false;
    }

    @Override
    public void receive(UUID channel, int signal, long now) {
        for (RedstoneRuntime runtime : redstone) {
            if (runtime == null) {
                continue;
            }
            for (int i = 0; i < runtime.config.inputs().length; i++) {
                if (channel.equals(runtime.config.inputs()[i])) {
                    runtime.levels[i] = signal;
                    runtime.lastReceived[i] = now;
                }
            }
            if (channel.equals(runtime.config.passInput())) {
                runtime.passLevel = signal;
                runtime.passReceived = now;
            }
        }
        for (LogicRuntime runtime : logic) {
            if (runtime == null) {
                continue;
            }
            for (int i = 0; i < runtime.config.inputs().length; i++) {
                if (channel.equals(runtime.config.inputs()[i])) {
                    runtime.levels[i] = signal;
                    runtime.lastReceived[i] = now;
                }
            }
        }
    }

    /** Hands the Crafting module's recipe to the attached grid, like the Crafting pipe; an empty recipe leaves the grid's own pattern alone. */
    private void applyCraftingPattern(int slot, NetworkCraftable craftable) {
        if (level == null) {
            return;
        }
        List<ItemStack> grid = ModuleConfig.read(moduleSlots.getStackInSlot(slot), ModuleConfig.PATTERN, ModuleConfig.PATTERN_SLOTS, level.registryAccess());
        if (grid.stream().anyMatch(stack -> !stack.isEmpty())) {
            craftable.applyPattern(grid);
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put("ModuleSlots", moduleSlots.serializeNBT(registries));
        if (hasLegacyFilters()) {
            tag.put("RequestFilters", legacyFilters.serializeNBT(registries));
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        if (tag.contains("ModuleSlots")) {
            moduleSlots.deserializeNBT(registries, tag.getCompound("ModuleSlots"));
        }
        if (tag.contains("ExtensionPaths")) {
            List<List<BlockPos>> paths = new ArrayList<>();
            for (net.minecraft.nbt.Tag entry : tag.getList("ExtensionPaths", net.minecraft.nbt.Tag.TAG_LONG_ARRAY)) {
                paths.add(java.util.Arrays.stream(((net.minecraft.nbt.LongArrayTag) entry).getAsLongArray()).mapToObj(BlockPos::of).toList());
            }
            extensionPaths = paths;
        }
        redstoneDirty = true;
        if (tag.contains("RequestFilters")) {
            legacyFilters.deserializeNBT(registries, tag.getCompound("RequestFilters"));
        }
    }

    private boolean hasLegacyFilters() {
        for (int i = 0; i < legacyFilters.getSlots(); i++) {
            if (!legacyFilters.getStackInSlot(i).isEmpty()) {
                return true;
            }
        }
        return false;
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable(getBlockState().getBlock().getDescriptionId());
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory playerInventory, Player player) {
        return new ModularPipeMenu(containerId, playerInventory, this);
    }
}
