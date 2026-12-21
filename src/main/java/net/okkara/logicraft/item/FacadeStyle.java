package net.okkara.logicraft.item;

import net.minecraft.network.chat.Component;
import net.minecraft.util.StringRepresentable;

import javax.annotation.Nullable;

/** How the socket of an {@link FacadeMode#OPEN} facade is dressed up where the pipe passes through; square, to match the pipes. */
public enum FacadeStyle implements StringRepresentable {
    /** Just the hole, its walls lined with the trim material. */
    PLAIN("plain", 0),
    /** One trim ring around the hole. */
    BORDERED("bordered", 1),
    /** Two trim rings stepping out from the hole. */
    STEPPED("stepped", 2),
    /** A raised square collar like the one a pipe wears where it connects to a storage vault. */
    CONNECTOR("connector", 0);

    private final String name;
    private final int rings;

    FacadeStyle(String name, int rings) {
        this.name = name;
        this.rings = rings;
    }

    @Override
    public String getSerializedName() {
        return name;
    }

    public int rings() {
        return rings;
    }

    public Component displayName() {
        return Component.translatable("facade_style.logicraft." + name);
    }

    public FacadeStyle next() {
        return values()[(ordinal() + 1) % values().length];
    }

    public static FacadeStyle byName(@Nullable String name) {
        for (FacadeStyle style : values()) {
            if (style.name.equals(name)) {
                return style;
            }
        }
        return PLAIN;
    }
}
