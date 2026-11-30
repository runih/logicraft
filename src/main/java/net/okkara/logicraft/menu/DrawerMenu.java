package net.okkara.logicraft.menu;

import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

/** A menu with a drawer on its right side that can be slid shut. The open state is remembered on the item. */
public interface DrawerMenu {

    String OPEN_TAG = "DrawerOpen";

    boolean isDrawerOpen();

    /** Client only: the screen hides the slots in the drawer while it is sliding or shut. */
    void setDrawerSlotsVisible(boolean visible);

    static boolean readOpen(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        return data == null || !data.contains(OPEN_TAG) || data.copyTag().getBoolean(OPEN_TAG);
    }

    static void writeOpen(ItemStack stack, boolean open) {
        stack.update(DataComponents.CUSTOM_DATA, CustomData.EMPTY, data -> data.update(tag -> tag.putBoolean(OPEN_TAG, open)));
    }
}
