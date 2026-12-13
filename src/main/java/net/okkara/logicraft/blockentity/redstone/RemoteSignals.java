package net.okkara.logicraft.blockentity.redstone;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.okkara.logicraft.LogiCraftMod;
import net.okkara.logicraft.chunk.ChunkRodLoading;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * The signal a Remote Chest sends on a Paired Signal Key's channel. Unlike an Input Redstone Link a chest is not in the world, so the
 * level it last sent is saved here and the Output Redstone Links holding the paired key read it by channel, in any dimension.
 * Outputs also register where they are, so a change of level can load their chunk for a moment: the Output then updates, and a Chunk
 * Rod beside it can take over loading the chunk.
 */
@EventBusSubscriber(modid = LogiCraftMod.MODID)
public final class RemoteSignals extends SavedData {

    private static final String DATA_NAME = "logicraft_remote_signals";
    /** How long an Output's chunk is held after a change, which is ample time for it to load and tick. */
    private static final int WAKE_TICKS = 100;

    private final Map<UUID, Integer> signals = new HashMap<>();
    private final Map<UUID, Set<GlobalPos>> outputs = new HashMap<>();

    /** Chunks being held open for a moment, by the Output that asked, with the server tick they are let go. */
    private static final Map<GlobalPos, Long> WAKING = new HashMap<>();

    private static RemoteSignals get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(new SavedData.Factory<>(RemoteSignals::new, RemoteSignals::load), DATA_NAME);
    }

    /** Sends {@code signal} (0-15) on {@code channel}; a change also wakes the chunks of the Outputs on it. */
    public static void send(MinecraftServer server, UUID channel, int signal) {
        RemoteSignals data = get(server);
        Integer previous = data.signals.put(channel, signal);
        if (previous == null || previous != signal) {
            data.setDirty();
            for (GlobalPos output : data.outputs.getOrDefault(channel, Set.of())) {
                wake(server, output);
            }
        }
    }

    /** The level last sent on {@code channel}, or -1 when none was ever sent. */
    public static int signal(MinecraftServer server, UUID channel) {
        return get(server).signals.getOrDefault(channel, -1);
    }

    public static void register(MinecraftServer server, UUID channel, GlobalPos output) {
        RemoteSignals data = get(server);
        if (data.outputs.computeIfAbsent(channel, id -> new HashSet<>()).add(output)) {
            data.setDirty();
        }
    }

    public static void unregister(MinecraftServer server, UUID channel, GlobalPos output) {
        RemoteSignals data = get(server);
        Set<GlobalPos> positions = data.outputs.get(channel);
        if (positions != null && positions.remove(output)) {
            if (positions.isEmpty()) {
                data.outputs.remove(channel);
            }
            data.setDirty();
        }
    }

    private static void wake(MinecraftServer server, GlobalPos output) {
        ServerLevel level = server.getLevel(output.dimension());
        if (level != null) {
            ChunkRodLoading.set(level, output.pos(), true);
            WAKING.put(output, (long) server.getTickCount() + WAKE_TICKS);
        }
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        if (WAKING.isEmpty()) {
            return;
        }
        MinecraftServer server = event.getServer();
        Iterator<Map.Entry<GlobalPos, Long>> it = WAKING.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<GlobalPos, Long> entry = it.next();
            if (server.getTickCount() >= entry.getValue()) {
                ServerLevel level = server.getLevel(entry.getKey().dimension());
                if (level != null) {
                    ChunkRodLoading.set(level, entry.getKey().pos(), false);
                }
                it.remove();
            }
        }
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        WAKING.clear();
    }

    private static RemoteSignals load(CompoundTag tag, HolderLookup.Provider registries) {
        RemoteSignals data = new RemoteSignals();
        for (Tag entry : tag.getList("Signals", Tag.TAG_COMPOUND)) {
            CompoundTag signal = (CompoundTag) entry;
            data.signals.put(signal.getUUID("Channel"), signal.getInt("Signal"));
        }
        for (Tag entry : tag.getList("Outputs", Tag.TAG_COMPOUND)) {
            CompoundTag output = (CompoundTag) entry;
            ResourceKey<Level> dimension = ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(output.getString("Dim")));
            data.outputs.computeIfAbsent(output.getUUID("Channel"), id -> new HashSet<>())
                    .add(GlobalPos.of(dimension, BlockPos.of(output.getLong("Pos"))));
        }
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag signalList = new ListTag();
        signals.forEach((channel, signal) -> {
            CompoundTag entry = new CompoundTag();
            entry.putUUID("Channel", channel);
            entry.putInt("Signal", signal);
            signalList.add(entry);
        });
        tag.put("Signals", signalList);
        ListTag outputList = new ListTag();
        outputs.forEach((channel, positions) -> {
            for (GlobalPos position : positions) {
                CompoundTag entry = new CompoundTag();
                entry.putUUID("Channel", channel);
                entry.putString("Dim", position.dimension().location().toString());
                entry.putLong("Pos", position.pos().asLong());
                outputList.add(entry);
            }
        });
        tag.put("Outputs", outputList);
        return tag;
    }
}
