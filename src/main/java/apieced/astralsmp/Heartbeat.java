package apieced.astralsmp;

/** The rhythm of a player being watched: a strong beat, a softer one, then a pause. */
public final class Heartbeat {
    public static final int PERIOD = 20, SECOND = 6;
    private static final double[] BEAT = {1, 1, 0.6, 0.3, 0.1};
    private static final double ZOOM = 0.2;

    private Heartbeat() {}

    /** How hard the heart is beating, from 0 to 1, this many ticks after it started. */
    public static double strength(int tick) {
        int at = Math.floorMod(tick, PERIOD);
        if (at < BEAT.length) return BEAT[at];
        return at >= SECOND && at < SECOND + BEAT.length ? 0.65 * BEAT[at - SECOND] : 0;
    }

    /**
     * The walk speed to tell the player's game about. It widens or narrows the view by comparing real
     * speed with this, so a higher number zooms in. A full beat is a zoom of a tenth.
     */
    public static float walkSpeed(float normal, double strength) {
        return (float) Math.clamp(normal / (1 - ZOOM * strength), -1, 1);
    }
}
