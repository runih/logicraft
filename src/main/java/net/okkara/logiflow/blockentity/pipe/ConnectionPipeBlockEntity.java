package net.okkara.logiflow.blockentity.pipe;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.okkara.logiflow.block.pipe.ConnectionPipeBlock;
import net.okkara.logiflow.logistics.LogisticsNetwork;
import net.okkara.logiflow.logistics.LogisticsNetworkManager;
import net.okkara.logiflow.registry.ModBlockEntities;

public class ConnectionPipeBlockEntity extends PipeBlockEntity {

    public ConnectionPipeBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.CONNECTION_PIPE.get(), pos, state);
    }

    public void tick() {
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }
        ensureNetworkMembership();
        LogisticsNetwork network = LogisticsNetworkManager.get(serverLevel).networkAt(worldPosition);
        boolean powered = network != null && network.hasReachablePower();

        BlockState state = getBlockState();
        if (state.getValue(ConnectionPipeBlock.POWERED) != powered) {
            level.setBlockAndUpdate(worldPosition, state.setValue(ConnectionPipeBlock.POWERED, powered));
        }
    }
}
