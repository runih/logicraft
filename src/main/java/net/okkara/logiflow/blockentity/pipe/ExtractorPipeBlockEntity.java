package net.okkara.logiflow.blockentity.pipe;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.block.state.BlockState;
import net.okkara.logiflow.block.pipe.ExtractorPipeBlock;
import net.okkara.logiflow.block.pipe.PipeTier;
import net.okkara.logiflow.logistics.LogisticsNetwork;
import net.okkara.logiflow.logistics.LogisticsNetworkManager;
import net.okkara.logiflow.menu.PipeInfoMenu;
import net.okkara.logiflow.registry.ModBlockEntities;

import javax.annotation.Nullable;

/**
 * Active endpoint: every {@link PipeTier#intervalTicks()} ticks, pushes a batch of items from
 * its attached inventory into the network. The tier comes from the block, so all four tiers share
 * this one block entity type.
 */
public class ExtractorPipeBlockEntity extends RoutingPipeBlockEntity implements MenuProvider {

    private final PipeTier tier;
    private int cooldown;

    public ExtractorPipeBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.EXTRACTOR_PIPE.get(), pos, state);
        this.tier = ((ExtractorPipeBlock) state.getBlock()).tier();
    }

    public void tick() {
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }
        ensureNetworkMembership();
        recomputeInventoryAttachment();
        updateConnectionStatus();
        syncLitProperty(ExtractorPipeBlock.POWERED, connectionStatus() == 2);
        tickInfoSnapshot(serverLevel);

        if (--cooldown > 0) {
            return;
        }
        cooldown = tier.intervalTicks();

        LogisticsNetwork network = LogisticsNetworkManager.get(serverLevel).networkAt(worldPosition);
        if (network == null) {
            return;
        }
        PipeTransferLogic.tryExtract(worldPosition, network, tier.batchSize());
    }

    @Override
    public Component getDisplayName() {
        return getBlockState().getBlock().getName();
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory playerInventory, Player player) {
        return new PipeInfoMenu(containerId, playerInventory, this);
    }
}
