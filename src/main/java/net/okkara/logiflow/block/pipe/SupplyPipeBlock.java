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
import net.minecraft.world.phys.BlockHitResult;
import net.minecraftforge.network.NetworkHooks;
import net.okkara.logiflow.blockentity.pipe.SupplyPipeBlockEntity;
import net.okkara.logiflow.registry.ModBlockEntities;

import javax.annotation.Nullable;

/**
 * Attaches to an inventory on every side it touches (unlike every other inventory-attaching pipe
 * type, which is limited to one) and makes all of their contents available for the network to
 * pull from via a combined view — see {@link SupplyPipeBlockEntity#currentInventory()}.
 *
 * <p>The socket facade itself still only shows on one side at a time, the same shared {@link
 * PipeBlock#SOCKET}/{@link PipeBlock#SOCKET_EXTENDED} properties every other pipe type uses — an
 * earlier version gave every side its own independent socket property, which multiplied this
 * block's possible states past 1.9 million and blew the heap just building the state permutation
 * table at startup. A multi-socket facade needs a renderer that reads per-side state from the
 * block entity instead of from more block-state properties; until that exists, this is the
 * functional fix without the memory cost.
 */
public class SupplyPipeBlock extends PipeBlock {

    public SupplyPipeBlock(BlockBehaviour.Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState()
                .setValue(CONNECTION_STATUS, 0).setValue(SOCKET, Socket.NONE).setValue(SOCKET_EXTENDED, false)
                .setValue(POWER_SOCKET, Socket.NONE).setValue(POWER_SOCKET_EXTENDED, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(CONNECTION_STATUS, SOCKET, SOCKET_EXTENDED, POWER_SOCKET, POWER_SOCKET_EXTENDED);
    }

    @Override
    public boolean supportsInventoryAttachment() {
        return true;
    }

    @Override
    public boolean supportsControllerAttachment() {
        return true;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new SupplyPipeBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return type == ModBlockEntities.SUPPLY_PIPE.get()
                ? (lvl, pos, st, be) -> ((SupplyPipeBlockEntity) be).tick()
                : null;
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        InteractionResult priorityResult = super.use(state, level, pos, player, hand, hit);
        if (priorityResult != InteractionResult.PASS) {
            return priorityResult;
        }
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof SupplyPipeBlockEntity pipe
                && player instanceof ServerPlayer serverPlayer) {
            NetworkHooks.openScreen(serverPlayer, pipe, pos);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
