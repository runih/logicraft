package net.okkara.logicraft.blockentity.fabricator;

import net.okkara.logicraft.blockentity.fabricator.FacadeFabricatorBlockEntity;

/**
 * Timing of the Facade Fabricator's saw, shared by the server (sounds and sparks on the beat) and the client
 * renderer, like {@link FabricatorAnimation}. A block {@link #BLOCK_SIZE} px wide is cut into {@link #SLICES}
 * slices by a blade that stops at each of the {@link #CUTS} boundaries; every slice peels off to the left once
 * it is cut. Positions are in sixteenths of a block, progress is a fraction of the whole craft.
 */
public final class FacadeFabricatorAnimation {

    public static final int SLICES = 6;
    public static final int CUTS = SLICES - 1;
    public static final float BLOCK_MIN_X = 5.5F;
    public static final float BLOCK_SIZE = 5F;
    public static final float SLICE_WIDTH = BLOCK_SIZE / SLICES;

    private static final float START_X = 3.2F;
    private static final float FIRST_ARRIVAL = 0.14F;
    private static final float CUT_PERIOD = 0.13F;
    private static final float HOLD = 0.05F;
    private static final float PEEL = 0.07F;
    private static final float SLICE_SPACING = 0.9F;
    private static final float FINISH_START = 0.88F;

    private FacadeFabricatorAnimation() {
    }

    /** Where the blade stands to cut boundary {@code cut}. */
    public static float boundaryX(int cut) {
        return BLOCK_MIN_X + (cut + 1) * SLICE_WIDTH;
    }

    private static float arrival(int cut) {
        return FIRST_ARRIVAL + cut * CUT_PERIOD;
    }

    public static int firstCutTick() {
        return Math.round(FIRST_ARRIVAL * FacadeFabricatorBlockEntity.CRAFT_TICKS);
    }

    public static int lastCutTick() {
        return Math.round((arrival(CUTS - 1) + PEEL) * FacadeFabricatorBlockEntity.CRAFT_TICKS);
    }

    private static float smooth(float t) {
        float c = Math.max(0F, Math.min(1F, t));
        return c * c * (3F - 2F * c);
    }

    /** The blade's x position: glides to each boundary, rests there while it cuts, then moves on. */
    public static float bladeX(float progress) {
        if (progress < arrival(0)) {
            return START_X + (boundaryX(0) - START_X) * smooth(progress / arrival(0));
        }
        for (int cut = 0; cut < CUTS - 1; cut++) {
            float leave = arrival(cut) + HOLD;
            if (progress < leave) {
                return boundaryX(cut);
            }
            if (progress < arrival(cut + 1)) {
                float t = smooth((progress - leave) / (arrival(cut + 1) - leave));
                return boundaryX(cut) + (boundaryX(cut + 1) - boundaryX(cut)) * t;
            }
        }
        return boundaryX(CUTS - 1);
    }

    /** How far, in px, slice {@code slice} has moved to the left; the last slice is never cut off. */
    public static float sliceOffset(int slice, float progress) {
        if (slice >= CUTS) {
            return 0F;
        }
        float peeled = smooth((progress - arrival(slice)) / PEEL);
        return -peeled * SLICE_SPACING * (CUTS - slice);
    }

    /** 1 while the slices are whole, falling to 0 as they dissolve into facade items at the very end. */
    public static float sliceScale(float progress) {
        return 1F - smooth((progress - FINISH_START) / (1F - FINISH_START));
    }

    /** How far the blade has lifted away at the end, 0..1. */
    public static float bladeLift(float progress) {
        return smooth((progress - arrival(CUTS - 1) - HOLD) / 0.15F);
    }

    /** The blade is on the block, and so makes noise and sparks, from the first cut to the last. */
    public static boolean isCutting(float progress) {
        return progress >= arrival(0) - 0.02F && progress < arrival(CUTS - 1) + PEEL;
    }
}
