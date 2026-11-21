package net.okkara.logiflow.blockentity.pipe;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.okkara.logiflow.block.pipe.ConnectionPipeBlock;
import net.okkara.logiflow.block.pipe.PipeBlock;
import net.okkara.logiflow.registry.ModBlockEntities;

public class ConnectionPipeBlockEntity extends PipeBlockEntity {

    public ConnectionPipeBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.CONNECTION_PIPE.get(), pos, state);
    }

    /** Connection pipes always relay RF from a Power Converter; only Routing pipes need an upgrade. */
    @Override
    public boolean isPowerConductor() {
        return true;
    }

    public void tick() {
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }
        ensureNetworkMembership();

        BlockState state = getBlockState();
        boolean connected = false;
        for (Direction dir : Direction.values()) {
            if (state.getValue(PipeBlock.propertyFor(dir))) {
                connected = true;
                break;
            }
        }
        if (state.getValue(ConnectionPipeBlock.CONNECTED) != connected) {
            level.setBlockAndUpdate(worldPosition, state.setValue(ConnectionPipeBlock.CONNECTED, connected));
        }
    }
}
