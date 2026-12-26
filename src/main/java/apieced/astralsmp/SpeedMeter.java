package apieced.astralsmp;

/** One player's Velocity speed meter, from 0 (Speed I) to 1 (Speed III). */
public class SpeedMeter {
    /** After a timed hit the meter waits 2 seconds, so that reaching a third lasts long enough to use. */
    static final int HOLD_TICKS = 40;
    private static final double CLOSE = 1e-9;

    private double value;
    private int hold;
    private boolean flow;

    /** Adds a third. Returns true if this fills the meter and starts flow state. */
    public boolean boost() {
        if (flow) return false;
        value = Math.min(1, value + 1 / 3.0);
        hold = HOLD_TICKS;
        flow = value >= 1 - CLOSE;
        return flow;
    }

    /** Drains one tick. The arguments are how long a full meter lasts. Returns true if flow state just ended. */
    public boolean drain(int normalTicks, int flowTicks) {
        if (!flow && hold > 0) {
            hold--;
            return false;
        }
        value -= 1.0 / (flow ? flowTicks : normalTicks);
        if (value > CLOSE) return false;
        value = 0;
        boolean ended = flow;
        flow = false;
        return ended;
    }

    public double value() {
        return value;
    }

    public boolean inFlow() {
        return flow;
    }

    /** 0 to 2 for each third passed, or 3 for the whole of flow state. */
    public int tier() {
        if (flow) return 3;
        if (value >= 2 / 3.0 - CLOSE) return 2;
        return value >= 1 / 3.0 - CLOSE ? 1 : 0;
    }

    /** Extra speed on top of Speed I (+20%), so that a full meter equals Speed III (+60%). */
    public double speedBonus() {
        return value / 3;
    }
}
