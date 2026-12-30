package net.okkara.logicraft.menu;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.SlotItemHandler;
import net.okkara.logicraft.blockentity.pipe.ModularPipeBlockEntity;
import net.okkara.logicraft.item.PowerUpgradeItem;
import net.okkara.logicraft.registry.ModMenus;


/**
 * One module slot per row, each with a cog button (see {@link #clickMenuButton}) that opens that
 * module's own settings screen ({@link ModuleConfigMenu}), then the standard player inventory.
 * The pipe's own Power Upgrade slot sits in the title row (the last slot, after the player
 * inventory); it sets how the pipe itself transports, unrelated to what a Power module feeds the
 * block it connects to. Positions must match {@code ModularPipeScreen}.
 */
public class ModularPipeMenu extends RoutingPipeMenu {

    public static final int ROWS_TOP = 26;
    public static final int ROW_HEIGHT = 20;

    private final int moduleSlotCount;

    public ModularPipeMenu(int containerId, Inventory playerInventory, RegistryFriendlyByteBuf extraData) {
        this(containerId, playerInventory, resolvePipe(playerInventory, extraData.readBlockPos()));
    }

    public ModularPipeMenu(int containerId, Inventory playerInventory, ModularPipeBlockEntity pipeBlockEntity) {
        super(ModMenus.MODULAR_PIPE.get(), containerId, pipeBlockEntity);
        this.moduleSlotCount = pipeBlockEntity.moduleSlotCount();

        for (int i = 0; i < moduleSlotCount; i++) {
            addSlot(new SlotItemHandler(pipeBlockEntity.moduleSlots(), i, 8, ROWS_TOP + i * ROW_HEIGHT));
        }
        addPlayerInventory(playerInventory, inventoryTop(moduleSlotCount));
        addUpgradeSlot(152, 5);
        addDataSlot(new DataSlot() {
            @Override
            public int get() {
                return pipeBlockEntity.craftInProgressSlot() + 1;
            }

            @Override
            public void set(int value) {
                craftingSlot = value - 1;
            }
        });
    }

    /** Client copy of the Crafting module's slot while it is mid-craft (the other modules wait), else -1. */
    private int craftingSlot = -1;

    public int craftingSlot() {
        return craftingSlot;
    }

    private static ModularPipeBlockEntity resolvePipe(Inventory inventory, BlockPos pos) {
        if (inventory.player.level().getBlockEntity(pos) instanceof ModularPipeBlockEntity pipe) {
            return pipe;
        }
        throw new IllegalStateException("No ModularPipeBlockEntity at " + pos);
    }

    public int moduleSlotCount() {
        return moduleSlotCount;
    }

    public static int priorityY(int moduleSlotCount) {
        return ROWS_TOP + moduleSlotCount * ROW_HEIGHT + 2;
    }

    public static int routedY(int moduleSlotCount) {
        return priorityY(moduleSlotCount) + 16;
    }

    public static int inventoryLabelY(int moduleSlotCount) {
        return routedY(moduleSlotCount) + 22;
    }

    public static int inventoryTop(int moduleSlotCount) {
        return inventoryLabelY(moduleSlotCount) + 10;
    }

    public static int panelHeight(int moduleSlotCount) {
        return inventoryTop(moduleSlotCount) + 83;
    }

    /** Button {@code id} is a module slot index: opens that module's settings. */
    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (id < 0 || id >= moduleSlotCount || !(player instanceof ServerPlayer serverPlayer)) {
            return false;
        }
        ModuleConfigMenu.open(serverPlayer, ModuleConfigMenu.Source.pipe(pipePos(), id));
        return true;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        int invEnd = moduleSlotCount + 36;
        int upgradeIndex = invEnd;
        Slot slot = slots.get(index);
        if (!slot.hasItem()) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getItem();
        ItemStack original = stack.copy();
        boolean moved;
        if (index == upgradeIndex) {
            moved = moveItemStackTo(stack, moduleSlotCount, invEnd, true);
        } else if (index < moduleSlotCount) {
            moved = moveItemStackTo(stack, moduleSlotCount, invEnd, true);
        } else if (stack.getItem() instanceof PowerUpgradeItem) {
            moved = moveItemStackTo(stack, upgradeIndex, upgradeIndex + 1, false);
        } else {
            moved = moveItemStackTo(stack, 0, moduleSlotCount, false);
        }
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
}
