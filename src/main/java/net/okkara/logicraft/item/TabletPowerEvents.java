package net.okkara.logicraft.item;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.okkara.logicraft.LogiCraftMod;
import net.okkara.logicraft.menu.TabletPoweredMenu;
import net.okkara.logicraft.registry.ModItems;

/** Drains the tablet while one of its windows is open, and closes the window when the battery runs dry. */
@EventBusSubscriber(modid = LogiCraftMod.MODID)
public final class TabletPowerEvents {

    private TabletPowerEvents() {
    }

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)
                || !(player.containerMenu instanceof TabletPoweredMenu menu) || !menu.drawsTabletPower()) {
            return;
        }
        ItemStack tablet = find(player);
        if (tablet.isEmpty() || TabletPower.draw(tablet, TabletPower.DRAW_PER_TICK) < TabletPower.DRAW_PER_TICK) {
            player.closeContainer();
            player.displayClientMessage(Component.translatable("item.logicraft.logistics_tablet.no_power").withStyle(ChatFormatting.RED), true);
        }
    }

    private static ItemStack find(ServerPlayer player) {
        for (InteractionHand hand : InteractionHand.values()) {
            ItemStack held = player.getItemInHand(hand);
            if (held.is(ModItems.LOGISTICS_TABLET.get())) {
                return held;
            }
        }
        for (ItemStack stack : player.getInventory().items) {
            if (stack.is(ModItems.LOGISTICS_TABLET.get()) && TabletPower.hasPower(stack)) {
                return stack;
            }
        }
        return ItemStack.EMPTY;
    }
}
