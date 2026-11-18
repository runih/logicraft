package net.okkara.logiflow.registry;

import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;
import net.okkara.logiflow.LogiFlowMod;

public final class ModItems {

    public static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, LogiFlowMod.MODID);

    public static final RegistryObject<Item> BASIC_PIPE_PLACEHOLDER = ITEMS.register("basic_pipe_placeholder",
            () -> new BlockItem(ModBlocks.BASIC_PIPE_PLACEHOLDER.get(), new Item.Properties()));

    private ModItems() {
    }
}
