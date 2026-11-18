package net.okkara.logiflow.blockentity.pipe;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.okkara.logiflow.registry.ModBlockEntities;

/** Passive endpoint: just keeps its inventory attachment fresh. The Extractor side does the work. */
public class DefaultPipeBlockEntity extends PipeBlockEntity {

    public DefaultPipeBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.DEFAULT_PIPE.get(), pos, state);
    }

    public void tick() {
        ensureNetworkMembership();
        recomputeInventoryAttachment();
        updateConnectionStatus();
    }
}
