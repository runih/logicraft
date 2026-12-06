package net.okkara.logicraft.blockentity.pipe;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.okkara.logicraft.block.pipe.ConnectionPipeBlock;
import net.okkara.logicraft.block.pipe.PipeBlock;
import net.okkara.logicraft.registry.ModBlockEntities;

/**
 * Block entity of the Connection pipe, the base of the pipe family
 * (Connection → Routing → Request/Supply/Crafting/Withdraw). It joins a logistics network,
 * keeps the {@code CONNECTED} block state up to date and relays power from a Power Converter.
 */
public class ConnectionPipeBlockEntity extends PipeBlockEntity {

    public ConnectionPipeBlockEntity(BlockPos pos, BlockState state) {
        this(ModBlockEntities.CONNECTION_PIPE.get(), pos, state);
    }

    /** Lets every pipe type built on Connection (Routing and, through it, every functional pipe) pass its own registered type up. */
    protected ConnectionPipeBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    /** Connection pipes always relay RF from a Power Converter; only Routing pipes need an upgrade. */
    @Override
    public boolean isPowerConductor() {
        return true;
    }

    @Override
    public boolean isSignalConductor() {
        return true;
    }

    public void tick() {
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }
        ensureNetworkMembership();

        BlockState state = getBlockState();
        BlockState updated = state;
        boolean connected = false;
        for (Direction dir : Direction.values()) {
            boolean linked = state.getValue(PipeBlock.propertyFor(dir));
            connected |= linked;
            boolean function = linked
                    && level.getBlockState(worldPosition.relative(dir)).getBlock() instanceof PipeBlock neighbour
                    && !neighbour.isBareConnectionPipe();
            updated = updated.setValue(ConnectionPipeBlock.functionPropertyFor(dir), function);
        }
        updated = updated.setValue(ConnectionPipeBlock.CONNECTED, connected);
        if (updated != state) {
            level.setBlockAndUpdate(worldPosition, updated);
        }
    }
}
