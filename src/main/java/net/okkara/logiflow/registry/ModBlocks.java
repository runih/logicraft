package net.okkara.logiflow.registry;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;
import net.okkara.logiflow.LogiFlowMod;
import net.okkara.logiflow.block.controller.PowerControllerBlock;
import net.okkara.logiflow.block.crafting.ImprovedCraftingGridBlock;
import net.okkara.logiflow.block.pipe.ConnectionPipeBlock;
import net.okkara.logiflow.block.pipe.DefaultPipeBlock;
import net.okkara.logiflow.block.pipe.ExtractorPipeBlock;
import net.okkara.logiflow.block.pipe.ModularPipeBlock;
import net.okkara.logiflow.block.pipe.PipeBlock;
import net.okkara.logiflow.block.pipe.RequestPipeBlock;
import net.okkara.logiflow.block.pipe.RoutingPipeBlock;
import net.okkara.logiflow.block.pipe.SupplyPipeBlock;
import net.okkara.logiflow.block.pipe.WithdrawPipeBlock;

public final class ModBlocks {

    public static final DeferredRegister<Block> BLOCKS =
            DeferredRegister.create(ForgeRegistries.BLOCKS, LogiFlowMod.MODID);

    public static final RegistryObject<Block> CONNECTION_PIPE = BLOCKS.register("connection_pipe",
            () -> new ConnectionPipeBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL)
                    .strength(1.5f)
                    .sound(SoundType.METAL)
                    .noOcclusion()
                    .lightLevel(state -> state.getValue(ConnectionPipeBlock.CONNECTED) ? 4 : 0)));

    public static final RegistryObject<Block> ROUTING_PIPE = BLOCKS.register("routing_pipe",
            () -> new RoutingPipeBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL)
                    .strength(1.5f)
                    .sound(SoundType.METAL)
                    .noOcclusion()
                    .lightLevel(state -> state.getValue(RoutingPipeBlock.POWERED) ? 4 : 0)));

    public static final RegistryObject<Block> REQUEST_PIPE = BLOCKS.register("request_pipe",
            () -> new RequestPipeBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL)
                    .strength(1.5f)
                    .sound(SoundType.METAL)
                    .noOcclusion()
                    .lightLevel(state -> state.getValue(PipeBlock.CONNECTION_STATUS) == 2 ? 4 : 0)));

    public static final RegistryObject<Block> SUPPLY_PIPE = BLOCKS.register("supply_pipe",
            () -> new SupplyPipeBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL)
                    .strength(1.5f)
                    .sound(SoundType.METAL)
                    .noOcclusion()
                    .lightLevel(state -> state.getValue(PipeBlock.CONNECTION_STATUS) == 2 ? 4 : 0)));

    public static final RegistryObject<Block> WITHDRAW_PIPE = BLOCKS.register("withdraw_pipe",
            () -> new WithdrawPipeBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL)
                    .strength(1.5f)
                    .sound(SoundType.METAL)
                    .noOcclusion()
                    .lightLevel(state -> state.getValue(WithdrawPipeBlock.POWERED) ? 4 : 0)));

    public static final RegistryObject<Block> EXTRACTOR_PIPE = BLOCKS.register("extractor_pipe",
            () -> new ExtractorPipeBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL)
                    .strength(1.5f)
                    .sound(SoundType.METAL)
                    .noOcclusion()
                    .lightLevel(state -> state.getValue(PipeBlock.CONNECTION_STATUS) == 2 ? 4 : 0)));

    public static final RegistryObject<Block> DEFAULT_PIPE = BLOCKS.register("default_pipe",
            () -> new DefaultPipeBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL)
                    .strength(1.5f)
                    .sound(SoundType.METAL)
                    .noOcclusion()
                    .lightLevel(state -> state.getValue(PipeBlock.CONNECTION_STATUS) == 2 ? 4 : 0)));

    public static final RegistryObject<Block> MODULAR_PIPE_MK1 = BLOCKS.register("modular_pipe_mk1",
            () -> new ModularPipeBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL)
                    .strength(1.5f)
                    .sound(SoundType.METAL)
                    .noOcclusion()
                    .lightLevel(state -> state.getValue(PipeBlock.CONNECTION_STATUS) == 2 ? 4 : 0), 2));

    public static final RegistryObject<Block> MODULAR_PIPE_MK2 = BLOCKS.register("modular_pipe_mk2",
            () -> new ModularPipeBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL)
                    .strength(1.5f)
                    .sound(SoundType.METAL)
                    .noOcclusion()
                    .lightLevel(state -> state.getValue(PipeBlock.CONNECTION_STATUS) == 2 ? 4 : 0), 3));

    public static final RegistryObject<Block> MODULAR_PIPE_MK3 = BLOCKS.register("modular_pipe_mk3",
            () -> new ModularPipeBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL)
                    .strength(1.5f)
                    .sound(SoundType.METAL)
                    .noOcclusion()
                    .lightLevel(state -> state.getValue(PipeBlock.CONNECTION_STATUS) == 2 ? 4 : 0), 4));

    public static final RegistryObject<Block> MODULAR_PIPE_MK4 = BLOCKS.register("modular_pipe_mk4",
            () -> new ModularPipeBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL)
                    .strength(1.5f)
                    .sound(SoundType.METAL)
                    .noOcclusion()
                    .lightLevel(state -> state.getValue(PipeBlock.CONNECTION_STATUS) == 2 ? 4 : 0), 5));

    public static final RegistryObject<Block> POWER_CONTROLLER = BLOCKS.register("power_controller",
            () -> new PowerControllerBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL)
                    .strength(3.0f, 5.0f)
                    .sound(SoundType.METAL)
                    .lightLevel(state -> state.getValue(PowerControllerBlock.CHARGE) / 2)));

    public static final RegistryObject<Block> IMPROVED_CRAFTING_GRID = BLOCKS.register("improved_crafting_grid",
            () -> new ImprovedCraftingGridBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.WOOD)
                    .strength(2.5f)
                    .sound(SoundType.WOOD)));

    private ModBlocks() {
    }
}
