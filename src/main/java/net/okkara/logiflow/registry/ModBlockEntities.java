package net.okkara.logiflow.registry;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.minecraft.core.registries.BuiltInRegistries;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.okkara.logiflow.LogiFlowMod;
import net.okkara.logiflow.blockentity.controller.PowerControllerBlockEntity;
import net.okkara.logiflow.blockentity.converter.PowerConverterBlockEntity;
import net.okkara.logiflow.blockentity.crafting.AutocrafterBlockEntity;
import net.okkara.logiflow.blockentity.crafting.ImprovedCraftingGridBlockEntity;
import net.okkara.logiflow.blockentity.fabricator.ModuleFabricatorBlockEntity;
import net.okkara.logiflow.blockentity.fabricator.PipeFabricatorBlockEntity;
import net.okkara.logiflow.blockentity.pipe.ConnectionPipeBlockEntity;
import net.okkara.logiflow.blockentity.pipe.CraftingPipeBlockEntity;
import net.okkara.logiflow.blockentity.pipe.BasicPipeBlockEntity;
import net.okkara.logiflow.blockentity.pipe.ExtractorPipeBlockEntity;
import net.okkara.logiflow.blockentity.pipe.ModularPipeBlockEntity;
import net.okkara.logiflow.blockentity.pipe.RequestPipeBlockEntity;
import net.okkara.logiflow.blockentity.pipe.RoutingPipeBlockEntity;
import net.okkara.logiflow.blockentity.pipe.SupplyPipeBlockEntity;
import net.okkara.logiflow.blockentity.pipe.WithdrawPipeBlockEntity;
import net.okkara.logiflow.blockentity.storage.StorageVaultBlockEntity;

public final class ModBlockEntities {

    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITY_TYPES =
            DeferredRegister.create(BuiltInRegistries.BLOCK_ENTITY_TYPE, LogiFlowMod.MODID);

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ConnectionPipeBlockEntity>> CONNECTION_PIPE =
            BLOCK_ENTITY_TYPES.register("connection_pipe",
                    () -> BlockEntityType.Builder.of(ConnectionPipeBlockEntity::new, ModBlocks.CONNECTION_PIPE.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<RequestPipeBlockEntity>> REQUEST_PIPE =
            BLOCK_ENTITY_TYPES.register("request_pipe",
                    () -> BlockEntityType.Builder.of(RequestPipeBlockEntity::new,
                            ModBlocks.REQUEST_PIPES.values().stream().map(h -> h.get()).toArray(Block[]::new)).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<SupplyPipeBlockEntity>> SUPPLY_PIPE =
            BLOCK_ENTITY_TYPES.register("supply_pipe",
                    () -> BlockEntityType.Builder.of(SupplyPipeBlockEntity::new,
                            ModBlocks.SUPPLY_PIPES.values().stream().map(h -> h.get()).toArray(Block[]::new)).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<PowerControllerBlockEntity>> POWER_CONTROLLER =
            BLOCK_ENTITY_TYPES.register("power_controller",
                    () -> BlockEntityType.Builder.of(PowerControllerBlockEntity::new, ModBlocks.POWER_CONTROLLER.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<StorageVaultBlockEntity>> STORAGE_VAULT =
            BLOCK_ENTITY_TYPES.register("storage_vault",
                    () -> BlockEntityType.Builder.of(StorageVaultBlockEntity::new, ModBlocks.STORAGE_VAULT.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<PowerConverterBlockEntity>> POWER_CONVERTER =
            BLOCK_ENTITY_TYPES.register("power_converter",
                    () -> BlockEntityType.Builder.of(PowerConverterBlockEntity::new, ModBlocks.POWER_CONVERTER.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<WithdrawPipeBlockEntity>> WITHDRAW_PIPE =
            BLOCK_ENTITY_TYPES.register("withdraw_pipe",
                    () -> BlockEntityType.Builder.of(WithdrawPipeBlockEntity::new,
                            ModBlocks.WITHDRAW_PIPES.values().stream().map(h -> h.get()).toArray(Block[]::new)).build(null));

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

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<AutocrafterBlockEntity>> AUTOCRAFTER =
            BLOCK_ENTITY_TYPES.register("autocrafter",
                    () -> BlockEntityType.Builder.of(AutocrafterBlockEntity::new, ModBlocks.AUTOCRAFTER.get()).build(null));

    private ModBlockEntities() {
    }
}
