package apieced.astralsmp;

import java.util.UUID;

/** One player's Ocean combo: five stages, then flow state. Times are server ticks. */
public class Combo {
    // These must match ocean.rs in pack-builder
    public static final int STAGES = 5, FRAMES = 10, LEVELS = 30, PHASES = 8;
    /** The combo is counted in half stages, so that a hit can be worth one and a half. */
    public static final int FULL = STAGES * 2, HALF_FRAMES = FRAMES / 2;

    private UUID target;
    private int stage, risenFrom, riseStart = -FRAMES - 1, flashUntil, flowEnd, flowTicks;
    private boolean flow;

    /** Moves the bar up. Hitting someone new starts over. Returns true if this starts flow state. */
    public boolean hit(UUID victim, int amount, int now, int flowTicks) {
        if (flow) return false;
        int before = stage;
        stage = Math.min(FULL, (victim.equals(target) ? before : 0) + amount);
        target = victim;
        risenFrom = Math.min(before, stage);
        riseStart = stage > before ? now : now - FRAMES;
        if (stage < FULL) return false;
        flow = true;
        this.flowTicks = flowTicks;
        flowEnd = now + FRAMES + flowTicks; // the bar finishes filling first
        return true;
    }

    /** Goes straight to flow state, or starts its time again. */
    public void startFlow(int now, int flowTicks) {
        this.flowTicks = flowTicks;
        if (flow) {
            flowEnd = now + flowTicks;
            return;
        }
        risenFrom = stage;
        stage = FULL;
        riseStart = now;
        flow = true;
        flowEnd = now + FRAMES + flowTicks;
    }

    /** Being hit by your target ends the combo, unless you're in flow. Returns true if it did. */
    public boolean struckBy(UUID attacker) {
        if (flow || stage == 0 || !attacker.equals(target)) return false;
        stage = 0;
        target = null;
        riseStart = -FRAMES - 1;
        return true;
    }

    public void flash(int now) {
        flashUntil = now + 4;
    }

    public boolean inFlow() {
        return flow;
    }

    public boolean flowOver(int now) {
        return flow && now >= flowEnd;
    }

    public int stage() {
        return stage;
    }

    /** Whether the bar looks different from the last tick. */
    public boolean changed(int now) {
        return now - riseStart <= FRAMES || (flow && now % 2 == 0) || now == flashUntil;
    }

    /** Which image of the bar to show: resting, flashing, rising, then the flow frames. */
    public int glyph(int now) {
        if (now - riseStart < FRAMES) {
            return 2 * (FULL + 1) + risenFrom * HALF_FRAMES + (now - riseStart) * (stage - risenFrom) / 2;
        }
        boolean flash = now < flashUntil;
        if (!flow) return flash ? FULL + 1 + stage : stage;
        int level = Math.clamp((int) Math.ceil((flowEnd - now) * (double) LEVELS / flowTicks), 1, LEVELS);
        int first = 2 * (FULL + 1) + FULL * HALF_FRAMES;
        return flash ? first + LEVELS * PHASES + level - 1 : first + (level - 1) * PHASES + now / 2 % PHASES;
    }
}
