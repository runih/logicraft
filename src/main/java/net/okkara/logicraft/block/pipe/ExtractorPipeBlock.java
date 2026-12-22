package net.okkara.logicraft.block.pipe;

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
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.okkara.logicraft.blockentity.pipe.ExtractorPipeBlockEntity;
import net.okkara.logicraft.registry.ModBlockEntities;

import javax.annotation.Nullable;

/**
 * Attaches to one inventory and actively pushes its contents into the network — the push
 * counterpart to the Provider pipe's passive "available to be pulled" role. Routes what it takes to
 * whichever Supply pipe currently has an unmet deficit for that item, or, if nothing wants it, to
 * a Basic pipe's attached inventory as a catch-all. How fast it does so depends on its
 * {@link PipeTier}: each tier is its own registered block. The socket facade and per-arm
 * link-diode are block-entity-driven, not blockstate properties — see {@link
 * net.okkara.logicraft.client.PowerConduitRenderer} — to avoid multiplying this block's state count
 * by another 42x across all four tiers. {@link #POWERED} is the one cheap boolean kept in
 * blockstate, purely because light emission can only ever read blockstate.
 */
public class ExtractorPipeBlock extends RoutingPipeBlock {

    public static final BooleanProperty POWERED = BlockStateProperties.LIT;

    private final PipeTier tier;

    public ExtractorPipeBlock(BlockBehaviour.Properties properties, PipeTier tier) {
        super(properties);
        this.tier = tier;
        registerDefaultState(defaultBlockState().setValue(POWERED, false));
    }

    public PipeTier tier() {
        return tier;
    }

    @Override
    public String facadeModelPrefix() {
        return "extractor_pipe";
    }

    /** Bypasses Connection/Routing's own rendering-only properties — see {@link PipeBlock#addCoreStateProperties}. */
    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        addCoreStateProperties(builder);
        builder.add(POWERED);
    }

    @Override
    public boolean supportsInventoryAttachment() {
        return true;
    }

    @Override
    public boolean supportsControllerAttachment() {
        return false;
    }

    @Override
    public boolean supportsPriority() {
        return true;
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
        InteractionResult priorityResult = tryPriorityCycle(state, level, pos, player);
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
