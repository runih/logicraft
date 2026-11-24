package net.okkara.logiflow.menu;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.ResultContainer;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.items.SlotItemHandler;
import net.okkara.logiflow.blockentity.crafting.ImprovedCraftingGridBlockEntity;
import net.okkara.logiflow.logistics.NetworkRecipe;
import net.okkara.logiflow.logistics.PendingRequestInfo;
import net.okkara.logiflow.logistics.TransitInfo;
import net.okkara.logiflow.registry.ModMenus;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Optional;

/**
 * Crafting grid (persistent, unlike a vanilla Crafting Table's) + a small buffer chest + the
 * player's own inventory, with a fourth section — the network search/withdraw grid — appearing
 * only when a Withdraw pipe is attached to this block. Whether that's the case is decided once,
 * server-side, when the screen opens ({@link ImprovedCraftingGridBlockEntity#findAttachedWithdrawPipe}),
 * and handed to the client through the menu's extra data so both sides agree on the layout.
 */
public class ImprovedCraftingGridMenu extends AbstractContainerMenu implements WithdrawCapableMenu {

    private static final int PANEL_WIDTH = 160;
    private static final int PANEL_GAP = 8;

    public static final int GRID_SLOT_START = 1;
    public static final int GRID_SLOT_COUNT = 9;
    private static final int BUFFER_SLOT_COUNT = 18;
    /** Where the "send back to the network" slot sits in this menu's slot list — right after the buffer. */
    public static final int INSERT_SLOT_INDEX = GRID_SLOT_START + GRID_SLOT_COUNT + BUFFER_SLOT_COUNT;
    /** Where the player's own inventory (main + hotbar) starts in this menu's slot list — see {@code JeiLogiFlowPlugin}. */
    public static final int PLAYER_INVENTORY_SLOT_START = INSERT_SLOT_INDEX + 1;
    public static final int PLAYER_INVENTORY_SLOT_COUNT = 36;

    private final ImprovedCraftingGridBlockEntity terminal;
    private final PersistentCraftingContainer craftingContainer;
    private final ResultContainer resultContainer = new ResultContainer();
    private final Player player;
    @Nullable
    private final BlockPos withdrawPipePos;
    private List<ItemStack> networkInventory = List.of();
    private List<NetworkRecipe> networkRecipes = List.of();
    private List<TransitInfo> requestTransits = List.of();
    private List<PendingRequestInfo> requestPending = List.of();

    public ImprovedCraftingGridMenu(int containerId, Inventory playerInventory, RegistryFriendlyByteBuf extraData) {
        this(containerId, playerInventory, resolveTerminal(playerInventory, extraData.readBlockPos()),
                extraData.readNullable(buf -> buf.readBlockPos()));
    }

    public ImprovedCraftingGridMenu(int containerId, Inventory playerInventory, ImprovedCraftingGridBlockEntity terminal) {
        this(containerId, playerInventory, terminal, terminal.findAttachedWithdrawPipe());
    }

    private ImprovedCraftingGridMenu(int containerId, Inventory playerInventory, ImprovedCraftingGridBlockEntity terminal,
                                  @Nullable BlockPos withdrawPipePos) {
        super(ModMenus.IMPROVED_CRAFTING_GRID.get(), containerId);
        this.terminal = terminal;
        this.player = playerInventory.player;
        this.withdrawPipePos = withdrawPipePos;
        this.craftingContainer = new PersistentCraftingContainer(this::onCraftingGridChanged, 3, 3, terminal.craftingGrid());

        int craftOffsetX = withdrawPipePos != null ? PANEL_WIDTH + PANEL_GAP : 0;
        int gridLeft = craftOffsetX + 30;
        int gridTop = 17;

        addSlot(new BufferFedResultSlot(player, craftingContainer, resultContainer, terminal.buffer(),
                0, gridLeft + 94, gridTop + 18));
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 3; col++) {
                addSlot(new Slot(craftingContainer, col + row * 3, gridLeft + col * 18, gridTop + row * 18));
            }
        }

        int bufferLeft = craftOffsetX + 8;
        int bufferTop = 96;
        for (int row = 0; row < 2; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new SlotItemHandler(terminal.buffer(), col + row * 9, bufferLeft + col * 18, bufferTop + row * 18));
            }
        }

        // Sits directly above the buffer's first column — the screen draws a downward arrow
        // between the two, so it reads as "drop an item here to send it down into network storage"
        // instead of looking like a second crafting output next to the result slot.
        addSlot(new SlotItemHandler(terminal.insertSlot(), 0, bufferLeft, gridTop + 36));

        int invLeft = craftOffsetX + 8;
        int invTop = 150;
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(playerInventory, col + row * 9 + 9, invLeft + col * 18, invTop + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(playerInventory, col, invLeft + col * 18, invTop + 58));
        }

        slotsChanged(craftingContainer);
    }

    private static ImprovedCraftingGridBlockEntity resolveTerminal(Inventory inventory, BlockPos pos) {
        if (inventory.player.level().getBlockEntity(pos) instanceof ImprovedCraftingGridBlockEntity terminal) {
            return terminal;
        }
        throw new IllegalStateException("No ImprovedCraftingGridBlockEntity at " + pos);
    }

    public boolean hasWithdrawPipe() {
        return withdrawPipePos != null;
    }

    @Override
    @Nullable
    public BlockPos withdrawPipePos() {
        return withdrawPipePos;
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

    private void onCraftingGridChanged() {
        slotsChanged(craftingContainer);
    }

    /**
     * Mirrors {@code CraftingMenu#slotChangedCraftingGrid} (that method is {@code protected
     * static} on a class we don't extend, so it isn't reachable directly) — recompute the result
     * from the current grid contents whenever a grid slot changes.
     */
    @Override
    public void slotsChanged(Container container) {
        if (container != craftingContainer || !(player.level() instanceof ServerLevel) || !(player instanceof ServerPlayer serverPlayer)) {
            return;
        }
        Level level = player.level();
        ItemStack result = ItemStack.EMPTY;
        Optional<RecipeHolder<CraftingRecipe>> match = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, craftingContainer.asCraftInput(), level);
        if (match.isPresent()) {
            RecipeHolder<CraftingRecipe> recipe = match.get();
            if (resultContainer.setRecipeUsed(level, serverPlayer, recipe)) {
                ItemStack assembled = recipe.value().assemble(craftingContainer.asCraftInput(), level.registryAccess());
                if (assembled.isItemEnabled(level.enabledFeatures())) {
                    result = assembled;
                }
            }
        }
        resultContainer.setItem(0, result);
        terminal.syncToClients();
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        ItemStack copy = ItemStack.EMPTY;
        Slot slot = slots.get(index);
        int gridEnd = GRID_SLOT_START + GRID_SLOT_COUNT;
        int bufferEnd = INSERT_SLOT_INDEX;
        int invStart = INSERT_SLOT_INDEX + 1;
        int invEnd = invStart + 36;

        if (slot != null && slot.hasItem()) {
            ItemStack stackInSlot = slot.getItem();
            copy = stackInSlot.copy();
            if (index == 0) {
                stackInSlot.getItem().onCraftedBy(stackInSlot, player.level(), player);
                // Deliberately skips the insert slot (bufferEnd..invStart) so a shift-clicked craft
                // result doesn't land somewhere it'd immediately get pushed back out of the block.
                if (!moveItemStackTo(stackInSlot, gridEnd, bufferEnd, false) && !moveItemStackTo(stackInSlot, invStart, invEnd, true)) {
                    return ItemStack.EMPTY;
                }
                slot.onQuickCraft(stackInSlot, copy);
            } else if (index < gridEnd) {
                if (!moveItemStackTo(stackInSlot, gridEnd, bufferEnd, false) && !moveItemStackTo(stackInSlot, invStart, invEnd, false)) {
                    return ItemStack.EMPTY;
                }
            } else if (index < bufferEnd) {
                if (!moveItemStackTo(stackInSlot, invStart, invEnd, false)) {
                    return ItemStack.EMPTY;
                }
            } else if (index == INSERT_SLOT_INDEX) {
                if (!moveItemStackTo(stackInSlot, invStart, invEnd, false)) {
                    return ItemStack.EMPTY;
                }
            } else if (!moveItemStackTo(stackInSlot, gridEnd, bufferEnd, false)) {
                // Player-inventory shift-click never auto-fills the insert slot (bufferEnd is its
                // index, excluded as an upper bound here) — only grid/buffer, so a quick-stash of
                // unrelated items never silently gets routed back out into the network.
                return ItemStack.EMPTY;
            }

            if (stackInSlot.isEmpty()) {
                slot.set(ItemStack.EMPTY);
            } else {
                slot.setChanged();
            }
            if (stackInSlot.getCount() == copy.getCount()) {
                return ItemStack.EMPTY;
            }
            slot.onTake(player, stackInSlot);
        }
        return copy;
    }

    @Override
    public boolean stillValid(Player player) {
        return stillValid(ContainerLevelAccess.create(terminal.getLevel(), terminal.getBlockPos()),
                player, terminal.getBlockState().getBlock());
    }
}
