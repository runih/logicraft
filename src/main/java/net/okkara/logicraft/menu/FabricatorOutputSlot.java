package net.okkara.logicraft.menu;

import net.minecraft.world.Container;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * Output-only — a plain accumulator a finished craft lands in (see {@code
 * AbstractFabricatorBlockEntity#tryAutoCraft}), the same shape as a furnace's output slot. Unlike
 * the old click-to-craft design, taking from this slot has no side effect of its own: crafting
 * itself already happened, triggered by a redstone pulse, before anything showed up here.
 */
final class FabricatorOutputSlot extends Slot {

    FabricatorOutputSlot(Container container, int slot, int x, int y) {
        super(container, slot, x, y);
    }

    @Override
    public boolean mayPlace(ItemStack stack) {
        return false;
    }
}
