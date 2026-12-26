package apieced.astralsmp;

import java.util.UUID;

/** One player's Ocean combo: five stages, then flow state. Times are server ticks. */
public class Combo {
    // These must match ocean.rs in pack-builder
    public static final int STAGES = 5, FRAMES = 10, LEVELS = 30, PHASES = 8;

    private UUID target;
    private int stage, risenFrom, riseStart = -FRAMES - 1, flashUntil, flowEnd, flowTicks;
    private boolean flow;

    /** Moves the bar up. Hitting someone new starts over. Returns true if this starts flow state. */
    public boolean hit(UUID victim, int amount, int now, int flowTicks) {
        if (flow) return false;
        int before = stage;
        stage = Math.min(STAGES, (victim.equals(target) ? before : 0) + amount);
        target = victim;
        risenFrom = Math.min(before, stage);
        riseStart = stage > before ? now : now - FRAMES;
        if (stage < STAGES) return false;
        flow = true;
        this.flowTicks = flowTicks;
        flowEnd = now + FRAMES + flowTicks; // the bar finishes filling first
        return true;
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

    /** Which image of the bar to show. */
    public int glyph(int now) {
        if (now - riseStart < FRAMES) {
            // A hit worth two stages plays both animations in the time of one
            return 12 + risenFrom * FRAMES + (now - riseStart) * (stage - risenFrom);
        }
        boolean flash = now < flashUntil;
        if (!flow) return flash ? STAGES + 1 + stage : stage;
        int level = Math.clamp((int) Math.ceil((flowEnd - now) * (double) LEVELS / flowTicks), 1, LEVELS);
        int first = 12 + STAGES * FRAMES;
        return flash ? first + LEVELS * PHASES + level - 1 : first + (level - 1) * PHASES + now / 2 % PHASES;
    }
}
