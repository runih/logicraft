package net.okkara.logicraft.blockentity.crafting;

/** Where an Autocrafter's finished craft goes, and what triggers it. Cycled by the GUI button. */
public enum AutocrafterOutputMode {
    /** A Crafting pipe/module triggers the craft; the result goes into the pipe network. */
    NETWORK("network"),
    /** Only a right-click crafts, handing the result straight to the player. */
    COLLECT("collect"),
    /** Crafts by itself whenever the grid is fully stocked and drops the result below the block. */
    DROP("drop");

    private final String id;

    AutocrafterOutputMode(String id) {
        this.id = id;
    }

    public String id() {
        return id;
    }

    public AutocrafterOutputMode next() {
        AutocrafterOutputMode[] all = values();
        return all[(ordinal() + 1) % all.length];
    }

    public static AutocrafterOutputMode byOrdinal(int ordinal) {
        AutocrafterOutputMode[] all = values();
        return ordinal >= 0 && ordinal < all.length ? all[ordinal] : NETWORK;
    }
}
