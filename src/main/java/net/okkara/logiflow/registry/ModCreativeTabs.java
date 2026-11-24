package net.okkara.logiflow.registry;

import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.okkara.logiflow.LogiFlowMod;
import net.okkara.logiflow.block.pipe.PipeTier;

public final class ModCreativeTabs {

    public static final DeferredRegister<CreativeModeTab> CREATIVE_MODE_TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, LogiFlowMod.MODID);

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> LOGIFLOW_TAB = CREATIVE_MODE_TABS.register("logiflow_tab",
            () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.logiflow"))
                    .icon(() -> ModItems.CONNECTION_PIPE.get().getDefaultInstance())
                    .displayItems((parameters, output) -> {
                        output.accept(ModItems.CONNECTION_PIPE.get());
                        output.accept(ModItems.ROUTING_PIPE.get());
                        for (PipeTier tier : PipeTier.values()) {
                            output.accept(ModItems.REQUEST_PIPES.get(tier).get());
                        }
                        for (PipeTier tier : PipeTier.values()) {
                            output.accept(ModItems.SUPPLY_PIPES.get(tier).get());
                        }
                        for (PipeTier tier : PipeTier.values()) {
                            output.accept(ModItems.EXTRACTOR_PIPES.get(tier).get());
                        }
                        output.accept(ModItems.BASIC_PIPE.get());
                        for (PipeTier tier : PipeTier.values()) {
                            output.accept(ModItems.WITHDRAW_PIPES.get(tier).get());
                        }
                        for (PipeTier tier : PipeTier.values()) {
                            output.accept(ModItems.CRAFTING_PIPES.get(tier).get());
                        }
                        output.accept(ModItems.MODULAR_PIPE_MK1.get());
                        output.accept(ModItems.MODULAR_PIPE_MK2.get());
                        output.accept(ModItems.MODULAR_PIPE_MK3.get());
                        output.accept(ModItems.MODULAR_PIPE_MK4.get());
                        output.accept(ModItems.REQUEST_MODULE.get());
                        output.accept(ModItems.SUPPLY_MODULE.get());
                        for (PipeTier tier : PipeTier.values()) {
                            output.accept(ModItems.EXTRACTOR_MODULES.get(tier).get());
                        }
                        output.accept(ModItems.BASIC_MODULE.get());
                        output.accept(ModItems.POLYMORPH_MODULE.get());
                        output.accept(ModItems.CRAFTING_MODULE.get());
                        output.accept(ModItems.POWER_MODULE.get());
                        output.accept(ModItems.POWER_UPGRADE.get());
                        output.accept(ModItems.PIPE_PLUG.get());
                        output.accept(ModItems.POWER_CONVERTER.get());
                        output.accept(ModItems.POWER_CONTROLLER.get());
                        output.accept(ModItems.IMPROVED_CRAFTING_GRID.get());
                        for (var memory : ModItems.RECIPE_MEMORIES) {
                            output.accept(memory.get());
                        }
                        output.accept(ModItems.PIPE_FABRICATOR.get());
                        output.accept(ModItems.MODULE_FABRICATOR.get());
                        output.accept(ModItems.AUTOCRAFTER.get());
                        output.accept(ModItems.DEBUG_GOGGLES.get());
                    })
                    .build());

    private ModCreativeTabs() {
    }
}
