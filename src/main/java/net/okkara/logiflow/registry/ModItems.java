package net.okkara.logiflow.registry;

import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;
import net.okkara.logiflow.LogiFlowMod;
import net.okkara.logiflow.item.goggles.DebugGogglesItem;
import net.okkara.logiflow.item.module.ModuleType;
import net.okkara.logiflow.item.module.PipeModuleItem;

public final class ModItems {

    public static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, LogiFlowMod.MODID);

    public static final RegistryObject<Item> CONNECTION_PIPE = ITEMS.register("connection_pipe",
            () -> new BlockItem(ModBlocks.CONNECTION_PIPE.get(), new Item.Properties()));

    public static final RegistryObject<Item> ROUTING_PIPE = ITEMS.register("routing_pipe",
            () -> new BlockItem(ModBlocks.ROUTING_PIPE.get(), new Item.Properties()));

    public static final RegistryObject<Item> REQUEST_PIPE = ITEMS.register("request_pipe",
            () -> new BlockItem(ModBlocks.REQUEST_PIPE.get(), new Item.Properties()));

    public static final RegistryObject<Item> SUPPLY_PIPE = ITEMS.register("supply_pipe",
            () -> new BlockItem(ModBlocks.SUPPLY_PIPE.get(), new Item.Properties()));

    public static final RegistryObject<Item> WITHDRAW_PIPE = ITEMS.register("withdraw_pipe",
            () -> new BlockItem(ModBlocks.WITHDRAW_PIPE.get(), new Item.Properties()));

    public static final RegistryObject<Item> EXTRACTOR_PIPE = ITEMS.register("extractor_pipe",
            () -> new BlockItem(ModBlocks.EXTRACTOR_PIPE.get(), new Item.Properties()));

    public static final RegistryObject<Item> DEFAULT_PIPE = ITEMS.register("default_pipe",
            () -> new BlockItem(ModBlocks.DEFAULT_PIPE.get(), new Item.Properties()));

    public static final RegistryObject<Item> MODULAR_PIPE_MK1 = ITEMS.register("modular_pipe_mk1",
            () -> new BlockItem(ModBlocks.MODULAR_PIPE_MK1.get(), new Item.Properties()));

    public static final RegistryObject<Item> MODULAR_PIPE_MK2 = ITEMS.register("modular_pipe_mk2",
            () -> new BlockItem(ModBlocks.MODULAR_PIPE_MK2.get(), new Item.Properties()));

    public static final RegistryObject<Item> MODULAR_PIPE_MK3 = ITEMS.register("modular_pipe_mk3",
            () -> new BlockItem(ModBlocks.MODULAR_PIPE_MK3.get(), new Item.Properties()));

    public static final RegistryObject<Item> MODULAR_PIPE_MK4 = ITEMS.register("modular_pipe_mk4",
            () -> new BlockItem(ModBlocks.MODULAR_PIPE_MK4.get(), new Item.Properties()));

    public static final RegistryObject<Item> REQUEST_MODULE = ITEMS.register("request_module",
            () -> new PipeModuleItem(new Item.Properties(), ModuleType.REQUEST));

    public static final RegistryObject<Item> SUPPLY_MODULE = ITEMS.register("supply_module",
            () -> new PipeModuleItem(new Item.Properties(), ModuleType.SUPPLY));

    public static final RegistryObject<Item> EXTRACTOR_MODULE = ITEMS.register("extractor_module",
            () -> new PipeModuleItem(new Item.Properties(), ModuleType.EXTRACTOR));

    public static final RegistryObject<Item> DEFAULT_MODULE = ITEMS.register("default_module",
            () -> new PipeModuleItem(new Item.Properties(), ModuleType.DEFAULT));

    public static final RegistryObject<Item> WITHDRAW_MODULE = ITEMS.register("withdraw_module",
            () -> new PipeModuleItem(new Item.Properties(), ModuleType.WITHDRAW));

    public static final RegistryObject<Item> POLYMORPH_MODULE = ITEMS.register("polymorph_module",
            () -> new PipeModuleItem(new Item.Properties(), ModuleType.POLYMORPH));

    public static final RegistryObject<Item> POWER_CONTROLLER = ITEMS.register("power_controller",
            () -> new BlockItem(ModBlocks.POWER_CONTROLLER.get(), new Item.Properties()));

    public static final RegistryObject<Item> IMPROVED_CRAFTING_GRID = ITEMS.register("improved_crafting_grid",
            () -> new BlockItem(ModBlocks.IMPROVED_CRAFTING_GRID.get(), new Item.Properties()));

    public static final RegistryObject<Item> DEBUG_GOGGLES = ITEMS.register("debug_goggles",
            () -> new DebugGogglesItem(new Item.Properties()));

    private ModItems() {
    }
}
