package net.okkara.logicraft.integration.create;

import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.okkara.logicraft.registry.ModCreativeTabs;

import java.util.List;
import java.util.Optional;

/**
 * Soft-dependency gate for Create integration. {@link #init} and {@link #describeForGoggles} are
 * the only places outside this package that may reference {@link CreateDynamoContent} /
 * {@link CreateDynamoBlock} / {@link CreateDynamoBlockEntity} — and both only do so once Create is
 * confirmed loaded, so the JVM never attempts to link against Create's classes when Create isn't
 * installed. The parameter/return types here are deliberately plain vanilla types, not Create
 * types, so callers never need a compile-time dependency on Create either.
 */
public final class CreateIntegration {

    private static final String CREATE_MODID = "create";

    public static boolean isCreateLoaded() {
        return ModList.get().isLoaded(CREATE_MODID);
    }

    /** Goggles overlay text for a block entity, if it's a Create Dynamo and Create is loaded. */
    public static Optional<List<String>> describeForGoggles(BlockEntity blockEntity) {
        if (!isCreateLoaded()) {
            return Optional.empty();
        }
        return CreateDynamoContent.describeForGoggles(blockEntity);
    }

    public static void init(IEventBus modEventBus) {
        if (!isCreateLoaded()) {
            return;
        }
        CreateDynamoContent.ensureRegistered();
        modEventBus.addListener(CreateDynamoContent::commonSetup);
        modEventBus.addListener(CreateDynamoContent::onClientSetup);
        modEventBus.addListener(CreateDynamoContent::registerCapabilities);
        modEventBus.addListener(CreateIntegration::addToCreativeTab);
    }

    private static void addToCreativeTab(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == ModCreativeTabs.LOGICRAFT_TAB.getKey()) {
            event.accept(CreateDynamoContent.CREATE_DYNAMO_ITEM.get());
        }
    }

    private CreateIntegration() {
    }
}
