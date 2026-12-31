package apieced.astralsmp;

/** The segment sweeping back and forth on the Velocity bar. Everyone's moves in step with the server clock. */
public final class Sweep {
    // These must match velocity.rs in pack-builder
    public static final int STEPS = 16;
    private static final int TRACK_LEFT = 10, TRACK_WIDTH = 162, SEGMENT = 32, LINE_LEFT = 90, LINE_RIGHT = 92;
    /** Ticks for the segment to cross once. Lower is faster. */
    private static final int CROSS_TICKS = 12;

    private Sweep() {}

    public static int step(int tick) {
        int phase = Math.floorMod(tick, CROSS_TICKS * 2);
        int along = phase <= CROSS_TICKS ? phase : CROSS_TICKS * 2 - phase;
        return (int) Math.round(along * (STEPS - 1) / (double) CROSS_TICKS);
    }

    /** Whether the segment is over the line in the middle. */
    public static boolean touching(int tick) {
        int left = TRACK_LEFT + (int) Math.rint(step(tick) * (TRACK_WIDTH - SEGMENT) / (double) (STEPS - 1));
        return left <= LINE_RIGHT && left + SEGMENT - 1 >= LINE_LEFT;
    }

    /**
     * Whether a hit arriving now was on time. The player saw an older bar, so this looks
     * back by their ping (up to half a second), and allows one tick either way.
     */
    public static boolean onTime(int now, int pingMillis) {
        int delay = Math.clamp(Math.round(pingMillis / 50f), 0, 10);
        return touching(now - delay) || touching(now - delay - 1);
    }
}
