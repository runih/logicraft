package net.okkara.logiflow.block.pipe;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.BlockHitResult;
import net.okkara.logiflow.blockentity.pipe.ExtractorPipeBlockEntity;
import net.okkara.logiflow.registry.ModBlockEntities;

import javax.annotation.Nullable;

/**
 * Attaches to one inventory and actively pushes its contents into the network — the push
 * counterpart to the Supply pipe's passive "available to be pulled" role. Routes what it takes to
 * whichever Request pipe currently has an unmet deficit for that item, or, if nothing wants it, to
 * a Basic pipe's attached inventory as a catch-all. How fast it does so depends on its
 * {@link ExtractorTier}: each tier is its own registered block.
 */
public class ExtractorPipeBlock extends PipeBlock {

    private final ExtractorTier tier;

    public ExtractorPipeBlock(BlockBehaviour.Properties properties, ExtractorTier tier) {
        super(properties);
        this.tier = tier;
        registerDefaultState(defaultBlockState().setValue(CONNECTION_STATUS, 0).setValue(SOCKET, Socket.NONE).setValue(SOCKET_EXTENDED, false));
    }

    public ExtractorTier tier() {
        return tier;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(CONNECTION_STATUS, SOCKET, SOCKET_EXTENDED);
    }

    @Override
    public boolean supportsInventoryAttachment() {
        return true;
    }

    @Override
    public boolean supportsControllerAttachment() {
        return false;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new ExtractorPipeBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return type == ModBlockEntities.EXTRACTOR_PIPE.get()
                ? (lvl, pos, st, be) -> ((ExtractorPipeBlockEntity) be).tick()
                : null;
    }

    @Override
    public InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        InteractionResult priorityResult = super.useWithoutItem(state, level, pos, player, hit);
        if (priorityResult != InteractionResult.PASS) {
            return priorityResult;
        }
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof ExtractorPipeBlockEntity pipe
                && player instanceof ServerPlayer serverPlayer) {
            serverPlayer.openMenu(pipe, pos);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
