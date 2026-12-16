package net.okkara.logicraft.menu;

import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.okkara.logicraft.blockentity.crafting.ImprovedCraftingGridBlockEntity;

/**
 * One cell of the Improved Crafting Grid. It shows what the cell crafts with — a real item placed
 * there, or else the phantom pattern item — but only the real item can ever be placed or taken;
 * the menu handles every click on it (see {@code ImprovedCraftingGridMenu#clicked}).
 */
final class GridCellSlot extends Slot {

    private static final SimpleContainer UNUSED = new SimpleContainer(0);

    private final ImprovedCraftingGridBlockEntity terminal;
    private final int cell;

    GridCellSlot(ImprovedCraftingGridBlockEntity terminal, int cell, int x, int y) {
        super(UNUSED, cell, x, y);
        this.terminal = terminal;
        this.cell = cell;
    }

    @Override
    public ItemStack getItem() {
        ItemStack real = terminal.realGrid().get(cell);
        // The real stack keeps its count so the screen can draw it; effectiveGrid() holds a single-item copy for recipe matching.
        return real.isEmpty() ? terminal.effectiveGrid().get(cell) : real;
    }

    /** True so the screen lets a drag run over the cell; the menu does the placing itself. */
    @Override
    public boolean mayPlace(ItemStack stack) {
        return true;
    }

    /**
     * Only a real item counts: the drag check refuses a cell that "has an item" of another kind,
     * and the phantom pattern item must not block dropping a real one onto it.
     */
    @Override
    public boolean hasItem() {
        return !terminal.realGrid().get(cell).isEmpty();
    }

    @Override
    public boolean mayPickup(Player player) {
        return false;
    }

    @Override
    public void set(ItemStack stack) {
    }
}
