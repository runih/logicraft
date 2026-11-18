package net.okkara.logiflow.blockentity.pipe;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.okkara.logiflow.logistics.LogisticsNetwork;
import net.okkara.logiflow.logistics.LogisticsNetworkManager;
import net.okkara.logiflow.registry.ModBlockEntities;

/** Active endpoint: every cycle, pushes one stack from its attached inventory into the network. */
public class ExtractorPipeBlockEntity extends PipeBlockEntity {

    private static final int TRANSFER_INTERVAL_TICKS = 10;

    private int tickCooldown;

    public ExtractorPipeBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.EXTRACTOR_PIPE.get(), pos, state);
    }

    public void tick() {
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }
        ensureNetworkMembership();
        recomputeInventoryAttachment();
        updateConnectionStatus();
        if (--tickCooldown > 0) {
            return;
        }
        tickCooldown = TRANSFER_INTERVAL_TICKS;

        LogisticsNetwork network = LogisticsNetworkManager.get(serverLevel).networkAt(worldPosition);
        if (network == null) {
            return;
        }
        PipeTransferLogic.tryExtract(worldPosition, network);
    }
}
