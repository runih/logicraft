package net.okkara.logiflow.blockentity.crafting;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;
import net.okkara.logiflow.blockentity.pipe.WithdrawPipeBlockEntity;
import net.okkara.logiflow.menu.ImprovedCraftingGridMenu;
import net.okkara.logiflow.registry.ModBlockEntities;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

public class ImprovedCraftingGridBlockEntity extends BlockEntity implements MenuProvider {

    public static final int GRID_SIZE = 9;
    public static final int BUFFER_SIZE = 18;

    private final NonNullList<ItemStack> craftingGrid = NonNullList.withSize(GRID_SIZE, ItemStack.EMPTY);
    private final ItemStackHandler buffer = new ItemStackHandler(BUFFER_SIZE) {
        @Override
        protected void onContentsChanged(int slot) {
            setChanged();
        }
    };
    private final LazyOptional<IItemHandler> bufferCapability = LazyOptional.of(() -> buffer);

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
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        ContainerHelper.loadAllItems(tag, craftingGrid);
        if (tag.contains("Buffer")) {
            buffer.deserializeNBT(tag.getCompound("Buffer"));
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
