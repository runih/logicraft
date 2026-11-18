package net.okkara.logiflow.menu;

import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.okkara.logiflow.blockentity.pipe.WithdrawPipeBlockEntity;
import net.okkara.logiflow.registry.ModMenus;

import java.util.List;

/**
 * No real item slots — this is a browse-and-withdraw terminal, not something you drag items
 * through. The player inventory below it is shown purely for reference. The searchable item list
 * itself lives client-side only, pushed by {@link WithdrawPipeBlockEntity#sendInventorySnapshot}
 * and read by the screen, since it has no fixed slot count to model as real {@link Slot}s.
 */
public class WithdrawPipeMenu extends AbstractContainerMenu {

    private final BlockPos pipePos;
    private final WithdrawPipeBlockEntity pipeBlockEntity;
    private List<ItemStack> networkInventory = List.of();

    public WithdrawPipeMenu(int containerId, Inventory playerInventory, FriendlyByteBuf extraData) {
        this(containerId, playerInventory, resolvePipe(playerInventory, extraData.readBlockPos()));
    }

    public WithdrawPipeMenu(int containerId, Inventory playerInventory, WithdrawPipeBlockEntity pipeBlockEntity) {
        super(ModMenus.WITHDRAW_PIPE.get(), containerId);
        this.pipePos = pipeBlockEntity.getBlockPos();
        this.pipeBlockEntity = pipeBlockEntity;

        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(playerInventory, col + row * 9 + 9, 8 + col * 18, 140 + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(playerInventory, col, 8 + col * 18, 198));
        }
    }

    private static WithdrawPipeBlockEntity resolvePipe(Inventory inventory, BlockPos pos) {
        if (inventory.player.level().getBlockEntity(pos) instanceof WithdrawPipeBlockEntity pipe) {
            return pipe;
        }
        throw new IllegalStateException("No WithdrawPipeBlockEntity at " + pos);
    }

    public BlockPos pipePos() {
        return pipePos;
    }

    /** Server-side helper for {@code WithdrawPipeBlock} to request an immediate refresh. */
    public WithdrawPipeBlockEntity pipeBlockEntity() {
        return pipeBlockEntity;
    }

    /** Called client-side when a fresh snapshot arrives. */
    public void setNetworkInventory(List<ItemStack> items) {
        this.networkInventory = items;
    }

    public List<ItemStack> networkInventory() {
        return networkInventory;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        return ItemStack.EMPTY;
    }

    @Override
    public boolean stillValid(Player player) {
        return stillValid(ContainerLevelAccess.create(pipeBlockEntity.getLevel(), pipeBlockEntity.getBlockPos()),
                player, pipeBlockEntity.getBlockState().getBlock());
    }
}
