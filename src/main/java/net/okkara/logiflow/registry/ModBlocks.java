package net.okkara.logiflow.registry;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;
import net.okkara.logiflow.LogiFlowMod;

public final class ModBlocks {

    public static final DeferredRegister<Block> BLOCKS =
            DeferredRegister.create(ForgeRegistries.BLOCKS, LogiFlowMod.MODID);

    // Phase 0 placeholder, standing in for the tier-1 pipe until Phase 1.
    public static final RegistryObject<Block> BASIC_PIPE_PLACEHOLDER = BLOCKS.register("basic_pipe_placeholder",
            () -> new Block(BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(2.0f)));

    private ModBlocks() {
    }
}
