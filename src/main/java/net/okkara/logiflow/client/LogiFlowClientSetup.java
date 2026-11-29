package net.okkara.logiflow.client;

import net.neoforged.api.distmarker.Dist;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.okkara.logiflow.LogiFlowMod;
import net.okkara.logiflow.client.goggles.GogglesOverlay;
import net.okkara.logiflow.client.screen.AutocrafterScreen;
import net.okkara.logiflow.client.screen.CraftingPipeScreen;
import net.okkara.logiflow.client.screen.ImprovedCraftingGridScreen;
import net.okkara.logiflow.client.screen.ModularPipeScreen;
import net.okkara.logiflow.client.screen.ModuleConfigScreen;
import net.okkara.logiflow.client.screen.ModuleFabricatorScreen;
import net.okkara.logiflow.client.screen.MobileChestScreen;
import net.okkara.logiflow.client.screen.MobileCraftingGridScreen;
import net.okkara.logiflow.client.screen.PipeFabricatorScreen;
import net.okkara.logiflow.client.screen.PipeInfoScreen;
import net.okkara.logiflow.client.screen.PowerControllerScreen;
import net.okkara.logiflow.client.screen.PowerConverterScreen;
import net.okkara.logiflow.client.screen.BasicPipeScreen;
import net.okkara.logiflow.client.screen.ExtractorPipeScreen;
import net.okkara.logiflow.client.screen.RequestPipeScreen;
import net.okkara.logiflow.client.screen.StorageVaultScreen;
import net.okkara.logiflow.client.screen.WithdrawPipeScreen;
import net.okkara.logiflow.registry.ModBlockEntities;
import net.okkara.logiflow.registry.ModBlocks;
import net.okkara.logiflow.registry.ModEntityTypes;
import net.okkara.logiflow.registry.ModItems;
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
        event.register(ModMenus.BASIC_PIPE.get(), BasicPipeScreen::new);
        event.register(ModMenus.EXTRACTOR_PIPE.get(), ExtractorPipeScreen::new);
        event.register(ModMenus.WITHDRAW_PIPE.get(), WithdrawPipeScreen::new);
        event.register(ModMenus.IMPROVED_CRAFTING_GRID.get(), ImprovedCraftingGridScreen::new);
        event.register(ModMenus.PIPE_INFO.get(), PipeInfoScreen::new);
        event.register(ModMenus.MODULAR_PIPE.get(), ModularPipeScreen::new);
        event.register(ModMenus.MODULE_CONFIG.get(), ModuleConfigScreen::new);
        event.register(ModMenus.POWER_CONTROLLER.get(), PowerControllerScreen::new);
        event.register(ModMenus.POWER_CONVERTER.get(), PowerConverterScreen::new);
        event.register(ModMenus.PIPE_FABRICATOR.get(), PipeFabricatorScreen::new);
        event.register(ModMenus.MODULE_FABRICATOR.get(), ModuleFabricatorScreen::new);
        event.register(ModMenus.AUTOCRAFTER.get(), AutocrafterScreen::new);
        event.register(ModMenus.MOBILE_CRAFTING_GRID.get(), MobileCraftingGridScreen::new);
        event.register(ModMenus.MOBILE_CHEST.get(), MobileChestScreen::new);
        event.register(ModMenus.CRAFTING_PIPE.get(), CraftingPipeScreen::new);
        event.register(ModMenus.STORAGE_VAULT.get(), StorageVaultScreen::new);
    }

    @SubscribeEvent
    public static void onRegisterOverlays(RegisterGuiLayersEvent event) {
        event.registerAboveAll(ResourceLocation.fromNamespaceAndPath(LogiFlowMod.MODID, "goggles"), GogglesOverlay.INSTANCE);
        event.registerAboveAll(ResourceLocation.fromNamespaceAndPath(LogiFlowMod.MODID, "storage_vault"), StorageVaultOverlay.INSTANCE);
    }

    @SubscribeEvent
    public static void onRegisterClientExtensions(RegisterClientExtensionsEvent event) {
        FacadeItemRenderer renderer = new FacadeItemRenderer();
        event.registerItem(new IClientItemExtensions() {
            @Override
            public net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer getCustomRenderer() {
                return renderer;
            }
        }, ModItems.FACADE.get());
    }

    @SubscribeEvent
    public static void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(ModEntityTypes.PIPE_ITEM.get(), PipeItemRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.IMPROVED_CRAFTING_GRID.get(), ImprovedCraftingGridRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.AUTOCRAFTER.get(), AutocrafterRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.POWER_CONVERTER.get(), PowerConverterRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.STORAGE_VAULT.get(), StorageVaultRenderer::new);
        // Every pipe type: power lines and Pipe Plugs are drawn by the same renderer.
        event.registerBlockEntityRenderer(ModBlockEntities.CONNECTION_PIPE.get(), PowerConduitRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.ROUTING_PIPE.get(), PowerConduitRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.MODULAR_PIPE.get(), PowerConduitRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.REQUEST_PIPE.get(), PowerConduitRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.SUPPLY_PIPE.get(), PowerConduitRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.WITHDRAW_PIPE.get(), PowerConduitRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.EXTRACTOR_PIPE.get(), PowerConduitRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.BASIC_PIPE.get(), PowerConduitRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.CRAFTING_PIPE.get(), PowerConduitRenderer::new);
    }

    /**
     * Without this, the Autocrafter's glass faces would render through the default "solid" layer,
     * which ignores a texture's alpha channel entirely — the glass would look either fully opaque
     * or glitch out, rather than actually being see-through.
     */
    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> ItemBlockRenderTypes.setRenderLayer(ModBlocks.AUTOCRAFTER.get(), RenderType.translucent()));
    }

    private LogiFlowClientSetup() {
    }
}
