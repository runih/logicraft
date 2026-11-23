package net.okkara.logiflow.blockentity.crafting;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.okkara.logiflow.blockentity.NetworkCraftable;
import net.okkara.logiflow.blockentity.pipe.WithdrawPipeBlockEntity;
import net.okkara.logiflow.menu.ImprovedCraftingGridMenu;
import net.okkara.logiflow.menu.PersistentCraftingContainer;
import net.okkara.logiflow.registry.ModBlockEntities;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public class ImprovedCraftingGridBlockEntity extends BlockEntity implements MenuProvider, NetworkCraftable {

    public static final int GRID_SIZE = 9;
    public static final int BUFFER_SIZE = 18;

    private final NonNullList<ItemStack> craftingGrid = NonNullList.withSize(GRID_SIZE, ItemStack.EMPTY);
    private final ItemStackHandler buffer = new ItemStackHandler(BUFFER_SIZE) {
        @Override
        protected void onContentsChanged(int slot) {
            syncToClients();
        }
    };

    /**
     * Not exposed as a generic {@code ITEM_HANDLER} capability like {@link #buffer} — reaching the
     * network from here requires a Withdraw pipe specifically, which looks this slot up by
     * instanceof check ({@code WithdrawPipeBlockEntity#tick}) rather than through the capability any
     * pipe type could grab. Items placed here stay put, untouched by normal gameplay, until that
     * attached pipe finds the network has room for them — see {@link
     * net.okkara.logiflow.blockentity.pipe.PipeTransferLogic#tryPush}.
     */
    private final ItemStackHandler insertSlot = new ItemStackHandler(1) {
        @Override
        protected void onContentsChanged(int slot) {
            syncToClients();
        }
    };

    /**
     * Read-only view of {@link #craftingGrid} used purely to match/assemble a recipe for the
     * hovering result item — never mutated, so its {@code onChange} callback is a no-op. Cached
     * alongside the last grid snapshot it was computed from, recomputed only when that changes.
     */
    private final PersistentCraftingContainer matchingView = new PersistentCraftingContainer(() -> { }, 3, 3, craftingGrid);
    private final NonNullList<ItemStack> lastMatchedSnapshot = NonNullList.withSize(GRID_SIZE, ItemStack.EMPTY);
    private ItemStack cachedResult = ItemStack.EMPTY;

    /**
     * Per grid slot, a 1-count copy of the last item type that sat there — never cleared when the
     * real slot empties out, so a Crafting Pipe/Module attached here knows what to refill each slot
     * with ({@link #pendingIngredientNeed}) long after the ingredient itself is gone. Whatever
     * pattern a player (or JEI's recipe-transfer) first set up in the grid becomes, implicitly, the
     * thing this block keeps reproducing — there's no separate "lock in a recipe" step.
     */
    private final NonNullList<ItemStack> slotTemplate = NonNullList.withSize(GRID_SIZE, ItemStack.EMPTY);

    public ImprovedCraftingGridBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.IMPROVED_CRAFTING_GRID.get(), pos, state);
    }

    /** The persistent 3x3 grid — unlike a vanilla Crafting Table, this survives closing the screen. */
    public NonNullList<ItemStack> craftingGrid() {
        return craftingGrid;
    }

    /** The small chest storage pipes can attach to. */
    public ItemStackHandler buffer() {
        return buffer;
    }

    /** The "send back to the network" slot — see {@link #insertSlot}. */
    public ItemStackHandler insertSlot() {
        return insertSlot;
    }

    /**
     * The item the current grid contents would craft, for the renderer to show hovering above the
     * block — recomputed only when the grid has actually changed since the last call, since recipe
     * matching scans every registered crafting recipe and this is read every render frame.
     */
    public ItemStack cachedCraftingResult() {
        if (level == null) {
            return cachedResult;
        }
        boolean changed = false;
        for (int i = 0; i < GRID_SIZE; i++) {
            if (!ItemStack.matches(craftingGrid.get(i), lastMatchedSnapshot.get(i))) {
                changed = true;
                break;
            }
        }
        if (!changed) {
            return cachedResult;
        }
        for (int i = 0; i < GRID_SIZE; i++) {
            lastMatchedSnapshot.set(i, craftingGrid.get(i).copy());
        }
        Optional<RecipeHolder<CraftingRecipe>> match = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, matchingView.asCraftInput(), level);
        cachedResult = match.map(holder -> holder.value().assemble(matchingView.asCraftInput(), level.registryAccess())).orElse(ItemStack.EMPTY);
        return cachedResult;
    }

    @Override
    public Map<Item, Integer> pendingIngredientNeed() {
        refreshSlotTemplate();
        Map<Item, Integer> need = new LinkedHashMap<>();
        for (int i = 0; i < GRID_SIZE; i++) {
            if (craftingGrid.get(i).isEmpty() && !slotTemplate.get(i).isEmpty()) {
                need.merge(slotTemplate.get(i).getItem(), 1, Integer::sum);
            }
        }
        return need;
    }

    @Override
    public IItemHandler ingredientInputHandler() {
        return buffer;
    }

    @Override
    public List<ItemStack> displayedIngredients() {
        refreshSlotTemplate();
        List<ItemStack> ingredients = new ArrayList<>();
        for (ItemStack template : slotTemplate) {
            if (!template.isEmpty() && ingredients.stream().noneMatch(existing -> ItemStack.isSameItemSameComponents(existing, template))) {
                ingredients.add(template.copyWithCount(1));
            }
        }
        return ingredients;
    }

    /**
     * Refills whichever grid slots are both empty and remembered ({@link #slotTemplate}) from the
     * buffer first, matches the result against every crafting-table recipe, and — only if there's
     * also room in the buffer for it — consumes the grid and deposits the result there. A silent
     * no-op at any point the pattern isn't fully present yet or the buffer has nowhere to put the
     * result, so a Crafting Pipe can call this every tick without worrying about partial state.
     */
    @Override
    public void autoCraftTick() {
        if (!(level instanceof ServerLevel)) {
            return;
        }
        refillFromBuffer();
        Optional<RecipeHolder<CraftingRecipe>> match = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, matchingView.asCraftInput(), level);
        if (match.isEmpty()) {
            return;
        }
        ItemStack result = match.get().value().assemble(matchingView.asCraftInput(), level.registryAccess());
        if (result.isEmpty() || !ItemHandlerHelper.insertItemStacked(buffer, result, true).isEmpty()) {
            return;
        }
        for (int i = 0; i < GRID_SIZE; i++) {
            ItemStack stack = craftingGrid.get(i);
            if (!stack.isEmpty()) {
                stack.shrink(1);
                if (stack.isEmpty()) {
                    craftingGrid.set(i, ItemStack.EMPTY);
                }
            }
        }
        ItemHandlerHelper.insertItemStacked(buffer, result, false);
        syncToClients();
    }

    /**
     * Makes {@code grid} (a Crafting Pipe's phantom pattern) this block's pattern: every slot whose
     * remembered template differs has its template replaced, and anything sitting in the wrong
     * slot is moved to the buffer (if there's room) so the next craft isn't built from it.
     */
    @Override
    public void applyPattern(List<ItemStack> grid) {
        boolean changed = false;
        for (int i = 0; i < GRID_SIZE && i < grid.size(); i++) {
            ItemStack wanted = grid.get(i).isEmpty() ? ItemStack.EMPTY : grid.get(i).copyWithCount(1);
            ItemStack inSlot = craftingGrid.get(i);
            if (!inSlot.isEmpty() && !ItemStack.isSameItemSameComponents(inSlot, wanted)) {
                if (!ItemHandlerHelper.insertItemStacked(buffer, inSlot, true).isEmpty()) {
                    continue;
                }
                ItemHandlerHelper.insertItemStacked(buffer, inSlot, false);
                craftingGrid.set(i, ItemStack.EMPTY);
                changed = true;
            }
            if (!ItemStack.isSameItemSameComponents(slotTemplate.get(i), wanted)) {
                slotTemplate.set(i, wanted);
                changed = true;
            }
        }
        if (changed) {
            syncToClients();
        }
    }

    private void refreshSlotTemplate() {
        for (int i = 0; i < GRID_SIZE; i++) {
            ItemStack stack = craftingGrid.get(i);
            if (!stack.isEmpty()) {
                slotTemplate.set(i, stack.copyWithCount(1));
            }
        }
    }

    private void refillFromBuffer() {
        refreshSlotTemplate();
        for (int i = 0; i < GRID_SIZE; i++) {
            if (!craftingGrid.get(i).isEmpty() || slotTemplate.get(i).isEmpty()) {
                continue;
            }
            for (int slot = 0; slot < buffer.getSlots(); slot++) {
                ItemStack existing = buffer.getStackInSlot(slot);
                if (existing.isEmpty() || !ItemStack.isSameItemSameComponents(existing, slotTemplate.get(i))) {
                    continue;
                }
                ItemStack extracted = buffer.extractItem(slot, 1, false);
                if (!extracted.isEmpty()) {
                    craftingGrid.set(i, extracted);
                    break;
                }
            }
        }
    }

    /** Pushes the grid/buffer contents to every client tracking this block, not just a viewer with the screen open. */
    public void syncToClients() {
        setChanged();
        if (level instanceof ServerLevel serverLevel) {
            BlockState state = getBlockState();
            serverLevel.sendBlockUpdated(worldPosition, state, state, Block.UPDATE_CLIENTS);
        }
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveWithoutMetadata(registries);
    }

    @Override
    @Nullable
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    /**
     * Which adjacent pipe (if any) is a Withdraw pipe attached specifically to this block —
     * checked once, server-side, when the screen opens, and handed to the client via the menu's
     * extra data rather than recomputed there, since a pipe's {@code inventorySide} is
     * server-only state the client has no reliable way to re-derive.
     */
    @Nullable
    public BlockPos findAttachedWithdrawPipe() {
        if (level == null) {
            return null;
        }
        for (Direction dir : Direction.values()) {
            BlockPos neighborPos = worldPosition.relative(dir);
            if (level.getBlockEntity(neighborPos) instanceof WithdrawPipeBlockEntity pipe
                    && dir.getOpposite().equals(pipe.inventorySide())) {
                return neighborPos;
            }
        }
        return null;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        ContainerHelper.saveAllItems(tag, craftingGrid, registries);
        tag.put("Buffer", buffer.serializeNBT(registries));
        tag.put("InsertSlot", insertSlot.serializeNBT(registries));
        CompoundTag templateTag = new CompoundTag();
        ContainerHelper.saveAllItems(templateTag, slotTemplate, registries);
        tag.put("SlotTemplate", templateTag);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        ContainerHelper.loadAllItems(tag, craftingGrid, registries);
        if (tag.contains("Buffer")) {
            buffer.deserializeNBT(registries, tag.getCompound("Buffer"));
        }
        if (tag.contains("InsertSlot")) {
            insertSlot.deserializeNBT(registries, tag.getCompound("InsertSlot"));
        }
        if (tag.contains("SlotTemplate")) {
            ContainerHelper.loadAllItems(tag.getCompound("SlotTemplate"), slotTemplate, registries);
        }
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("block.logiflow.improved_crafting_grid");
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory playerInventory, Player player) {
        return new ImprovedCraftingGridMenu(containerId, playerInventory, this);
    }
}
