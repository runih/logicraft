package net.okkara.logiflow.block.pipe;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.okkara.logiflow.blockentity.pipe.DefaultPipeBlockEntity;
import net.okkara.logiflow.registry.ModBlockEntities;

import javax.annotation.Nullable;

/**
 * Attaches to one inventory and serves as the network's fallback destination: when an Extractor
 * pipe pushes an item that no Request pipe currently wants, it lands here instead of being stuck.
 * Passive otherwise — same shape as Supply/Request pipes, just a different role in the network.
 */
public class DefaultPipeBlock extends PipeBlock {

    public DefaultPipeBlock(BlockBehaviour.Properties properties) {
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
        return new DefaultPipeBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return type == ModBlockEntities.DEFAULT_PIPE.get()
                ? (lvl, pos, st, be) -> ((DefaultPipeBlockEntity) be).tick()
                : null;
    }
}
