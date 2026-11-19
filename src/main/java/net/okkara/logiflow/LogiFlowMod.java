package net.okkara.logiflow;

import com.mojang.logging.LogUtils;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.okkara.logiflow.config.LogiFlowConfig;
import net.okkara.logiflow.integration.create.CreateIntegration;
import net.okkara.logiflow.registry.ModBlockEntities;
import net.okkara.logiflow.registry.ModBlocks;
import net.okkara.logiflow.registry.ModCreativeTabs;
import net.okkara.logiflow.registry.ModEntityTypes;
import net.okkara.logiflow.registry.ModItems;
import net.okkara.logiflow.network.LogiFlowNetworking;
import net.okkara.logiflow.registry.ModMenus;
import org.slf4j.Logger;

@Mod(LogiFlowMod.MODID)
public class LogiFlowMod {

    public static final String MODID = "logiflow";
    public static final Logger LOGGER = LogUtils.getLogger();

    public LogiFlowMod(FMLJavaModLoadingContext context) {
        IEventBus modEventBus = context.getModEventBus();

        ModBlocks.BLOCKS.register(modEventBus);
        ModItems.ITEMS.register(modEventBus);
        ModBlockEntities.BLOCK_ENTITY_TYPES.register(modEventBus);
        ModEntityTypes.ENTITY_TYPES.register(modEventBus);
        ModCreativeTabs.CREATIVE_MODE_TABS.register(modEventBus);
        ModMenus.MENU_TYPES.register(modEventBus);

        LogiFlowNetworking.register();

        CreateIntegration.init(modEventBus);

        ModLoadingContext.get().registerConfig(ModConfig.Type.COMMON, LogiFlowConfig.SPEC);
    }
}
