package net.okkara.logicraft.logistics;

import net.minecraft.server.level.ServerLevel;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.okkara.logicraft.LogiCraftMod;

/** Drives every in-flight {@link PipeItemTransit} once per level per server tick. */
@EventBusSubscriber(modid = LogiCraftMod.MODID)
public final class LogisticsTicking {

    @SubscribeEvent
    public static void onLevelTick(LevelTickEvent.Pre event) {
        if (event.getLevel() instanceof ServerLevel serverLevel) {
            LogisticsNetworkManager manager = LogisticsNetworkManager.get(serverLevel);
            manager.tickTransits();
            manager.tickOrders();
        }
    }

    private LogisticsTicking() {
    }
}
