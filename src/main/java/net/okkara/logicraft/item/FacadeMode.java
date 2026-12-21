package net.okkara.logicraft.item;

import net.minecraft.network.chat.Component;
import net.minecraft.util.StringRepresentable;

import javax.annotation.Nullable;

/** How a facade sits on a pipe side; chosen in the Facade Fabricator and stored on the facade item. */
public enum FacadeMode implements StringRepresentable {
    /** A plain panel over the side; the pipe stays connected. */
    COVER("cover", false),
    /** A panel that also closes the side, so nothing links across it, like a Pipe Plug. */
    SEAL("seal", true),
    /** A frame around a hole the pipe's arm shows through; the pipe stays connected. */
    OPEN("open", false);

    private final String name;
    private final boolean sealed;

    FacadeMode(String name, boolean sealed) {
        this.name = name;
        this.sealed = sealed;
    }

    @Override
    public String getSerializedName() {
        return name;
    }

    /** Whether a facade in this mode blocks links across its side. */
    public boolean seals() {
        return sealed;
    }

    public boolean hasHole() {
        return this == OPEN;
    }

    public Component displayName() {
        return Component.translatable("facade_mode.logicraft." + name);
    }

    public Component description() {
        return Component.translatable("facade_mode.logicraft." + name + ".description");
    }

    /** The mode saved under {@code name}, or {@link #COVER} for an unknown or missing one. */
    public static FacadeMode byName(@Nullable String name) {
        for (FacadeMode mode : values()) {
            if (mode.name.equals(name)) {
                return mode;
            }
        }
        return COVER;
    }
}
