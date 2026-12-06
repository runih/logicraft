package net.okkara.logicraft.blockentity.pipe;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.block.state.BlockState;
import net.okkara.logicraft.block.pipe.PipeTier;
import net.okkara.logicraft.block.pipe.WithdrawPipeBlock;
import net.okkara.logicraft.blockentity.crafting.ImprovedCraftingGridBlockEntity;
import net.okkara.logicraft.logistics.LogisticsNetwork;
import net.okkara.logicraft.logistics.LogisticsNetworkManager;
import net.okkara.logicraft.logistics.RemoteOrdering;
import net.okkara.logicraft.menu.WithdrawCapableMenu;
import net.okkara.logicraft.menu.WithdrawPipeMenu;
import net.okkara.logicraft.registry.ModBlockEntities;

import javax.annotation.Nullable;

/**
 * Block entity of the Withdraw pipe. It lets a player browse the network's stock and withdraw
 * items into the attached inventory, and remembers what is still on its way.
 */
public class WithdrawPipeBlockEntity extends RoutingPipeBlockEntity implements MenuProvider {

    private static final int SNAPSHOT_INTERVAL_TICKS = 10;
    private static final int INSERT_ITEMS_PER_TICK = 1;

    private int snapshotCooldown;

    private final PipeTier tier;

    public WithdrawPipeBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.WITHDRAW_PIPE.get(), pos, state);
        this.tier = ((WithdrawPipeBlock) state.getBlock()).tier();
    }

    public PipeTier tier() {
        return tier;
    }

    @Override
    public boolean actsAsRequestEndpoint() {
        return true;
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

    /** @see RemoteOrdering#sendInventorySnapshot */
    public void sendInventorySnapshot(ServerPlayer player) {
        RemoteOrdering.sendInventorySnapshot(player, this);
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("block.logicraft.withdraw_pipe");
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory playerInventory, Player player) {
        return new WithdrawPipeMenu(containerId, playerInventory, this);
    }
}
