package net.okkara.logicraft.menu;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.okkara.logicraft.blockentity.pipe.RequestPipeBlockEntity;
import net.okkara.logicraft.logistics.NetworkRecipe;
import net.okkara.logicraft.logistics.PendingRequestInfo;
import net.okkara.logicraft.logistics.TransitInfo;
import net.okkara.logicraft.registry.ModMenus;

import java.util.List;

/**
 * The Power Upgrade slot every pipe built on Routing has (see {@link RoutingPipeMenu}), then the
 * player inventory shown purely for reference — this is a browse-and-request terminal, not
 * something you drag items through otherwise. The searchable item list itself lives client-side
 * only, pushed by {@link RequestPipeBlockEntity#sendInventorySnapshot} and read by the screen,
 * since it has no fixed slot count to model as real {@link Slot}s.
 */
public class RequestPipeMenu extends RoutingPipeMenu implements RequestCapableMenu {

    public static final int UPGRADE_SLOT = 0;
    /** In the side panel under the priority and routes controls, so it has room around it and a label. */
    public static final int UPGRADE_SLOT_X = 188;
    public static final int UPGRADE_SLOT_Y = 85;
    private static final int PLAYER_INV_START = 1;
    private static final int PLAYER_INV_END = PLAYER_INV_START + 27;
    private static final int HOTBAR_END = PLAYER_INV_END + 9;

    /** Where the player inventory sits before the screen has had a chance to fit it to the window (the smallest layout). */
    public static final int DEFAULT_INVENTORY_TOP = 176;

    private final BlockPos pipePos;
    private final Inventory playerInventory;
    private List<ItemStack> networkInventory = List.of();
    private List<NetworkRecipe> networkRecipes = List.of();
    private List<TransitInfo> requestTransits = List.of();
    private List<PendingRequestInfo> requestPending = List.of();

    public RequestPipeMenu(int containerId, Inventory playerInventory, RegistryFriendlyByteBuf extraData) {
        this(containerId, playerInventory, resolvePipe(playerInventory, extraData.readBlockPos()));
    }

    public RequestPipeMenu(int containerId, Inventory playerInventory, RequestPipeBlockEntity pipeBlockEntity) {
        super(ModMenus.REQUEST_PIPE.get(), containerId, pipeBlockEntity);
        this.pipePos = pipeBlockEntity.getBlockPos();
        this.playerInventory = playerInventory;
        addUpgradeSlot(UPGRADE_SLOT_X, UPGRADE_SLOT_Y);
        addPlayerInventory(playerInventory, DEFAULT_INVENTORY_TOP);
    }

    /**
     * Client-side only: the screen's height follows the game window, so the player inventory
     * moves with it. {@code Slot#x}/{@code y} are final, so each slot is swapped for one at the
     * new position, keeping its index — the server never reads a slot's position, only its index.
     */
    public void layoutPlayerInventory(int top) {
        for (int i = 0; i < HOTBAR_END - PLAYER_INV_START; i++) {
            int containerSlot = i < 27 ? i + 9 : i - 27;
            int y = i < 27 ? top + (i / 9) * 18 : top + 58;
            Slot slot = new Slot(playerInventory, containerSlot, 8 + (i % 9) * 18, y);
            slot.index = PLAYER_INV_START + i;
            slots.set(PLAYER_INV_START + i, slot);
        }
    }

    private static RequestPipeBlockEntity resolvePipe(Inventory inventory, BlockPos pos) {
        if (inventory.player.level().getBlockEntity(pos) instanceof RequestPipeBlockEntity pipe) {
            return pipe;
        }
        throw new IllegalStateException("No RequestPipeBlockEntity at " + pos);
    }

    @Override
    public BlockPos requestPipePos() {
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
    public void setRequests(List<TransitInfo> transits, List<PendingRequestInfo> pending) {
        this.requestTransits = transits;
        this.requestPending = pending;
    }

    @Override
    public List<TransitInfo> requestTransits() {
        return requestTransits;
    }

    @Override
    public List<PendingRequestInfo> requestPending() {
        return requestPending;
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
