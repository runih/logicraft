package net.okkara.logiflow.registry;

import net.minecraft.world.inventory.MenuType;
import net.minecraftforge.common.extensions.IForgeMenuType;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;
import net.okkara.logiflow.LogiFlowMod;
import net.okkara.logiflow.menu.ImprovedCraftingGridMenu;
import net.okkara.logiflow.menu.ModularPipeMenu;
import net.okkara.logiflow.menu.PipeInfoMenu;
import net.okkara.logiflow.menu.PowerControllerMenu;
import net.okkara.logiflow.menu.RequestPipeMenu;
import net.okkara.logiflow.menu.WithdrawPipeMenu;

public final class ModMenus {

    public static final DeferredRegister<MenuType<?>> MENU_TYPES =
            DeferredRegister.create(ForgeRegistries.MENU_TYPES, LogiFlowMod.MODID);

    public static final RegistryObject<MenuType<RequestPipeMenu>> REQUEST_PIPE = MENU_TYPES.register("request_pipe",
            () -> IForgeMenuType.create(RequestPipeMenu::new));

    public static final RegistryObject<MenuType<WithdrawPipeMenu>> WITHDRAW_PIPE = MENU_TYPES.register("withdraw_pipe",
            () -> IForgeMenuType.create(WithdrawPipeMenu::new));

    public static final RegistryObject<MenuType<ImprovedCraftingGridMenu>> IMPROVED_CRAFTING_GRID = MENU_TYPES.register("improved_crafting_grid",
            () -> IForgeMenuType.create(ImprovedCraftingGridMenu::new));

    public static final RegistryObject<MenuType<PipeInfoMenu>> PIPE_INFO = MENU_TYPES.register("pipe_info",
            () -> IForgeMenuType.create(PipeInfoMenu::new));

    public static final RegistryObject<MenuType<ModularPipeMenu>> MODULAR_PIPE = MENU_TYPES.register("modular_pipe",
            () -> IForgeMenuType.create(ModularPipeMenu::new));

    public static final RegistryObject<MenuType<PowerControllerMenu>> POWER_CONTROLLER = MENU_TYPES.register("power_controller",
            () -> IForgeMenuType.create(PowerControllerMenu::new));

    private ModMenus() {
    }
}
