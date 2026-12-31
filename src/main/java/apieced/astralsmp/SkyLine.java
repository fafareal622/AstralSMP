package apieced.astralsmp;

/**
 * Points going up into the sky. They are evenly spaced at first, then further apart the higher they
 * are, because distance hides the gaps. That is what makes light this tall possible with particles.
 *
 * @param step blocks between points near the ground
 * @param even how many points have that spacing
 */
record SkyLine(double step, int even) {
    /** Minecraft doesn't send particles to players further away than this. */
    static final int TOP = 512;

    double height(int point) {
        return point < even ? point * step : even * step * Math.exp((point - even) / (double) even);
    }

    int points() {
        return even + (int) (even * Math.log(TOP / (even * step)));
    }
}
