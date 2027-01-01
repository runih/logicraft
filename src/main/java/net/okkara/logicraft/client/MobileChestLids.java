package net.okkara.logicraft.client;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.okkara.logicraft.LogiCraftMod;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.Map;

/** Which players currently have a Mobile Chest window open, and in which hand, as told by the server. */
@EventBusSubscriber(modid = LogiCraftMod.MODID, value = Dist.CLIENT)
public final class MobileChestLids {

    private static final Map<Integer, InteractionHand> OPEN = new HashMap<>();

    private MobileChestLids() {
    }

    public static void set(int entityId, @Nullable InteractionHand hand) {
        if (hand == null) {
            OPEN.remove(entityId);
        } else {
            OPEN.put(entityId, hand);
        }
    }

    /** Whether {@code stack} is the chest {@code player} has the window open on. */
    public static boolean isOpen(Player player, ItemStack stack) {
        InteractionHand hand = OPEN.get(player.getId());
        return hand != null && player.getItemInHand(hand) == stack;
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        OPEN.clear();
    }
}
