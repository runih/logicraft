package net.okkara.logicraft.integration.create;

import com.simibubi.create.api.stress.BlockStressValues;
import com.simibubi.create.content.kinetics.base.ShaftVisual;
import dev.engine_room.flywheel.api.visualization.VisualizerRegistry;
import dev.engine_room.flywheel.lib.visualization.SimpleBlockEntityVisualizer;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.okkara.logicraft.registry.ModBlockEntities;
import net.okkara.logicraft.registry.ModBlocks;
import net.okkara.logicraft.registry.ModItems;

import java.util.List;
import java.util.Optional;

/** Registry entries for the Create Dynamo. Only ever touched when {@link CreateIntegration#isCreateLoaded()}. */
final class CreateDynamoContent {

    // Flat stress cost so the dynamo behaves like a real load on the kinetic network, not free power.
    private static final double STRESS_IMPACT = 8.0;

    static final DeferredHolder<Block, Block> CREATE_DYNAMO = ModBlocks.BLOCKS.register("create_dynamo",
            () -> new CreateDynamoBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.GOLD)
                    .strength(3.5f, 6.0f)
                    .sound(SoundType.METAL)
                    .requiresCorrectToolForDrops()
                    .noOcclusion()
                    .lightLevel(state -> state.getValue(CreateDynamoBlock.LIT) ? 10 : 0)));

    static final DeferredHolder<Item, Item> CREATE_DYNAMO_ITEM = ModItems.ITEMS.register("create_dynamo",
            () -> new BlockItem(CREATE_DYNAMO.get(), new Item.Properties()));

    static final DeferredHolder<BlockEntityType<?>, BlockEntityType<CreateDynamoBlockEntity>> CREATE_DYNAMO_BLOCK_ENTITY =
            ModBlockEntities.BLOCK_ENTITY_TYPES.register("create_dynamo",
                    () -> BlockEntityType.Builder.of(CreateDynamoBlockEntity::new, CREATE_DYNAMO.get()).build(null));

    /**
     * No-op, but calling it forces this class to load and run its static initializers (the
     * {@code register(...)} calls above) right now. A bare method reference like
     * {@code CreateDynamoContent::commonSetup} does NOT do this — resolving a method handle
     * doesn't trigger class initialization, only actually invoking the method does, and
     * {@link FMLCommonSetupEvent} doesn't fire until after the registries have already been
     * frozen by {@code RegisterEvent}. This must be called during mod construction.
     */
    static void ensureRegistered() {
    }

    static void commonSetup(FMLCommonSetupEvent event) {
        event.enqueueWork(() -> BlockStressValues.IMPACTS.register(CREATE_DYNAMO.get(), () -> STRESS_IMPACT));
    }

    /**
     * Registered only when Create is loaded (see {@link CreateIntegration#init}) — unlike {@link
     * net.okkara.logicraft.registry.ModCapabilities}, which handles every capability this mod
     * exposes unconditionally.
     */
    static void registerCapabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, CREATE_DYNAMO_BLOCK_ENTITY.get(),
                (be, side) -> be.energyStorageForSide(side));
    }

    /**
     * Registered unconditionally from {@link CreateIntegration#init}, but the client-only types
     * referenced in this method body ({@link BlockEntityRenderers}, {@link CreateDynamoRenderer})
     * are only ever resolved if this method actually runs — and {@link FMLClientSetupEvent} is
     * never fired on a dedicated server, so this is safe there even with Create installed.
     *
     * <p>Two rendering paths are registered because Create's classic {@code BlockEntityRenderer}
     * path ({@link CreateDynamoRenderer}) deliberately no-ops whenever Flywheel visualization is
     * active on the level — it defers entirely to a registered Flywheel {@code Visual}
     * ({@link ShaftVisual}) in that case. Registering both covers Flywheel-on (the common case)
     * and Flywheel-off/unsupported (the fallback) with the same spinning-shaft look either way.
     */
    static void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> {
            BlockEntityRenderers.register(CREATE_DYNAMO_BLOCK_ENTITY.get(), CreateDynamoRenderer::new);
            VisualizerRegistry.setVisualizer(CREATE_DYNAMO_BLOCK_ENTITY.get(),
                    SimpleBlockEntityVisualizer.builder(CREATE_DYNAMO_BLOCK_ENTITY.get())
                            .factory(ShaftVisual::new)
                            .neverSkipVanillaRender()
                            .apply());
        });
    }

    static Optional<List<String>> describeForGoggles(BlockEntity blockEntity) {
        if (!(blockEntity instanceof CreateDynamoBlockEntity dynamo)) {
            return Optional.empty();
        }
        return Optional.of(List.of(
                "Create Dynamo",
                "Speed: " + Math.round(Math.abs(dynamo.getSpeed())) + " RPM",
                "Generating: " + dynamo.currentRfPerTick() + " RF/t",
                "RF buffered: " + dynamo.getEnergyStored() + " / " + dynamo.getCapacity()));
    }

    private CreateDynamoContent() {
    }
}
