package net.okkara.logicraft;

import com.mojang.logging.LogUtils;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.okkara.logicraft.config.LogiCraftClientConfig;
import net.okkara.logicraft.config.LogiCraftConfig;
import net.okkara.logicraft.integration.create.CreateIntegration;
import net.okkara.logicraft.item.goggles.GogglesArmorMaterial;
import net.okkara.logicraft.registry.ModBlockEntities;
import net.okkara.logicraft.registry.ModBlocks;
import net.okkara.logicraft.registry.ModCreativeTabs;
import net.okkara.logicraft.registry.ModDataComponents;
import net.okkara.logicraft.registry.ModEntityTypes;
import net.okkara.logicraft.registry.ModItems;
import net.okkara.logicraft.network.LogiCraftNetworking;
import net.okkara.logicraft.registry.ModMenus;
import net.okkara.logicraft.registry.ModRecipes;
import org.slf4j.Logger;

@Mod(LogiCraftMod.MODID)
public class LogiCraftMod {

    public static final String MODID = "logicraft";
    public static final Logger LOGGER = LogUtils.getLogger();

    public LogiCraftMod(IEventBus modEventBus, ModContainer modContainer) {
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

        LogiCraftNetworking.register(modEventBus);

        CreateIntegration.init(modEventBus);

        modContainer.registerConfig(ModConfig.Type.COMMON, LogiCraftConfig.SPEC);
        modContainer.registerConfig(ModConfig.Type.CLIENT, LogiCraftClientConfig.SPEC);
    }
}
