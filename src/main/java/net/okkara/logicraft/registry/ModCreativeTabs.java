package net.okkara.logicraft.registry;

import net.okkara.logicraft.item.TabletPower;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.level.block.Blocks;
import net.okkara.logicraft.item.FacadeItem;
import net.okkara.logicraft.item.PairedSignalKeyItem;
import java.util.List;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.okkara.logicraft.LogiCraftMod;
import net.okkara.logicraft.block.pipe.PipeTier;

/** Registers the LogiCraft creative-mode tab and lists which items appear in it, and in what order. */
public final class ModCreativeTabs {

    public static final DeferredRegister<CreativeModeTab> CREATIVE_MODE_TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, LogiCraftMod.MODID);

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> LOGICRAFT_TAB = CREATIVE_MODE_TABS.register("logicraft_tab",
            () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.logicraft"))
                    .icon(() -> ModItems.CONNECTION_PIPE.get().getDefaultInstance())
                    .displayItems((parameters, output) -> {
                        output.accept(ModItems.CONNECTION_PIPE.get());
                        output.accept(ModItems.ROUTING_PIPE.get());
                        for (PipeTier tier : PipeTier.values()) {
                            output.accept(ModItems.SUPPLY_PIPES.get(tier).get());
                        }
                        for (PipeTier tier : PipeTier.values()) {
                            output.accept(ModItems.PROVIDER_PIPES.get(tier).get());
                        }
                        for (PipeTier tier : PipeTier.values()) {
                            output.accept(ModItems.EXTRACTOR_PIPES.get(tier).get());
                        }
                        output.accept(ModItems.BASIC_PIPE.get());
                        output.accept(ModItems.TERMINUS_PIPE.get());
                        output.accept(ModItems.FLUID_EXTRACTOR_PIPE.get());
                        output.accept(ModItems.FLUID_OUTLET_PIPE.get());
                        output.accept(ModItems.REDSTONE_PIPE.get());
                        for (PipeTier tier : PipeTier.values()) {
                            output.accept(ModItems.REQUEST_PIPES.get(tier).get());
                        }
                        for (PipeTier tier : PipeTier.values()) {
                            output.accept(ModItems.CRAFTING_PIPES.get(tier).get());
                        }
                        output.accept(ModItems.MODULAR_PIPE_MK1.get());
                        output.accept(ModItems.MODULAR_PIPE_MK2.get());
                        output.accept(ModItems.MODULAR_PIPE_MK3.get());
                        output.accept(ModItems.MODULAR_PIPE_MK4.get());
                        output.accept(ModItems.SUPPLY_MODULE.get());
                        output.accept(ModItems.PROVIDER_MODULE.get());
                        for (PipeTier tier : PipeTier.values()) {
                            output.accept(ModItems.EXTRACTOR_MODULES.get(tier).get());
                        }
                        output.accept(ModItems.BASIC_MODULE.get());
                        output.accept(ModItems.SUPPLY_MOD_MODULE.get());
                        output.accept(ModItems.POLYMORPH_MODULE.get());
                        output.accept(ModItems.CRAFTING_MODULE.get());
                        output.accept(ModItems.POWER_MODULE.get());
                        output.accept(ModItems.FLUID_EXTRACTOR_MODULE.get());
                        output.accept(ModItems.FLUID_OUTLET_MODULE.get());
                        output.accept(ModItems.FLUID_PROVIDER_MODULE.get());
                        output.accept(ModItems.FLUID_SUPPLY_MODULE.get());
                        output.accept(ModItems.ENERGY_CHARGER_MODULE.get());
                        output.accept(ModItems.ENERGY_DISCHARGER_MODULE.get());
                        output.accept(ModItems.ENERGY_SUPPLY_MODULE.get());
                        output.accept(ModItems.EXTENSION_MODULE.get());
                        output.accept(ModItems.REDSTONE_MODULE.get());
                        output.accept(ModItems.REDSTONE_LOGIC_CARD.get());
                        output.accept(ModItems.MASK_CARD.get());
                        output.accept(ModItems.REDSTONE_UPGRADE.get());
                        for (PipeTier tier : PipeTier.values()) {
                            output.accept(ModItems.POWER_UPGRADES.get(tier).get());
                        }
                        output.accept(ModItems.PIPE_PLUG.get());
                        for (var block : List.of(Blocks.STONE, Blocks.OAK_PLANKS, Blocks.BRICKS, Blocks.GLASS, Blocks.IRON_BLOCK, Blocks.WHITE_WOOL)) {
                            for (var mode : net.okkara.logicraft.item.FacadeMode.values()) {
                                output.accept(FacadeItem.of(block, 1, mode));
                            }
                        }
                        output.accept(ModItems.POWER_CONVERTER.get());
                        output.accept(ModItems.POWER_CONTROLLER.get());
                        output.accept(ModItems.REDSTONE_LINK.get());
                        output.accept(ModItems.SIGNAL_KEY.get());
                        output.accept(PairedSignalKeyItem.pair(1));
                        output.accept(ModItems.STORAGE_VAULT.get());
                        output.accept(ModItems.REMOTE_VAULT.get());
                        output.accept(ModItems.REMOTE_KEY_CARD.get());
                        output.accept(ModItems.CHUNK_ROD.get());
                        for (var card : ModItems.STORAGE_CARDS) {
                            output.accept(card.get());
                        }
                        output.accept(ModItems.CREATIVE_STORAGE_CARD.get());
                        output.accept(ModItems.IMPROVED_CRAFTING_GRID.get());
                        output.accept(ModItems.MOBILE_CHEST.get());
                        output.accept(ModItems.LARGE_MOBILE_CHEST.get());
                        output.accept(ModItems.MOBILE_CRAFTING_GRID.get());
                        output.accept(ModItems.LOGISTICS_TABLET.get());
                        ItemStack chargedTablet = new ItemStack(ModItems.LOGISTICS_TABLET.get());
                        TabletPower.set(chargedTablet, TabletPower.CAPACITY);
                        output.accept(chargedTablet);
                        output.accept(ModItems.WELCOME_BOOKLET.get());
                        for (var memory : ModItems.RECIPE_MEMORIES) {
                            output.accept(memory.get());
                        }
                        output.accept(ModItems.PIPE_FABRICATOR.get());
                        output.accept(ModItems.MODULE_FABRICATOR.get());
                        output.accept(ModItems.FACADE_FABRICATOR.get());
                        output.accept(ModItems.AUTOCRAFTER.get());
                        output.accept(ModItems.DEBUG_GOGGLES.get());
                    })
                    .build());

    private ModCreativeTabs() {
    }
}
