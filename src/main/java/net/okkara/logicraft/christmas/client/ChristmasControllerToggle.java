package net.okkara.logicraft.christmas.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Checkbox;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.okkara.logicraft.LogiCraftMod;
import net.okkara.logicraft.christmas.ChristmasTheme;
import net.okkara.logicraft.christmas.network.ToggleChristmasThemePacket;
import net.okkara.logicraft.client.screen.PowerControllerScreen;

/** Adds the "Christmas" toggle to the Power Controller screen from the outside, without the screen knowing about it. */
@EventBusSubscriber(modid = LogiCraftMod.MODID, value = Dist.CLIENT)
public final class ChristmasControllerToggle {

    private ChristmasControllerToggle() {
    }

    @SubscribeEvent
    public static void onInit(ScreenEvent.Init.Post event) {
        if (!(event.getScreen() instanceof PowerControllerScreen screen)) {
            return;
        }
        Checkbox toggle = Checkbox.builder(Component.translatable("gui.logicraft.power_controller.christmas"), Minecraft.getInstance().font)
                .pos(screen.getGuiLeft() + screen.getXSize() - 8 - 80, screen.getGuiTop() + 2)
                .selected(ChristmasTheme.clientEnabled())
                .onValueChange((box, selected) -> PacketDistributor.sendToServer(new ToggleChristmasThemePacket()))
                .build();
        event.addListener(toggle);
    }
}
