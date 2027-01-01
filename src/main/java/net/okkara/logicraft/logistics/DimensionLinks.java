package net.okkara.logicraft.logistics;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.okkara.logicraft.blockentity.ChunkRodBlockEntity;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Lets a Logistics Tablet reach linked blocks in other dimensions. A player's master Chunk Rod sits in one dimension, and satellite rods in others join it
 * with a card stamped by the master. Every rod that is on has RF. Crossing from one dimension to another works while the master and the rods in both
 * dimensions are loaded and powered; the rods keep no chunks loaded on behalf of the link.
 */
public final class DimensionLinks {

    /** What each item moved across dimensions costs in RF, from the rod at each end, on top of the tablet's own cost. */
    public static final int ITEM_COST = 4;

    public enum Status {
        OK, NO_NETWORK, MASTER_OFF, NOT_HERE, NOT_THERE
    }

    private static final Set<ChunkRodBlockEntity> RODS = ConcurrentHashMap.newKeySet();

    private DimensionLinks() {
    }

    public static void register(ChunkRodBlockEntity rod) {
        RODS.add(rod);
    }

    public static void unregister(ChunkRodBlockEntity rod) {
        RODS.remove(rod);
    }

    /** One master and the dimensions it reaches: its own, and those of every powered satellite keyed to it. */
    private record Reach(Map<ResourceKey<Level>, ChunkRodBlockEntity> rods, boolean masterOn) {
    }

    private static Reach reachOf(ChunkRodBlockEntity master) {
        Map<ResourceKey<Level>, ChunkRodBlockEntity> rods = new HashMap<>();
        if (master.online() && master.getLevel() != null) {
            rods.put(master.getLevel().dimension(), master);
            for (ChunkRodBlockEntity rod : RODS) {
                if (rod.role() == ChunkRodBlockEntity.ROLE_SATELLITE && rod.online() && master.linkAccess().id().equals(rod.networkId()) && rod.getLevel() != null) {
                    rods.putIfAbsent(rod.getLevel().dimension(), rod);
                }
            }
        }
        return new Reach(rods, master.online());
    }

    /** Whether {@code player}'s tablet can act in {@code target}, and if not, what is missing. Acting in the dimension the player is in is always fine. */
    public static Status check(ServerPlayer player, ResourceKey<Level> target) {
        return evaluate(player, target, null);
    }

    private static Status evaluate(ServerPlayer player, ResourceKey<Level> target, @Nullable Map<ResourceKey<Level>, ChunkRodBlockEntity>[] found) {
        ResourceKey<Level> here = player.level().dimension();
        if (here.equals(target)) {
            return Status.OK;
        }
        Status result = Status.NO_NETWORK;
        for (ChunkRodBlockEntity master : RODS) {
            if (master.role() != ChunkRodBlockEntity.ROLE_MASTER || !player.getUUID().equals(master.linkAccess().owner())) {
                continue;
            }
            Reach reach = reachOf(master);
            Status status;
            if (!reach.masterOn()) {
                status = Status.MASTER_OFF;
            } else if (!reach.rods().containsKey(here)) {
                status = Status.NOT_HERE;
            } else if (!reach.rods().containsKey(target)) {
                status = Status.NOT_THERE;
            } else {
                if (found != null) {
                    found[0] = reach.rods();
                }
                return Status.OK;
            }
            if (status.ordinal() > result.ordinal()) {
                result = status;
            }
        }
        return result;
    }

    public static Component message(Status status, ResourceKey<Level> here, ResourceKey<Level> target) {
        return Component.translatable("message.logicraft.dimension_link." + status.name().toLowerCase(java.util.Locale.ROOT),
                here.location().getPath(), target.location().getPath()).withStyle(ChatFormatting.RED);
    }

    /** How many items the two end rods can still pay to move across dimensions; unlimited within the player's own. Tells the player when the link is down. */
    public static int affordableItems(ServerPlayer player, ResourceKey<Level> target) {
        @SuppressWarnings("unchecked")
        Map<ResourceKey<Level>, ChunkRodBlockEntity>[] found = new Map[1];
        Status status = evaluate(player, target, found);
        if (status != Status.OK) {
            player.displayClientMessage(message(status, player.level().dimension(), target), true);
            return 0;
        }
        if (found[0] == null) {
            return Integer.MAX_VALUE;
        }
        int items = Integer.MAX_VALUE;
        for (ResourceKey<Level> end : new ResourceKey[] {player.level().dimension(), target}) {
            items = Math.min(items, found[0].get(end).energy() / ITEM_COST);
        }
        if (items <= 0) {
            player.displayClientMessage(Component.translatable("message.logicraft.dimension_link.no_rf").withStyle(ChatFormatting.RED), true);
        }
        return items;
    }

    /** Takes the crossing cost of {@code count} items from the rod at each end. */
    public static void payForItems(ServerPlayer player, ResourceKey<Level> target, int count) {
        @SuppressWarnings("unchecked")
        Map<ResourceKey<Level>, ChunkRodBlockEntity>[] found = new Map[1];
        if (count <= 0 || evaluate(player, target, found) != Status.OK || found[0] == null) {
            return;
        }
        for (ResourceKey<Level> end : new ResourceKey[] {player.level().dimension(), target}) {
            found[0].get(end).drawEnergy(count * ITEM_COST);
        }
    }
}
