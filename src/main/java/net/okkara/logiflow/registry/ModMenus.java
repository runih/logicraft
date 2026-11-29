package net.okkara.logiflow.registry;

import net.minecraft.world.inventory.MenuType;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.minecraft.core.registries.BuiltInRegistries;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.okkara.logiflow.LogiFlowMod;
import net.okkara.logiflow.menu.AutocrafterMenu;
import net.okkara.logiflow.menu.CraftingPipeMenu;
import net.okkara.logiflow.menu.BasicPipeMenu;
import net.okkara.logiflow.menu.ExtractorPipeMenu;
import net.okkara.logiflow.menu.ImprovedCraftingGridMenu;
import net.okkara.logiflow.menu.ModularPipeMenu;
import net.okkara.logiflow.menu.ModuleConfigMenu;
import net.okkara.logiflow.menu.ModuleFabricatorMenu;
import net.okkara.logiflow.menu.MobileChestMenu;
import net.okkara.logiflow.menu.MobileCraftingGridMenu;
import net.okkara.logiflow.menu.PipeFabricatorMenu;
import net.okkara.logiflow.menu.PipeInfoMenu;
import net.okkara.logiflow.menu.PowerControllerMenu;
import net.okkara.logiflow.menu.PowerConverterMenu;
import net.okkara.logiflow.menu.StorageVaultMenu;
import net.okkara.logiflow.menu.RequestPipeMenu;
import net.okkara.logiflow.menu.WithdrawPipeMenu;

public final class ModMenus {

    public static final DeferredRegister<MenuType<?>> MENU_TYPES =
            DeferredRegister.create(BuiltInRegistries.MENU, LogiFlowMod.MODID);

    public static final DeferredHolder<MenuType<?>, MenuType<RequestPipeMenu>> REQUEST_PIPE = MENU_TYPES.register("request_pipe",
            () -> IMenuTypeExtension.create(RequestPipeMenu::new));

    public static final DeferredHolder<MenuType<?>, MenuType<ExtractorPipeMenu>> EXTRACTOR_PIPE = MENU_TYPES.register("extractor_pipe",
            () -> IMenuTypeExtension.create(ExtractorPipeMenu::new));
    public static final DeferredHolder<MenuType<?>, MenuType<BasicPipeMenu>> BASIC_PIPE = MENU_TYPES.register("basic_pipe",
            () -> IMenuTypeExtension.create(BasicPipeMenu::new));

    public static final DeferredHolder<MenuType<?>, MenuType<WithdrawPipeMenu>> WITHDRAW_PIPE = MENU_TYPES.register("withdraw_pipe",
            () -> IMenuTypeExtension.create(WithdrawPipeMenu::new));

    public static final DeferredHolder<MenuType<?>, MenuType<ImprovedCraftingGridMenu>> IMPROVED_CRAFTING_GRID = MENU_TYPES.register("improved_crafting_grid",
            () -> IMenuTypeExtension.create(ImprovedCraftingGridMenu::new));

    public static final DeferredHolder<MenuType<?>, MenuType<PipeInfoMenu>> PIPE_INFO = MENU_TYPES.register("pipe_info",
            () -> IMenuTypeExtension.create(PipeInfoMenu::new));

    public static final DeferredHolder<MenuType<?>, MenuType<ModularPipeMenu>> MODULAR_PIPE = MENU_TYPES.register("modular_pipe",
            () -> IMenuTypeExtension.create(ModularPipeMenu::new));

    public static final DeferredHolder<MenuType<?>, MenuType<ModuleConfigMenu>> MODULE_CONFIG = MENU_TYPES.register("module_config",
            () -> IMenuTypeExtension.create(ModuleConfigMenu::new));

    public static final DeferredHolder<MenuType<?>, MenuType<PowerControllerMenu>> POWER_CONTROLLER = MENU_TYPES.register("power_controller",
            () -> IMenuTypeExtension.create(PowerControllerMenu::new));

    public static final DeferredHolder<MenuType<?>, MenuType<StorageVaultMenu>> STORAGE_VAULT = MENU_TYPES.register("storage_vault",
            () -> IMenuTypeExtension.create(StorageVaultMenu::new));

    public static final DeferredHolder<MenuType<?>, MenuType<PowerConverterMenu>> POWER_CONVERTER = MENU_TYPES.register("power_converter",
            () -> IMenuTypeExtension.create(PowerConverterMenu::new));

    public static final DeferredHolder<MenuType<?>, MenuType<PipeFabricatorMenu>> PIPE_FABRICATOR = MENU_TYPES.register("pipe_fabricator",
            () -> IMenuTypeExtension.create(PipeFabricatorMenu::new));

    public static final DeferredHolder<MenuType<?>, MenuType<ModuleFabricatorMenu>> MODULE_FABRICATOR = MENU_TYPES.register("module_fabricator",
            () -> IMenuTypeExtension.create(ModuleFabricatorMenu::new));

    public static final DeferredHolder<MenuType<?>, MenuType<AutocrafterMenu>> AUTOCRAFTER = MENU_TYPES.register("autocrafter",
            () -> IMenuTypeExtension.create(AutocrafterMenu::new));

    public static final DeferredHolder<MenuType<?>, MenuType<CraftingPipeMenu>> CRAFTING_PIPE = MENU_TYPES.register("crafting_pipe",
            () -> IMenuTypeExtension.create(CraftingPipeMenu::new));

    public static final DeferredHolder<MenuType<?>, MenuType<MobileCraftingGridMenu>> MOBILE_CRAFTING_GRID = MENU_TYPES.register("mobile_crafting_grid",
            () -> IMenuTypeExtension.create((id, inventory, buf) -> new MobileCraftingGridMenu(id, inventory)));

    public static final DeferredHolder<MenuType<?>, MenuType<MobileChestMenu>> MOBILE_CHEST = MENU_TYPES.register("mobile_chest",
            () -> IMenuTypeExtension.create((id, inventory, buf) -> new MobileChestMenu(id, inventory)));

    private ModMenus() {
    }
}
