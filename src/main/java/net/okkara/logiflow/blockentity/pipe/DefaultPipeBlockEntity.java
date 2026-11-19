package net.okkara.logiflow.blockentity.pipe;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.block.state.BlockState;
import net.okkara.logiflow.menu.PipeInfoMenu;
import net.okkara.logiflow.registry.ModBlockEntities;

import javax.annotation.Nullable;

/** Passive endpoint: just keeps its inventory attachment fresh. The Extractor side does the work. */
public class DefaultPipeBlockEntity extends PipeBlockEntity implements MenuProvider {

    public DefaultPipeBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.DEFAULT_PIPE.get(), pos, state);
    }

    public void tick() {
        ensureNetworkMembership();
        recomputeInventoryAttachment();
        updateConnectionStatus();
        if (level instanceof ServerLevel serverLevel) {
            tickInfoSnapshot(serverLevel);
        }
    }

    @Override
    public boolean actsAsDefaultEndpoint() {
        return true;
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("block.logiflow.default_pipe");
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory playerInventory, Player player) {
        return new PipeInfoMenu(containerId, playerInventory, this);
    }
}
