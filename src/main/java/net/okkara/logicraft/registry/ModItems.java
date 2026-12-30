package net.okkara.logicraft.registry;

import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.Block;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.okkara.logicraft.block.pipe.PipeTier;
import net.okkara.logicraft.item.MaskCardItem;
import net.okkara.logicraft.item.RedstoneUpgradeItem;
import net.okkara.logicraft.item.TieredPipeItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.minecraft.core.registries.BuiltInRegistries;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.okkara.logicraft.LogiCraftMod;
import net.okkara.logicraft.item.FacadeItem;
import net.okkara.logicraft.item.ChemicalCapsuleItem;
import net.okkara.logicraft.item.EnergyCellItem;
import net.okkara.logicraft.item.FluidCapsuleItem;
import net.okkara.logicraft.item.RemoteKeyCardItem;
import net.okkara.logicraft.item.PairedSignalKeyItem;
import net.okkara.logicraft.item.SignalKeyItem;
import net.okkara.logicraft.item.MobileChestItem;
import net.okkara.logicraft.item.LogisticsTabletItem;
import net.okkara.logicraft.item.MobileCraftingGridItem;
import net.okkara.logicraft.item.WelcomeBookletItem;
import net.okkara.logicraft.item.PipePlugItem;
import net.okkara.logicraft.item.goggles.DebugGogglesItem;
import net.okkara.logicraft.item.memory.RecipeMemoryItem;
import net.okkara.logicraft.item.storage.StorageCardItem;
import net.okkara.logicraft.item.PowerUpgradeItem;
import net.okkara.logicraft.item.module.ModuleType;
import net.okkara.logicraft.item.module.PipeModuleItem;

/**
 * Registers every item in the mod: the block items for {@link ModBlocks} plus standalone items
 * such as modules, upgrades and goggles. Tiered pipes are kept in a map keyed by
 * {@link PipeTier} so code can look up the item for any tier.
 */
public final class ModItems {

    public static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(BuiltInRegistries.ITEM, LogiCraftMod.MODID);

    public static final DeferredHolder<Item, Item> CONNECTION_PIPE = ITEMS.register("connection_pipe",
            () -> new BlockItem(ModBlocks.CONNECTION_PIPE.get(), new Item.Properties()));

    public static final DeferredHolder<Item, Item> ROUTING_PIPE = ITEMS.register("routing_pipe",
            () -> new BlockItem(ModBlocks.ROUTING_PIPE.get(), new Item.Properties()));

    public static final Map<PipeTier, DeferredHolder<Item, Item>> SUPPLY_PIPES =
            registerTieredPipeItems("supply_pipe", ModBlocks.SUPPLY_PIPES);

    public static final Map<PipeTier, DeferredHolder<Item, Item>> PROVIDER_PIPES =
            registerTieredPipeItems("provider_pipe", ModBlocks.PROVIDER_PIPES);

    public static final Map<PipeTier, DeferredHolder<Item, Item>> REQUEST_PIPES =
            registerTieredPipeItems("request_pipe", ModBlocks.REQUEST_PIPES);

    public static final Map<PipeTier, DeferredHolder<Item, Item>> EXTRACTOR_PIPES =
            registerTieredPipeItems("extractor_pipe", ModBlocks.EXTRACTOR_PIPES);

    public static final DeferredHolder<Item, Item> BASIC_PIPE = ITEMS.register("basic_pipe",
            () -> new BlockItem(ModBlocks.BASIC_PIPE.get(), new Item.Properties()));

    public static final DeferredHolder<Item, Item> REDSTONE_PIPE = ITEMS.register("redstone_pipe",
            () -> new BlockItem(ModBlocks.REDSTONE_PIPE.get(), new Item.Properties()));
    public static final DeferredHolder<Item, Item> TERMINUS_PIPE = ITEMS.register("terminus_pipe",
            () -> new BlockItem(ModBlocks.TERMINUS_PIPE.get(), new Item.Properties()));

    public static final DeferredHolder<Item, Item> FLUID_CAPSULE = ITEMS.register("fluid_capsule",
            () -> new FluidCapsuleItem(new Item.Properties().stacksTo(1)));
    public static final DeferredHolder<Item, Item> CHEMICAL_CAPSULE = ITEMS.register("chemical_capsule",
            () -> new ChemicalCapsuleItem(new Item.Properties().stacksTo(1)));
    public static final DeferredHolder<Item, Item> ENERGY_CELL = ITEMS.register("energy_cell",
            () -> new EnergyCellItem(new Item.Properties().stacksTo(1)));
    public static final DeferredHolder<Item, Item> FLUID_EXTRACTOR_PIPE = ITEMS.register("fluid_extractor_pipe",
            () -> new BlockItem(ModBlocks.FLUID_EXTRACTOR_PIPE.get(), new Item.Properties()));
    public static final DeferredHolder<Item, Item> FLUID_OUTLET_PIPE = ITEMS.register("fluid_outlet_pipe",
            () -> new BlockItem(ModBlocks.FLUID_OUTLET_PIPE.get(), new Item.Properties()));

    public static final Map<PipeTier, DeferredHolder<Item, Item>> CRAFTING_PIPES =
            registerTieredPipeItems("crafting_pipe", ModBlocks.CRAFTING_PIPES);

    public static final DeferredHolder<Item, Item> MODULAR_PIPE_MK1 = ITEMS.register("modular_pipe_mk1",
            () -> new BlockItem(ModBlocks.MODULAR_PIPE_MK1.get(), new Item.Properties()));

    public static final DeferredHolder<Item, Item> MODULAR_PIPE_MK2 = ITEMS.register("modular_pipe_mk2",
            () -> new BlockItem(ModBlocks.MODULAR_PIPE_MK2.get(), new Item.Properties()));

    public static final DeferredHolder<Item, Item> MODULAR_PIPE_MK3 = ITEMS.register("modular_pipe_mk3",
            () -> new BlockItem(ModBlocks.MODULAR_PIPE_MK3.get(), new Item.Properties()));

    public static final DeferredHolder<Item, Item> MODULAR_PIPE_MK4 = ITEMS.register("modular_pipe_mk4",
            () -> new BlockItem(ModBlocks.MODULAR_PIPE_MK4.get(), new Item.Properties()));

    public static final DeferredHolder<Item, Item> SUPPLY_MODULE = ITEMS.register("supply_module",
            () -> new PipeModuleItem(new Item.Properties().stacksTo(1), ModuleType.SUPPLY));

    public static final DeferredHolder<Item, Item> PROVIDER_MODULE = ITEMS.register("provider_module",
            () -> new PipeModuleItem(new Item.Properties(), ModuleType.PROVIDER));

    public static final Map<PipeTier, DeferredHolder<Item, Item>> EXTRACTOR_MODULES = registerExtractorModules();

    public static final DeferredHolder<Item, Item> BASIC_MODULE = ITEMS.register("basic_module",
            () -> new PipeModuleItem(new Item.Properties().stacksTo(1), ModuleType.BASIC));

    public static final DeferredHolder<Item, Item> SUPPLY_MOD_MODULE = ITEMS.register("supply_mod_module",
            () -> new PipeModuleItem(new Item.Properties().stacksTo(1), ModuleType.SUPPLY_MOD));

    public static final DeferredHolder<Item, Item> POLYMORPH_MODULE = ITEMS.register("polymorph_module",
            () -> new PipeModuleItem(new Item.Properties(), ModuleType.POLYMORPH));

    public static final DeferredHolder<Item, Item> CRAFTING_MODULE = ITEMS.register("crafting_module",
            () -> new PipeModuleItem(new Item.Properties().stacksTo(1), ModuleType.CRAFTING));

    public static final DeferredHolder<Item, Item> POWER_MODULE = ITEMS.register("power_module",
            () -> new PipeModuleItem(new Item.Properties().stacksTo(1), ModuleType.POWER));

    public static final DeferredHolder<Item, Item> FLUID_EXTRACTOR_MODULE = ITEMS.register("fluid_extractor_module",
            () -> new PipeModuleItem(new Item.Properties().stacksTo(1), ModuleType.FLUID_EXTRACTOR));

    public static final DeferredHolder<Item, Item> FLUID_OUTLET_MODULE = ITEMS.register("fluid_outlet_module",
            () -> new PipeModuleItem(new Item.Properties().stacksTo(1), ModuleType.FLUID_OUTLET));

    public static final DeferredHolder<Item, Item> FLUID_SUPPLY_MODULE = ITEMS.register("fluid_supply_module",
            () -> new PipeModuleItem(new Item.Properties().stacksTo(1), ModuleType.FLUID_SUPPLY));

    public static final DeferredHolder<Item, Item> ENERGY_CHARGER_MODULE = ITEMS.register("energy_charger_module",
            () -> new PipeModuleItem(new Item.Properties().stacksTo(1), ModuleType.ENERGY_CHARGER));

    public static final DeferredHolder<Item, Item> ENERGY_DISCHARGER_MODULE = ITEMS.register("energy_discharger_module",
            () -> new PipeModuleItem(new Item.Properties().stacksTo(1), ModuleType.ENERGY_DISCHARGER));

    public static final DeferredHolder<Item, Item> ENERGY_SUPPLY_MODULE = ITEMS.register("energy_supply_module",
            () -> new PipeModuleItem(new Item.Properties().stacksTo(1), ModuleType.ENERGY_SUPPLY));

    public static final DeferredHolder<Item, Item> EXTENSION_MODULE = ITEMS.register("extension_module",
            () -> new PipeModuleItem(new Item.Properties().stacksTo(1), ModuleType.EXTENSION));

    public static final DeferredHolder<Item, Item> FLUID_PROVIDER_MODULE = ITEMS.register("fluid_provider_module",
            () -> new PipeModuleItem(new Item.Properties().stacksTo(1), ModuleType.FLUID_PROVIDER));

    public static final DeferredHolder<Item, Item> REDSTONE_UPGRADE = ITEMS.register("redstone_upgrade",
            () -> new RedstoneUpgradeItem(new Item.Properties().stacksTo(1)));

    public static final DeferredHolder<Item, Item> REDSTONE_LOGIC_CARD = ITEMS.register("redstone_logic_card",
            () -> new PipeModuleItem(new Item.Properties().stacksTo(1), ModuleType.LOGIC));

    public static final DeferredHolder<Item, Item> EXTENSION_CARD = ITEMS.register("extension_card",
            () -> new net.okkara.logicraft.item.ExtensionCardItem(new Item.Properties().stacksTo(1)));

    public static final DeferredHolder<Item, Item> MASK_CARD = ITEMS.register("mask_card",
            () -> new MaskCardItem(new Item.Properties().stacksTo(1)));

    public static final DeferredHolder<Item, Item> REDSTONE_MODULE = ITEMS.register("redstone_module",
            () -> new PipeModuleItem(new Item.Properties().stacksTo(1), ModuleType.REDSTONE));

    /** The Iron tier keeps the pre-tier id {@code power_upgrade} so existing upgrades stay valid. */
    public static final Map<PipeTier, DeferredHolder<Item, Item>> POWER_UPGRADES = registerPowerUpgrades();

    public static final DeferredHolder<Item, Item> PIPE_PLUG = ITEMS.register("pipe_plug",
            () -> new PipePlugItem(new Item.Properties()));

    public static final DeferredHolder<Item, Item> FACADE = ITEMS.register("facade",
            () -> new FacadeItem(new Item.Properties()));

    public static final DeferredHolder<Item, Item> MOBILE_CHEST = ITEMS.register("mobile_chest",
            () -> new MobileChestItem(new Item.Properties().stacksTo(1)));

    public static final DeferredHolder<Item, Item> MOBILE_CRAFTING_GRID = ITEMS.register("mobile_crafting_grid",
            () -> new MobileCraftingGridItem(new Item.Properties().stacksTo(1)));

    public static final DeferredHolder<Item, Item> LOGISTICS_TABLET = ITEMS.register("logistics_tablet",
            () -> new LogisticsTabletItem(new Item.Properties().stacksTo(1)));

    public static final DeferredHolder<Item, Item> WELCOME_BOOKLET = ITEMS.register("welcome_booklet",
            () -> new WelcomeBookletItem(new Item.Properties().stacksTo(1)));

    public static final DeferredHolder<Item, Item> POWER_CONVERTER = ITEMS.register("power_converter",
            () -> new BlockItem(ModBlocks.POWER_CONVERTER.get(), new Item.Properties()));

    public static final DeferredHolder<Item, Item> REDSTONE_LINK = ITEMS.register("redstone_link",
            () -> new BlockItem(ModBlocks.REDSTONE_LINK.get(), new Item.Properties()));

    public static final DeferredHolder<Item, Item> SIGNAL_KEY = ITEMS.register("signal_key",
            () -> new SignalKeyItem(new Item.Properties().stacksTo(1)));

    public static final DeferredHolder<Item, Item> PAIRED_SIGNAL_KEY = ITEMS.register("paired_signal_key",
            () -> new PairedSignalKeyItem(new Item.Properties().stacksTo(1)));

    public static final DeferredHolder<Item, Item> STORAGE_VAULT = ITEMS.register("storage_vault",
            () -> new BlockItem(ModBlocks.STORAGE_VAULT.get(), new Item.Properties()));

    public static final DeferredHolder<Item, Item> REMOTE_VAULT = ITEMS.register("remote_vault",
            () -> new BlockItem(ModBlocks.REMOTE_VAULT.get(), new Item.Properties()));

    public static final DeferredHolder<Item, Item> CHUNK_ROD = ITEMS.register("chunk_rod",
            () -> new BlockItem(ModBlocks.CHUNK_ROD.get(), new Item.Properties()));

    public static final DeferredHolder<Item, Item> REMOTE_KEY_CARD = ITEMS.register("remote_key_card",
            () -> new RemoteKeyCardItem(new Item.Properties().stacksTo(1)));

    /** Memory cards for the Storage Vault, Mk. I to Mk. V. */
    public static final List<DeferredHolder<Item, Item>> STORAGE_CARDS = registerStorageCards();

    public static final DeferredHolder<Item, Item> CREATIVE_STORAGE_CARD = ITEMS.register("storage_card_creative",
            () -> new StorageCardItem(new Item.Properties().stacksTo(1).rarity(Rarity.EPIC), StorageCardItem.CREATIVE_TIER));

    public static final DeferredHolder<Item, Item> POWER_CONTROLLER = ITEMS.register("power_controller",
            () -> new BlockItem(ModBlocks.POWER_CONTROLLER.get(), new Item.Properties()));

    public static final DeferredHolder<Item, Item> IMPROVED_CRAFTING_GRID = ITEMS.register("improved_crafting_grid",
            () -> new BlockItem(ModBlocks.IMPROVED_CRAFTING_GRID.get(), new Item.Properties()));

    public static final DeferredHolder<Item, Item> PIPE_FABRICATOR = ITEMS.register("pipe_fabricator",
            () -> new BlockItem(ModBlocks.PIPE_FABRICATOR.get(), new Item.Properties()));

    public static final DeferredHolder<Item, Item> MODULE_FABRICATOR = ITEMS.register("module_fabricator",
            () -> new BlockItem(ModBlocks.MODULE_FABRICATOR.get(), new Item.Properties()));

    public static final DeferredHolder<Item, Item> FACADE_FABRICATOR = ITEMS.register("facade_fabricator",
            () -> new BlockItem(ModBlocks.FACADE_FABRICATOR.get(), new Item.Properties()));

    public static final DeferredHolder<Item, Item> AUTOCRAFTER = ITEMS.register("autocrafter",
            () -> new BlockItem(ModBlocks.AUTOCRAFTER.get(), new Item.Properties()));

    /** Recipe memory chips for the Improved Crafting Grid, Mk. I to Mk. IV. */
    public static final List<DeferredHolder<Item, Item>> RECIPE_MEMORIES = registerRecipeMemories();

    public static final DeferredHolder<Item, Item> DEBUG_GOGGLES = ITEMS.register("debug_goggles",
            () -> new DebugGogglesItem(new Item.Properties().durability(200)));

    /** One {@link TieredPipeItem} per tier of {@code blocks}, registered as {@code <tier>_<roleSuffix>}. */
    private static Map<PipeTier, DeferredHolder<Item, Item>> registerTieredPipeItems(
            String roleSuffix, Map<PipeTier, DeferredHolder<Block, Block>> blocks) {
        Map<PipeTier, DeferredHolder<Item, Item>> map = new EnumMap<>(PipeTier.class);
        for (PipeTier tier : PipeTier.values()) {
            map.put(tier, ITEMS.register(tier.id() + "_" + roleSuffix,
                    () -> new TieredPipeItem(blocks.get(tier).get(), new Item.Properties(), tier)));
        }
        return map;
    }

    private static Map<PipeTier, DeferredHolder<Item, Item>> registerExtractorModules() {
        Map<PipeTier, DeferredHolder<Item, Item>> map = new EnumMap<>(PipeTier.class);
        for (PipeTier tier : PipeTier.values()) {
            map.put(tier, ITEMS.register(tier.id() + "_extractor_module",
                    () -> new PipeModuleItem(new Item.Properties().stacksTo(1), tier)));
        }
        return map;
    }

    private static Map<PipeTier, DeferredHolder<Item, Item>> registerPowerUpgrades() {
        Map<PipeTier, DeferredHolder<Item, Item>> map = new EnumMap<>(PipeTier.class);
        for (PipeTier tier : PipeTier.values()) {
            String id = tier == PipeTier.IRON ? "power_upgrade" : tier.id() + "_power_upgrade";
            map.put(tier, ITEMS.register(id, () -> new PowerUpgradeItem(new Item.Properties(), tier)));
        }
        return map;
    }

    private static List<DeferredHolder<Item, Item>> registerRecipeMemories() {
        List<DeferredHolder<Item, Item>> memories = new ArrayList<>();
        for (int tier = 0; tier < RecipeMemoryItem.TIER_CAPACITY.length; tier++) {
            int t = tier;
            memories.add(ITEMS.register("recipe_memory_mk" + (tier + 1),
                    () -> new RecipeMemoryItem(new Item.Properties().stacksTo(1), t)));
        }
        return memories;
    }

    private static List<DeferredHolder<Item, Item>> registerStorageCards() {
        List<DeferredHolder<Item, Item>> cards = new ArrayList<>();
        for (int tier = 1; tier <= StorageCardItem.MAX_TIER; tier++) {
            int t = tier;
            cards.add(ITEMS.register("storage_card_mk" + tier,
                    () -> new StorageCardItem(new Item.Properties().stacksTo(1), t)));
        }
        return cards;
    }

    private ModItems() {
    }
}
