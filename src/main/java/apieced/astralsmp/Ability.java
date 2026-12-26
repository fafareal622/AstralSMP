package apieced.astralsmp;

/** Every star has these two. Primary is the swap hands key, secondary is sneak + swap hands. */
public enum Ability {
    PRIMARY, SECONDARY;

    /** Null if the name isn't an ability. */
    public static Ability parse(String name) {
        for (Ability ability : values()) {
            if (ability.name().equalsIgnoreCase(name)) return ability;
        }
        return null;
    }
}
