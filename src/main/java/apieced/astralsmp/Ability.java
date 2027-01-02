package apieced.astralsmp;

/** Primary is the swap hands key, secondary is sneak + swap hands. The Ocean, Fire and Blood stars also have a tertiary. */
public enum Ability {
    PRIMARY, SECONDARY, TERTIARY;

    /** Null if the name isn't an ability. */
    public static Ability parse(String name) {
        for (Ability ability : values()) {
            if (ability.name().equalsIgnoreCase(name)) return ability;
        }
        return null;
    }
}
