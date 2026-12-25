package net.okkara.logicraft.registry;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.minecraft.core.registries.BuiltInRegistries;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.okkara.logicraft.LogiCraftMod;
import net.okkara.logicraft.blockentity.ChunkRodBlockEntity;
import net.okkara.logicraft.blockentity.controller.PowerControllerBlockEntity;
import net.okkara.logicraft.blockentity.converter.PowerConverterBlockEntity;
import net.okkara.logicraft.blockentity.redstone.RedstoneLinkBlockEntity;
import net.okkara.logicraft.blockentity.crafting.AutocrafterBlockEntity;
import net.okkara.logicraft.blockentity.crafting.ImprovedCraftingGridBlockEntity;
import net.okkara.logicraft.blockentity.fabricator.FacadeFabricatorBlockEntity;
import net.okkara.logicraft.blockentity.fabricator.ModuleFabricatorBlockEntity;
import net.okkara.logicraft.blockentity.fabricator.PipeFabricatorBlockEntity;
import net.okkara.logicraft.blockentity.pipe.ConnectionPipeBlockEntity;
import net.okkara.logicraft.blockentity.pipe.CraftingPipeBlockEntity;
import net.okkara.logicraft.blockentity.pipe.BasicPipeBlockEntity;
import net.okkara.logicraft.blockentity.pipe.ExtractorPipeBlockEntity;
import net.okkara.logicraft.blockentity.pipe.ModularPipeBlockEntity;
import net.okkara.logicraft.blockentity.pipe.SupplyPipeBlockEntity;
import net.okkara.logicraft.blockentity.pipe.RoutingPipeBlockEntity;
import net.okkara.logicraft.blockentity.pipe.ProviderPipeBlockEntity;
import net.okkara.logicraft.blockentity.pipe.RedstonePipeBlockEntity;
import net.okkara.logicraft.blockentity.pipe.FluidPipeBlockEntity;
import net.okkara.logicraft.blockentity.pipe.TerminusPipeBlockEntity;
import net.okkara.logicraft.blockentity.pipe.RequestPipeBlockEntity;
import net.okkara.logicraft.blockentity.storage.RemoteVaultBlockEntity;
import net.okkara.logicraft.blockentity.storage.StorageVaultBlockEntity;

/**
 * Registers the block entity types. A block entity is the object that holds a placed block's
 * data and ticks every game tick (a pipe's filters, a vault's items and so on). Each type
 * lists which blocks from {@link ModBlocks} it may be attached to.
 */
public final class ModBlockEntities {

    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITY_TYPES =
            DeferredRegister.create(BuiltInRegistries.BLOCK_ENTITY_TYPE, LogiCraftMod.MODID);

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ConnectionPipeBlockEntity>> CONNECTION_PIPE =
            BLOCK_ENTITY_TYPES.register("connection_pipe",
                    () -> BlockEntityType.Builder.of(ConnectionPipeBlockEntity::new, ModBlocks.CONNECTION_PIPE.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<SupplyPipeBlockEntity>> SUPPLY_PIPE =
            BLOCK_ENTITY_TYPES.register("supply_pipe",
                    () -> BlockEntityType.Builder.of(SupplyPipeBlockEntity::new,
                            ModBlocks.SUPPLY_PIPES.values().stream().map(h -> h.get()).toArray(Block[]::new)).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ProviderPipeBlockEntity>> PROVIDER_PIPE =
            BLOCK_ENTITY_TYPES.register("provider_pipe",
                    () -> BlockEntityType.Builder.of(ProviderPipeBlockEntity::new,
                            ModBlocks.PROVIDER_PIPES.values().stream().map(h -> h.get()).toArray(Block[]::new)).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<PowerControllerBlockEntity>> POWER_CONTROLLER =
            BLOCK_ENTITY_TYPES.register("power_controller",
                    () -> BlockEntityType.Builder.of(PowerControllerBlockEntity::new, ModBlocks.POWER_CONTROLLER.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<StorageVaultBlockEntity>> STORAGE_VAULT =
            BLOCK_ENTITY_TYPES.register("storage_vault",
                    () -> BlockEntityType.Builder.of(StorageVaultBlockEntity::new, ModBlocks.STORAGE_VAULT.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<RemoteVaultBlockEntity>> REMOTE_VAULT =
            BLOCK_ENTITY_TYPES.register("remote_vault",
                    () -> BlockEntityType.Builder.of(RemoteVaultBlockEntity::new, ModBlocks.REMOTE_VAULT.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ChunkRodBlockEntity>> CHUNK_ROD =
            BLOCK_ENTITY_TYPES.register("chunk_rod",
                    () -> BlockEntityType.Builder.of(ChunkRodBlockEntity::new, ModBlocks.CHUNK_ROD.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<PowerConverterBlockEntity>> POWER_CONVERTER =
            BLOCK_ENTITY_TYPES.register("power_converter",
                    () -> BlockEntityType.Builder.of(PowerConverterBlockEntity::new, ModBlocks.POWER_CONVERTER.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<RedstoneLinkBlockEntity>> REDSTONE_LINK =
            BLOCK_ENTITY_TYPES.register("redstone_link",
                    () -> BlockEntityType.Builder.of(RedstoneLinkBlockEntity::new, ModBlocks.REDSTONE_LINK.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<RequestPipeBlockEntity>> REQUEST_PIPE =
            BLOCK_ENTITY_TYPES.register("request_pipe",
                    () -> BlockEntityType.Builder.of(RequestPipeBlockEntity::new,
                            ModBlocks.REQUEST_PIPES.values().stream().map(h -> h.get()).toArray(Block[]::new)).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ImprovedCraftingGridBlockEntity>> IMPROVED_CRAFTING_GRID =
            BLOCK_ENTITY_TYPES.register("improved_crafting_grid",
                    () -> BlockEntityType.Builder.of(ImprovedCraftingGridBlockEntity::new, ModBlocks.IMPROVED_CRAFTING_GRID.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ExtractorPipeBlockEntity>> EXTRACTOR_PIPE =
            BLOCK_ENTITY_TYPES.register("extractor_pipe",
                    () -> BlockEntityType.Builder.of(ExtractorPipeBlockEntity::new,
                            ModBlocks.EXTRACTOR_PIPES.values().stream().map(h -> h.get()).toArray(Block[]::new)).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<BasicPipeBlockEntity>> BASIC_PIPE =
            BLOCK_ENTITY_TYPES.register("basic_pipe",
                    () -> BlockEntityType.Builder.of(BasicPipeBlockEntity::new, ModBlocks.BASIC_PIPE.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<RedstonePipeBlockEntity>> REDSTONE_PIPE =
            BLOCK_ENTITY_TYPES.register("redstone_pipe",
                    () -> BlockEntityType.Builder.of(RedstonePipeBlockEntity::new, ModBlocks.REDSTONE_PIPE.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<TerminusPipeBlockEntity>> TERMINUS_PIPE =
            BLOCK_ENTITY_TYPES.register("terminus_pipe",
                    () -> BlockEntityType.Builder.of(TerminusPipeBlockEntity::new, ModBlocks.TERMINUS_PIPE.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<FluidPipeBlockEntity>> FLUID_PIPE =
            BLOCK_ENTITY_TYPES.register("fluid_pipe",
                    () -> BlockEntityType.Builder.of(FluidPipeBlockEntity::new,
                            ModBlocks.FLUID_EXTRACTOR_PIPE.get(), ModBlocks.FLUID_OUTLET_PIPE.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ModularPipeBlockEntity>> MODULAR_PIPE =
            BLOCK_ENTITY_TYPES.register("modular_pipe",
                    () -> BlockEntityType.Builder.of(ModularPipeBlockEntity::new,
                            ModBlocks.MODULAR_PIPE_MK1.get(), ModBlocks.MODULAR_PIPE_MK2.get(),
                            ModBlocks.MODULAR_PIPE_MK3.get(), ModBlocks.MODULAR_PIPE_MK4.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<RoutingPipeBlockEntity>> ROUTING_PIPE =
            BLOCK_ENTITY_TYPES.register("routing_pipe",
                    () -> BlockEntityType.Builder.of(RoutingPipeBlockEntity::new, ModBlocks.ROUTING_PIPE.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<CraftingPipeBlockEntity>> CRAFTING_PIPE =
            BLOCK_ENTITY_TYPES.register("crafting_pipe",
                    () -> BlockEntityType.Builder.of(CraftingPipeBlockEntity::new,
                            ModBlocks.CRAFTING_PIPES.values().stream().map(h -> h.get()).toArray(Block[]::new)).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<PipeFabricatorBlockEntity>> PIPE_FABRICATOR =
            BLOCK_ENTITY_TYPES.register("pipe_fabricator",
                    () -> BlockEntityType.Builder.of(PipeFabricatorBlockEntity::new, ModBlocks.PIPE_FABRICATOR.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ModuleFabricatorBlockEntity>> MODULE_FABRICATOR =
            BLOCK_ENTITY_TYPES.register("module_fabricator",
                    () -> BlockEntityType.Builder.of(ModuleFabricatorBlockEntity::new, ModBlocks.MODULE_FABRICATOR.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<FacadeFabricatorBlockEntity>> FACADE_FABRICATOR =
            BLOCK_ENTITY_TYPES.register("facade_fabricator",
                    () -> BlockEntityType.Builder.of(FacadeFabricatorBlockEntity::new, ModBlocks.FACADE_FABRICATOR.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<AutocrafterBlockEntity>> AUTOCRAFTER =
            BLOCK_ENTITY_TYPES.register("autocrafter",
                    () -> BlockEntityType.Builder.of(AutocrafterBlockEntity::new, ModBlocks.AUTOCRAFTER.get()).build(null));

    private ModBlockEntities() {
    }
}
