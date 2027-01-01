package net.okkara.logicraft.client;

import net.neoforged.api.distmarker.Dist;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.client.renderer.item.ItemProperties;
import net.okkara.logicraft.item.RemoteLink;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import net.neoforged.neoforge.fluids.FluidStack;
import net.okkara.logicraft.blockentity.pipe.ChemicalPorts;
import net.okkara.logicraft.item.ChemicalCapsuleItem;
import net.okkara.logicraft.item.ChemicalContent;
import net.okkara.logicraft.item.FluidCapsuleItem;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.okkara.logicraft.LogiCraftMod;
import net.okkara.logicraft.client.goggles.GogglesOverlay;
import net.okkara.logicraft.client.screen.AutocrafterScreen;
import net.okkara.logicraft.client.screen.ChunkRodScreen;
import net.okkara.logicraft.client.screen.CraftingPipeScreen;
import net.okkara.logicraft.client.screen.ImprovedCraftingGridScreen;
import net.okkara.logicraft.client.screen.ModularPipeScreen;
import net.okkara.logicraft.client.screen.ModuleConfigScreen;
import net.okkara.logicraft.client.screen.FacadeFabricatorScreen;
import net.okkara.logicraft.client.screen.ModuleFabricatorScreen;
import net.okkara.logicraft.client.screen.MobileChestScreen;
import net.okkara.logicraft.client.screen.LogisticsTabletScreen;
import net.okkara.logicraft.client.screen.MobileCraftingGridScreen;
import net.okkara.logicraft.client.screen.PipeFabricatorScreen;
import net.okkara.logicraft.client.screen.PipeInfoScreen;
import net.okkara.logicraft.client.screen.PowerControllerScreen;
import net.okkara.logicraft.client.screen.PowerConverterScreen;
import net.okkara.logicraft.client.screen.RedstoneLinkScreen;
import net.okkara.logicraft.client.screen.LogicCardScreen;
import net.okkara.logicraft.client.screen.MaskCardScreen;
import net.okkara.logicraft.client.screen.RedstoneModuleScreen;
import net.okkara.logicraft.client.screen.BasicPipeScreen;
import net.okkara.logicraft.client.screen.ExtractorPipeScreen;
import net.okkara.logicraft.client.screen.SupplyPipeScreen;
import net.okkara.logicraft.client.screen.CardConfigScreen;
import net.okkara.logicraft.client.screen.RemoteVaultScreen;
import net.okkara.logicraft.client.screen.StorageVaultScreen;
import net.okkara.logicraft.client.screen.RedstonePipeScreen;
import net.okkara.logicraft.client.screen.TerminusPipeScreen;
import net.okkara.logicraft.client.screen.RequestPipeScreen;
import net.okkara.logicraft.item.SignalKeyItem;
import net.okkara.logicraft.registry.ModBlockEntities;
import net.okkara.logicraft.registry.ModBlocks;
import net.okkara.logicraft.registry.ModEntityTypes;
import net.okkara.logicraft.registry.ModItems;
import net.okkara.logicraft.registry.ModMenus;

/**
 * {@code value = Dist.CLIENT} tells Forge to never load this class on a dedicated server, so it's
 * safe to reference client-only screen/rendering types here.
 */
@EventBusSubscriber(modid = LogiCraftMod.MODID, value = Dist.CLIENT)
public final class LogiCraftClientSetup {

    @SubscribeEvent
    public static void onRegisterItemColors(RegisterColorHandlersEvent.Item event) {
        // Only the key's light (layer 1) takes the dye colour.
        event.register((stack, tintIndex) -> tintIndex == 1 ? 0xFF000000 | SignalKeyItem.colorOf(stack) : -1,
                ModItems.SIGNAL_KEY.get(), ModItems.PAIRED_SIGNAL_KEY.get());
        // The Mobile Chest's body, lid and handle take the dye colour; undyed it keeps a wooden brown.
        event.register((stack, tintIndex) -> {
            DyedItemColor dyed = stack.get(DataComponents.DYED_COLOR);
            return tintIndex != 0 ? -1 : 0xFF000000 | (dyed == null ? 0x966E3C : dyed.rgb() & 0xFFFFFF);
        }, ModItems.MOBILE_CHEST.get(), ModItems.LARGE_MOBILE_CHEST.get());
        // The capsule's fluid layer (layer 1) takes the fluid's own colour.
        event.register((stack, tintIndex) -> {
            if (tintIndex != 1) {
                return -1;
            }
            FluidStack fluid = FluidCapsuleItem.contents(stack);
            return fluid.isEmpty() ? -1 : CapsuleColors.of(fluid);
        }, ModItems.FLUID_CAPSULE.get());
        event.register((stack, tintIndex) -> {
            ChemicalContent chemical = ChemicalCapsuleItem.chemical(stack);
            return tintIndex != 1 || chemical == null ? -1 : ChemicalPorts.tint(chemical.id());
        }, ModItems.CHEMICAL_CAPSULE.get());
    }

    @SubscribeEvent
    public static void onRegisterScreens(RegisterMenuScreensEvent event) {
        event.register(ModMenus.SUPPLY_PIPE.get(), SupplyPipeScreen::new);
        event.register(ModMenus.BASIC_PIPE.get(), BasicPipeScreen::new);
        event.register(ModMenus.TERMINUS_PIPE.get(), TerminusPipeScreen::new);
        event.register(ModMenus.REDSTONE_PIPE.get(), RedstonePipeScreen::new);
        event.register(ModMenus.EXTRACTOR_PIPE.get(), ExtractorPipeScreen::new);
        event.register(ModMenus.REQUEST_PIPE.get(), RequestPipeScreen::new);
        event.register(ModMenus.IMPROVED_CRAFTING_GRID.get(), ImprovedCraftingGridScreen::new);
        event.register(ModMenus.PIPE_INFO.get(), PipeInfoScreen::new);
        event.register(ModMenus.MODULAR_PIPE.get(), ModularPipeScreen::new);
        event.register(ModMenus.MODULE_CONFIG.get(), ModuleConfigScreen::new);
        event.register(ModMenus.POWER_CONTROLLER.get(), PowerControllerScreen::new);
        event.register(ModMenus.POWER_CONVERTER.get(), PowerConverterScreen::new);
        event.register(ModMenus.REDSTONE_LINK.get(), RedstoneLinkScreen::new);
        event.register(ModMenus.REDSTONE_MODULE.get(), RedstoneModuleScreen::new);
        event.register(ModMenus.LOGIC_CARD.get(), LogicCardScreen::new);
        event.register(ModMenus.MASK_CARD.get(), MaskCardScreen::new);
        event.register(ModMenus.PIPE_FABRICATOR.get(), PipeFabricatorScreen::new);
        event.register(ModMenus.MODULE_FABRICATOR.get(), ModuleFabricatorScreen::new);
        event.register(ModMenus.FACADE_FABRICATOR.get(), FacadeFabricatorScreen::new);
        event.register(ModMenus.AUTOCRAFTER.get(), AutocrafterScreen::new);
        event.register(ModMenus.MOBILE_CRAFTING_GRID.get(), MobileCraftingGridScreen::new);
        event.register(ModMenus.LOGISTICS_TABLET.get(), LogisticsTabletScreen::new);
        event.register(ModMenus.MOBILE_CHEST.get(), MobileChestScreen::new);
        event.register(ModMenus.CRAFTING_PIPE.get(), CraftingPipeScreen::new);
        event.register(ModMenus.STORAGE_VAULT.get(), StorageVaultScreen::new);
        event.register(ModMenus.REMOTE_VAULT.get(), RemoteVaultScreen::new);
        event.register(ModMenus.CARD_CONFIG.get(), CardConfigScreen::new);
        event.register(ModMenus.CHUNK_ROD.get(), ChunkRodScreen::new);
    }

    @SubscribeEvent
    public static void onRegisterOverlays(RegisterGuiLayersEvent event) {
        event.registerAboveAll(ResourceLocation.fromNamespaceAndPath(LogiCraftMod.MODID, "goggles"), GogglesOverlay.INSTANCE);
        event.registerAboveAll(ResourceLocation.fromNamespaceAndPath(LogiCraftMod.MODID, "storage_vault"), StorageVaultOverlay.INSTANCE);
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
        event.registerBlockEntityRenderer(ModBlockEntities.POWER_CONTROLLER.get(), PowerControllerRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.REDSTONE_LINK.get(), RedstoneLinkRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.STORAGE_VAULT.get(), StorageVaultRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.REMOTE_VAULT.get(), RemoteVaultRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.CHUNK_ROD.get(), ChunkRodRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.FACADE_FABRICATOR.get(), FacadeFabricatorRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.PIPE_FABRICATOR.get(), context -> new FabricatorRenderer<>(context, FabricatorRenderer.Layout.PIPE, new float[]{0.88F, 0.56F, 0.16F}));
        event.registerBlockEntityRenderer(ModBlockEntities.MODULE_FABRICATOR.get(),
                context -> new FabricatorRenderer<>(context, FabricatorRenderer.Layout.MODULE, new float[]{0.31F, 0.58F, 0.92F}));
        // Every pipe type: power lines and Pipe Plugs are drawn by the same renderer.
        event.registerBlockEntityRenderer(ModBlockEntities.CONNECTION_PIPE.get(), PowerConduitRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.ROUTING_PIPE.get(), PowerConduitRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.MODULAR_PIPE.get(), PowerConduitRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.SUPPLY_PIPE.get(), PowerConduitRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.PROVIDER_PIPE.get(), PowerConduitRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.REQUEST_PIPE.get(), PowerConduitRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.EXTRACTOR_PIPE.get(), PowerConduitRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.BASIC_PIPE.get(), PowerConduitRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.TERMINUS_PIPE.get(), PowerConduitRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.FLUID_PIPE.get(), PowerConduitRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.REDSTONE_PIPE.get(), PowerConduitRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.CRAFTING_PIPE.get(), PowerConduitRenderer::new);
    }

    /**
     * Without this, the Autocrafter's glass faces would render through the default "solid" layer,
     * which ignores a texture's alpha channel entirely — the glass would look either fully opaque
     * or glitch out, rather than actually being see-through.
     */
    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> {
            ItemBlockRenderTypes.setRenderLayer(ModBlocks.AUTOCRAFTER.get(), RenderType.translucent());
            ItemProperties.register(ModItems.REMOTE_KEY_CARD.get(),
                    ResourceLocation.fromNamespaceAndPath(LogiCraftMod.MODID, "linked"),
                    (stack, level, entity, seed) -> RemoteLink.get(stack) != null ? 1F : 0F);
            // The server tells everyone who can see a player which chest they have open, so the lid shows open on their held chest too.
            for (var chest : java.util.List.of(ModItems.MOBILE_CHEST.get(), ModItems.LARGE_MOBILE_CHEST.get())) {
                ItemProperties.register(chest, ResourceLocation.fromNamespaceAndPath(LogiCraftMod.MODID, "open"),
                        (stack, level, entity, seed) -> {
                            if (!(entity instanceof net.minecraft.world.entity.player.Player holder)) {
                                return 0F;
                            }
                            var mc = net.minecraft.client.Minecraft.getInstance();
                            if (holder == mc.player && mc.screen instanceof net.okkara.logicraft.client.screen.MobileChestScreen
                                    && (stack == holder.getMainHandItem() || stack == holder.getOffhandItem())) {
                                return 1F;
                            }
                            return MobileChestLids.isOpen(holder, stack) ? 1F : 0F;
                        });
            }
        });
    }

    private LogiCraftClientSetup() {
    }
}
