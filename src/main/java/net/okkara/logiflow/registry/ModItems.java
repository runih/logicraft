package net.okkara.logiflow.registry;

import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;
import net.okkara.logiflow.LogiFlowMod;
import net.okkara.logiflow.item.goggles.DebugGogglesItem;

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

    public static final RegistryObject<Item> POWER_CONTROLLER = ITEMS.register("power_controller",
            () -> new BlockItem(ModBlocks.POWER_CONTROLLER.get(), new Item.Properties()));

    public static final RegistryObject<Item> IMPROVED_CRAFTING_GRID = ITEMS.register("improved_crafting_grid",
            () -> new BlockItem(ModBlocks.IMPROVED_CRAFTING_GRID.get(), new Item.Properties()));

    public static final RegistryObject<Item> DEBUG_GOGGLES = ITEMS.register("debug_goggles",
            () -> new DebugGogglesItem(new Item.Properties()));

    private ModItems() {
    }
}
