package net.okkara.logiflow.blockentity.pipe;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.okkara.logiflow.registry.ModBlockEntities;

/** Passive endpoint: just keeps its inventory attachment fresh. The pull side does the work. */
public class SupplyPipeBlockEntity extends PipeBlockEntity {

    public SupplyPipeBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.SUPPLY_PIPE.get(), pos, state);
    }

    public void tick() {
        ensureNetworkMembership();
        recomputeInventoryAttachment();
        updateConnectionStatus();
    }
}
