package net.okkara.logiflow.blockentity.pipe;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.network.PacketDistributor;
import net.okkara.logiflow.block.pipe.WithdrawPipeBlock;
import net.okkara.logiflow.blockentity.crafting.ImprovedCraftingGridBlockEntity;
import net.okkara.logiflow.logistics.LogisticsNetwork;
import net.okkara.logiflow.logistics.LogisticsNetworkManager;
import net.okkara.logiflow.menu.WithdrawCapableMenu;
import net.okkara.logiflow.menu.WithdrawPipeMenu;
import net.okkara.logiflow.network.LogiFlowNetworking;
import net.okkara.logiflow.network.WithdrawInventoryPacket;
import net.okkara.logiflow.registry.ModBlockEntities;

import javax.annotation.Nullable;
import java.util.List;

public class WithdrawPipeBlockEntity extends PipeBlockEntity implements MenuProvider {

    private static final int SNAPSHOT_INTERVAL_TICKS = 10;
    private static final int INSERT_ITEMS_PER_TICK = 1;

    private int snapshotCooldown;

    public WithdrawPipeBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.WITHDRAW_PIPE.get(), pos, state);
    }

    public void tick() {
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }
        ensureNetworkMembership();
        recomputeInventoryAttachment();

        LogisticsNetwork network = LogisticsNetworkManager.get(serverLevel).networkAt(worldPosition);
        boolean powered = network != null && network.hasPowerAt(worldPosition);
        BlockState state = getBlockState();
        if (state.getValue(WithdrawPipeBlock.POWERED) != powered) {
            level.setBlockAndUpdate(worldPosition, state.setValue(WithdrawPipeBlock.POWERED, powered));
        }

        Direction side = inventorySide();
        if (network != null && side != null
                && level.getBlockEntity(worldPosition.relative(side)) instanceof ImprovedCraftingGridBlockEntity grid) {
            PipeTransferLogic.tryPush(grid.insertSlot(), worldPosition, network, INSERT_ITEMS_PER_TICK);
        }

        tickInfoSnapshot(serverLevel);

        if (--snapshotCooldown > 0) {
            return;
        }
        snapshotCooldown = SNAPSHOT_INTERVAL_TICKS;
        for (ServerPlayer player : serverLevel.players()) {
            if (player.containerMenu instanceof WithdrawCapableMenu menu && worldPosition.equals(menu.withdrawPipePos())) {
                sendInventorySnapshot(player);
            }
        }
    }

    /** Pushes a fresh aggregated-inventory snapshot to one player viewing this pipe's screen. */
    public void sendInventorySnapshot(ServerPlayer player) {
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }
        LogisticsNetwork network = LogisticsNetworkManager.get(serverLevel).networkAt(worldPosition);
        List<ItemStack> items = network == null ? List.of() : network.aggregatedInventory();
        LogiFlowNetworking.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new WithdrawInventoryPacket(items));
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("block.logiflow.withdraw_pipe");
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory playerInventory, Player player) {
        return new WithdrawPipeMenu(containerId, playerInventory, this);
    }
}
