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
import net.okkara.logicraft.item.module.ModuleConfig;
import net.okkara.logicraft.item.module.ModuleType;
import net.okkara.logicraft.item.module.PipeModuleItem;
import net.okkara.logicraft.item.module.RedstoneModuleConfig;
import net.okkara.logicraft.registry.ModMenus;

/**
 * The settings screen of a Redstone module: four input key slots, one output key slot and the gate settings, all
 * stored on the module stack (see {@link RedstoneModuleConfig}). Opened like any module screen, from the cog in a
 * Modular Pipe or by right-clicking the module; the live input levels only exist while it sits in a pipe.
 */
public class RedstoneModuleMenu extends AbstractContainerMenu {

    public static final int INPUTS = RedstoneModuleConfig.INPUTS;
    public static final int OUTPUT_SLOT = RedstoneModuleConfig.OUTPUT_SLOT;

    public static final int BUTTON_GATE_BASE = 0;
    public static final int BUTTON_NOT_OUT = 3;
    public static final int BUTTON_INPUT_BASE = 4;
    public static final int INPUT_BUTTONS = 3;
    public static final int INPUT_INVERT = 0;
    public static final int INPUT_LOWER = 1;
    public static final int INPUT_RAISE = 2;
    public static final int BUTTON_LEVEL_DOWN = 16;
    public static final int BUTTON_LEVEL_UP = 17;
    public static final int BUTTON_BACK = 20;
    /** Bit {@code n} of the pass-through sides is toggled by button {@code BUTTON_SIDE_BASE + n}. */
    public static final int BUTTON_SIDE_BASE = 24;
    public static final int BUTTON_TAB_SIMPLE = 30;
    public static final int BUTTON_TAB_ADVANCED = 31;

    private static final int GATE = 0;
    private static final int NOT_OUT = 1;
    private static final int OUT_LEVEL = 2;
    private static final int ON = 3;
    private static final int LEVELS = 4;
    private static final int THRESHOLDS = LEVELS + INPUTS;
    private static final int INVERTS = THRESHOLDS + INPUTS;
    private static final int PASS_LEVEL = INVERTS + INPUTS;
    private static final int PASS_SIDES = PASS_LEVEL + 1;
    private static final int DATA_COUNT = PASS_SIDES + 1;

    public static final int INPUT_SLOT_X = 9;
    public static final int INPUT_SLOT_Y = 40;
    public static final int INPUT_ROW_PITCH = 22;
    public static final int OUTPUT_SLOT_X = 9;
    public static final int OUTPUT_SLOT_Y = 165;
    public static final int PASS_SLOT_X = 9;
    public static final int PASS_SLOT_Y = 44;
    public static final int INVENTORY_X = 32;
    public static final int INVENTORY_Y = 196;

    private final Player player;
    private final ModuleConfigMenu.Source source;
    private final ContainerData data;
    /** Which tab is showing; the slots of the other one are inactive. Kept on both sides, set by the tab buttons. */
    private boolean advanced;

    public RedstoneModuleMenu(int containerId, Inventory playerInventory, RegistryFriendlyByteBuf extraData) {
        this(containerId, playerInventory, ModuleConfigMenu.Source.read(extraData), new SimpleContainerData(DATA_COUNT));
    }

    public RedstoneModuleMenu(int containerId, Inventory playerInventory, ModuleConfigMenu.Source source) {
        this(containerId, playerInventory, source, liveData(playerInventory.player, source));
    }

    private RedstoneModuleMenu(int containerId, Inventory playerInventory, ModuleConfigMenu.Source source, ContainerData data) {
        super(ModMenus.REDSTONE_MODULE.get(), containerId);
        this.player = playerInventory.player;
        this.source = source;
        this.data = data;
        addDataSlots(data);

        ItemStack module = source.resolve(player);
        ItemStackHandler keys;
        if (module.isEmpty()) {
            keys = new ItemStackHandler(RedstoneModuleConfig.KEY_SLOTS);
        } else {
            if (!player.level().isClientSide) {
                RedstoneModuleConfig.channel(module);
            }
            keys = RedstoneModuleConfig.keys(module, player.level().registryAccess(), this::moduleChanged);
        }
        for (int i = 0; i < INPUTS; i++) {
            addSlot(new TabSlot(keys, i, INPUT_SLOT_X + 1, INPUT_SLOT_Y + 1 + i * INPUT_ROW_PITCH, true));
        }
        addSlot(new TabSlot(keys, OUTPUT_SLOT, OUTPUT_SLOT_X + 1, OUTPUT_SLOT_Y + 1, true));
        addSlot(new TabSlot(keys, RedstoneModuleConfig.PASS_SLOT, PASS_SLOT_X + 1, PASS_SLOT_Y + 1, false));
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

    private final class TabSlot extends SlotItemHandler {
        private final boolean advancedOnly;

        TabSlot(ItemStackHandler keys, int index, int x, int y, boolean advancedOnly) {
            super(keys, index, x, y);
            this.advancedOnly = advancedOnly;
        }

        @Override
        public boolean isActive() {
            return advanced == advancedOnly;
        }
    }

    public boolean advanced() {
        return advanced;
    }

    public void showAdvanced(boolean advanced) {
        this.advanced = advanced;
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
                if (index == GATE) {
                    return RedstoneModuleConfig.gate(module);
                } else if (index == NOT_OUT) {
                    return ModuleConfig.flag(module, RedstoneModuleConfig.INVERT_OUTPUT) ? 1 : 0;
                } else if (index == OUT_LEVEL) {
                    return RedstoneModuleConfig.outputLevel(module);
                } else if (index == ON) {
                    return pipe != null && pipe.redstoneOutputOn(source.pipeSlot()) ? 1 : 0;
                } else if (index < THRESHOLDS) {
                    return pipe == null ? 0 : pipe.redstoneInputLevel(source.pipeSlot(), index - LEVELS);
                } else if (index < INVERTS) {
                    return RedstoneModuleConfig.threshold(module, index - THRESHOLDS);
                } else if (index == PASS_LEVEL) {
                    return pipe == null ? 0 : pipe.redstonePassLevel(source.pipeSlot());
                } else if (index == PASS_SIDES) {
                    return RedstoneModuleConfig.passSides(module);
                }
                return RedstoneModuleConfig.isInverted(module, index - INVERTS) ? 1 : 0;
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

    public int gate() {
        return data.get(GATE);
    }

    public boolean invertOutput() {
        return data.get(NOT_OUT) != 0;
    }

    public int outputLevel() {
        return data.get(OUT_LEVEL);
    }

    public boolean isOn() {
        return data.get(ON) != 0;
    }

    public int inputLevel(int index) {
        return data.get(LEVELS + index);
    }

    public int threshold(int index) {
        return data.get(THRESHOLDS + index);
    }

    public int passLevel() {
        return data.get(PASS_LEVEL);
    }

    public boolean passesTo(int side) {
        return (data.get(PASS_SIDES) & (1 << side)) != 0;
    }

    public boolean isInverted(int index) {
        return data.get(INVERTS + index) != 0;
    }

    public boolean isSatisfied(int index) {
        return RedstoneModuleConfig.isSatisfied(inputLevel(index), threshold(index), isInverted(index));
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (id == BUTTON_TAB_SIMPLE || id == BUTTON_TAB_ADVANCED) {
            advanced = id == BUTTON_TAB_ADVANCED;
            return true;
        }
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
        if (id >= BUTTON_GATE_BASE && id < BUTTON_GATE_BASE + 3) {
            RedstoneModuleConfig.setGate(module, id - BUTTON_GATE_BASE);
        } else if (id == BUTTON_NOT_OUT) {
            ModuleConfig.setFlag(module, RedstoneModuleConfig.INVERT_OUTPUT,
                    !ModuleConfig.flag(module, RedstoneModuleConfig.INVERT_OUTPUT));
        } else if (id == BUTTON_LEVEL_DOWN) {
            RedstoneModuleConfig.setOutputLevel(module, RedstoneModuleConfig.outputLevel(module) - 1);
        } else if (id == BUTTON_LEVEL_UP) {
            RedstoneModuleConfig.setOutputLevel(module, RedstoneModuleConfig.outputLevel(module) + 1);
        } else if (id >= BUTTON_SIDE_BASE && id < BUTTON_SIDE_BASE + RedstoneModuleConfig.SIDES) {
            RedstoneModuleConfig.togglePassSide(module, id - BUTTON_SIDE_BASE);
        } else if (id >= BUTTON_INPUT_BASE && id < BUTTON_INPUT_BASE + INPUTS * INPUT_BUTTONS) {
            int input = (id - BUTTON_INPUT_BASE) / INPUT_BUTTONS;
            switch ((id - BUTTON_INPUT_BASE) % INPUT_BUTTONS) {
                case INPUT_INVERT -> RedstoneModuleConfig.setInverted(module, input, !RedstoneModuleConfig.isInverted(module, input));
                case INPUT_LOWER -> RedstoneModuleConfig.setThreshold(module, input, RedstoneModuleConfig.threshold(module, input) - 1);
                default -> RedstoneModuleConfig.setThreshold(module, input, RedstoneModuleConfig.threshold(module, input) + 1);
            }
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
        int keySlots = RedstoneModuleConfig.KEY_SLOTS;
        int from = advanced ? 0 : RedstoneModuleConfig.PASS_SLOT;
        int to = advanced ? RedstoneModuleConfig.PASS_SLOT : keySlots;
        if (index < keySlots) {
            if (!moveItemStackTo(stack, keySlots, slots.size(), true)) {
                return ItemStack.EMPTY;
            }
        } else if (!moveItemStackTo(stack, from, to, false)) {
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
        if (module.isEmpty() || ((PipeModuleItem) module.getItem()).type() != ModuleType.REDSTONE) {
            return false;
        }
        BlockPos pos = source.pipePos();
        return pos == null || player.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) <= 64.0;
    }
}
