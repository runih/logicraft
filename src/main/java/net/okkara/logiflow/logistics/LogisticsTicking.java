package net.okkara.logiflow.logistics;

import net.minecraft.server.level.ServerLevel;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.okkara.logiflow.LogiFlowMod;

/** Drives every in-flight {@link PipeItemTransit} once per level per server tick. */
@Mod.EventBusSubscriber(modid = LogiFlowMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class LogisticsTicking {

    @SubscribeEvent
    public static void onLevelTick(TickEvent.LevelTickEvent event) {
        if (event.phase == TickEvent.Phase.START && event.level instanceof ServerLevel serverLevel) {
            LogisticsNetworkManager.get(serverLevel).tickTransits();
        }
    }

    private LogisticsTicking() {
    }
}
