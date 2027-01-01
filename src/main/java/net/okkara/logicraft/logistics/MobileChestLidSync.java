package net.okkara.logicraft.logistics;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.okkara.logicraft.LogiCraftMod;
import net.okkara.logicraft.menu.MobileChestMenu;
import net.okkara.logicraft.network.MobileChestLidPacket;

import javax.annotation.Nullable;

/** Tells everyone who can see a player when their Mobile Chest window opens or closes, and anyone who starts seeing them while it is open. */
@EventBusSubscriber(modid = LogiCraftMod.MODID)
public final class MobileChestLidSync {

    private MobileChestLidSync() {
    }

    public static void broadcast(ServerPlayer player, @Nullable InteractionHand hand) {
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(player, MobileChestLidPacket.of(player.getId(), hand));
    }

    @SubscribeEvent
    public static void onStartTracking(PlayerEvent.StartTracking event) {
        if (event.getTarget() instanceof ServerPlayer target && event.getEntity() instanceof ServerPlayer watcher
                && target.containerMenu instanceof MobileChestMenu menu && menu.hand() != null) {
            PacketDistributor.sendToPlayer(watcher, MobileChestLidPacket.of(target.getId(), menu.hand()));
        }
    }
}
