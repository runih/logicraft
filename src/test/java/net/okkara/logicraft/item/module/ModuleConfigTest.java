package net.okkara.logicraft.item.module;

import net.minecraft.core.RegistryAccess;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.okkara.logicraft.block.pipe.PipeTier;
import net.okkara.logicraft.registry.ModItems;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ModuleConfigTest {

    private static ItemStack module() {
        return new ItemStack(Items.STICK);
    }

    private static ItemStack upgrade(PipeTier tier) {
        return new ItemStack(ModItems.POWER_UPGRADES.get(tier).get());
    }

    @Test
    void powerRateWithoutUpgradesIsTheBaseRate() {
        assertEquals(ModuleConfig.BASE_POWER_RATE, ModuleConfig.powerRate(List.of()));
    }

    @Test
    void powerRateAddsEachUpgradeBonus() {
        int expected = ModuleConfig.BASE_POWER_RATE
                + PipeTier.IRON.upgradeRateBonus() + PipeTier.GOLD.upgradeRateBonus();
        assertEquals(expected, ModuleConfig.powerRate(List.of(upgrade(PipeTier.IRON), upgrade(PipeTier.GOLD), ItemStack.EMPTY)));
    }

    @Test
    void powerRateIgnoresItemsThatAreNotUpgrades() {
        assertEquals(ModuleConfig.BASE_POWER_RATE, ModuleConfig.powerRate(List.of(new ItemStack(Items.DIRT))));
    }

    @Test
    void modsAreAddedInOrderWithoutDuplicates() {
        ItemStack module = module();
        assertTrue(ModuleConfig.addMod(module, "create"));
        assertTrue(ModuleConfig.addMod(module, "mekanism"));
        assertFalse(ModuleConfig.addMod(module, "create"));
        assertEquals(List.of("create", "mekanism"), ModuleConfig.mods(module));
    }

    @Test
    void removeModChecksTheIndexAndKeepsTheRest() {
        ItemStack module = module();
        ModuleConfig.addMod(module, "create");
        ModuleConfig.addMod(module, "mekanism");

        assertFalse(ModuleConfig.removeMod(module, -1));
        assertFalse(ModuleConfig.removeMod(module, 2));
        assertTrue(ModuleConfig.removeMod(module, 0));
        assertEquals(List.of("mekanism"), ModuleConfig.mods(module));
    }

    @Test
    void flagsDefaultToFalseAndCanBeToggled() {
        ItemStack module = module();
        assertFalse(ModuleConfig.flag(module, ModuleConfig.TOGGLE));

        ModuleConfig.setFlag(module, ModuleConfig.TOGGLE, true);
        assertTrue(ModuleConfig.flag(module, ModuleConfig.TOGGLE));
        assertFalse(ModuleConfig.flag(module, ModuleConfig.WAIT_FULL));

        ModuleConfig.setFlag(module, ModuleConfig.TOGGLE, false);
        assertFalse(ModuleConfig.flag(module, ModuleConfig.TOGGLE));
    }

    @Test
    void namespaceOfReadsTheItemsRegistryNamespace() {
        assertEquals("minecraft", ModuleConfig.namespaceOf(new ItemStack(Items.DIRT)));
        assertEquals("logicraft", ModuleConfig.namespaceOf(upgrade(PipeTier.IRON)));
    }

    @Test
    void providerModulesHaveNoConfigScreen() {
        for (ModuleType type : ModuleType.values()) {
            boolean none = type == ModuleType.PROVIDER || type == ModuleType.FLUID_PROVIDER;
            assertEquals(!none, ModuleConfig.isConfigurable(type), type.name());
        }
    }

    @Test
    void liveHandlerWritesChangesBackToTheModuleItem() {
        ItemStack module = module();
        int[] changes = {0};
        ItemStackHandler handler = ModuleConfig.handler(module, ModuleConfig.FILTERS, ModuleConfig.FILTER_SLOTS,
                RegistryAccess.EMPTY, () -> changes[0]++);

        handler.setStackInSlot(0, new ItemStack(Items.DIRT, 5));

        assertEquals(1, changes[0]);
        List<ItemStack> saved = ModuleConfig.read(module, ModuleConfig.FILTERS, ModuleConfig.FILTER_SLOTS, RegistryAccess.EMPTY);
        assertEquals(ModuleConfig.FILTER_SLOTS, saved.size());
        assertEquals(Items.DIRT, saved.get(0).getItem());
        assertEquals(5, saved.get(0).getCount());
        assertTrue(saved.get(1).isEmpty());
    }

    @Test
    void fluidModuleFilterPicksFluidsByTheirContainer() {
        ItemStack module = module();
        FluidStack water = new FluidStack(Fluids.WATER, 1000);
        FluidStack lava = new FluidStack(Fluids.LAVA, 1000);
        assertTrue(ModuleConfig.fluidAllowed(module, lava, RegistryAccess.EMPTY));

        ModuleConfig.handler(module, ModuleConfig.FILTERS, ModuleConfig.FILTER_SLOTS, RegistryAccess.EMPTY, () -> { })
                .setStackInSlot(0, new ItemStack(Items.WATER_BUCKET));

        assertTrue(ModuleConfig.fluidAllowed(module, water, RegistryAccess.EMPTY));
        assertFalse(ModuleConfig.fluidAllowed(module, lava, RegistryAccess.EMPTY));
        ModuleConfig.setFlag(module, ModuleConfig.TOGGLE, true);
        assertFalse(ModuleConfig.fluidAllowed(module, water, RegistryAccess.EMPTY));
        assertTrue(ModuleConfig.fluidAllowed(module, lava, RegistryAccess.EMPTY));
    }
}
