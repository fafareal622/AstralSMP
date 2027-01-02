package apieced.astralsmp;

/** One player's Void bar, from 0 to 1. {@code shown} is what the bar displays while it catches up. */
public class VoidMeter {
    private static final double CLOSE = 1e-9;
    private double value, shown;

    public void add(double amount) {
        value = Math.min(1, value + amount);
    }

    public void spend(double amount) {
        value = Math.max(0, value - amount);
    }

    /** 0 below 30%, then 1 (field), 2 (from 65%, cosmic force) or 3 (full, black hole). */
    public int tier() {
        if (value >= 1 - CLOSE) return 3;
        if (value >= 0.65 - CLOSE) return 2;
        return value >= 0.30 - CLOSE ? 1 : 0;
    }

    public void tick() {
        shown = shown < value ? Math.min(value, shown + 0.01) : Math.max(value, shown - 0.035);
    }

    public double value() {
        return value;
    }

    public double shown() {
        return shown;
    }

    public boolean draining() {
        return shown > value + CLOSE;
    }
}
