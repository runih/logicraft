package net.okkara.logicraft.menu;

import net.minecraft.world.item.ItemStack;

/** What the Logistics Tablet's card dock needs to know, whichever window (vault or crafting grid) it sits beside. */
public interface TabletDockView {

    int cardCount();

    ItemStack card(int index);

    int activeCard();

    int signalCount();

    /** The Paired Signal Key in signal slot {@code index}, or empty. */
    ItemStack signalKey(int index);

    boolean signalOn(int index);

    /** Whether the active card currently reaches its block. */
    boolean online();

    /** Names the card or signal key in a container slot (cards first, then signal keys); blank clears it. */
    void renameCard(int index, String name);
}
