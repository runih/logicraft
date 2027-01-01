package net.okkara.logicraft.registry;

import net.minecraft.world.inventory.MenuType;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.minecraft.core.registries.BuiltInRegistries;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.okkara.logicraft.LogiCraftMod;
import net.okkara.logicraft.menu.AutocrafterMenu;
import net.okkara.logicraft.menu.CardConfigMenu;
import net.okkara.logicraft.menu.ChunkRodMenu;
import net.okkara.logicraft.menu.CraftingPipeMenu;
import net.okkara.logicraft.menu.LogisticsTabletMenu;
import net.okkara.logicraft.menu.BasicPipeMenu;
import net.okkara.logicraft.menu.RedstonePipeMenu;
import net.okkara.logicraft.menu.TerminusPipeMenu;
import net.okkara.logicraft.menu.ExtractorPipeMenu;
import net.okkara.logicraft.menu.ImprovedCraftingGridMenu;
import net.okkara.logicraft.menu.ModularPipeMenu;
import net.okkara.logicraft.menu.ModuleConfigMenu;
import net.okkara.logicraft.menu.FacadeFabricatorMenu;
import net.okkara.logicraft.menu.ModuleFabricatorMenu;
import net.okkara.logicraft.menu.RedstoneLinkMenu;
import net.okkara.logicraft.menu.LogicCardMenu;
import net.okkara.logicraft.menu.MaskCardMenu;
import net.okkara.logicraft.menu.RedstoneModuleMenu;
import net.okkara.logicraft.menu.MobileChestMenu;
import net.okkara.logicraft.menu.MobileCraftingGridMenu;
import net.okkara.logicraft.menu.PipeFabricatorMenu;
import net.okkara.logicraft.menu.PipeInfoMenu;
import net.okkara.logicraft.menu.PowerControllerMenu;
import net.okkara.logicraft.menu.PowerConverterMenu;
import net.okkara.logicraft.menu.RemoteVaultMenu;
import net.okkara.logicraft.menu.StorageVaultMenu;
import net.okkara.logicraft.menu.SupplyPipeMenu;
import net.okkara.logicraft.menu.RequestPipeMenu;

/**
 * Registers the menu types. A menu is the server-side half of a GUI (slots and item-moving
 * rules); the matching client-side screen is bound to it in {@code LogiCraftClientSetup}.
 */
public final class ModMenus {

    public static final DeferredRegister<MenuType<?>> MENU_TYPES =
            DeferredRegister.create(BuiltInRegistries.MENU, LogiCraftMod.MODID);

    public static final DeferredHolder<MenuType<?>, MenuType<SupplyPipeMenu>> SUPPLY_PIPE = MENU_TYPES.register("supply_pipe",
            () -> IMenuTypeExtension.create(SupplyPipeMenu::new));

    public static final DeferredHolder<MenuType<?>, MenuType<ExtractorPipeMenu>> EXTRACTOR_PIPE = MENU_TYPES.register("extractor_pipe",
            () -> IMenuTypeExtension.create(ExtractorPipeMenu::new));
    public static final DeferredHolder<MenuType<?>, MenuType<BasicPipeMenu>> BASIC_PIPE = MENU_TYPES.register("basic_pipe",
            () -> IMenuTypeExtension.create(BasicPipeMenu::new));

    public static final DeferredHolder<MenuType<?>, MenuType<TerminusPipeMenu>> TERMINUS_PIPE = MENU_TYPES.register("terminus_pipe",
            () -> IMenuTypeExtension.create(TerminusPipeMenu::new));

    public static final DeferredHolder<MenuType<?>, MenuType<RequestPipeMenu>> REQUEST_PIPE = MENU_TYPES.register("request_pipe",
            () -> IMenuTypeExtension.create(RequestPipeMenu::new));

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

    public static final DeferredHolder<MenuType<?>, MenuType<ChunkRodMenu>> CHUNK_ROD = MENU_TYPES.register("chunk_rod",
            () -> IMenuTypeExtension.create(ChunkRodMenu::new));

    public static final DeferredHolder<MenuType<?>, MenuType<CardConfigMenu>> CARD_CONFIG = MENU_TYPES.register("card_config",
            () -> IMenuTypeExtension.create(CardConfigMenu::new));

    public static final DeferredHolder<MenuType<?>, MenuType<RemoteVaultMenu>> REMOTE_VAULT = MENU_TYPES.register("remote_vault",
            () -> IMenuTypeExtension.create(RemoteVaultMenu::new));

    public static final DeferredHolder<MenuType<?>, MenuType<PowerConverterMenu>> POWER_CONVERTER = MENU_TYPES.register("power_converter",
            () -> IMenuTypeExtension.create(PowerConverterMenu::new));

    public static final DeferredHolder<MenuType<?>, MenuType<RedstoneLinkMenu>> REDSTONE_LINK = MENU_TYPES.register("redstone_link",
            () -> IMenuTypeExtension.create(RedstoneLinkMenu::new));

    public static final DeferredHolder<MenuType<?>, MenuType<RedstonePipeMenu>> REDSTONE_PIPE = MENU_TYPES.register("redstone_pipe",
            () -> IMenuTypeExtension.create(RedstonePipeMenu::new));

    public static final DeferredHolder<MenuType<?>, MenuType<RedstoneModuleMenu>> REDSTONE_MODULE = MENU_TYPES.register("redstone_module",
            () -> IMenuTypeExtension.create(RedstoneModuleMenu::new));

    public static final DeferredHolder<MenuType<?>, MenuType<LogicCardMenu>> LOGIC_CARD = MENU_TYPES.register("logic_card",
            () -> IMenuTypeExtension.create(LogicCardMenu::new));

    public static final DeferredHolder<MenuType<?>, MenuType<MaskCardMenu>> MASK_CARD = MENU_TYPES.register("mask_card",
            () -> IMenuTypeExtension.create(MaskCardMenu::new));

    public static final DeferredHolder<MenuType<?>, MenuType<PipeFabricatorMenu>> PIPE_FABRICATOR = MENU_TYPES.register("pipe_fabricator",
            () -> IMenuTypeExtension.create(PipeFabricatorMenu::new));

    public static final DeferredHolder<MenuType<?>, MenuType<ModuleFabricatorMenu>> MODULE_FABRICATOR = MENU_TYPES.register("module_fabricator",
            () -> IMenuTypeExtension.create(ModuleFabricatorMenu::new));

    public static final DeferredHolder<MenuType<?>, MenuType<FacadeFabricatorMenu>> FACADE_FABRICATOR = MENU_TYPES.register("facade_fabricator",
            () -> IMenuTypeExtension.create(FacadeFabricatorMenu::new));

    public static final DeferredHolder<MenuType<?>, MenuType<AutocrafterMenu>> AUTOCRAFTER = MENU_TYPES.register("autocrafter",
            () -> IMenuTypeExtension.create(AutocrafterMenu::new));

    public static final DeferredHolder<MenuType<?>, MenuType<CraftingPipeMenu>> CRAFTING_PIPE = MENU_TYPES.register("crafting_pipe",
            () -> IMenuTypeExtension.create(CraftingPipeMenu::new));

    public static final DeferredHolder<MenuType<?>, MenuType<MobileCraftingGridMenu>> MOBILE_CRAFTING_GRID = MENU_TYPES.register("mobile_crafting_grid",
            () -> IMenuTypeExtension.create((id, inventory, buf) -> new MobileCraftingGridMenu(id, inventory)));

    public static final DeferredHolder<MenuType<?>, MenuType<LogisticsTabletMenu>> LOGISTICS_TABLET = MENU_TYPES.register("logistics_tablet",
            () -> IMenuTypeExtension.create(LogisticsTabletMenu::new));

    public static final DeferredHolder<MenuType<?>, MenuType<MobileChestMenu>> MOBILE_CHEST = MENU_TYPES.register("mobile_chest",
            () -> IMenuTypeExtension.create((id, inventory, buf) -> new MobileChestMenu(id, inventory, buf.readVarInt())));

    private ModMenus() {
    }
}
