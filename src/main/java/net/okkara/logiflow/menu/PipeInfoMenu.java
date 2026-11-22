package net.okkara.logiflow.menu;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.okkara.logiflow.blockentity.pipe.RoutingPipeBlockEntity;
import net.okkara.logiflow.registry.ModMenus;

/**
 * The read-only "inspector" GUI for any pipe type with no other functional screen of its own
 * (Routing/Supply/Extractor) — just the routing table, priority stepper, pass-through counter and
 * Power Upgrade slot every pipe built on Routing now shows; Request and Withdraw pipes show the
 * same three things, but inline alongside their own functional slots in their own menus, rather
 * than through this one. Nothing beyond what {@link RoutingPipeMenu} already provides, so this is
 * literally just that base class with a concrete constructor.
 */
public class PipeInfoMenu extends RoutingPipeMenu {

    public static final int UPGRADE_SLOT_X = 8;
    public static final int UPGRADE_SLOT_Y = 104;

    public PipeInfoMenu(int containerId, Inventory playerInventory, RegistryFriendlyByteBuf extraData) {
        this(containerId, playerInventory, resolvePipe(playerInventory, extraData.readBlockPos()));
    }

    public PipeInfoMenu(int containerId, Inventory playerInventory, RoutingPipeBlockEntity pipeBlockEntity) {
        super(ModMenus.PIPE_INFO.get(), containerId, pipeBlockEntity);
        addUpgradeSlot(UPGRADE_SLOT_X + 1, UPGRADE_SLOT_Y + 1);
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(playerInventory, col + row * 9 + 9, 8 + col * 18, 140 + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(playerInventory, col, 8 + col * 18, 198));
        }
    }

    private static RoutingPipeBlockEntity resolvePipe(Inventory inventory, BlockPos pos) {
        if (inventory.player.level().getBlockEntity(pos) instanceof RoutingPipeBlockEntity pipe) {
            return pipe;
        }
        throw new IllegalStateException("No RoutingPipeBlockEntity at " + pos);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (!slot.hasItem()) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getItem();
        ItemStack original = stack.copy();
        int upgradeIndex = 0;
        boolean moved = index == upgradeIndex
                ? moveItemStackTo(stack, 1, slots.size(), true)
                : moveItemStackTo(stack, upgradeIndex, upgradeIndex + 1, false);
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
