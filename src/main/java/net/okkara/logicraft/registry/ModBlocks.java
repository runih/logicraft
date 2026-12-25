package net.okkara.logicraft.registry;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import java.util.EnumMap;
import java.util.Map;
import java.util.function.BiFunction;
import java.util.function.Supplier;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.minecraft.core.registries.BuiltInRegistries;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.okkara.logicraft.LogiCraftMod;
import net.okkara.logicraft.block.ChunkRodBlock;
import net.okkara.logicraft.block.controller.PowerControllerBlock;
import net.okkara.logicraft.block.converter.PowerConverterBlock;
import net.okkara.logicraft.block.redstone.RedstoneLinkBlock;
import net.okkara.logicraft.block.storage.RemoteVaultBlock;
import net.okkara.logicraft.block.storage.StorageVaultBlock;
import net.okkara.logicraft.block.crafting.AutocrafterBlock;
import net.okkara.logicraft.block.crafting.ImprovedCraftingGridBlock;
import net.okkara.logicraft.block.fabricator.FacadeFabricatorBlock;
import net.okkara.logicraft.block.fabricator.ModuleFabricatorBlock;
import net.okkara.logicraft.block.fabricator.PipeFabricatorBlock;
import net.okkara.logicraft.block.pipe.ConnectionPipeBlock;
import net.okkara.logicraft.block.pipe.CraftingPipeBlock;
import net.okkara.logicraft.block.pipe.BasicPipeBlock;
import net.okkara.logicraft.block.pipe.ExtractorPipeBlock;
import net.okkara.logicraft.block.pipe.PipeTier;
import net.okkara.logicraft.block.pipe.ModularPipeBlock;
import net.okkara.logicraft.block.pipe.PipeBlock;
import net.okkara.logicraft.block.pipe.SupplyPipeBlock;
import net.okkara.logicraft.block.pipe.RoutingPipeBlock;
import net.okkara.logicraft.block.pipe.RedstonePipeBlock;
import net.okkara.logicraft.block.pipe.FluidPipeBlock;
import net.okkara.logicraft.block.pipe.TerminusPipeBlock;
import net.okkara.logicraft.block.pipe.ProviderPipeBlock;
import net.okkara.logicraft.block.pipe.RequestPipeBlock;

/**
 * Registers every block in the mod. A {@link DeferredRegister} collects the blocks and NeoForge
 * creates them at the right moment during startup; each {@link DeferredHolder} is a handle you
 * call {@code .get()} on later. Every block here has a matching item in {@link ModItems} and,
 * when it stores data, a block entity type in {@link ModBlockEntities}.
 */
public final class ModBlocks {

    public static final DeferredRegister<Block> BLOCKS =
            DeferredRegister.create(BuiltInRegistries.BLOCK, LogiCraftMod.MODID);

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

    public static final Map<PipeTier, DeferredHolder<Block, Block>> SUPPLY_PIPES = registerTieredPipes("supply_pipe",
            () -> BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(1.5f).sound(SoundType.METAL).noOcclusion()
                    .lightLevel(state -> state.getValue(SupplyPipeBlock.POWERED) ? 4 : 0),
            SupplyPipeBlock::new);

    public static final Map<PipeTier, DeferredHolder<Block, Block>> PROVIDER_PIPES = registerTieredPipes("provider_pipe",
            () -> BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(1.5f).sound(SoundType.METAL).noOcclusion()
                    .lightLevel(state -> state.getValue(ProviderPipeBlock.POWERED) ? 4 : 0),
            ProviderPipeBlock::new);

    public static final Map<PipeTier, DeferredHolder<Block, Block>> REQUEST_PIPES = registerTieredPipes("request_pipe",
            () -> BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(1.5f).sound(SoundType.METAL).noOcclusion()
                    .lightLevel(state -> state.getValue(RequestPipeBlock.POWERED) ? 4 : 0),
            RequestPipeBlock::new);

    public static final Map<PipeTier, DeferredHolder<Block, Block>> EXTRACTOR_PIPES = registerTieredPipes("extractor_pipe",
            () -> BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(1.5f).sound(SoundType.METAL).noOcclusion()
                    .lightLevel(state -> state.getValue(ExtractorPipeBlock.POWERED) ? 4 : 0),
            ExtractorPipeBlock::new);

    /** One block per {@link PipeTier}, registered as {@code <tier>_<roleSuffix>} — the shape every tiered pipe role shares. */
    private static Map<PipeTier, DeferredHolder<Block, Block>> registerTieredPipes(
            String roleSuffix, Supplier<BlockBehaviour.Properties> propertiesFactory,
            BiFunction<BlockBehaviour.Properties, PipeTier, ? extends PipeBlock> factory) {
        Map<PipeTier, DeferredHolder<Block, Block>> map = new EnumMap<>(PipeTier.class);
        for (PipeTier tier : PipeTier.values()) {
            map.put(tier, BLOCKS.register(tier.id() + "_" + roleSuffix,
                    () -> factory.apply(propertiesFactory.get(), tier)));
        }
        return map;
    }

    public static final DeferredHolder<Block, Block> BASIC_PIPE = BLOCKS.register("basic_pipe",
            () -> new BasicPipeBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL)
                    .strength(1.5f)
                    .sound(SoundType.METAL)
                    .noOcclusion()
                    .lightLevel(state -> state.getValue(BasicPipeBlock.POWERED) ? 4 : 0)));

    public static final DeferredHolder<Block, Block> REDSTONE_PIPE = BLOCKS.register("redstone_pipe",
            () -> new RedstonePipeBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL)
                    .strength(1.5f)
                    .sound(SoundType.METAL)
                    .noOcclusion()
                    .lightLevel(state -> state.getValue(BasicPipeBlock.POWERED) ? 4 : 0)));

    public static final DeferredHolder<Block, Block> TERMINUS_PIPE = BLOCKS.register("terminus_pipe",
            () -> new TerminusPipeBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL)
                    .strength(1.5f)
                    .sound(SoundType.METAL)
                    .noOcclusion()
                    .lightLevel(state -> state.getValue(BasicPipeBlock.POWERED) ? 4 : 0)));

    public static final DeferredHolder<Block, Block> FLUID_EXTRACTOR_PIPE = BLOCKS.register("fluid_extractor_pipe",
            () -> new FluidPipeBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL)
                    .strength(1.5f)
                    .sound(SoundType.METAL)
                    .noOcclusion()
                    .lightLevel(state -> state.getValue(BasicPipeBlock.POWERED) ? 4 : 0), FluidPipeBlock.Role.EXTRACTOR));

    public static final DeferredHolder<Block, Block> FLUID_OUTLET_PIPE = BLOCKS.register("fluid_outlet_pipe",
            () -> new FluidPipeBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL)
                    .strength(1.5f)
                    .sound(SoundType.METAL)
                    .noOcclusion()
                    .lightLevel(state -> state.getValue(BasicPipeBlock.POWERED) ? 4 : 0), FluidPipeBlock.Role.OUTLET));

    public static final Map<PipeTier, DeferredHolder<Block, Block>> CRAFTING_PIPES = registerTieredPipes("crafting_pipe",
            () -> BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(1.5f).sound(SoundType.METAL).noOcclusion()
                    .lightLevel(state -> state.getValue(CraftingPipeBlock.POWERED) ? 4 : 0),
            CraftingPipeBlock::new);

    public static final DeferredHolder<Block, Block> MODULAR_PIPE_MK1 = BLOCKS.register("modular_pipe_mk1",
            () -> new ModularPipeBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL)
                    .strength(1.5f)
                    .sound(SoundType.METAL)
                    .noOcclusion()
                    .lightLevel(state -> state.getValue(ModularPipeBlock.POWERED) ? 4 : 0), 2, "modular_pipe_mk1"));

    public static final DeferredHolder<Block, Block> MODULAR_PIPE_MK2 = BLOCKS.register("modular_pipe_mk2",
            () -> new ModularPipeBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL)
                    .strength(1.5f)
                    .sound(SoundType.METAL)
                    .noOcclusion()
                    .lightLevel(state -> state.getValue(ModularPipeBlock.POWERED) ? 4 : 0), 3, "modular_pipe_mk2"));

    public static final DeferredHolder<Block, Block> MODULAR_PIPE_MK3 = BLOCKS.register("modular_pipe_mk3",
            () -> new ModularPipeBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL)
                    .strength(1.5f)
                    .sound(SoundType.METAL)
                    .noOcclusion()
                    .lightLevel(state -> state.getValue(ModularPipeBlock.POWERED) ? 4 : 0), 4, "modular_pipe_mk3"));

    public static final DeferredHolder<Block, Block> MODULAR_PIPE_MK4 = BLOCKS.register("modular_pipe_mk4",
            () -> new ModularPipeBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL)
                    .strength(1.5f)
                    .sound(SoundType.METAL)
                    .noOcclusion()
                    .lightLevel(state -> state.getValue(ModularPipeBlock.POWERED) ? 4 : 0), 5, "modular_pipe_mk4"));

    public static final DeferredHolder<Block, Block> STORAGE_VAULT = BLOCKS.register("storage_vault",
            () -> new StorageVaultBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL)
                    .strength(3.0f, 5.0f)
                    .sound(SoundType.METAL)
                    .noOcclusion()));

    public static final DeferredHolder<Block, Block> REMOTE_VAULT = BLOCKS.register("remote_vault",
            () -> new RemoteVaultBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL)
                    .strength(3.0f, 5.0f)
                    .sound(SoundType.METAL)
                    .noOcclusion()));

    public static final DeferredHolder<Block, Block> CHUNK_ROD = BLOCKS.register("chunk_rod",
            () -> new ChunkRodBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL)
                    .strength(1.5f, 3.0f)
                    .sound(SoundType.METAL)
                    .lightLevel(state -> 10)
                    .noOcclusion()));

    public static final DeferredHolder<Block, Block> POWER_CONTROLLER = BLOCKS.register("power_controller",
            () -> new PowerControllerBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL)
                    .strength(3.0f, 5.0f)
                    .sound(SoundType.METAL)
                    .noOcclusion()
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
                    .sound(SoundType.WOOD)
                    .noOcclusion()
                    .lightLevel(state -> state.getValue(ImprovedCraftingGridBlock.LINKED) ? 7 : 0)));

    public static final DeferredHolder<Block, Block> REDSTONE_LINK = BLOCKS.register("redstone_link",
            () -> new RedstoneLinkBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL)
                    .strength(3.0f)
                    .sound(SoundType.METAL)
                    .noOcclusion()
                    .lightLevel(state -> state.getValue(RedstoneLinkBlock.POWER) > 0 ? 6 : 0)));

    public static final DeferredHolder<Block, Block> PIPE_FABRICATOR = BLOCKS.register("pipe_fabricator",
            () -> new PipeFabricatorBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL)
                    .strength(3.0f)
                    .sound(SoundType.METAL)
                    .noOcclusion()));

    public static final DeferredHolder<Block, Block> MODULE_FABRICATOR = BLOCKS.register("module_fabricator",
            () -> new ModuleFabricatorBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL)
                    .strength(3.0f)
                    .sound(SoundType.METAL)
                    .noOcclusion()));

    public static final DeferredHolder<Block, Block> FACADE_FABRICATOR = BLOCKS.register("facade_fabricator",
            () -> new FacadeFabricatorBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL)
                    .strength(3.0f)
                    .sound(SoundType.METAL)
                    .noOcclusion()));

    public static final DeferredHolder<Block, Block> AUTOCRAFTER = BLOCKS.register("autocrafter",
            () -> new AutocrafterBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL)
                    .strength(3.0f)
                    .sound(SoundType.METAL)
                    .noOcclusion()));

    private ModBlocks() {
    }
}
