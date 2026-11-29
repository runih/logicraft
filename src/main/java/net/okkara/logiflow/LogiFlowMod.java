package net.okkara.logiflow;

import com.mojang.logging.LogUtils;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.okkara.logiflow.config.LogiFlowClientConfig;
import net.okkara.logiflow.config.LogiFlowConfig;
import net.okkara.logiflow.integration.create.CreateIntegration;
import net.okkara.logiflow.item.goggles.GogglesArmorMaterial;
import net.okkara.logiflow.registry.ModBlockEntities;
import net.okkara.logiflow.registry.ModBlocks;
import net.okkara.logiflow.registry.ModCreativeTabs;
import net.okkara.logiflow.registry.ModDataComponents;
import net.okkara.logiflow.registry.ModEntityTypes;
import net.okkara.logiflow.registry.ModItems;
import net.okkara.logiflow.network.LogiFlowNetworking;
import net.okkara.logiflow.registry.ModMenus;
import net.okkara.logiflow.registry.ModRecipes;
import org.slf4j.Logger;

@Mod(LogiFlowMod.MODID)
public class LogiFlowMod {

    public static final String MODID = "logiflow";
    public static final Logger LOGGER = LogUtils.getLogger();

    public LogiFlowMod(IEventBus modEventBus, ModContainer modContainer) {
        ModBlocks.BLOCKS.register(modEventBus);
        ModItems.ITEMS.register(modEventBus);
        ModDataComponents.COMPONENTS.register(modEventBus);
        ModDataComponents.INGREDIENT_TYPES.register(modEventBus);
        GogglesArmorMaterial.ARMOR_MATERIALS.register(modEventBus);
        ModBlockEntities.BLOCK_ENTITY_TYPES.register(modEventBus);
        ModEntityTypes.ENTITY_TYPES.register(modEventBus);
        ModCreativeTabs.CREATIVE_MODE_TABS.register(modEventBus);
        ModMenus.MENU_TYPES.register(modEventBus);
        ModRecipes.TYPES.register(modEventBus);
        ModRecipes.SERIALIZERS.register(modEventBus);

        LogiFlowNetworking.register(modEventBus);

        CreateIntegration.init(modEventBus);

        modContainer.registerConfig(ModConfig.Type.COMMON, LogiFlowConfig.SPEC);
        modContainer.registerConfig(ModConfig.Type.CLIENT, LogiFlowClientConfig.SPEC);
    }
}
