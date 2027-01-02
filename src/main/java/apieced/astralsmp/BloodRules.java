package apieced.astralsmp;

/** The Blood star's timing and sums. */
final class BloodRules {
    /** An ability in use takes 1% every this many ticks, which is 5% a second. */
    static final int DRAIN_TICKS = 4;
    /** Ticks the bar takes to glow at its brightest once blood has arrived. */
    static final int RISE = 12;
    /** When sneaking catches the blood, in ticks since the bar began to glow, and when it is too early to count as a try. */
    static final int CATCH_FROM = RISE - 3, CATCH_UNTIL = RISE + 7, TRY_FROM = RISE - 6;

    enum Try { NOTHING, MISSED, CAUGHT }

    private BloodRules() {}

    /** What sneaking does this many ticks after the bar began to glow. */
    static Try judge(int seen) {
        if (seen < TRY_FROM) return Try.NOTHING;
        return seen >= CATCH_FROM && seen <= CATCH_UNTIL ? Try.CAUGHT : Try.MISSED;
    }

    /** How bright the bar is this many ticks after it began to glow, from 0 to 1. */
    static double glow(int age) {
        double t = Math.clamp(age / (double) RISE, 0, 1);
        return t * t * (3 - 2 * t);
    }

    /** Health taken for this many hearts. It always leaves at least one heart. */
    static double stolen(int hearts, double maxHealth) {
        return Math.clamp(Math.floor(maxHealth) - 2, 0, hearts * 2);
    }
}
