package net.okkara.logicraft.block.pipe;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.okkara.logicraft.blockentity.pipe.RequestPipeBlockEntity;
import net.okkara.logicraft.registry.ModBlockEntities;

import javax.annotation.Nullable;

/**
 * Attaches to one inventory and pulls items from the network into it. Each material tier is its
 * own registered block. The socket facade and the per-arm link-diode on/off model used to be
 * blockstate properties ({@code SOCKET}/{@code SOCKET_EXTENDED}/{@code CONNECTION_STATUS}) — that
 * multiplied every one of these blocks' state count ~42x (64 × 3 × 7 × 2), which is
 * exactly what blew up client-side model baking once there were four tiers of it. Both are now
 * drawn procedurally from {@code RequestPipeBlockEntity}'s own fields instead — see {@link
 * net.okkara.logicraft.client.PowerConduitRenderer}. {@link #POWERED} is the one cheap boolean kept
 * in blockstate, purely because light emission can only ever read blockstate.
 */
public class RequestPipeBlock extends RoutingPipeBlock {

    public static final BooleanProperty POWERED = BlockStateProperties.LIT;

    private final PipeTier tier;

    public RequestPipeBlock(BlockBehaviour.Properties properties, PipeTier tier) {
        super(properties);
        this.tier = tier;
        registerDefaultState(defaultBlockState().setValue(POWERED, false));
    }

    public PipeTier tier() {
        return tier;
    }

    @Override
    public String facadeModelPrefix() {
        return "request_pipe";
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
        return new RequestPipeBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return type == ModBlockEntities.REQUEST_PIPE.get()
                ? (lvl, pos, st, be) -> ((RequestPipeBlockEntity) be).tick()
                : null;
    }

    @Override
    public InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        InteractionResult priorityResult = tryPriorityCycle(state, level, pos, player);
        if (priorityResult != InteractionResult.PASS) {
            return priorityResult;
        }
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof RequestPipeBlockEntity pipe) {
            ((ServerPlayer) player).openMenu(pipe, pos);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
