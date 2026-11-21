package net.okkara.logiflow.registry;

import net.minecraft.world.item.BlockItem;
import java.util.EnumMap;
import java.util.Map;
import net.minecraft.world.item.Item;
import net.okkara.logiflow.block.pipe.ExtractorTier;
import net.okkara.logiflow.item.ExtractorPipeItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.minecraft.core.registries.BuiltInRegistries;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.okkara.logiflow.LogiFlowMod;
import net.okkara.logiflow.item.PipePlugItem;
import net.okkara.logiflow.item.PowerUpgradeItem;
import net.okkara.logiflow.item.goggles.DebugGogglesItem;
import net.okkara.logiflow.item.module.ModuleType;
import net.okkara.logiflow.item.module.PipeModuleItem;

public final class ModItems {

    public static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(BuiltInRegistries.ITEM, LogiFlowMod.MODID);

    public static final DeferredHolder<Item, Item> CONNECTION_PIPE = ITEMS.register("connection_pipe",
            () -> new BlockItem(ModBlocks.CONNECTION_PIPE.get(), new Item.Properties()));

    public static final DeferredHolder<Item, Item> ROUTING_PIPE = ITEMS.register("routing_pipe",
            () -> new BlockItem(ModBlocks.ROUTING_PIPE.get(), new Item.Properties()));

    public static final DeferredHolder<Item, Item> REQUEST_PIPE = ITEMS.register("request_pipe",
            () -> new BlockItem(ModBlocks.REQUEST_PIPE.get(), new Item.Properties()));

    public static final DeferredHolder<Item, Item> SUPPLY_PIPE = ITEMS.register("supply_pipe",
            () -> new BlockItem(ModBlocks.SUPPLY_PIPE.get(), new Item.Properties()));

    public static final DeferredHolder<Item, Item> WITHDRAW_PIPE = ITEMS.register("withdraw_pipe",
            () -> new BlockItem(ModBlocks.WITHDRAW_PIPE.get(), new Item.Properties()));

    public static final Map<ExtractorTier, DeferredHolder<Item, Item>> EXTRACTOR_PIPES = registerExtractorPipes();

    public static final DeferredHolder<Item, Item> BASIC_PIPE = ITEMS.register("basic_pipe",
            () -> new BlockItem(ModBlocks.BASIC_PIPE.get(), new Item.Properties()));

    public static final DeferredHolder<Item, Item> CRAFTING_PIPE = ITEMS.register("crafting_pipe",
            () -> new BlockItem(ModBlocks.CRAFTING_PIPE.get(), new Item.Properties()));

    public static final DeferredHolder<Item, Item> MODULAR_PIPE_MK1 = ITEMS.register("modular_pipe_mk1",
            () -> new BlockItem(ModBlocks.MODULAR_PIPE_MK1.get(), new Item.Properties()));

    public static final DeferredHolder<Item, Item> MODULAR_PIPE_MK2 = ITEMS.register("modular_pipe_mk2",
            () -> new BlockItem(ModBlocks.MODULAR_PIPE_MK2.get(), new Item.Properties()));

    public static final DeferredHolder<Item, Item> MODULAR_PIPE_MK3 = ITEMS.register("modular_pipe_mk3",
            () -> new BlockItem(ModBlocks.MODULAR_PIPE_MK3.get(), new Item.Properties()));

    public static final DeferredHolder<Item, Item> MODULAR_PIPE_MK4 = ITEMS.register("modular_pipe_mk4",
            () -> new BlockItem(ModBlocks.MODULAR_PIPE_MK4.get(), new Item.Properties()));

    public static final DeferredHolder<Item, Item> REQUEST_MODULE = ITEMS.register("request_module",
            () -> new PipeModuleItem(new Item.Properties(), ModuleType.REQUEST));

    public static final DeferredHolder<Item, Item> SUPPLY_MODULE = ITEMS.register("supply_module",
            () -> new PipeModuleItem(new Item.Properties(), ModuleType.SUPPLY));

    public static final Map<ExtractorTier, DeferredHolder<Item, Item>> EXTRACTOR_MODULES = registerExtractorModules();

    public static final DeferredHolder<Item, Item> BASIC_MODULE = ITEMS.register("basic_module",
            () -> new PipeModuleItem(new Item.Properties(), ModuleType.BASIC));

    public static final DeferredHolder<Item, Item> WITHDRAW_MODULE = ITEMS.register("withdraw_module",
            () -> new PipeModuleItem(new Item.Properties(), ModuleType.WITHDRAW));

    public static final DeferredHolder<Item, Item> POLYMORPH_MODULE = ITEMS.register("polymorph_module",
            () -> new PipeModuleItem(new Item.Properties(), ModuleType.POLYMORPH));

    public static final DeferredHolder<Item, Item> CRAFTING_MODULE = ITEMS.register("crafting_module",
            () -> new PipeModuleItem(new Item.Properties(), ModuleType.CRAFTING));

    public static final DeferredHolder<Item, Item> POWER_MODULE = ITEMS.register("power_module",
            () -> new PipeModuleItem(new Item.Properties(), ModuleType.POWER));

    public static final DeferredHolder<Item, Item> POWER_UPGRADE = ITEMS.register("power_upgrade",
            () -> new PowerUpgradeItem(new Item.Properties()));

    public static final DeferredHolder<Item, Item> PIPE_PLUG = ITEMS.register("pipe_plug",
            () -> new PipePlugItem(new Item.Properties()));

    public static final DeferredHolder<Item, Item> POWER_CONVERTER = ITEMS.register("power_converter",
            () -> new BlockItem(ModBlocks.POWER_CONVERTER.get(), new Item.Properties()));

    public static final DeferredHolder<Item, Item> POWER_CONTROLLER = ITEMS.register("power_controller",
            () -> new BlockItem(ModBlocks.POWER_CONTROLLER.get(), new Item.Properties()));

    public static final DeferredHolder<Item, Item> IMPROVED_CRAFTING_GRID = ITEMS.register("improved_crafting_grid",
            () -> new BlockItem(ModBlocks.IMPROVED_CRAFTING_GRID.get(), new Item.Properties()));

    public static final DeferredHolder<Item, Item> PIPE_FABRICATOR = ITEMS.register("pipe_fabricator",
            () -> new BlockItem(ModBlocks.PIPE_FABRICATOR.get(), new Item.Properties()));

    public static final DeferredHolder<Item, Item> MODULE_FABRICATOR = ITEMS.register("module_fabricator",
            () -> new BlockItem(ModBlocks.MODULE_FABRICATOR.get(), new Item.Properties()));

    public static final DeferredHolder<Item, Item> AUTOCRAFTER = ITEMS.register("autocrafter",
            () -> new BlockItem(ModBlocks.AUTOCRAFTER.get(), new Item.Properties()));

    public static final DeferredHolder<Item, Item> DEBUG_GOGGLES = ITEMS.register("debug_goggles",
            () -> new DebugGogglesItem(new Item.Properties().durability(200)));

    private static Map<ExtractorTier, DeferredHolder<Item, Item>> registerExtractorPipes() {
        Map<ExtractorTier, DeferredHolder<Item, Item>> map = new EnumMap<>(ExtractorTier.class);
        for (ExtractorTier tier : ExtractorTier.values()) {
            map.put(tier, ITEMS.register(tier.id() + "_extractor_pipe",
                    () -> new ExtractorPipeItem(ModBlocks.EXTRACTOR_PIPES.get(tier).get(), new Item.Properties(), tier)));
        }
        return map;
    }

    private static Map<ExtractorTier, DeferredHolder<Item, Item>> registerExtractorModules() {
        Map<ExtractorTier, DeferredHolder<Item, Item>> map = new EnumMap<>(ExtractorTier.class);
        for (ExtractorTier tier : ExtractorTier.values()) {
            map.put(tier, ITEMS.register(tier.id() + "_extractor_module",
                    () -> new PipeModuleItem(new Item.Properties(), tier)));
        }
        return map;
    }

    private ModItems() {
    }
}
