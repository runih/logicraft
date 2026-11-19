package net.okkara.logiflow.blockentity.pipe;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.block.state.BlockState;
import net.okkara.logiflow.block.pipe.RoutingPipeBlock;
import net.okkara.logiflow.logistics.LogisticsNetwork;
import net.okkara.logiflow.logistics.LogisticsNetworkManager;
import net.okkara.logiflow.menu.PipeInfoMenu;
import net.okkara.logiflow.registry.ModBlockEntities;

import javax.annotation.Nullable;

public class RoutingPipeBlockEntity extends PipeBlockEntity implements MenuProvider {

    public RoutingPipeBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.ROUTING_PIPE.get(), pos, state);
    }

    public void tick() {
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }
        ensureNetworkMembership();
        LogisticsNetwork network = LogisticsNetworkManager.get(serverLevel).networkAt(worldPosition);
        boolean powered = network != null && network.hasPowerAt(worldPosition);

        BlockState state = getBlockState();
        if (state.getValue(RoutingPipeBlock.POWERED) != powered) {
            level.setBlockAndUpdate(worldPosition, state.setValue(RoutingPipeBlock.POWERED, powered));
        }
        tickInfoSnapshot(serverLevel);
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("block.logiflow.routing_pipe");
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory playerInventory, Player player) {
        return new PipeInfoMenu(containerId, playerInventory, this);
    }
}
