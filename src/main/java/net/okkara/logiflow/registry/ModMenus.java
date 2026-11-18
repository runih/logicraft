package net.okkara.logiflow.registry;

import net.minecraft.world.inventory.MenuType;
import net.minecraftforge.common.extensions.IForgeMenuType;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;
import net.okkara.logiflow.LogiFlowMod;
import net.okkara.logiflow.menu.RequestPipeMenu;
import net.okkara.logiflow.menu.WithdrawPipeMenu;

public final class ModMenus {

    public static final DeferredRegister<MenuType<?>> MENU_TYPES =
            DeferredRegister.create(ForgeRegistries.MENU_TYPES, LogiFlowMod.MODID);

    public static final RegistryObject<MenuType<RequestPipeMenu>> REQUEST_PIPE = MENU_TYPES.register("request_pipe",
            () -> IForgeMenuType.create(RequestPipeMenu::new));

    public static final RegistryObject<MenuType<WithdrawPipeMenu>> WITHDRAW_PIPE = MENU_TYPES.register("withdraw_pipe",
            () -> IForgeMenuType.create(WithdrawPipeMenu::new));

    private ModMenus() {
    }
}
