package net.okkara.logiflow.client;

import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import net.okkara.logiflow.LogiFlowMod;
import net.okkara.logiflow.client.goggles.GogglesOverlay;
import net.okkara.logiflow.client.screen.ImprovedCraftingGridScreen;
import net.okkara.logiflow.client.screen.ModularPipeScreen;
import net.okkara.logiflow.client.screen.PipeInfoScreen;
import net.okkara.logiflow.client.screen.PowerControllerScreen;
import net.okkara.logiflow.client.screen.RequestPipeScreen;
import net.okkara.logiflow.client.screen.WithdrawPipeScreen;
import net.okkara.logiflow.registry.ModBlockEntities;
import net.okkara.logiflow.registry.ModEntityTypes;
import net.okkara.logiflow.registry.ModMenus;

/**
 * {@code value = Dist.CLIENT} tells Forge to never load this class on a dedicated server, so it's
 * safe to reference client-only screen/rendering types here.
 */
@Mod.EventBusSubscriber(modid = LogiFlowMod.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class LogiFlowClientSetup {

    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> {
            MenuScreens.register(ModMenus.REQUEST_PIPE.get(), RequestPipeScreen::new);
            MenuScreens.register(ModMenus.WITHDRAW_PIPE.get(), WithdrawPipeScreen::new);
            MenuScreens.register(ModMenus.IMPROVED_CRAFTING_GRID.get(), ImprovedCraftingGridScreen::new);
            MenuScreens.register(ModMenus.PIPE_INFO.get(), PipeInfoScreen::new);
            MenuScreens.register(ModMenus.MODULAR_PIPE.get(), ModularPipeScreen::new);
            MenuScreens.register(ModMenus.POWER_CONTROLLER.get(), PowerControllerScreen::new);
        });
    }

    @SubscribeEvent
    public static void onRegisterOverlays(RegisterGuiOverlaysEvent event) {
        event.registerAboveAll("goggles", GogglesOverlay.INSTANCE);
    }

    @SubscribeEvent
    public static void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(ModEntityTypes.PIPE_ITEM.get(), PipeItemRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.IMPROVED_CRAFTING_GRID.get(), ImprovedCraftingGridRenderer::new);
    }

    private LogiFlowClientSetup() {
    }
}
