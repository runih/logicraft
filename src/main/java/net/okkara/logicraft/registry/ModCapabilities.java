package net.okkara.logicraft.registry;

import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.okkara.logicraft.LogiCraftMod;
import net.okkara.logicraft.item.TabletPower;

/**
 * Registers every capability provider this mod exposes on its own block entities. NeoForge's
 * capability system is event-registration-based rather than the old per-block-entity {@code
 * getCapability}/{@code invalidateCaps} override pattern: a block entity just exposes a plain
 * accessor method, and the actual wiring to a capability type happens once, here, at mod startup.
 * The LogiDynamo's own energy capability is registered separately, from {@code
 * LogiDynamoContent}, since that class — and the event listener registering it — only ever
 * loads when Create is actually present.
 */
@EventBusSubscriber(modid = LogiCraftMod.MODID)
public final class ModCapabilities {

    @SubscribeEvent
    public static void register(RegisterCapabilitiesEvent event) {
        event.registerItem(Capabilities.EnergyStorage.ITEM, (stack, context) -> TabletPower.storage(stack), ModItems.LOGISTICS_TABLET.get());
        event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, ModBlockEntities.CHUNK_ROD.get(),
                (be, side) -> be.energyStorage());
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, ModBlockEntities.IMPROVED_CRAFTING_GRID.get(),
                (be, side) -> be.buffer());
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, ModBlockEntities.STORAGE_VAULT.get(),
                (be, side) -> be.itemHandler());
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, ModBlockEntities.REMOTE_VAULT.get(),
                (be, side) -> be.itemHandler());
        event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, ModBlockEntities.POWER_CONTROLLER.get(),
                (be, side) -> be.energyStorage());
        event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, ModBlockEntities.POWER_CONVERTER.get(),
                (be, side) -> be.inputOnlyEnergy());
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, ModBlockEntities.PIPE_FABRICATOR.get(),
                (be, side) -> be.itemHandler());
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, ModBlockEntities.MODULE_FABRICATOR.get(),
                (be, side) -> be.itemHandler());
        event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, ModBlockEntities.PIPE_FABRICATOR.get(),
                (be, side) -> be.energyStorage());
        event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, ModBlockEntities.MODULE_FABRICATOR.get(),
                (be, side) -> be.energyStorage());
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, ModBlockEntities.FACADE_FABRICATOR.get(),
                (be, side) -> be.itemHandler());
        event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, ModBlockEntities.FACADE_FABRICATOR.get(),
                (be, side) -> be.energyStorage());
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, ModBlockEntities.AUTOCRAFTER.get(),
                (be, side) -> be.networkHandler());
        // Attachable pipes take items pushed in from outside (e.g. a Digital Miner's auto-eject).
        for (var type : java.util.List.of(ModBlockEntities.SUPPLY_PIPE.get(), ModBlockEntities.PROVIDER_PIPE.get(),
                ModBlockEntities.REQUEST_PIPE.get(), ModBlockEntities.EXTRACTOR_PIPE.get(),
                ModBlockEntities.BASIC_PIPE.get(), ModBlockEntities.TERMINUS_PIPE.get(), ModBlockEntities.MODULAR_PIPE.get(),
                ModBlockEntities.CRAFTING_PIPE.get())) {
            event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, type, (be, side) -> be.intakeHandler(side));
        }
    }

    private ModCapabilities() {
    }
}
