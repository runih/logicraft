package net.okkara.logiflow.block.pipe;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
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
import net.minecraftforge.network.NetworkHooks;
import net.okkara.logiflow.blockentity.pipe.WithdrawPipeBlockEntity;
import net.okkara.logiflow.registry.ModBlockEntities;

import javax.annotation.Nullable;

/**
 * Never attaches to a Controller — it's a terminal, not a power endpoint. Right-click with an
 * empty hand opens a searchable view of everything the network's Supply pipes hold, lets the
 * player pick an item and a quantity, and withdraws it: straight into an attached inventory if
 * this pipe has one (same single-inventory-side mechanism as Request/Supply), otherwise dropped
 * in the world at this pipe — see {@code PipeItemTransit#complete} for the destination logic.
 */
public class WithdrawPipeBlock extends PipeBlock {

    public static final BooleanProperty POWERED = BlockStateProperties.LIT;

    public WithdrawPipeBlock(BlockBehaviour.Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(POWERED, false).setValue(SOCKET, Socket.NONE).setValue(SOCKET_EXTENDED, false));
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
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(POWERED, SOCKET, SOCKET_EXTENDED);
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new WithdrawPipeBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return type == ModBlockEntities.WITHDRAW_PIPE.get()
                ? (lvl, pos, st, be) -> ((WithdrawPipeBlockEntity) be).tick()
                : null;
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        InteractionResult priorityResult = super.use(state, level, pos, player, hand, hit);
        if (priorityResult != InteractionResult.PASS) {
            return priorityResult;
        }
        if (!player.getItemInHand(hand).isEmpty()) {
            return InteractionResult.PASS;
        }
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof WithdrawPipeBlockEntity pipe
                && player instanceof ServerPlayer serverPlayer) {
            NetworkHooks.openScreen(serverPlayer, pipe, pos);
            pipe.sendInventorySnapshot(serverPlayer);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
