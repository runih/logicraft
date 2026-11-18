package net.okkara.logiflow.registry;

import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;
import net.okkara.logiflow.LogiFlowMod;

public final class ModCreativeTabs {

    public static final DeferredRegister<CreativeModeTab> CREATIVE_MODE_TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, LogiFlowMod.MODID);

    public static final RegistryObject<CreativeModeTab> LOGIFLOW_TAB = CREATIVE_MODE_TABS.register("logiflow_tab",
            () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.logiflow"))
                    .icon(() -> ModItems.BASIC_PIPE_PLACEHOLDER.get().getDefaultInstance())
                    .displayItems((parameters, output) -> output.accept(ModItems.BASIC_PIPE_PLACEHOLDER.get()))
                    .build());

    private ModCreativeTabs() {
    }
}
