package net.okkara.logicraft.block.crafting;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.okkara.logicraft.blockentity.crafting.ImprovedCraftingGridBlockEntity;
import net.okkara.logicraft.registry.ModBlockEntities;

import javax.annotation.Nullable;

/**
 * A small persistent chest (the "buffer") plus a 3x3 crafting grid that survives closing the
 * screen — unlike a vanilla Crafting Table, whose grid is thrown away the moment you close it.
 * Attaching a Withdraw pipe to it (same single-inventory-side mechanism as any other pipe) feeds
 * withdrawn items straight into the buffer, and also surfaces that pipe's search/withdraw UI
 * directly inside this block's own screen — see {@code ImprovedCraftingGridMenu}.
 */
public class ImprovedCraftingGridBlock extends Block implements EntityBlock {

    /** True while a Withdraw pipe is attached to this block: switches to the glass-and-circuitry look. */
    public static final BooleanProperty LINKED = BooleanProperty.create("linked");

    public ImprovedCraftingGridBlock(BlockBehaviour.Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(LINKED, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(LINKED);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return !level.isClientSide && type == ModBlockEntities.IMPROVED_CRAFTING_GRID.get()
                ? (lvl, pos, st, be) -> ((ImprovedCraftingGridBlockEntity) be).serverTick()
                : null;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new ImprovedCraftingGridBlockEntity(pos, state);
    }

    @Override
    public InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof ImprovedCraftingGridBlockEntity terminal
                && player instanceof ServerPlayer serverPlayer) {
            BlockPos withdrawPipePos = terminal.findAttachedWithdrawPipe();
            serverPlayer.openMenu(terminal, buf -> {
                buf.writeBoolean(false);
                buf.writeBlockPos(pos);
                buf.writeNullable(withdrawPipePos, (b, p) -> b.writeBlockPos(p));
                buf.writeUtf(terminal.linkAccess().ownerName());
            });
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (!level.isClientSide && placer instanceof Player player && level.getBlockEntity(pos) instanceof ImprovedCraftingGridBlockEntity terminal) {
            terminal.linkAccess().claim(player);
            terminal.setChanged();
        }
    }

    /**
     * The buffer and insert slot hold real player items (unlike a plain pipe), so breaking this
     * block must drop them explicitly. The phantom crafting pattern drops nothing, but real items placed in the grid and the memory chip do.
     */
    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean isMoving) {
        if (state.getBlock() != newState.getBlock()) {
            if (level.getBlockEntity(pos) instanceof ImprovedCraftingGridBlockEntity terminal) {
                for (int slot = 0; slot < terminal.buffer().getSlots(); slot++) {
                    Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(), terminal.buffer().getStackInSlot(slot));
                }
                Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(), terminal.insertSlot().getStackInSlot(0));
                for (ItemStack real : terminal.realGrid()) {
                    Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(), real);
                }
                Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(), terminal.memorySlot().getStackInSlot(0));
                Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(), terminal.stampSlot().getStackInSlot(0));
            }
            super.onRemove(state, level, pos, newState, isMoving);
        }
    }
}
