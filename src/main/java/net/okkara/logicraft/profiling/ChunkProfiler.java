package net.okkara.logicraft.profiling;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Adds up how long the entities and block entities of watched chunks (the ones with a Chunk Rod) take to tick. Everything
 * here runs on the server thread, and costs next to nothing while no chunk is watched.
 */
public final class ChunkProfiler {

    /** One kind of ticking thing in a chunk and what it cost per tick over the last window. */
    public record Entry(String id, boolean blockEntity, double ms, int count) {
    }

    /** Everything ticking in a chunk, and the most expensive kinds of it. */
    public record Report(double totalMs, List<Entry> top) {
        public static final Report EMPTY = new Report(0, List.of());
    }

    private static final int TOP = 3;

    private static final class Cost {
        long nanos;
        int calls;
        final boolean blockEntity;

        Cost(boolean blockEntity) {
            this.blockEntity = blockEntity;
        }
    }

    private static final class Window {
        final Map<String, Cost> costs = new HashMap<>();
        long total;
        long startTick;
    }

    private static final Map<ResourceKey<Level>, Long2ObjectOpenHashMap<Window>> WATCHED = new HashMap<>();

    private ChunkProfiler() {
    }

    public static boolean active() {
        return !WATCHED.isEmpty();
    }

    public static void watch(ServerLevel level, ChunkPos chunk) {
        WATCHED.computeIfAbsent(level.dimension(), key -> new Long2ObjectOpenHashMap<>())
                .computeIfAbsent(chunk.toLong(), key -> newWindow(level));
    }

    public static void unwatch(Level level, ChunkPos chunk) {
        Long2ObjectOpenHashMap<Window> chunks = WATCHED.get(level.dimension());
        if (chunks != null) {
            chunks.remove(chunk.toLong());
            if (chunks.isEmpty()) {
                WATCHED.remove(level.dimension());
            }
        }
    }

    public static void clear() {
        WATCHED.clear();
    }

    public static boolean isWatched(Level level, long chunk) {
        Long2ObjectOpenHashMap<Window> chunks = WATCHED.get(level.dimension());
        return chunks != null && chunks.containsKey(chunk);
    }

    public static void record(Level level, BlockPos pos, String id, boolean blockEntity, long nanos) {
        Long2ObjectOpenHashMap<Window> chunks = WATCHED.get(level.dimension());
        Window window = chunks == null ? null : chunks.get(ChunkPos.asLong(pos));
        if (window != null) {
            Cost cost = window.costs.computeIfAbsent((blockEntity ? "B" : "E") + id, key -> new Cost(blockEntity));
            cost.nanos += nanos;
            cost.calls++;
            window.total += nanos;
        }
    }

    /** Summarises what has been recorded since the last call and starts a new window. */
    public static Report drain(ServerLevel level, ChunkPos chunk) {
        Long2ObjectOpenHashMap<Window> chunks = WATCHED.get(level.dimension());
        Window window = chunks == null ? null : chunks.get(chunk.toLong());
        if (window == null) {
            return Report.EMPTY;
        }
        double ticks = Math.max(1, level.getGameTime() - window.startTick);
        List<Entry> entries = new ArrayList<>();
        window.costs.forEach((key, cost) -> entries.add(
                new Entry(key.substring(1), cost.blockEntity, cost.nanos / 1.0e6 / ticks, (int) Math.round(cost.calls / ticks))));
        entries.sort(Comparator.comparingDouble(Entry::ms).reversed());
        Report report = new Report(window.total / 1.0e6 / ticks, List.copyOf(entries.subList(0, Math.min(TOP, entries.size()))));
        chunks.put(chunk.toLong(), newWindow(level));
        return report;
    }

    private static Window newWindow(ServerLevel level) {
        Window window = new Window();
        window.startTick = level.getGameTime();
        return window;
    }
}
