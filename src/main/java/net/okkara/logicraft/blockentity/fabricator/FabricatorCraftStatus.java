package net.okkara.logicraft.blockentity.fabricator;

/** Why the Create button is, or isn't, available — the screen turns each reason into a tooltip. */
public enum FabricatorCraftStatus {
    NO_RECIPE,
    BUSY,
    MISSING_INGREDIENTS,
    NOT_ENOUGH_ENERGY,
    OUTPUT_BLOCKED,
    READY
}
