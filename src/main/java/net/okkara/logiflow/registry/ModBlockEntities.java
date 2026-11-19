package net.okkara.logiflow.registry;

import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;
import net.okkara.logiflow.LogiFlowMod;
import net.okkara.logiflow.blockentity.controller.PowerControllerBlockEntity;
import net.okkara.logiflow.blockentity.crafting.ImprovedCraftingGridBlockEntity;
import net.okkara.logiflow.blockentity.pipe.ConnectionPipeBlockEntity;
import net.okkara.logiflow.blockentity.pipe.DefaultPipeBlockEntity;
import net.okkara.logiflow.blockentity.pipe.ExtractorPipeBlockEntity;
import net.okkara.logiflow.blockentity.pipe.ModularPipeBlockEntity;
import net.okkara.logiflow.blockentity.pipe.RequestPipeBlockEntity;
import net.okkara.logiflow.blockentity.pipe.RoutingPipeBlockEntity;
import net.okkara.logiflow.blockentity.pipe.SupplyPipeBlockEntity;
import net.okkara.logiflow.blockentity.pipe.WithdrawPipeBlockEntity;

public final class ModBlockEntities {

    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITY_TYPES =
            DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES, LogiFlowMod.MODID);

    public static final RegistryObject<BlockEntityType<ConnectionPipeBlockEntity>> CONNECTION_PIPE =
            BLOCK_ENTITY_TYPES.register("connection_pipe",
                    () -> BlockEntityType.Builder.of(ConnectionPipeBlockEntity::new, ModBlocks.CONNECTION_PIPE.get()).build(null));

    public static final RegistryObject<BlockEntityType<RequestPipeBlockEntity>> REQUEST_PIPE =
            BLOCK_ENTITY_TYPES.register("request_pipe",
                    () -> BlockEntityType.Builder.of(RequestPipeBlockEntity::new, ModBlocks.REQUEST_PIPE.get()).build(null));

    public static final RegistryObject<BlockEntityType<SupplyPipeBlockEntity>> SUPPLY_PIPE =
            BLOCK_ENTITY_TYPES.register("supply_pipe",
                    () -> BlockEntityType.Builder.of(SupplyPipeBlockEntity::new, ModBlocks.SUPPLY_PIPE.get()).build(null));

    public static final RegistryObject<BlockEntityType<PowerControllerBlockEntity>> POWER_CONTROLLER =
            BLOCK_ENTITY_TYPES.register("power_controller",
                    () -> BlockEntityType.Builder.of(PowerControllerBlockEntity::new, ModBlocks.POWER_CONTROLLER.get()).build(null));

    public static final RegistryObject<BlockEntityType<WithdrawPipeBlockEntity>> WITHDRAW_PIPE =
            BLOCK_ENTITY_TYPES.register("withdraw_pipe",
                    () -> BlockEntityType.Builder.of(WithdrawPipeBlockEntity::new, ModBlocks.WITHDRAW_PIPE.get()).build(null));

    public static final RegistryObject<BlockEntityType<ImprovedCraftingGridBlockEntity>> IMPROVED_CRAFTING_GRID =
            BLOCK_ENTITY_TYPES.register("improved_crafting_grid",
                    () -> BlockEntityType.Builder.of(ImprovedCraftingGridBlockEntity::new, ModBlocks.IMPROVED_CRAFTING_GRID.get()).build(null));

    public static final RegistryObject<BlockEntityType<ExtractorPipeBlockEntity>> EXTRACTOR_PIPE =
            BLOCK_ENTITY_TYPES.register("extractor_pipe",
                    () -> BlockEntityType.Builder.of(ExtractorPipeBlockEntity::new, ModBlocks.EXTRACTOR_PIPE.get()).build(null));

    public static final RegistryObject<BlockEntityType<DefaultPipeBlockEntity>> DEFAULT_PIPE =
            BLOCK_ENTITY_TYPES.register("default_pipe",
                    () -> BlockEntityType.Builder.of(DefaultPipeBlockEntity::new, ModBlocks.DEFAULT_PIPE.get()).build(null));

    public static final RegistryObject<BlockEntityType<ModularPipeBlockEntity>> MODULAR_PIPE =
            BLOCK_ENTITY_TYPES.register("modular_pipe",
                    () -> BlockEntityType.Builder.of(ModularPipeBlockEntity::new,
                            ModBlocks.MODULAR_PIPE_MK1.get(), ModBlocks.MODULAR_PIPE_MK2.get(),
                            ModBlocks.MODULAR_PIPE_MK3.get(), ModBlocks.MODULAR_PIPE_MK4.get()).build(null));

    public static final RegistryObject<BlockEntityType<RoutingPipeBlockEntity>> ROUTING_PIPE =
            BLOCK_ENTITY_TYPES.register("routing_pipe",
                    () -> BlockEntityType.Builder.of(RoutingPipeBlockEntity::new, ModBlocks.ROUTING_PIPE.get()).build(null));

    private ModBlockEntities() {
    }
}
