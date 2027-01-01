package apieced.astralsmp;

/** The Blood star's timing and sums. */
final class BloodRules {
    /** An ability in use takes 1% every this many ticks, which is 5% a second. */
    static final int DRAIN_TICKS = 4;
    /** Ticks blood takes to fall onto the bar. */
    static final int FALL = 20;
    /** When sneaking catches the blood, in ticks since it began to fall, and when it is too early to count as a try. */
    static final int CATCH_FROM = FALL - 3, CATCH_UNTIL = FALL + 7, TRY_FROM = FALL - 10;

    enum Try { NOTHING, MISSED, CAUGHT }

    private BloodRules() {}

    /** What sneaking does this many ticks after the blood began to fall. */
    static Try judge(int seen) {
        if (seen < TRY_FROM) return Try.NOTHING;
        return seen >= CATCH_FROM && seen <= CATCH_UNTIL ? Try.CAUGHT : Try.MISSED;
    }

    /** Health taken for this many hearts. It always leaves at least one heart. */
    static double stolen(int hearts, double maxHealth) {
        return Math.clamp(Math.floor(maxHealth) - 2, 0, hearts * 2);
    }
}
