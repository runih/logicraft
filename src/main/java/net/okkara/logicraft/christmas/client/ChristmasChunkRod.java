package net.okkara.logicraft.christmas.client;

import net.okkara.logicraft.christmas.ChristmasTheme;

/** Recolours the Chunk Rod's falling-glyph borders from matrix green to a Christmas red-and-green, with snowflakes for glyphs. */
public final class ChristmasChunkRod {

    private static final String[] SNOW_GLYPHS = {"*", "*", "\u2744", "\u00B7", "+", "*"};
    private static final int[] GREEN = {30, 175, 60};
    private static final int[] RED = {225, 35, 45};

    private ChristmasChunkRod() {
    }

    public static boolean active() {
        return ChristmasTheme.active();
    }

    /** The glyph to draw instead of {@code original} while the theme is active. */
    public static String glyph(String original, int hash) {
        return active() ? SNOW_GLYPHS[Math.floorMod(hash, SNOW_GLYPHS.length)] : original;
    }

    /** Maps a matrix-coloured pixel at height {@code y} to green low down and red high up; the bright parts stay near white. */
    public static int[] tint(int r, int g, int b, float y) {
        float t = Math.max(0F, Math.min(1F, (y + 6F) / 24F));
        float lum = (r + g + b) / (3F * 255F);
        float white = Math.max(0F, Math.min(1F, (lum - 0.6F) / 0.4F));
        int[] out = new int[3];
        for (int i = 0; i < 3; i++) {
            float base = GREEN[i] + (RED[i] - GREEN[i]) * t;
            out[i] = Math.round(base + (255 - base) * white);
        }
        return out;
    }

    /** {@link #tint(int, int, int, float)} for a packed ARGB colour; the alpha is kept. */
    public static int tintArgb(int argb, float y) {
        int[] c = tint(argb >> 16 & 0xFF, argb >> 8 & 0xFF, argb & 0xFF, y);
        return argb & 0xFF000000 | c[0] << 16 | c[1] << 8 | c[2];
    }
}
