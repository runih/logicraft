package net.okkara.logiflow.client;

import net.neoforged.api.distmarker.Dist;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.okkara.logiflow.LogiFlowMod;
import net.okkara.logiflow.client.goggles.GogglesOverlay;
import net.okkara.logiflow.client.screen.ImprovedCraftingGridScreen;
import net.okkara.logiflow.client.screen.ModularPipeScreen;
import net.okkara.logiflow.client.screen.ModuleFabricatorScreen;
import net.okkara.logiflow.client.screen.PipeFabricatorScreen;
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
@EventBusSubscriber(modid = LogiFlowMod.MODID, value = Dist.CLIENT)
public final class LogiFlowClientSetup {

    @SubscribeEvent
    public static void onRegisterScreens(RegisterMenuScreensEvent event) {
        event.register(ModMenus.REQUEST_PIPE.get(), RequestPipeScreen::new);
        event.register(ModMenus.WITHDRAW_PIPE.get(), WithdrawPipeScreen::new);
        event.register(ModMenus.IMPROVED_CRAFTING_GRID.get(), ImprovedCraftingGridScreen::new);
        event.register(ModMenus.PIPE_INFO.get(), PipeInfoScreen::new);
        event.register(ModMenus.MODULAR_PIPE.get(), ModularPipeScreen::new);
        event.register(ModMenus.POWER_CONTROLLER.get(), PowerControllerScreen::new);
        event.register(ModMenus.PIPE_FABRICATOR.get(), PipeFabricatorScreen::new);
        event.register(ModMenus.MODULE_FABRICATOR.get(), ModuleFabricatorScreen::new);
    }

    @SubscribeEvent
    public static void onRegisterOverlays(RegisterGuiLayersEvent event) {
        event.registerAboveAll(ResourceLocation.fromNamespaceAndPath(LogiFlowMod.MODID, "goggles"), GogglesOverlay.INSTANCE);
    }

    @SubscribeEvent
    public static void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(ModEntityTypes.PIPE_ITEM.get(), PipeItemRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.IMPROVED_CRAFTING_GRID.get(), ImprovedCraftingGridRenderer::new);
    }

    private LogiFlowClientSetup() {
    }
}
