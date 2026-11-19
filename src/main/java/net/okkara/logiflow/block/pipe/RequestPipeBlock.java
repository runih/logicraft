package net.okkara.logiflow.block.pipe;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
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
import net.minecraft.world.phys.BlockHitResult;
import net.minecraftforge.network.NetworkHooks;
import net.okkara.logiflow.blockentity.pipe.RequestPipeBlockEntity;
import net.okkara.logiflow.registry.ModBlockEntities;

import javax.annotation.Nullable;

/** Attaches to one inventory and pulls items from the network into it. */
public class RequestPipeBlock extends PipeBlock {

    public RequestPipeBlock(BlockBehaviour.Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(CONNECTION_STATUS, 0).setValue(SOCKET, Socket.NONE).setValue(SOCKET_EXTENDED, false));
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
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        InteractionResult priorityResult = super.use(state, level, pos, player, hand, hit);
        if (priorityResult != InteractionResult.PASS) {
            return priorityResult;
        }
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof RequestPipeBlockEntity pipe) {
            NetworkHooks.openScreen((ServerPlayer) player, pipe, pos);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
