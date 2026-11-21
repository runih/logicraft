package net.okkara.logiflow.registry;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import java.util.EnumMap;
import java.util.Map;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.minecraft.core.registries.BuiltInRegistries;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.okkara.logiflow.LogiFlowMod;
import net.okkara.logiflow.block.controller.PowerControllerBlock;
import net.okkara.logiflow.block.converter.PowerConverterBlock;
import net.okkara.logiflow.block.crafting.AutocrafterBlock;
import net.okkara.logiflow.block.crafting.ImprovedCraftingGridBlock;
import net.okkara.logiflow.block.fabricator.ModuleFabricatorBlock;
import net.okkara.logiflow.block.fabricator.PipeFabricatorBlock;
import net.okkara.logiflow.block.pipe.ConnectionPipeBlock;
import net.okkara.logiflow.block.pipe.CraftingPipeBlock;
import net.okkara.logiflow.block.pipe.BasicPipeBlock;
import net.okkara.logiflow.block.pipe.ExtractorPipeBlock;
import net.okkara.logiflow.block.pipe.ExtractorTier;
import net.okkara.logiflow.block.pipe.ModularPipeBlock;
import net.okkara.logiflow.block.pipe.PipeBlock;
import net.okkara.logiflow.block.pipe.RequestPipeBlock;
import net.okkara.logiflow.block.pipe.RoutingPipeBlock;
import net.okkara.logiflow.block.pipe.SupplyPipeBlock;
import net.okkara.logiflow.block.pipe.WithdrawPipeBlock;

public final class ModBlocks {

    public static final DeferredRegister<Block> BLOCKS =
            DeferredRegister.create(BuiltInRegistries.BLOCK, LogiFlowMod.MODID);

    public static final DeferredHolder<Block, Block> CONNECTION_PIPE = BLOCKS.register("connection_pipe",
            () -> new ConnectionPipeBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL)
                    .strength(1.5f)
                    .sound(SoundType.METAL)
                    .noOcclusion()
                    .lightLevel(state -> state.getValue(ConnectionPipeBlock.CONNECTED) ? 4 : 0)));

    public static final DeferredHolder<Block, Block> ROUTING_PIPE = BLOCKS.register("routing_pipe",
            () -> new RoutingPipeBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL)
                    .strength(1.5f)
                    .sound(SoundType.METAL)
                    .noOcclusion()
                    .lightLevel(state -> state.getValue(RoutingPipeBlock.POWERED) ? 4 : 0)));

    public static final DeferredHolder<Block, Block> REQUEST_PIPE = BLOCKS.register("request_pipe",
            () -> new RequestPipeBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL)
                    .strength(1.5f)
                    .sound(SoundType.METAL)
                    .noOcclusion()
                    .lightLevel(state -> state.getValue(PipeBlock.CONNECTION_STATUS) == 2 ? 4 : 0)));

    public static final DeferredHolder<Block, Block> SUPPLY_PIPE = BLOCKS.register("supply_pipe",
            () -> new SupplyPipeBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL)
                    .strength(1.5f)
                    .sound(SoundType.METAL)
                    .noOcclusion()
                    .lightLevel(state -> state.getValue(PipeBlock.CONNECTION_STATUS) == 2 ? 4 : 0)));

    public static final DeferredHolder<Block, Block> WITHDRAW_PIPE = BLOCKS.register("withdraw_pipe",
            () -> new WithdrawPipeBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL)
                    .strength(1.5f)
                    .sound(SoundType.METAL)
                    .noOcclusion()
                    .lightLevel(state -> state.getValue(WithdrawPipeBlock.POWERED) ? 4 : 0)));

    public static final Map<ExtractorTier, DeferredHolder<Block, Block>> EXTRACTOR_PIPES = registerExtractorPipes();

    private static Map<ExtractorTier, DeferredHolder<Block, Block>> registerExtractorPipes() {
        Map<ExtractorTier, DeferredHolder<Block, Block>> map = new EnumMap<>(ExtractorTier.class);
        for (ExtractorTier tier : ExtractorTier.values()) {
            map.put(tier, BLOCKS.register(tier.id() + "_extractor_pipe",
                    () -> new ExtractorPipeBlock(BlockBehaviour.Properties.of()
                            .mapColor(MapColor.METAL)
                            .strength(1.5f)
                            .sound(SoundType.METAL)
                            .noOcclusion()
                            .lightLevel(state -> state.getValue(PipeBlock.CONNECTION_STATUS) == 2 ? 4 : 0), tier)));
        }
        return map;
    }

    public static final DeferredHolder<Block, Block> BASIC_PIPE = BLOCKS.register("basic_pipe",
            () -> new BasicPipeBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL)
                    .strength(1.5f)
                    .sound(SoundType.METAL)
                    .noOcclusion()
                    .lightLevel(state -> state.getValue(PipeBlock.CONNECTION_STATUS) == 2 ? 4 : 0)));

    public static final DeferredHolder<Block, Block> CRAFTING_PIPE = BLOCKS.register("crafting_pipe",
            () -> new CraftingPipeBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL)
                    .strength(1.5f)
                    .sound(SoundType.METAL)
                    .noOcclusion()
                    .lightLevel(state -> state.getValue(PipeBlock.CONNECTION_STATUS) == 2 ? 4 : 0)));

    public static final DeferredHolder<Block, Block> MODULAR_PIPE_MK1 = BLOCKS.register("modular_pipe_mk1",
            () -> new ModularPipeBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL)
                    .strength(1.5f)
                    .sound(SoundType.METAL)
                    .noOcclusion()
                    .lightLevel(state -> state.getValue(PipeBlock.CONNECTION_STATUS) == 2 ? 4 : 0), 2));

    public static final DeferredHolder<Block, Block> MODULAR_PIPE_MK2 = BLOCKS.register("modular_pipe_mk2",
            () -> new ModularPipeBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL)
                    .strength(1.5f)
                    .sound(SoundType.METAL)
                    .noOcclusion()
                    .lightLevel(state -> state.getValue(PipeBlock.CONNECTION_STATUS) == 2 ? 4 : 0), 3));

    public static final DeferredHolder<Block, Block> MODULAR_PIPE_MK3 = BLOCKS.register("modular_pipe_mk3",
            () -> new ModularPipeBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL)
                    .strength(1.5f)
                    .sound(SoundType.METAL)
                    .noOcclusion()
                    .lightLevel(state -> state.getValue(PipeBlock.CONNECTION_STATUS) == 2 ? 4 : 0), 4));

    public static final DeferredHolder<Block, Block> MODULAR_PIPE_MK4 = BLOCKS.register("modular_pipe_mk4",
            () -> new ModularPipeBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL)
                    .strength(1.5f)
                    .sound(SoundType.METAL)
                    .noOcclusion()
                    .lightLevel(state -> state.getValue(PipeBlock.CONNECTION_STATUS) == 2 ? 4 : 0), 5));

    public static final DeferredHolder<Block, Block> POWER_CONTROLLER = BLOCKS.register("power_controller",
            () -> new PowerControllerBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL)
                    .strength(3.0f, 5.0f)
                    .sound(SoundType.METAL)
                    .lightLevel(state -> state.getValue(PowerControllerBlock.CHARGE) / 2)));

    public static final DeferredHolder<Block, Block> POWER_CONVERTER = BLOCKS.register("power_converter",
            () -> new PowerConverterBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL)
                    .strength(3.0f, 5.0f)
                    .sound(SoundType.METAL)
                    .noOcclusion()
                    .lightLevel(state -> state.getValue(PowerConverterBlock.ACTIVE) ? 8 : 0)));

    public static final DeferredHolder<Block, Block> IMPROVED_CRAFTING_GRID = BLOCKS.register("improved_crafting_grid",
            () -> new ImprovedCraftingGridBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.WOOD)
                    .strength(2.5f)
                    .sound(SoundType.WOOD)));

    public static final DeferredHolder<Block, Block> PIPE_FABRICATOR = BLOCKS.register("pipe_fabricator",
            () -> new PipeFabricatorBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL)
                    .strength(3.0f)
                    .sound(SoundType.METAL)));

    public static final DeferredHolder<Block, Block> MODULE_FABRICATOR = BLOCKS.register("module_fabricator",
            () -> new ModuleFabricatorBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL)
                    .strength(3.0f)
                    .sound(SoundType.METAL)));

    public static final DeferredHolder<Block, Block> AUTOCRAFTER = BLOCKS.register("autocrafter",
            () -> new AutocrafterBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL)
                    .strength(3.0f)
                    .sound(SoundType.METAL)
                    .noOcclusion()));

    private ModBlocks() {
    }
}
