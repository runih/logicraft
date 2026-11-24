package net.okkara.logiflow.blockentity.pipe;

import net.minecraft.core.BlockPos;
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
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.okkara.logiflow.block.pipe.ModularPipeBlock;
import net.okkara.logiflow.blockentity.NetworkCraftable;
import net.okkara.logiflow.item.module.ModuleType;
import net.okkara.logiflow.item.module.PipeModuleItem;
import net.okkara.logiflow.item.module.PowerLink;
import net.okkara.logiflow.logistics.LogisticsNetwork;
import net.okkara.logiflow.logistics.LogisticsNetworkManager;
import net.okkara.logiflow.menu.ModularPipeMenu;
import net.okkara.logiflow.registry.ModBlockEntities;

import javax.annotation.Nullable;
import java.util.UUID;

/**
 * One Modular Pipe of any tier. {@link #moduleSlotCount} comes from the block itself (each tier
 * is a distinct {@link ModularPipeBlock} instance), not from this class, since every tier shares
 * the same behavior and only differs in how many module slots it has.
 *
 * <p>Every filled module slot runs independently every tick ({@link #tick()}) — that's the whole
 * point of "modular" over a fixed pipe type. A Request module's filter/target lives in {@link
 * #requestFilters}, index-aligned with {@link #moduleSlots} (slot {@code i}'s filter is {@code
 * requestFilters.getStackInSlot(i)}), rather than inside the module item itself, since a slot's
 * filter is "this pipe's business", not something that should travel with the item if it's ever
 * removed and placed in a different pipe.
 */
public class ModularPipeBlockEntity extends RoutingPipeBlockEntity implements MenuProvider {

    private static final int TICK_INTERVAL = 10;

    private final ItemStackHandler moduleSlots;
    private final ItemStackHandler requestFilters;
    /** Fractional items an Extractor module has earned but not yet sent, so slow tiers can run below one item per cycle. */
    private final double[] extractBudget;
    private int tickCooldown;
    private final FurnaceNetworkCraftable.Orders furnaceOrders = new FurnaceNetworkCraftable.Orders();

    public ModularPipeBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.MODULAR_PIPE.get(), pos, state);
        int slots = ((ModularPipeBlock) state.getBlock()).moduleSlotCount();
        this.moduleSlots = new ItemStackHandler(slots) {
            @Override
            public boolean isItemValid(int slot, ItemStack stack) {
                return stack.getItem() instanceof PipeModuleItem;
            }

            @Override
            protected void onContentsChanged(int slot) {
                setChanged();
                syncToClients();
                if (level instanceof ServerLevel serverLevel) {
                    LogisticsNetworkManager.get(serverLevel).onTopologyChanged(worldPosition);
                }
            }
        };
        this.requestFilters = new ItemStackHandler(slots) {
            @Override
            protected void onContentsChanged(int slot) {
                setChanged();
            }
        };
        this.extractBudget = new double[slots];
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
        extractBudget[slot] -= PipeTransferLogic.pushUpTo(inventory, worldPosition, network, allowed);
    }

    public int moduleSlotCount() {
        return moduleSlots.getSlots();
    }

    public ItemStackHandler moduleSlots() {
        return moduleSlots;
    }

    public ItemStackHandler requestFilters() {
        return requestFilters;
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

    @Override
    public void dropContents(Level level, BlockPos pos) {
        super.dropContents(level, pos);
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
    public boolean actsAsRequestEndpoint() {
        return hasModule(ModuleType.REQUEST) || hasModule(ModuleType.POLYMORPH) || hasModule(ModuleType.CRAFTING);
    }

    @Override
    public boolean actsAsSupplyEndpoint() {
        return hasModule(ModuleType.SUPPLY) || hasModule(ModuleType.CRAFTING);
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
     * Furnace/Smoker/Blast Furnace instead, fed from the Crafting module's own filter slot (the
     * same {@link #requestFilters} entry a Request module would otherwise use as its target/
     * amount — repurposed here as "what to feed the furnace", since the two module types never
     * occupy the same slot index at once). {@code null} if neither applies.
     */
    @Nullable
    private NetworkCraftable networkCraftableFor(@Nullable BlockEntity target) {
        if (target instanceof NetworkCraftable craftable) {
            return craftable.isIdleAndEmpty() ? null : craftable;
        }
        if (target instanceof AbstractFurnaceBlockEntity furnace) {
            int slot = craftingModuleSlot();
            ItemStack ingredient = slot >= 0 ? requestFilters.getStackInSlot(slot) : ItemStack.EMPTY;
            return new FurnaceNetworkCraftable(furnace, ingredient, furnaceOrders);
        }
        int slot = craftingModuleSlot();
        Direction side = inventorySide();
        return slot < 0 || side == null ? null
                : MachineNetworkCraftable.of(target, side.getOpposite(), requestFilters.getStackInSlot(slot), furnaceOrders);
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
    @Nullable
    @Override
    public IItemHandler currentInventory() {
        if (hasModule(ModuleType.CRAFTING) && !(attachedCraftable() instanceof NetworkCraftable)) {
            NetworkCraftable cooking = networkCraftableFor(attachedCraftable());
            if (cooking != null) {
                return cooking.ingredientInputHandler();
            }
        }
        return super.currentInventory();
    }

    @Nullable
    @Override
    public IItemHandler deliveryInventory() {
        IItemHandler inventory = currentInventory();
        NetworkCraftable craftable = networkCraftable();
        return craftable != null && craftable.usesPipeBuffer() ? withCraftBuffer(inventory, false) : inventory;
    }

    @Override
    public boolean actsAsBasicEndpoint() {
        return hasModule(ModuleType.BASIC);
    }

    /**
     * Checks both a Request module's manual filter and a Polymorph module's automatic one (target
     * = the attached inventory filled entirely with whatever's already present, not just one
     * stack of it — the downstream insert simulation in {@link PipeTransferLogic} still caps the
     * actual amount moved to however much room genuinely exists) and returns whichever deficit is
     * largest, so {@link PipeTransferLogic#findDestination} can treat this pipe as one request
     * destination regardless of how many request-capable modules it holds or why they want the
     * item.
     */
    @Override
    public int deficitFor(ItemStack template, LogisticsNetwork network) {
        if (template.isEmpty()) {
            return 0;
        }
        NetworkCraftable craftable = hasModule(ModuleType.CRAFTING) ? networkCraftableFor(attachedCraftable()) : null;
        if (craftable != null) {
            Integer need = craftable.pendingIngredientNeed().get(template.getItem());
            if (need != null && need > 0) {
                return need;
            }
        }
        IItemHandler inventory = currentInventory();
        if (inventory == null) {
            return 0;
        }
        int best = 0;
        for (int i = 0; i < moduleSlots.getSlots(); i++) {
            ModuleType type = moduleTypeAt(i);
            int target;
            if (type == ModuleType.REQUEST) {
                ItemStack filter = requestFilters.getStackInSlot(i);
                if (filter.isEmpty() || !ItemStack.isSameItemSameComponents(filter, template)) {
                    continue;
                }
                target = filter.getCount();
            } else if (type == ModuleType.POLYMORPH) {
                if (PipeTransferLogic.countMatching(inventory, template) <= 0) {
                    continue;
                }
                target = inventory.getSlots() * template.getMaxStackSize();
            } else {
                continue;
            }
            int deficit = target - PipeTransferLogic.countMatching(inventory, template) - network.countInFlightTo(worldPosition, template);
            best = Math.max(best, deficit);
        }
        return Math.max(best, 0);
    }

    public void tick() {
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }
        ensureNetworkMembership();
        recomputeInventoryAttachment();
        updateConnectionStatus();
        syncLitProperty(ModularPipeBlock.POWERED, connectionStatus() == 2);
        tickInfoSnapshot(serverLevel);

        if (--tickCooldown > 0) {
            return;
        }
        tickCooldown = TICK_INTERVAL;

        LogisticsNetwork network = LogisticsNetworkManager.get(serverLevel).networkAt(worldPosition);
        if (network == null) {
            return;
        }
        IItemHandler inventory = currentInventory();

        boolean polymorphHandled = false;
        boolean craftingHandled = false;
        for (int i = 0; i < moduleSlots.getSlots(); i++) {
            ModuleType type = moduleTypeAt(i);
            if (type == null) {
                continue;
            }
            switch (type) {
                case REQUEST -> {
                    if (inventory != null) {
                        ItemStack filter = requestFilters.getStackInSlot(i);
                        if (!filter.isEmpty()) {
                            PipeTransferLogic.tryPullMatching(filter, inventory, worldPosition, network);
                        }
                    }
                }
                case EXTRACTOR -> tickExtractorModule(i, inventory, network);
                case POLYMORPH -> {
                    if (!polymorphHandled) {
                        tickPolymorph(inventory, network);
                        polymorphHandled = true;
                    }
                }
                case CRAFTING -> {
                    if (!craftingHandled) {
                        PipeTransferLogic.tryCraftOnDemand(worldPosition, networkCraftableFor(attachedCraftable()), network);
                        craftingHandled = true;
                    }
                }
                case SUPPLY, BASIC, WITHDRAW, POWER -> {
                    // Passive: handled by the endpoint-role flags, this pipe's own GUI (Withdraw), or the paired Power Converter (Power).
                }
            }
        }
    }

    /**
     * Keeps restocking whatever item types already sit in the attached inventory — not capped at
     * one stack of each, but at "the whole inventory full of it" ({@code slots * maxStackSize}),
     * so a chest with free slots keeps receiving more instead of stopping once the first slot
     * tops out. The real ceiling is still whatever room and network stock genuinely exist; this
     * target is deliberately generous so it's never the thing standing in the way.
     */
    private void tickPolymorph(@Nullable IItemHandler inventory, LogisticsNetwork network) {
        if (inventory == null) {
            return;
        }
        for (int slot = 0; slot < inventory.getSlots(); slot++) {
            ItemStack stack = inventory.getStackInSlot(slot);
            if (stack.isEmpty()) {
                continue;
            }
            ItemStack template = stack.copyWithCount(inventory.getSlots() * stack.getMaxStackSize());
            PipeTransferLogic.tryPullMatching(template, inventory, worldPosition, network);
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put("ModuleSlots", moduleSlots.serializeNBT(registries));
        tag.put("RequestFilters", requestFilters.serializeNBT(registries));
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        if (tag.contains("ModuleSlots")) {
            moduleSlots.deserializeNBT(registries, tag.getCompound("ModuleSlots"));
        }
        if (tag.contains("RequestFilters")) {
            requestFilters.deserializeNBT(registries, tag.getCompound("RequestFilters"));
        }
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
