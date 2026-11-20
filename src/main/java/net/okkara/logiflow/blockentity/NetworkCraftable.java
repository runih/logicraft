package net.okkara.logiflow.blockentity;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandler;

import java.util.List;
import java.util.Map;

/**
 * Implemented by {@code ImprovedCraftingGridBlockEntity} and {@code AbstractFabricatorBlockEntity}
 * — anything a Crafting Pipe or Crafting Module can drive. That pipe/module is the only thing that
 * ever calls these: without one attached, both blocks still work exactly as before (manual
 * placement, manual/redstone-triggered crafting), since nothing else in the mod reaches for this
 * interface. The "pattern" each block is currently set up to reproduce is read from whatever it
 * already tracks for its existing manual workflow (the Improved Crafting Grid's own grid contents;
 * a Fabricator's selected recipe) — this interface doesn't introduce a separate configuration step.
 */
public interface NetworkCraftable {

    /** Item types (and how many more units) the current pattern still needs to complete — empty if nothing's missing or no pattern is set. */
    Map<Item, Integer> pendingIngredientNeed();

    /** Where a Crafting Pipe/Module should deliver pulled ingredients — the Improved Crafting Grid's buffer, or a Fabricator's grid+output handler. */
    IItemHandler ingredientInputHandler();

    /** Runs a craft right now if everything lines up (full pattern present, enough RF where that applies, room for the result); a silent no-op otherwise. */
    void autoCraftTick();

    /**
     * The item the current pattern is set up to produce, independent of whether the ingredients to
     * actually make it are on hand right now — what {@link
     * net.okkara.logiflow.logistics.LogisticsNetwork#aggregatedInventory()} surfaces (at whatever
     * real stock happens to exist, possibly zero) so a Withdraw pipe's browse panel can list it as
     * requestable even while the network's still empty-handed. {@link ItemStack#EMPTY} if nothing's
     * been set up to build, or this implementation doesn't support being discovered this way.
     */
    default ItemStack displayedResult() {
        return ItemStack.EMPTY;
    }

    /**
     * The distinct ingredient types (one representative stack each, count meaningless) the current
     * pattern is built from — purely for display, in a network-wide "if you put this in, this is
     * what comes out" recipes panel ({@code LogisticsNetwork#knownRecipes()}). Empty if nothing's
     * set up, or this implementation has nothing meaningful to show.
     */
    default List<ItemStack> displayedIngredients() {
        return List.of();
    }
}
