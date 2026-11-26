package net.okkara.logiflow.logistics;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.okkara.logiflow.LogiFlowMod;
import net.okkara.logiflow.registry.ModItems;

/** Hands every player the welcome booklet the first time they join a world. */
@EventBusSubscriber(modid = LogiFlowMod.MODID)
public final class WelcomeBookletHandler {

    private static final String RECEIVED = "logiflow_welcome_booklet";

    private WelcomeBookletHandler() {
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        Player player = event.getEntity();
        if (player.level().isClientSide) {
            return;
        }
        CompoundTag persisted = player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        if (persisted.getBoolean(RECEIVED)) {
            return;
        }
        persisted.putBoolean(RECEIVED, true);
        player.getPersistentData().put(Player.PERSISTED_NBT_TAG, persisted);
        ItemStack booklet = new ItemStack(ModItems.WELCOME_BOOKLET.get());
        if (!player.getInventory().add(booklet)) {
            player.drop(booklet, false);
        }
    }
}
