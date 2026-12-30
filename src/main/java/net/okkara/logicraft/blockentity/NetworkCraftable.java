package net.okkara.logicraft.blockentity;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.items.IItemHandler;

import javax.annotation.Nullable;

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

    /**
     * True while this crafter has nothing configured and nothing left to hand over, so the
     * Crafting pipe/module attached to it should treat it as if it weren't there at all — it
     * advertises no recipe, requests no ingredients and takes part in no build order. The default,
     * false, suits crafters that a pipe itself configures (they'd otherwise never get a pattern).
     */
    default boolean isIdleAndEmpty() {
        return false;
    }

    /**
     * The separate things this crafter can be asked to make. Most crafters have exactly one (themselves,
     * set up with a single pattern); a Fabricator can build any recipe it knows, so it returns one
     * view per recipe — each with its own result, ingredients and build orders — which the network
     * lists, plans and orders from independently. Only one of them can use the machine at a time.
     */
    default List<NetworkCraftable> variants() {
        return List.of(this);
    }

    /** Item types (and how many more units) the current pattern still needs to complete — empty if nothing's missing or no pattern is set. */
    Map<Item, Integer> pendingIngredientNeed();

    /** Where a Crafting Pipe/Module should deliver pulled ingredients — the Improved Crafting Grid's buffer, or a Fabricator's grid+output handler. */
    IItemHandler ingredientInputHandler();

    /** Runs a craft right now if everything lines up (full pattern present, enough RF where that applies, room for the result); a silent no-op otherwise. */
    void autoCraftTick();

    /**
     * The item the current pattern is set up to produce, independent of whether the ingredients to
     * actually make it are on hand right now — what {@link
     * net.okkara.logicraft.logistics.LogisticsNetwork#aggregatedInventory()} surfaces (at whatever
     * real stock happens to exist, possibly zero) so a Request pipe's browse panel can list it as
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

    /**
     * What one craft of the current pattern consumes, per item type. Together with {@link
     * #suppliesNetwork()} this is what lets {@code CraftingPlanner} treat this as a producer in a
     * multi-step build order. Empty if nothing's set up or this implementation can't be planned through.
     */
    default Map<Item, Integer> recipeIngredients() {
        return Map.of();
    }

    /** What's already sitting in the ingredient buffer, per item type — counted as available by the planner. */
    default Map<Item, Integer> stagedIngredients() {
        return Map.of();
    }

    /** Whether finished results end up as network supply, i.e. whether the planner may count on this to make an ingredient for something else. */
    default boolean suppliesNetwork() {
        return true;
    }

    /**
     * The inventory holding only finished results, when it's separate from the ingredient buffer —
     * so the network's stock count never mistakes ingredients waiting in a grid for finished goods.
     * {@code null} means the whole attached inventory counts.
     */
    @Nullable
    default IItemHandler outputInventory() {
        return null;
    }

    /**
     * True when the Crafting pipe/module should keep this one's ingredients stocked on its own,
     * rather than only while something wants what it makes — for a crafter that's triggered some
     * other way than by network demand (a player's right-click, or its own timer).
     */
    default boolean keepsGridStocked() {
        return false;
    }

    /**
     * The ingredients currently sitting in the grid, exposed extractably — what the Crafting
     * pipe/module sends back into the network once nothing wants this crafter's result any more.
     * {@code null} where that doesn't apply (the default).
     */
    @Nullable
    default IItemHandler returnableIngredients() {
        return null;
    }

    /** Whether the Crafting pipe/module may stock several crafts' worth of ingredients in its own buffer and feed them in as the grid empties. */
    default boolean usesPipeBuffer() {
        return false;
    }

    /** Called by the Crafting pipe/module when it can't supply what a waiting player is after; ends that wait and tells them why. */
    default void failManualRequest(Component message) {
    }

    /**
     * Records that a build order started at {@code source} wants {@code units} more of this
     * pattern's result made, until {@code expiresAtGameTime} — the crafter counts down what it
     * makes against it, and only asks for ingredients while an order has anything left. A no-op by default.
     */
    default void setPlannedOutput(BlockPos source, int units, long expiresAtGameTime) {
    }

    /**
     * Hands this crafter the 3x3 pattern (row-major, 9 stacks, empty = unused) a Crafting Pipe is
     * configured with, so it reproduces that instead of whatever it was last set up with by hand.
     * Called repeatedly by the pipe, so it must be idempotent. A no-op by default — implementations
     * whose pattern comes from somewhere else (a Fabricator's selected recipe) ignore it.
     */
    default void applyPattern(List<ItemStack> grid) {
    }

    /** Drops every build order steering this crafter, whoever placed it — a manual reset from a Crafting pipe's Contents tab. A no-op by default. */
    default void clearPlannedOutputs() {
    }

    /**
     * Ingredients sitting in the crafter that a manual reset may pull back out, extractable. Unlike
     * {@link #returnableIngredients} this is never used automatically, so it may include a half-assembled
     * grid. Defaults to {@link #returnableIngredients}.
     */
    @Nullable
    default IItemHandler resettableIngredients() {
        return returnableIngredients();
    }

    /** What this crafter is doing about its recipe right now; server side only. {@link CraftActivity#UNKNOWN} where it can't tell. */
    default CraftActivity craftActivity() {
        return CraftActivity.UNKNOWN;
    }

    /** How many of this crafter's result are being made right now: their ingredients are already spent, but the product hasn't come out yet. */
    default int unitsInProgress() {
        return 0;
    }

    /** The most still left to make on any unexpired {@link #setPlannedOutput} order; 0 when nothing's asking. */
    default int plannedOutput(long gameTime) {
        return 0;
    }
}
