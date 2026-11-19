package net.okkara.logiflow.blockentity.pipe;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.block.state.BlockState;
import net.okkara.logiflow.logistics.LogisticsNetwork;
import net.okkara.logiflow.logistics.LogisticsNetworkManager;
import net.okkara.logiflow.menu.PipeInfoMenu;
import net.okkara.logiflow.registry.ModBlockEntities;

import javax.annotation.Nullable;

/** Active endpoint, tier 1: every tick, pushes a single item from its attached inventory into the network. */
public class ExtractorPipeBlockEntity extends PipeBlockEntity implements MenuProvider {

    private static final int ITEMS_PER_TICK = 1;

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
        tickInfoSnapshot(serverLevel);

        LogisticsNetwork network = LogisticsNetworkManager.get(serverLevel).networkAt(worldPosition);
        if (network == null) {
            return;
        }
        PipeTransferLogic.tryExtract(worldPosition, network, ITEMS_PER_TICK);
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("block.logiflow.extractor_pipe");
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory playerInventory, Player player) {
        return new PipeInfoMenu(containerId, playerInventory, this);
    }
}
