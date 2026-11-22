package net.okkara.logiflow.menu;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.okkara.logiflow.blockentity.pipe.WithdrawPipeBlockEntity;
import net.okkara.logiflow.logistics.NetworkRecipe;
import net.okkara.logiflow.registry.ModMenus;

import java.util.List;

/**
 * The Power Upgrade slot every pipe built on Routing has (see {@link RoutingPipeMenu}), then the
 * player inventory shown purely for reference — this is a browse-and-withdraw terminal, not
 * something you drag items through otherwise. The searchable item list itself lives client-side
 * only, pushed by {@link WithdrawPipeBlockEntity#sendInventorySnapshot} and read by the screen,
 * since it has no fixed slot count to model as real {@link Slot}s.
 */
public class WithdrawPipeMenu extends RoutingPipeMenu implements WithdrawCapableMenu {

    private static final int UPGRADE_SLOT = 0;
    private static final int PLAYER_INV_START = 1;
    private static final int PLAYER_INV_END = PLAYER_INV_START + 27;
    private static final int HOTBAR_END = PLAYER_INV_END + 9;

    private final BlockPos pipePos;
    private List<ItemStack> networkInventory = List.of();
    private List<NetworkRecipe> networkRecipes = List.of();

    public WithdrawPipeMenu(int containerId, Inventory playerInventory, RegistryFriendlyByteBuf extraData) {
        this(containerId, playerInventory, resolvePipe(playerInventory, extraData.readBlockPos()));
    }

    public WithdrawPipeMenu(int containerId, Inventory playerInventory, WithdrawPipeBlockEntity pipeBlockEntity) {
        super(ModMenus.WITHDRAW_PIPE.get(), containerId, pipeBlockEntity);
        this.pipePos = pipeBlockEntity.getBlockPos();
        addUpgradeSlot(8, 80);
        addPlayerInventory(playerInventory, 140);
    }

    private static WithdrawPipeBlockEntity resolvePipe(Inventory inventory, BlockPos pos) {
        if (inventory.player.level().getBlockEntity(pos) instanceof WithdrawPipeBlockEntity pipe) {
            return pipe;
        }
        throw new IllegalStateException("No WithdrawPipeBlockEntity at " + pos);
    }

    @Override
    public BlockPos withdrawPipePos() {
        return pipePos;
    }

    @Override
    public void setNetworkInventory(List<ItemStack> items) {
        this.networkInventory = items;
    }

    @Override
    public List<ItemStack> networkInventory() {
        return networkInventory;
    }

    @Override
    public void setNetworkRecipes(List<NetworkRecipe> recipes) {
        this.networkRecipes = recipes;
    }

    @Override
    public List<NetworkRecipe> networkRecipes() {
        return networkRecipes;
    }

    /** Shift-clicking the Power Upgrade moves it to the player's inventory; nothing else here is draggable. */
    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        if (index != UPGRADE_SLOT) {
            return ItemStack.EMPTY;
        }
        Slot slot = slots.get(index);
        if (!slot.hasItem()) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getItem();
        ItemStack original = stack.copy();
        if (!moveItemStackTo(stack, PLAYER_INV_START, HOTBAR_END, true)) {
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
