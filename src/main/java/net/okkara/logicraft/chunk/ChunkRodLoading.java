package net.okkara.logicraft.chunk;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.world.chunk.RegisterTicketControllersEvent;
import net.neoforged.neoforge.common.world.chunk.TicketController;
import net.okkara.logicraft.LogiCraftMod;
import net.okkara.logicraft.block.ChunkRodBlock;

import java.util.List;

/** Keeps a powered Chunk Rod's chunk loaded (and ticking) through NeoForge's persistent ticket system. */
@EventBusSubscriber(modid = LogiCraftMod.MODID)
public final class ChunkRodLoading {

    private static final TicketController CONTROLLER = new TicketController(
            ResourceLocation.fromNamespaceAndPath(LogiCraftMod.MODID, "chunk_rod"),
            (level, helper) -> {
                // Drop tickets whose rod was removed while the world was closed.
                List<BlockPos> owners = List.copyOf(helper.getBlockTickets().keySet());
                for (BlockPos owner : owners) {
                    if (!(level.getBlockState(owner).getBlock() instanceof ChunkRodBlock)) {
                        helper.removeAllTickets(owner);
                    }
                }
            });

    private ChunkRodLoading() {
    }

    @SubscribeEvent
    public static void register(RegisterTicketControllersEvent event) {
        event.register(CONTROLLER);
    }

    public static void set(ServerLevel level, BlockPos rod, boolean load) {
        ChunkPos chunk = new ChunkPos(rod);
        CONTROLLER.forceChunk(level, rod, chunk.x, chunk.z, load, true);
    }
}
