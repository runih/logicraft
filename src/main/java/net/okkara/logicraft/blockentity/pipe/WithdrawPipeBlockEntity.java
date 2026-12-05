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
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.network.PacketDistributor;
import net.okkara.logicraft.block.pipe.PipeTier;
import net.okkara.logicraft.block.pipe.WithdrawPipeBlock;
import net.okkara.logicraft.blockentity.crafting.ImprovedCraftingGridBlockEntity;
import net.okkara.logicraft.logistics.LogisticsNetwork;
import net.okkara.logicraft.logistics.LogisticsNetworkManager;
import net.okkara.logicraft.logistics.PendingRequestInfo;
import net.okkara.logicraft.logistics.TransitInfo;
import net.okkara.logicraft.menu.WithdrawCapableMenu;
import net.okkara.logicraft.menu.WithdrawPipeMenu;
import net.okkara.logicraft.network.NetworkRecipesPacket;
import net.okkara.logicraft.network.WithdrawCancelPacket;
import net.okkara.logicraft.network.WithdrawInventoryPacket;
import net.okkara.logicraft.network.WithdrawRequestsPacket;
import net.okkara.logicraft.registry.ModBlockEntities;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * Block entity of the Withdraw pipe. It lets a player browse the network's stock and withdraw
 * items into the attached inventory, and remembers what is still on its way.
 */
public class WithdrawPipeBlockEntity extends RoutingPipeBlockEntity implements MenuProvider {

    private static final int SNAPSHOT_INTERVAL_TICKS = 10;
    private static final int INSERT_ITEMS_PER_TICK = 1;

    private int snapshotCooldown;

    /**
     * The last item a player tried to withdraw through this pipe that the network couldn't fully
     * cover from existing stock — {@code count} is how many of it this pipe still has to receive,
     * and it only goes down as items actually arrive here (see {@link #onItemsDelivered}), never
     * by looking at what the attached inventory holds, so using or returning the items afterwards
     * doesn't make the pipe order them again. Set by {@code WithdrawRequestPacket}; read by {@link
     * #deficitFor}, which is what lets an Autocrafter's freshly-crafted output get routed
     * specifically back to whatever this pipe is attached to (an Improved Crafting Grid's buffer,
     * most likely) instead of wherever else in the network it would otherwise end up. {@link #tick}
     * keeps pulling the rest from the network's stock until it is all in.
     */
    private ItemStack pendingWant = ItemStack.EMPTY;
    private final PipeTier tier;

    public WithdrawPipeBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.WITHDRAW_PIPE.get(), pos, state);
        this.tier = ((WithdrawPipeBlock) state.getBlock()).tier();
    }

    public PipeTier tier() {
        return tier;
    }

    public void setPendingWant(ItemStack wanted) {
        this.pendingWant = wanted;
    }

    /** @see #pendingWant */
    public ItemStack pendingWant() {
        return pendingWant;
    }

    @Override
    public boolean actsAsRequestEndpoint() {
        return true;
    }

    @Override
    public int deficitFor(ItemStack template, LogisticsNetwork network) {
        if (pendingWant.isEmpty() || !ItemStack.isSameItemSameComponents(pendingWant, template)) {
            return 0;
        }
        IItemHandler inventory = currentInventory();
        if (inventory == null) {
            return 0;
        }
        return pendingWant.getCount() - network.countInFlightTo(worldPosition, template);
    }

    @Override
    public void onItemsDelivered(ItemStack stack, int count) {
        if (pendingWant.isEmpty() || !ItemStack.isSameItemSameComponents(pendingWant, stack)) {
            return;
        }
        int left = pendingWant.getCount() - count;
        pendingWant = left > 0 ? pendingWant.copyWithCount(left) : ItemStack.EMPTY;
        setChanged();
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

        // The actual delivery for #pendingWant: the original withdraw click only ever pulled what
        // was available *at that instant*, so anything still short — including something a
        // Crafting Pipe/module only just started making in response to that same want — needs this
        // pipe to keep trying on its own. Stops once the full amount has arrived (see #onItemsDelivered).
        IItemHandler inventory = currentInventory();
        if (network != null && inventory != null && !pendingWant.isEmpty()) {
            PipeTransferLogic.tryPullAmount(pendingWant,
                    pendingWant.getCount() - network.countInFlightTo(worldPosition, pendingWant), inventory, worldPosition, network);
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

    /** Pushes a fresh aggregated-inventory snapshot, and the network's known recipes, to one player viewing this pipe's screen. */
    public void sendInventorySnapshot(ServerPlayer player) {
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }
        LogisticsNetwork network = LogisticsNetworkManager.get(serverLevel).networkAt(worldPosition);
        List<ItemStack> items = network == null ? List.of() : network.aggregatedInventory();
        PacketDistributor.sendToPlayer(player, new WithdrawInventoryPacket(items));
        PacketDistributor.sendToPlayer(player, new NetworkRecipesPacket(network == null ? List.of() : network.knownRecipes()));
        sendRequestsSnapshot(player);
    }

    /** Pushes what is still on its way to this pipe — headed-here transits and the unfulfilled want — for the screen's Requests tab. */
    public void sendRequestsSnapshot(ServerPlayer player) {
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }
        LogisticsNetwork network = LogisticsNetworkManager.get(serverLevel).networkAt(worldPosition);
        PacketDistributor.sendToPlayer(player,
                new WithdrawRequestsPacket(incomingTransits(network), pendingRequest(network)));
    }

    private List<TransitInfo> incomingTransits(@Nullable LogisticsNetwork network) {
        List<TransitInfo> result = new ArrayList<>();
        if (network != null) {
            for (TransitInfo transit : network.activeTransits()) {
                if (!transit.returning() && worldPosition.equals(transit.destination())) {
                    result.add(transit);
                }
            }
        }
        return result;
    }

    private List<PendingRequestInfo> pendingRequest(@Nullable LogisticsNetwork network) {
        if (network == null || pendingWant.isEmpty()) {
            return List.of();
        }
        return network.pendingRequests().stream().filter(p -> worldPosition.equals(p.withdrawPipePos())).toList();
    }

    /**
     * Cancels one thing requested through this pipe: a transit headed here by id, the standing
     * want ({@code WithdrawCancelPacket#PENDING_WANT}), or all of it ({@code EVERYTHING}).
     * Transit ids are checked against this pipe's own incoming list so a client can't cancel
     * someone else's delivery.
     */
    public void cancelRequests(long target) {
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }
        LogisticsNetwork network = LogisticsNetworkManager.get(serverLevel).networkAt(worldPosition);
        if (target == WithdrawCancelPacket.PENDING_WANT || target == WithdrawCancelPacket.EVERYTHING) {
            pendingWant = ItemStack.EMPTY;
        }
        if (network == null || target == WithdrawCancelPacket.PENDING_WANT) {
            return;
        }
        for (TransitInfo transit : incomingTransits(network)) {
            if (target == WithdrawCancelPacket.EVERYTHING || transit.id() == target) {
                network.cancelTransit(transit.id());
            }
        }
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
