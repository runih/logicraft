package net.okkara.logicraft.menu;

import net.minecraft.world.item.ItemStack;

/** What the Logistics Tablet's card dock needs to know, whichever window (vault or crafting grid) it sits beside. */
public interface TabletDockView {

    int cardCount();

    ItemStack card(int index);

    int activeCard();

    ItemStack signalKey();

    boolean signalOn();

    /** Whether the active card currently reaches its block. */
    boolean online();

    /** Names the card in a slot; blank clears it. */
    void renameCard(int index, String name);
}
