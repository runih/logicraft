package net.okkara.logicraft.menu;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.items.SlotItemHandler;
import net.okkara.logicraft.blockentity.pipe.ModularPipeBlockEntity;
import net.okkara.logicraft.item.module.LogicCardConfig;
import net.okkara.logicraft.item.module.ModuleConfig;
import net.okkara.logicraft.item.module.ModuleType;
import net.okkara.logicraft.item.module.PipeModuleItem;
import net.okkara.logicraft.registry.ModMenus;

/**
 * The settings screen of a Redstone Logic Card: per row a key slot and a Mask Card slot, plus the output key slots. Which
 * slots exist depends on the mode: Combine uses all four row keys and one output key, Split uses row 0's key and one
 * output key per row. Settings live in the module stack (see {@link LogicCardConfig}); the live levels only exist while it sits in a pipe.
 */
public class LogicCardMenu extends AbstractContainerMenu {

    public static final int ROWS = LogicCardConfig.ROWS;

    public static final int BUTTON_MODE_BASE = 0;
    public static final int BUTTON_GATE_BASE = 2;
    public static final int BUTTON_NOT = 5;
    public static final int BUTTON_LEVEL_DOWN = 6;
    public static final int BUTTON_LEVEL_UP = 7;
    public static final int BUTTON_BACK = 20;

    private static final int MODE = 0;
    private static final int GATE = 1;
    private static final int NOT = 2;
    private static final int OUT_LEVEL = 3;
    private static final int COMBINED_ON = 4;
    private static final int LEVELS = 5;
    private static final int ROWS_ON = LEVELS + ROWS;
    private static final int DATA_COUNT = ROWS_ON + ROWS;

    public static final int ROW_Y = 32;
    public static final int ROW_PITCH = 24;
    public static final int KEY_X = 8;
    public static final int MASK_X = 30;
    public static final int SPLIT_OUT_X = 196;
    public static final int COMBINE_OUT_X = 8;
    public static final int COMBINE_OUT_Y = 146;
    public static final int INVENTORY_X = 32;
    public static final int INVENTORY_Y = 176;

    private final Player player;
    private final ModuleConfigMenu.Source source;
    private final ContainerData data;

    public LogicCardMenu(int containerId, Inventory playerInventory, RegistryFriendlyByteBuf extraData) {
        this(containerId, playerInventory, ModuleConfigMenu.Source.read(extraData), new SimpleContainerData(DATA_COUNT));
    }

    public LogicCardMenu(int containerId, Inventory playerInventory, ModuleConfigMenu.Source source) {
        this(containerId, playerInventory, source, liveData(playerInventory.player, source));
    }

    private LogicCardMenu(int containerId, Inventory playerInventory, ModuleConfigMenu.Source source, ContainerData data) {
        super(ModMenus.LOGIC_CARD.get(), containerId);
        this.player = playerInventory.player;
        this.source = source;
        this.data = data;
        addDataSlots(data);

        ItemStack module = source.resolve(player);
        ItemStackHandler slots;
        if (module.isEmpty()) {
            slots = new ItemStackHandler(LogicCardConfig.SLOT_COUNT);
        } else {
            if (!player.level().isClientSide) {
                LogicCardConfig.ensureChannels(module);
            }
            slots = LogicCardConfig.slots(module, player.level().registryAccess(), this::moduleChanged);
        }
        for (int i = 0; i < ROWS; i++) {
            int y = ROW_Y + i * ROW_PITCH;
            int row = i;
            addSlot(new ModeSlot(slots, LogicCardConfig.KEY_BASE + i, KEY_X + 1, y + 1, () -> row == 0 || !isSplit()));
        }
        for (int i = 0; i < ROWS; i++) {
            addSlot(new ModeSlot(slots, LogicCardConfig.MASK_BASE + i, MASK_X + 1, ROW_Y + i * ROW_PITCH + 1, () -> true));
        }
        for (int i = 0; i < ROWS; i++) {
            addSlot(new ModeSlot(slots, LogicCardConfig.outputSlot(i), SPLIT_OUT_X + 1, ROW_Y + i * ROW_PITCH + 1, this::isSplit));
        }
        addSlot(new ModeSlot(slots, LogicCardConfig.COMBINE_OUT, COMBINE_OUT_X + 1, COMBINE_OUT_Y + 1, () -> !isSplit()));
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(playerInventory, col + row * 9 + 9, INVENTORY_X + col * 18, INVENTORY_Y + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            boolean held = source.hand() == InteractionHand.MAIN_HAND && col == playerInventory.selected;
            addSlot(new Slot(playerInventory, col, INVENTORY_X + col * 18, INVENTORY_Y + 58) {
                @Override
                public boolean mayPickup(Player player) {
                    return !held && super.mayPickup(player);
                }
            });
        }
    }

    /** A slot that only exists in the modes where {@code active} says so. */
    private static final class ModeSlot extends SlotItemHandler {
        private final java.util.function.BooleanSupplier active;

        ModeSlot(ItemStackHandler handler, int index, int x, int y, java.util.function.BooleanSupplier active) {
            super(handler, index, x, y);
            this.active = active;
        }

        @Override
        public boolean isActive() {
            return active.getAsBoolean();
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return active.getAsBoolean() && super.mayPlace(stack);
        }
    }

    private static ContainerData liveData(Player player, ModuleConfigMenu.Source source) {
        return new ContainerData() {
            @Override
            public int get(int index) {
                ItemStack module = source.resolve(player);
                if (module.isEmpty()) {
                    return 0;
                }
                ModularPipeBlockEntity pipe = source.pipePos() != null && player.level().getBlockEntity(source.pipePos()) instanceof ModularPipeBlockEntity found
                        ? found : null;
                if (index == MODE) {
                    return LogicCardConfig.mode(module);
                } else if (index == GATE) {
                    return LogicCardConfig.gate(module);
                } else if (index == NOT) {
                    return ModuleConfig.flag(module, LogicCardConfig.INVERT_OUTPUT) ? 1 : 0;
                } else if (index == OUT_LEVEL) {
                    return LogicCardConfig.outputLevel(module);
                } else if (index == COMBINED_ON) {
                    return pipe != null && pipe.logicCombinedOn(source.pipeSlot()) ? 1 : 0;
                } else if (index < ROWS_ON) {
                    return pipe == null ? 0 : pipe.logicInputLevel(source.pipeSlot(), index - LEVELS);
                }
                return pipe != null && pipe.logicRowOn(source.pipeSlot(), index - ROWS_ON) ? 1 : 0;
            }

            @Override
            public void set(int index, int value) {
            }

            @Override
            public int getCount() {
                return DATA_COUNT;
            }
        };
    }

    /** The key slots and settings sit inside the pipe's module stack, which the pipe only saves when told. */
    private void moduleChanged() {
        if (source.pipePos() != null && player.level().getBlockEntity(source.pipePos()) instanceof ModularPipeBlockEntity pipe) {
            pipe.moduleConfigChanged();
        }
    }

    public boolean inPipe() {
        return source.inPipe();
    }

    public boolean isSplit() {
        return data.get(MODE) == LogicCardConfig.MODE_SPLIT;
    }

    public int gate() {
        return data.get(GATE);
    }

    public boolean invertOutput() {
        return data.get(NOT) != 0;
    }

    public int outputLevel() {
        return data.get(OUT_LEVEL);
    }

    public boolean combinedOn() {
        return data.get(COMBINED_ON) != 0;
    }

    public int inputLevel(int row) {
        return data.get(LEVELS + row);
    }

    public boolean rowOn(int row) {
        return data.get(ROWS_ON + row) != 0;
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        ItemStack module = source.resolve(player);
        if (module.isEmpty()) {
            return false;
        }
        if (id == BUTTON_BACK) {
            BlockPos pos = source.pipePos();
            if (pos != null && player instanceof ServerPlayer serverPlayer && player.level().getBlockEntity(pos) instanceof ModularPipeBlockEntity pipe) {
                serverPlayer.openMenu(pipe, buf -> buf.writeBlockPos(pos));
                return true;
            }
            return false;
        }
        if (id >= BUTTON_MODE_BASE && id < BUTTON_MODE_BASE + 2) {
            LogicCardConfig.setMode(module, id - BUTTON_MODE_BASE);
        } else if (id >= BUTTON_GATE_BASE && id < BUTTON_GATE_BASE + 3) {
            LogicCardConfig.setGate(module, id - BUTTON_GATE_BASE);
        } else if (id == BUTTON_NOT) {
            ModuleConfig.setFlag(module, LogicCardConfig.INVERT_OUTPUT, !ModuleConfig.flag(module, LogicCardConfig.INVERT_OUTPUT));
        } else if (id == BUTTON_LEVEL_DOWN) {
            LogicCardConfig.setOutputLevel(module, LogicCardConfig.outputLevel(module) - 1);
        } else if (id == BUTTON_LEVEL_UP) {
            LogicCardConfig.setOutputLevel(module, LogicCardConfig.outputLevel(module) + 1);
        } else {
            return false;
        }
        moduleChanged();
        return true;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (!slot.hasItem()) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getItem();
        ItemStack original = stack.copy();
        int cardSlots = LogicCardConfig.SLOT_COUNT;
        if (index < cardSlots) {
            if (!moveItemStackTo(stack, cardSlots, slots.size(), true)) {
                return ItemStack.EMPTY;
            }
        } else if (!moveItemStackTo(stack, 0, cardSlots, false)) {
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
        if (module.isEmpty() || ((PipeModuleItem) module.getItem()).type() != ModuleType.LOGIC) {
            return false;
        }
        BlockPos pos = source.pipePos();
        return pos == null || player.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) <= 64.0;
    }
}
