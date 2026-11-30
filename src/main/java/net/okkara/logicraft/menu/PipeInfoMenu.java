package net.okkara.logicraft.menu;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.okkara.logicraft.blockentity.pipe.RoutingPipeBlockEntity;
import net.okkara.logicraft.registry.ModBlockEntities;
import net.okkara.logicraft.registry.ModMenus;

/**
 * The read-only "inspector" GUI for any pipe type with no other functional screen of its own
 * (Routing/Supply) — just the routing table, priority stepper, pass-through counter and
 * Power Upgrade slot every pipe built on Routing now shows; Request and Withdraw pipes show the
 * same three things, but inline alongside their own functional slots in their own menus, rather
 * than through this one. Positions must match {@code PipeInfoScreen}.
 */
public class PipeInfoMenu extends RoutingPipeMenu {

    public static final int UPGRADE_SLOT = 0;
    public static final int UPGRADE_SLOT_X = 152;
    public static final int UPGRADE_SLOT_Y = 5;

    public PipeInfoMenu(int containerId, Inventory playerInventory, RegistryFriendlyByteBuf extraData) {
        this(containerId, playerInventory, resolvePipe(playerInventory, extraData.readBlockPos()));
    }

    public PipeInfoMenu(int containerId, Inventory playerInventory, RoutingPipeBlockEntity pipeBlockEntity) {
        super(ModMenus.PIPE_INFO.get(), containerId, pipeBlockEntity);
        addUpgradeSlot(UPGRADE_SLOT_X, UPGRADE_SLOT_Y);
        addPlayerInventory(playerInventory, 73);
    }

    /** True for a plain Routing pipe, whose priority is added to every pipe behind it. */
    public boolean boostsPipesBehind() {
        return pipeBlockEntity.getType() == ModBlockEntities.ROUTING_PIPE.get();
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
