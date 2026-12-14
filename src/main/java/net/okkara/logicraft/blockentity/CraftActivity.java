package net.okkara.logicraft.blockentity;

/**
 * What a crafter is doing about its recipe right now, for the Requests tab: is the craft moving,
 * waiting for something, or stuck. Declared from least to most "alive" so that, when several
 * crafters make the same item, the highest ordinal is the one that tells how the request is doing.
 */
public enum CraftActivity {
    /** This kind of crafter can't tell. */
    UNKNOWN,
    /** A finished craft can't be delivered because the output is full. */
    OUTPUT_BLOCKED,
    /** The attached network doesn't hold the RF for the next craft. */
    WAITING_POWER,
    /** The next craft is missing ingredients. */
    WAITING_INGREDIENTS,
    /** Nothing in the way, but nothing running either: queued, or about to start. */
    IDLE,
    /** A craft is running. */
    WORKING;

    /** True for the states where the craft is stuck until something outside changes. */
    public boolean isStalled() {
        return this == OUTPUT_BLOCKED || this == WAITING_POWER || this == WAITING_INGREDIENTS;
    }
}
