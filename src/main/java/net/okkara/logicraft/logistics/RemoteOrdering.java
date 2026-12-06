package net.okkara.logicraft.logistics;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import net.okkara.logicraft.blockentity.pipe.PipeBlockEntity;
import net.okkara.logicraft.blockentity.pipe.WithdrawPipeBlockEntity;
import net.okkara.logicraft.network.NetworkRecipesPacket;
import net.okkara.logicraft.network.WithdrawCancelPacket;
import net.okkara.logicraft.network.WithdrawInventoryPacket;
import net.okkara.logicraft.network.WithdrawRequestsPacket;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * The server side of ordering items to a pipe: what a Withdraw pipe's screen and a Logistics
 * Tablet's screen both do for "the pipe I'm ordering to". The pipe can be any pipe with somewhere
 * to put the items ({@link #canOrderTo}); a Withdraw pipe has no inventory and drops what arrives instead.
 */
public final class RemoteOrdering {

    /** Whether items ordered to {@code pipe} have anywhere to go: an Withdraw pipe, or any pipe that delivers into an inventory. */
    public static boolean canOrderTo(PipeBlockEntity pipe) {
        return pipe instanceof WithdrawPipeBlockEntity || pipe.deliveryInventory() != null || pipe.dropsDeliveriesIntoWorld();
    }

    /** Pushes the network's current stock and known recipes, and the pipe's requests, to one player viewing a terminal for {@code pipe}. */
    public static void sendInventorySnapshot(ServerPlayer player, PipeBlockEntity pipe) {
        if (!(pipe.getLevel() instanceof ServerLevel serverLevel)) {
            return;
        }
        LogisticsNetwork network = LogisticsNetworkManager.get(serverLevel).networkAt(pipe.getBlockPos());
        List<ItemStack> items = network == null ? List.of() : network.aggregatedInventory();
        PacketDistributor.sendToPlayer(player, new WithdrawInventoryPacket(items));
        PacketDistributor.sendToPlayer(player, new NetworkRecipesPacket(network == null ? List.of() : network.knownRecipes()));
        sendRequestsSnapshot(player, pipe);
    }

    /** Pushes what is still on its way to the pipe — headed-here transits and the unfulfilled want — for the screen's Requests tab. */
    public static void sendRequestsSnapshot(ServerPlayer player, PipeBlockEntity pipe) {
        if (!(pipe.getLevel() instanceof ServerLevel serverLevel)) {
            return;
        }
        LogisticsNetwork network = LogisticsNetworkManager.get(serverLevel).networkAt(pipe.getBlockPos());
        PacketDistributor.sendToPlayer(player, new WithdrawRequestsPacket(incomingTransits(pipe, network), pendingRequest(pipe, network)));
    }

    private static List<TransitInfo> incomingTransits(PipeBlockEntity pipe, @Nullable LogisticsNetwork network) {
        List<TransitInfo> result = new ArrayList<>();
        if (network != null) {
            for (TransitInfo transit : network.activeTransits()) {
                if (!transit.returning() && pipe.getBlockPos().equals(transit.destination())) {
                    result.add(transit);
                }
            }
        }
        return result;
    }

    private static List<PendingRequestInfo> pendingRequest(PipeBlockEntity pipe, @Nullable LogisticsNetwork network) {
        if (network == null || pipe.pendingWant().isEmpty()) {
            return List.of();
        }
        return network.pendingRequests().stream().filter(p -> pipe.getBlockPos().equals(p.withdrawPipePos())).toList();
    }

    /**
     * Cancels one thing ordered to {@code pipe}: a transit headed there by id, the standing want
     * ({@link WithdrawCancelPacket#PENDING_WANT}), or all of it ({@link WithdrawCancelPacket#EVERYTHING}).
     * Transit ids are checked against the pipe's own incoming list so a client can't cancel
     * someone else's delivery.
     */
    public static void cancelRequests(PipeBlockEntity pipe, long target) {
        if (!(pipe.getLevel() instanceof ServerLevel serverLevel)) {
            return;
        }
        LogisticsNetwork network = LogisticsNetworkManager.get(serverLevel).networkAt(pipe.getBlockPos());
        if (target == WithdrawCancelPacket.PENDING_WANT || target == WithdrawCancelPacket.EVERYTHING) {
            pipe.setPendingWant(ItemStack.EMPTY);
        }
        if (network == null || target == WithdrawCancelPacket.PENDING_WANT) {
            return;
        }
        for (TransitInfo transit : incomingTransits(pipe, network)) {
            if (target == WithdrawCancelPacket.EVERYTHING || transit.id() == target) {
                network.cancelTransit(transit.id());
            }
        }
    }

    private RemoteOrdering() {
    }
}
