package net.okkara.logiflow.blockentity.crafting;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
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
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;
import net.okkara.logiflow.blockentity.pipe.WithdrawPipeBlockEntity;
import net.okkara.logiflow.menu.ImprovedCraftingGridMenu;
import net.okkara.logiflow.menu.PersistentCraftingContainer;
import net.okkara.logiflow.registry.ModBlockEntities;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.Optional;

public class ImprovedCraftingGridBlockEntity extends BlockEntity implements MenuProvider {

    public static final int GRID_SIZE = 9;
    public static final int BUFFER_SIZE = 18;

    private final NonNullList<ItemStack> craftingGrid = NonNullList.withSize(GRID_SIZE, ItemStack.EMPTY);
    private final ItemStackHandler buffer = new ItemStackHandler(BUFFER_SIZE) {
        @Override
        protected void onContentsChanged(int slot) {
            syncToClients();
        }
    };
    private final LazyOptional<IItemHandler> bufferCapability = LazyOptional.of(() -> buffer);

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
        Optional<CraftingRecipe> match = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, matchingView, level);
        cachedResult = match.map(recipe -> recipe.assemble(matchingView, level.registryAccess())).orElse(ItemStack.EMPTY);
        return cachedResult;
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
    public CompoundTag getUpdateTag() {
        return saveWithoutMetadata();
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
    @Nonnull
    public <T> LazyOptional<T> getCapability(Capability<T> cap, @Nullable Direction side) {
        if (cap == ForgeCapabilities.ITEM_HANDLER) {
            return bufferCapability.cast();
        }
        return super.getCapability(cap, side);
    }

    @Override
    public void invalidateCaps() {
        super.invalidateCaps();
        bufferCapability.invalidate();
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        ContainerHelper.saveAllItems(tag, craftingGrid);
        tag.put("Buffer", buffer.serializeNBT());
        tag.put("InsertSlot", insertSlot.serializeNBT());
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        ContainerHelper.loadAllItems(tag, craftingGrid);
        if (tag.contains("Buffer")) {
            buffer.deserializeNBT(tag.getCompound("Buffer"));
        }
        if (tag.contains("InsertSlot")) {
            insertSlot.deserializeNBT(tag.getCompound("InsertSlot"));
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
