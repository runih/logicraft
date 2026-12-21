package net.okkara.logicraft.block.pipe;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.okkara.logicraft.blockentity.pipe.RedstonePipeBlockEntity;
import net.okkara.logicraft.registry.ModBlockEntities;

import javax.annotation.Nullable;

/**
 * The pipe that meets the redstone world: each side reads redstone in or powers it out, on a channel — see
 * {@link RedstonePipeBlockEntity}. A side that is switched on draws an arm toward its neighbour, the way a
 * Basic pipe does toward an inventory.
 */
public class RedstonePipeBlock extends BasicPipeBlock {

    public RedstonePipeBlock(BlockBehaviour.Properties properties) {
        super(properties);
    }

    @Override
    public String facadeModelPrefix() {
        return null;
    }

    @Override
    public boolean supportsInventoryAttachment() {
        return false;
    }

    @Override
    public boolean supportsPriority() {
        return false;
    }

    @Override
    protected boolean canLinkTowards(BlockGetter level, BlockPos pos, Direction direction) {
        if (super.canLinkTowards(level, pos, direction)) {
            return true;
        }
        return !blocksLink(level, pos, direction)
                && level.getBlockEntity(pos) instanceof RedstonePipeBlockEntity pipe
                && pipe.mode(direction) != RedstonePipeBlockEntity.OFF;
    }

    @Override
    public boolean isSignalSource(BlockState state) {
        return true;
    }

    @Override
    public boolean canConnectRedstone(BlockState state, BlockGetter level, BlockPos pos, @Nullable Direction direction) {
        return direction != null;
    }

    @Override
    public int getSignal(BlockState state, BlockGetter level, BlockPos pos, Direction direction) {
        return level.getBlockEntity(pos) instanceof RedstonePipeBlockEntity pipe ? pipe.emittedTo(direction.getOpposite()) : 0;
    }

    @Override
    public int getDirectSignal(BlockState state, BlockGetter level, BlockPos pos, Direction direction) {
        return getSignal(state, level, pos, direction);
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new RedstonePipeBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return type == ModBlockEntities.REDSTONE_PIPE.get()
                ? (lvl, pos, st, be) -> ((RedstonePipeBlockEntity) be).tick()
                : null;
    }

    @Override
    public InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof RedstonePipeBlockEntity pipe
                && player instanceof ServerPlayer serverPlayer) {
            serverPlayer.openMenu(pipe, buf -> buf.writeBlockPos(pos));
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
