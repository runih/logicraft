package net.okkara.logicraft.menu;

import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.okkara.logicraft.blockentity.crafting.AutocrafterBlockEntity;

/**
 * One cell of the Autocrafter's grid: frozen entirely (no placing, no picking up) while the recipe
 * is locked — see {@code AutocrafterBlockEntity#isLocked} — and while unlocked, it only accepts an
 * item matching this slot's remembered {@code slotTemplate} entry, or anything at all if that
 * slot's pattern hasn't been decided yet. Same "only ingredients belonging to the active recipe"
 * rule {@code AutocrafterItemHandler} already enforces for a pipe's automatic refills, just applied
 * to the player's own manual placement here. Capped at a single item regardless of the item's own
 * stack size — the grid is meant to be fed one at a time by a Crafting Pipe/Module, not stockpiled.
 */
public class AutocrafterGridSlot extends Slot {

    private final AutocrafterBlockEntity autocrafter;

    public AutocrafterGridSlot(Container container, int index, int x, int y, AutocrafterBlockEntity autocrafter) {
        super(container, index, x, y);
        this.autocrafter = autocrafter;
    }

    @Override
    public boolean mayPlace(ItemStack stack) {
        if (autocrafter.isLocked()) {
            return false;
        }
        ItemStack template = autocrafter.slotTemplate().get(getContainerSlot());
        return template.isEmpty() || ItemStack.isSameItemSameComponents(template, stack);
    }

    @Override
    public boolean mayPickup(Player player) {
        return !autocrafter.isLocked();
    }

    @Override
    public int getMaxStackSize(ItemStack stack) {
        return 1;
    }
}
