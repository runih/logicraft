package net.okkara.logicraft.blockentity.fabricator;

/**
 * Timing of the Pipe Fabricator's assembly animation, shared by the server (which plays the sounds
 * and sparks on the beat) and the client renderer (which draws the moving parts), so the two can
 * never drift apart. Everything is expressed as a fraction of the whole craft, 0.0 to 1.0.
 */
public final class FabricatorAnimation {

    /** How long a craft takes from pressing Create until the result lands in the output slot. */
    public static final int DURATION_TICKS = 40;

    /** Cheap recipes take {@link #DURATION_TICKS}; beyond that a craft takes cost squared over this many ticks, so more power takes disproportionately more time (2000 RF is about 10 minutes). */
    public static final int RF_SQUARED_PER_TICK = 333;

    public static int durationFor(int rfCost) {
        return (int) Math.max(DURATION_TICKS, (long) rfCost * rfCost / RF_SQUARED_PER_TICK);
    }

    /** The ingredients fly into the middle and merge into the pipe until this point. */
    public static final float ASSEMBLE_END = 0.45F;

    /** The moments the press hits the pipe, as fractions of the craft. */
    public static final float[] STROKES = {0.5F, 0.7F, 0.9F};

    /** How long the press takes to come down onto the pipe (and again to go back up), as a fraction of the craft. */
    public static final float STROKE_HALF_WIDTH = 0.06F;

    /** How far down the press is at {@code progress}: 0 = resting up, 1 = pressing on the pipe. */
    public static float pressDepth(float progress) {
        float depth = 0F;
        for (float stroke : STROKES) {
            float distance = Math.abs(progress - stroke) / STROKE_HALF_WIDTH;
            depth = Math.max(depth, 1F - distance);
        }
        return Math.max(0F, depth);
    }

    /** The Module Fabricator's laser traces this many rows across the module between {@link #ASSEMBLE_END} and the end. */
    public static final int LASER_ROWS = 4;

    /** How far through the laser's sweep the craft is: 0 before it starts, 1 at the end. */
    public static float laserSweep(float progress) {
        return Math.max(0F, Math.min(1F, (progress - ASSEMBLE_END) / (1F - ASSEMBLE_END)));
    }

    /**
     * Where the laser is aimed on the module's surface during its sweep, each as -0.5 to 0.5 across it:
     * {@code [x, z]}. It zig-zags along the rows from one side to the other.
     */
    public static float[] laserSpot(float progress) {
        float scan = laserSweep(progress) * LASER_ROWS;
        int row = Math.min((int) scan, LASER_ROWS - 1);
        float along = scan - row;
        float x = (row % 2 == 0 ? along : 1F - along) - 0.5F;
        float z = scan / LASER_ROWS - 0.5F;
        return new float[]{x, z};
    }

    /** Whether the press hits the pipe on exactly this tick of the craft. */
    public static boolean isStrokeTick(int elapsedTicks, int durationTicks) {
        for (float stroke : STROKES) {
            if (Math.round(stroke * durationTicks) == elapsedTicks) {
                return true;
            }
        }
        return false;
    }

    private FabricatorAnimation() {
    }
}
