package net.okkara.logicraft.profiling;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.okkara.logicraft.LogiCraftMod;

/** Times entity ticks for {@link ChunkProfiler}; block entities are timed by {@code LevelMixin}. */
@EventBusSubscriber(modid = LogiCraftMod.MODID)
public final class ChunkProfilerEvents {

    private static Entity ticking;
    private static long start;

    private ChunkProfilerEvents() {
    }

    @SubscribeEvent
    public static void onEntityTickPre(EntityTickEvent.Pre event) {
        Entity entity = event.getEntity();
        if (ChunkProfiler.active() && entity.level() instanceof ServerLevel level
                && ChunkProfiler.isWatched(level, entity.chunkPosition().toLong())) {
            ticking = entity;
            start = System.nanoTime();
        }
    }

    @SubscribeEvent
    public static void onEntityTickPost(EntityTickEvent.Post event) {
        Entity entity = event.getEntity();
        if (entity == ticking) {
            long nanos = System.nanoTime() - start;
            ticking = null;
            ChunkProfiler.record(entity.level(), entity.blockPosition(),
                    BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).toString(), false, nanos);
        }
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        ChunkProfiler.clear();
    }
}
