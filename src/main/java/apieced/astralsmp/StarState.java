package apieced.astralsmp;

/** How strong a star is, based on its stardust. */
public enum StarState {
    DEAD("Dead"), DYING("Dying"), LIGHTED("Lighted"), SHINING("Shining");

    public static final int MAX_DUST = 5;
    public final String display;

    StarState(String display) {
        this.display = display;
    }

    public static StarState of(int dust) {
        if (dust <= 0) return DEAD;
        if (dust == 1) return DYING;
        return dust <= 3 ? LIGHTED : SHINING;
    }
}
