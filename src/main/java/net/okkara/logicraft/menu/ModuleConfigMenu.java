package net.okkara.logicraft.menu;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.items.SlotItemHandler;
import net.okkara.logicraft.item.PowerUpgradeItem;
import net.okkara.logicraft.blockentity.pipe.ModularPipeBlockEntity;
import net.okkara.logicraft.blockentity.pipe.PipeBlockEntity;
import net.okkara.logicraft.item.module.FluidFilterEntries;
import net.okkara.logicraft.item.module.ModuleConfig;
import net.okkara.logicraft.item.module.ModuleType;
import net.okkara.logicraft.item.module.PipeModuleItem;
import net.okkara.logicraft.registry.ModMenus;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * The settings screen of one module (Request, Extractor, Basic, Crafting or Power; the Power module's is four Power Upgrade slots), edited in place on
 * the module's own stack — see {@link ModuleConfig}. It is opened either from the cog next to a
 * module in a Modular Pipe ({@link Source#pipe}, which also offers a Back button) or by
 * right-clicking the module in hand ({@link Source#hand}).
 *
 * <p>Filter modules show nine phantom filter slots and one toggle; the Crafting module shows the
 * Crafting/Furnace mode selector with a 3x3 recipe or a single furnace ingredient; the Polymorph
 * module has only its toggle; the Supply Mod module has an Active toggle, one phantom slot to pick a
 * mod from and the list of mods (Add and remove are menu buttons). Phantom slots
 * only ever hold markers, same as the pipes' own menus. Positions must match {@code
 * ModuleConfigScreen}.
 */
public class ModuleConfigMenu extends AbstractContainerMenu implements CraftingContentsMenu {

    public static final int BUTTON_TOGGLE = 0;
    public static final int BUTTON_CRAFTING_MODE = 1;
    public static final int BUTTON_FURNACE_MODE = 2;
    public static final int BUTTON_BACK = 3;
    public static final int BUTTON_PARTIAL = 4;
    public static final int BUTTON_PER_SLOT = 5;
    public static final int BUTTON_ADD_MOD = 6;
    /** Crafting module: drop the running order and send everything back into the network. */
    public static final int BUTTON_RESET_CRAFTING = 7;
    /** Supply Mod: this id plus the list index removes that mod. */
    public static final int BUTTON_REMOVE_MOD = 100;
    /** Fluid modules: pressing {@code BUTTON_FACE + n} selects face n (0 = Auto, else Direction data value + 1). */
    public static final int BUTTON_FACE = 200;
    /** Fluid modules: pressing {@code BUTTON_FILTER + n} toggles entry n of {@link FluidFilterEntries#all()}. */
    public static final int BUTTON_FILTER = 1000;
    /** Fluid Supply: {@code BUTTON_AMOUNT + 4n + k} moves entry n's target by {@link #AMOUNT_DELTAS}[k]. */
    public static final int BUTTON_AMOUNT = 10000;
    public static final int[] AMOUNT_DELTAS = {1000, -1000, 10000, -10000};
    /** Energy modules: {@code BUTTON_LEVEL + k} moves the level by the type's {@code levelDeltas()[k]}. */
    public static final int BUTTON_LEVEL = 300;
    public static final int[] SUPPLY_LEVEL_DELTAS = {-50, -10, -1, 1, 10, 50};
    public static final int[] CHARGER_LEVEL_DELTAS = {-10, -5, -1, 1, 5, 10};
    public static final int LEVEL_INV_TOP = 64;

    public static final int FILTER_X = 8;
    public static final int FILTER_Y = 25;
    public static final int FILTER_INV_TOP = 84;
    public static final int CRAFT_GRID_X = 8;
    public static final int CRAFT_GRID_Y = 44;
    public static final int CRAFT_FURNACE_X = 26;
    /** The product slot, in the middle of the screen's target cell. */
    public static final int CRAFT_TARGET_X = 110;
    public static final int CRAFT_TARGET_Y = 62;
    private static final int TARGET_SLOT = ModuleConfig.PATTERN_SLOTS + 1;
    public static final int CRAFT_FURNACE_Y = 62;
    public static final int CRAFT_INV_TOP = 130;
    public static final int POLYMORPH_INV_TOP = 52;
    public static final int EXTENSION_INV_TOP = 68;
    public static final int CARD_TAB_X = 12;
    public static final int CARD_TAB_Y = 28;
    public static final int REQUEST_INV_TOP = 112;
    public static final int MOD_SLOT_X = 8;
    public static final int MOD_SLOT_Y = 40;
    public static final int MOD_INV_TOP = 138;
    public static final int POWER_SLOT_X = 8;
    public static final int POWER_SLOT_Y = 25;
    public static final int POWER_INV_TOP = 72;
    public static final int FLUID_INV_TOP = 156;

    /** Where the edited module stack lives: in a hand, or in a slot of a Modular Pipe. */
    public record Source(@Nullable InteractionHand hand, @Nullable BlockPos pipePos, int pipeSlot) {

        public static Source hand(InteractionHand hand) {
            return new Source(hand, null, 0);
        }

        public static Source pipe(BlockPos pos, int slot) {
            return new Source(null, pos, slot);
        }

        public boolean inPipe() {
            return pipePos != null;
        }

        public void write(RegistryFriendlyByteBuf buf) {
            buf.writeBoolean(inPipe());
            if (pipePos != null) {
                buf.writeBlockPos(pipePos);
                buf.writeVarInt(pipeSlot);
            } else {
                buf.writeBoolean(hand == InteractionHand.MAIN_HAND);
            }
        }

        public static Source read(RegistryFriendlyByteBuf buf) {
            if (buf.readBoolean()) {
                return pipe(buf.readBlockPos(), buf.readVarInt());
            }
            return hand(buf.readBoolean() ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND);
        }

        /** The live module stack, or empty if it's gone. */
        public ItemStack resolve(Player player) {
            ItemStack stack = ItemStack.EMPTY;
            if (pipePos != null) {
                if (player.level().getBlockEntity(pipePos) instanceof ModularPipeBlockEntity pipe && pipeSlot < pipe.moduleSlotCount()) {
                    stack = pipe.moduleSlots().getStackInSlot(pipeSlot);
                }
            } else if (hand != null) {
                stack = player.getItemInHand(hand);
            }
            return stack.getItem() instanceof PipeModuleItem ? stack : ItemStack.EMPTY;
        }
    }

    /** Opens the settings screen for the module at {@code source}, if it has one. */
    public static void open(ServerPlayer player, Source source) {
        ItemStack module = source.resolve(player);
        if (module.isEmpty() || !ModuleConfig.isConfigurable(((PipeModuleItem) module.getItem()).type())) {
            return;
        }
        if (((PipeModuleItem) module.getItem()).type() == ModuleType.REDSTONE) {
            player.openMenu(new SimpleMenuProvider((containerId, inventory, ignored) -> new RedstoneModuleMenu(containerId, inventory, source),
                    module.getHoverName()), source::write);
            return;
        }
        if (((PipeModuleItem) module.getItem()).type() == ModuleType.LOGIC) {
            player.openMenu(new SimpleMenuProvider((containerId, inventory, ignored) -> new LogicCardMenu(containerId, inventory, source),
                    module.getHoverName()), source::write);
            return;
        }
        player.openMenu(new SimpleMenuProvider((containerId, inventory, ignored) -> new ModuleConfigMenu(containerId, inventory, source),
                module.getHoverName()), source::write);
    }

    private final Player player;
    private final Source source;
    private final CraftingContentsLink contents = new CraftingContentsLink(this::sourcePipe);
    private final ModuleType type;
    private final boolean craftingLayout;
    private final boolean toggleOnly;
    private final boolean powerLayout;
    private final boolean modLayout;
    private final boolean faceLayout;
    private final boolean levelLayout;
    private final boolean extensionLayout;
    private int linkSlotStart = -1;
    private final int playerInvStart;
    private final int hotbarEnd;
    private final int phantomEnd;

    public ModuleConfigMenu(int containerId, Inventory playerInventory, RegistryFriendlyByteBuf extraData) {
        this(containerId, playerInventory, Source.read(extraData));
    }

    public ModuleConfigMenu(int containerId, Inventory playerInventory, Source source) {
        super(ModMenus.MODULE_CONFIG.get(), containerId);
        this.player = playerInventory.player;
        this.source = source;
        ItemStack module = source.resolve(player);
        if (module.isEmpty()) {
            throw new IllegalStateException("No module to configure at " + source);
        }
        this.type = ((PipeModuleItem) module.getItem()).type();
        this.craftingLayout = type == ModuleType.CRAFTING;
        this.toggleOnly = type == ModuleType.POLYMORPH;
        this.powerLayout = type == ModuleType.POWER;
        this.modLayout = type == ModuleType.SUPPLY_MOD;
        this.faceLayout = type == ModuleType.FLUID_EXTRACTOR || type == ModuleType.FLUID_OUTLET || type == ModuleType.FLUID_SUPPLY;

        this.levelLayout = ModuleConfig.levelMax(type) > 0;
        this.extensionLayout = type == ModuleType.EXTENSION;

        var registries = player.level().registryAccess();
        Runnable onChange = this::moduleChanged;
        int invTop;
        if (craftingLayout) {
            ItemStackHandler pattern = ModuleConfig.handler(module, ModuleConfig.PATTERN, ModuleConfig.PATTERN_SLOTS, registries, onChange);
            ItemStackHandler ingredient = ModuleConfig.handler(module, ModuleConfig.INGREDIENT, 1, registries, onChange);
            for (int i = 0; i < ModuleConfig.PATTERN_SLOTS; i++) {
                addSlot(new ModeSlot(pattern, i, CRAFT_GRID_X + (i % 3) * 18, CRAFT_GRID_Y + (i / 3) * 18, false));
            }
            addSlot(new ModeSlot(ingredient, 0, CRAFT_FURNACE_X, CRAFT_FURNACE_Y, true));
            ItemStackHandler target = ModuleConfig.handler(module, ModuleConfig.TARGET, 1, registries, onChange);
            addSlot(new ModeSlot(target, 0, CRAFT_TARGET_X, CRAFT_TARGET_Y, false));
            ItemStackHandler links = ModuleConfig.handler(module, ModuleConfig.EXTENSION_LINKS, ModuleConfig.EXTENSION_LINK_SLOTS, registries, onChange);
            linkSlotStart = slots.size();
            for (int i = 0; i < ModuleConfig.EXTENSION_LINK_SLOTS; i++) {
                addSlot(new PhantomSlot(links, i, CARD_TAB_X + i * 18, CARD_TAB_Y) {
                    @Override
                    public boolean isActive() {
                        return contents.extensionsTab();
                    }
                });
            }
            invTop = CRAFT_INV_TOP;
        } else if (powerLayout) {
            ItemStackHandler upgrades = ModuleConfig.handler(module, ModuleConfig.UPGRADES, ModuleConfig.POWER_UPGRADE_SLOTS, registries, onChange);
            for (int i = 0; i < ModuleConfig.POWER_UPGRADE_SLOTS; i++) {
                addSlot(new UpgradeSlot(upgrades, i, POWER_SLOT_X + i * 18, POWER_SLOT_Y));
            }
            invTop = POWER_INV_TOP;
        } else if (modLayout) {
            ItemStackHandler pick = ModuleConfig.handler(module, ModuleConfig.MOD_PICK, 1, registries, onChange);
            addSlot(new PhantomSlot(pick, 0, MOD_SLOT_X, MOD_SLOT_Y));
            invTop = MOD_INV_TOP;
        } else if (extensionLayout) {
            ItemStackHandler items = ModuleConfig.handler(module, ModuleConfig.EXTENSION, ModuleConfig.EXTENSION_SLOTS, registries, onChange);
            for (int i = 0; i < ModuleConfig.EXTENSION_SLOTS; i++) {
                addSlot(new PhantomSlot(items, i, FILTER_X + i * 18, FILTER_Y + 12));
            }
            invTop = EXTENSION_INV_TOP;
        } else if (levelLayout) {
            invTop = LEVEL_INV_TOP;
        } else if (toggleOnly) {
            invTop = POLYMORPH_INV_TOP;
        } else if (faceLayout) {
            invTop = FLUID_INV_TOP;
        } else {
            ItemStackHandler filters = ModuleConfig.handler(module, ModuleConfig.FILTERS, ModuleConfig.FILTER_SLOTS, registries, onChange);
            for (int i = 0; i < ModuleConfig.FILTER_SLOTS; i++) {
                addSlot(new PhantomSlot(filters, i, FILTER_X + i * 18, FILTER_Y));
            }
            invTop = inventoryTop();
        }
        this.playerInvStart = slots.size();
        addPlayerInventory(playerInventory, invTop);
        this.hotbarEnd = slots.size();
        this.phantomEnd = powerLayout ? 0 : playerInvStart;

        addDataSlot(flagSlot(ModuleConfig.TOGGLE));
        addDataSlot(flagSlot(ModuleConfig.FURNACE_MODE));
        addDataSlot(flagSlot(ModuleConfig.WAIT_FULL));
        addDataSlot(flagSlot(ModuleConfig.PER_SLOT));
        addDataSlot(new DataSlot() {
            @Override
            public int get() {
                return ModuleConfig.getInt(source.resolve(player), ModuleConfig.LEVEL, 0);
            }

            @Override
            public void set(int value) {
                ItemStack module = source.resolve(player);
                if (!module.isEmpty() && ModuleConfig.getInt(module, ModuleConfig.LEVEL, 0) != value) {
                    ModuleConfig.setInt(module, ModuleConfig.LEVEL, value);
                    moduleChanged();
                }
            }
        });
        addDataSlot(new DataSlot() {
            @Override
            public int get() {
                return ModuleConfig.getInt(source.resolve(player), ModuleConfig.FACE, 0);
            }

            @Override
            public void set(int value) {
                ItemStack module = source.resolve(player);
                if (!module.isEmpty() && ModuleConfig.getInt(module, ModuleConfig.FACE, 0) != value) {
                    ModuleConfig.setInt(module, ModuleConfig.FACE, value);
                    moduleChanged();
                }
            }
        });
    }

    private DataSlot flagSlot(String key) {
        return new DataSlot() {
            @Override
            public int get() {
                return ModuleConfig.flag(source.resolve(player), key) ? 1 : 0;
            }

            @Override
            public void set(int value) {
                ItemStack module = source.resolve(player);
                if (!module.isEmpty() && ModuleConfig.flag(module, key) != (value != 0)) {
                    ModuleConfig.setFlag(module, key, value != 0);
                    moduleChanged();
                }
            }
        };
    }

    /** Settings sit inside the pipe's module stack, which the pipe only saves when told. */
    private void moduleChanged() {
        if (source.pipePos() != null && player.level().getBlockEntity(source.pipePos()) instanceof ModularPipeBlockEntity pipe) {
            pipe.moduleConfigChanged();
        }
    }

    private void addPlayerInventory(Inventory playerInventory, int top) {
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(playerInventory, col + row * 9 + 9, 8 + col * 18, top + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            int index = col;
            // The module being edited can't be moved out from under its own screen.
            boolean held = source.hand() == InteractionHand.MAIN_HAND && index == playerInventory.selected;
            addSlot(new Slot(playerInventory, index, 8 + col * 18, top + 58) {
                @Override
                public boolean mayPickup(Player player) {
                    return !held && super.mayPickup(player);
                }

                @Override
                public boolean mayPlace(ItemStack stack) {
                    return !held && super.mayPlace(stack);
                }
            });
        }
    }

    public ModuleType type() {
        return type;
    }

    @Nullable
    private PipeBlockEntity sourcePipe() {
        BlockPos pos = source.pipePos();
        return pos != null && player.level().getBlockEntity(pos) instanceof PipeBlockEntity pipe ? pipe : null;
    }

    @Override
    public CraftingContentsLink contentsLink() {
        return contents;
    }

    @Override
    public void broadcastChanges() {
        super.broadcastChanges();
        contents.tick(player);
        if (type == ModuleType.FLUID_SUPPLY && player instanceof ServerPlayer serverPlayer && ++availableTimer % 10 == 1) {
            PipeBlockEntity pipe = sourcePipe();
            if (pipe != null) {
                List<String> ids = pipe.providedFluidIds();
                if (!ids.equals(sentAvailable)) {
                    sentAvailable = ids;
                    net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(serverPlayer, new net.okkara.logicraft.network.AvailableFluidsPacket(ids));
                }
            }
        }
    }

    private int availableTimer;
    private List<String> sentAvailable;
    @Nullable
    private Set<String> availableFluids;

    public void setAvailableFluids(List<String> ids) {
        availableFluids = new HashSet<>(ids);
    }

    /** Fluid Supply: the ids the network's providers hold, or null while unknown (then every entry is listed). */
    @Nullable
    public Set<String> availableFluids() {
        return availableFluids;
    }

    public boolean craftingLayout() {
        return craftingLayout;
    }

    public boolean inPipe() {
        return source.inPipe();
    }

    public boolean toggleOnly() {
        return toggleOnly;
    }

    public boolean powerLayout() {
        return powerLayout;
    }

    /** RF per tick the edited Power module delivers with the upgrades currently in its slots. */
    public int powerRate() {
        List<ItemStack> upgrades = new ArrayList<>(ModuleConfig.POWER_UPGRADE_SLOTS);
        for (int i = 0; i < ModuleConfig.POWER_UPGRADE_SLOTS; i++) {
            upgrades.add(slots.get(i).getItem());
        }
        return ModuleConfig.powerRate(upgrades);
    }

    public boolean modLayout() {
        return modLayout;
    }

    /** The mod namespaces listed on the edited Supply Mod module. */
    public List<String> mods() {
        return ModuleConfig.mods(source.resolve(player));
    }

    /** The namespace of the item in the pick slot, or null while it is empty. */
    @Nullable
    public String pickedMod() {
        ItemStack picked = slots.get(0).getItem();
        return picked.isEmpty() ? null : ModuleConfig.namespaceOf(picked);
    }

    public boolean canAddMod() {
        String picked = pickedMod();
        return picked != null && !mods().contains(picked);
    }

    public int inventoryTop() {
        return extensionLayout ? EXTENSION_INV_TOP : craftingLayout ? CRAFT_INV_TOP : levelLayout ? LEVEL_INV_TOP : powerLayout ? POWER_INV_TOP : modLayout ? MOD_INV_TOP : toggleOnly ? POLYMORPH_INV_TOP
                : type == ModuleType.SUPPLY ? REQUEST_INV_TOP : faceLayout ? FLUID_INV_TOP : FILTER_INV_TOP;
    }

    /** The fluid and gas ids listed on the edited fluid module. */
    public List<String> fluidFilter() {
        return ModuleConfig.fluidFilter(source.resolve(player));
    }

    public boolean supplyAmounts() {
        return type == ModuleType.FLUID_SUPPLY;
    }

    /** The target in mB set for {@code id} on a Fluid Supply module. */
    public int fluidTarget(String id) {
        return ModuleConfig.fluidTarget(source.resolve(player), id);
    }

    public boolean faceLayout() {
        return faceLayout;
    }

    public boolean levelLayout() {
        return levelLayout;
    }

    /** Whether any link slot of a Crafting module holds an Extension module. */
    public boolean hasExtensionLinks() {
        for (int i = 0; linkSlotStart >= 0 && i < ModuleConfig.EXTENSION_LINK_SLOTS; i++) {
            if (!slots.get(linkSlotStart + i).getItem().isEmpty()) {
                return true;
            }
        }
        return false;
    }

    public boolean extensionLayout() {
        return extensionLayout;
    }

    public int level() {
        return ModuleConfig.getInt(source.resolve(player), ModuleConfig.LEVEL, 0);
    }

    public int[] levelDeltas() {
        return type == ModuleType.ENERGY_SUPPLY ? SUPPLY_LEVEL_DELTAS : CHARGER_LEVEL_DELTAS;
    }

    /** 0 = Auto, else Direction's 3D data value + 1. */
    public int faceState() {
        return ModuleConfig.getInt(source.resolve(player), ModuleConfig.FACE, 0);
    }

    public boolean toggleState() {
        return ModuleConfig.flag(source.resolve(player), ModuleConfig.TOGGLE);
    }

    public boolean partialState() {
        return !ModuleConfig.flag(source.resolve(player), ModuleConfig.WAIT_FULL);
    }

    public boolean perSlotState() {
        return ModuleConfig.flag(source.resolve(player), ModuleConfig.PER_SLOT);
    }

    public boolean furnaceMode() {
        return ModuleConfig.flag(source.resolve(player), ModuleConfig.FURNACE_MODE);
    }

    /** The recipe grid's current markers, row-major (crafting layout only). */
    public List<ItemStack> patternStacks() {
        List<ItemStack> stacks = new ArrayList<>(ModuleConfig.PATTERN_SLOTS);
        for (int i = 0; i < ModuleConfig.PATTERN_SLOTS; i++) {
            stacks.add(slots.get(i).getItem());
        }
        return stacks;
    }

    /** The product the player marked for a machine, or empty (crafting layout only). */
    public ItemStack targetStack() {
        return slots.get(TARGET_SLOT).getItem();
    }

    public ItemStack furnaceInput() {
        return slots.get(ModuleConfig.PATTERN_SLOTS).getItem();
    }

    /** What a filter slot is set to when marked with {@code held}: a Request filter keeps the held count (its target amount). */
    private ItemStack markerFor(ItemStack held) {
        return type == ModuleType.SUPPLY ? held.copy() : held.copyWithCount(1);
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        ItemStack module = source.resolve(player);
        if (module.isEmpty()) {
            return false;
        }
        if (modLayout && id >= BUTTON_REMOVE_MOD) {
            if (ModuleConfig.removeMod(module, id - BUTTON_REMOVE_MOD)) {
                moduleChanged();
            }
            return true;
        }
        if (levelLayout && id >= BUTTON_LEVEL && id < BUTTON_LEVEL + levelDeltas().length) {
            int level = ModuleConfig.getInt(module, ModuleConfig.LEVEL, 0) + levelDeltas()[id - BUTTON_LEVEL];
            ModuleConfig.setInt(module, ModuleConfig.LEVEL, Math.max(0, Math.min(ModuleConfig.levelMax(type), level)));
            moduleChanged();
            return true;
        }
        if (faceLayout && id >= BUTTON_AMOUNT) {
            List<FluidFilterEntries.Entry> entries = FluidFilterEntries.all();
            int index = (id - BUTTON_AMOUNT) / 4;
            if (type != ModuleType.FLUID_SUPPLY || index >= entries.size() || !ModuleConfig.fluidFilter(module).contains(entries.get(index).id())) {
                return false;
            }
            ModuleConfig.adjustFluidTarget(module, entries.get(index).id(), AMOUNT_DELTAS[(id - BUTTON_AMOUNT) % 4]);
            moduleChanged();
            return true;
        }
        if (faceLayout && id >= BUTTON_FILTER) {
            List<FluidFilterEntries.Entry> entries = FluidFilterEntries.all();
            if (id - BUTTON_FILTER < entries.size()) {
                ModuleConfig.toggleFluidFilter(module, entries.get(id - BUTTON_FILTER).id());
                moduleChanged();
                return true;
            }
            return false;
        }
        if (faceLayout && id >= BUTTON_FACE && id <= BUTTON_FACE + 6) {
            ModuleConfig.setInt(module, ModuleConfig.FACE, id - BUTTON_FACE);
            moduleChanged();
            return true;
        }
        switch (id) {
            case BUTTON_ADD_MOD -> {
                String picked = modLayout ? pickedMod() : null;
                if (picked != null && ModuleConfig.addMod(module, picked)) {
                    moduleChanged();
                }
                return picked != null;
            }
            case BUTTON_TOGGLE -> {
                ModuleConfig.setFlag(module, ModuleConfig.TOGGLE, !ModuleConfig.flag(module, ModuleConfig.TOGGLE));
                moduleChanged();
                return true;
            }
            case BUTTON_PARTIAL -> {
                ModuleConfig.setFlag(module, ModuleConfig.WAIT_FULL, !ModuleConfig.flag(module, ModuleConfig.WAIT_FULL));
                moduleChanged();
                return true;
            }
            case BUTTON_PER_SLOT -> {
                ModuleConfig.setFlag(module, ModuleConfig.PER_SLOT, !ModuleConfig.flag(module, ModuleConfig.PER_SLOT));
                moduleChanged();
                return true;
            }
            case CraftingContentsLink.BUTTON_SHOW, CraftingContentsLink.BUTTON_SEND_ALL -> {
                return craftingLayout && inPipe() && contents.handleButton(player, id);
            }
            case CraftingContentsLink.BUTTON_HIDE, CraftingContentsLink.BUTTON_EXTENSIONS -> {
                return craftingLayout && contents.handleButton(player, id);
            }
            case BUTTON_RESET_CRAFTING -> {
                PipeBlockEntity pipe = craftingLayout ? sourcePipe() : null;
                if (pipe == null) {
                    return false;
                }
                int moved = net.okkara.logicraft.blockentity.pipe.CraftingContents.sendAllToNetwork(pipe);
                player.displayClientMessage(Component.translatable("gui.logicraft.crafting_contents.reset", moved), true);
                return true;
            }
            case BUTTON_CRAFTING_MODE, BUTTON_FURNACE_MODE -> {
                ModuleConfig.setFlag(module, ModuleConfig.FURNACE_MODE, id == BUTTON_FURNACE_MODE);
                moduleChanged();
                return true;
            }
            case BUTTON_BACK -> {
                BlockPos pos = source.pipePos();
                if (pos != null && player instanceof ServerPlayer serverPlayer
                        && player.level().getBlockEntity(pos) instanceof ModularPipeBlockEntity pipe) {
                    serverPlayer.openMenu(pipe, buf -> buf.writeBlockPos(pos));
                    return true;
                }
            }
            default -> {
            }
        }
        return false;
    }

    @Override
    public void clicked(int slotId, int button, ClickType clickType, Player player) {
        if (slotId < 0 || slotId >= phantomEnd) {
            super.clicked(slotId, button, clickType, player);
            return;
        }
        Slot slot = slots.get(slotId);
        if (!slot.isActive()) {
            return;
        }
        if (linkSlotStart >= 0 && slotId >= linkSlotStart && slotId < linkSlotStart + ModuleConfig.EXTENSION_LINK_SLOTS) {
            clickLink(slot, clickType);
        } else if (craftingLayout && slotId == TARGET_SLOT || extensionLayout && slotId < ModuleConfig.EXTENSION_SLOTS) {
            PhantomSlot.clickCounted(slot, getCarried(), button, clickType);
        } else if (clickType == ClickType.PICKUP || clickType == ClickType.QUICK_MOVE) {
            ItemStack carried = getCarried();
            if (clickType == ClickType.PICKUP && !carried.isEmpty()) {
                slot.set(craftingLayout ? carried.copyWithCount(1) : markerFor(carried));
            } else {
                slot.set(ItemStack.EMPTY);
            }
        }
    }

    /**
     * A link slot only copies the Extension module shown to it. A module nobody has linked yet gets its
     * id stamped first (on the module in hand, so the player keeps it to put in a pipe).
     */
    private void clickLink(Slot slot, ClickType clickType) {
        ItemStack carried = getCarried();
        boolean extension = carried.getItem() instanceof PipeModuleItem module && module.type() == ModuleType.EXTENSION;
        if (clickType != ClickType.PICKUP || !extension) {
            slot.set(ItemStack.EMPTY);
            return;
        }
        if (net.okkara.logicraft.item.module.ExtensionLink.get(carried) == null) {
            net.okkara.logicraft.item.module.ExtensionLink.stamp(carried, java.util.UUID.randomUUID());
        }
        slot.set(carried.copyWithCount(1));
    }

    /** Shift-clicking an inventory item marks it in the next free phantom slot instead of moving it. */
    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        if (powerLayout) {
            return quickMoveUpgrade(index);
        }
        if (faceLayout) {
            return ItemStack.EMPTY;
        }
        if (index < playerInvStart || index >= hotbarEnd) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slots.get(index).getItem();
        if (stack.isEmpty()) {
            return ItemStack.EMPTY;
        }
        if (craftingLayout && furnaceMode()) {
            slots.get(ModuleConfig.PATTERN_SLOTS).set(stack.copyWithCount(1));
            return ItemStack.EMPTY;
        }
        if (modLayout) {
            slots.get(0).set(stack.copyWithCount(1));
            return ItemStack.EMPTY;
        }
        int count = craftingLayout ? ModuleConfig.PATTERN_SLOTS : extensionLayout ? ModuleConfig.EXTENSION_SLOTS : ModuleConfig.FILTER_SLOTS;
        int firstFree = -1;
        for (int i = 0; i < count; i++) {
            ItemStack marked = slots.get(i).getItem();
            if (marked.isEmpty()) {
                if (firstFree < 0) {
                    firstFree = i;
                }
            } else if (!craftingLayout && ItemStack.isSameItemSameComponents(marked, stack)) {
                return ItemStack.EMPTY;
            }
        }
        if (firstFree >= 0) {
            slots.get(firstFree).set(craftingLayout ? stack.copyWithCount(1) : markerFor(stack));
        }
        return ItemStack.EMPTY;
    }

    /** Power layout: upgrades are real items, so shift-click moves them between the module's slots and the inventory. */
    private ItemStack quickMoveUpgrade(int index) {
        Slot slot = slots.get(index);
        if (!slot.hasItem()) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getItem();
        ItemStack original = stack.copy();
        boolean moved = index < playerInvStart
                ? moveItemStackTo(stack, playerInvStart, hotbarEnd, true)
                : stack.getItem() instanceof PowerUpgradeItem && moveItemStackTo(stack, 0, playerInvStart, false);
        if (!moved) {
            return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) {
            slot.setByPlayer(ItemStack.EMPTY);
        } else {
            slot.setChanged();
        }
        return original;
    }

    @Override
    public boolean stillValid(Player player) {
        ItemStack module = source.resolve(player);
        if (module.isEmpty() || ((PipeModuleItem) module.getItem()).type() != type) {
            return false;
        }
        BlockPos pos = source.pipePos();
        return pos == null || player.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) <= 64.0;
    }

    /** A real slot holding one Power Upgrade of the edited Power module. */
    private static final class UpgradeSlot extends SlotItemHandler {

        UpgradeSlot(IItemHandler handler, int index, int x, int y) {
            super(handler, index, x, y);
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return stack.getItem() instanceof PowerUpgradeItem;
        }

        @Override
        public int getMaxStackSize() {
            return 1;
        }
    }

    /** A phantom slot that's only present in one of the Crafting module's two modes. */
    private final class ModeSlot extends PhantomSlot {

        private final boolean furnaceSlot;

        ModeSlot(IItemHandler handler, int index, int x, int y, boolean furnaceSlot) {
            super(handler, index, x, y);
            this.furnaceSlot = furnaceSlot;
        }

        @Override
        public boolean isActive() {
            return !contents.showing() && furnaceMode() == furnaceSlot;
        }
    }
}
