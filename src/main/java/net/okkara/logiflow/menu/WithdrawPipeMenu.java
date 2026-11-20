package net.okkara.logiflow.menu;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.okkara.logiflow.blockentity.pipe.WithdrawPipeBlockEntity;
import net.okkara.logiflow.logistics.NetworkRecipe;
import net.okkara.logiflow.logistics.RouteEntry;
import net.okkara.logiflow.registry.ModMenus;

import java.util.List;

/**
 * No real item slots — this is a browse-and-withdraw terminal, not something you drag items
 * through. The player inventory below it is shown purely for reference. The searchable item list
 * itself lives client-side only, pushed by {@link WithdrawPipeBlockEntity#sendInventorySnapshot}
 * and read by the screen, since it has no fixed slot count to model as real {@link Slot}s.
 */
public class WithdrawPipeMenu extends AbstractContainerMenu implements WithdrawCapableMenu, PipeInfoCapableMenu {

    private final BlockPos pipePos;
    private final WithdrawPipeBlockEntity pipeBlockEntity;
    private List<ItemStack> networkInventory = List.of();
    private List<NetworkRecipe> networkRecipes = List.of();
    private int priority;
    private int itemsRouted;
    private List<RouteEntry> routingTable = List.of();

    public WithdrawPipeMenu(int containerId, Inventory playerInventory, RegistryFriendlyByteBuf extraData) {
        this(containerId, playerInventory, resolvePipe(playerInventory, extraData.readBlockPos()));
    }

    public WithdrawPipeMenu(int containerId, Inventory playerInventory, WithdrawPipeBlockEntity pipeBlockEntity) {
        super(ModMenus.WITHDRAW_PIPE.get(), containerId);
        this.pipePos = pipeBlockEntity.getBlockPos();
        this.pipeBlockEntity = pipeBlockEntity;
        this.priority = pipeBlockEntity.priority();
        this.itemsRouted = pipeBlockEntity.itemsRouted();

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

    @Override
    public void setPipeInfo(int priority, int itemsRouted, List<RouteEntry> routingTable) {
        this.priority = priority;
        this.itemsRouted = itemsRouted;
        this.routingTable = routingTable;
    }

    @Override
    public int priority() {
        return priority;
    }

    @Override
    public int itemsRouted() {
        return itemsRouted;
    }

    @Override
    public List<RouteEntry> routingTable() {
        return routingTable;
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
