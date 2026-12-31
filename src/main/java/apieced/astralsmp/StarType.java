package apieced.astralsmp;

import org.bukkit.Color;

/** Add new stars here, then create their class in {@link Stars}. Cooldowns are dying, lighted, shining. */
public enum StarType {
    OCEAN("Ocean", 0x8EF0FF, 0x2E9BFF,
            "Water Vortex", new int[]{150, 105, 75},
            "Hot Bath", new int[]{105, 80, 60}),
    VELOCITY("Velocity", 0xFFF6C8, 0xFFB81F,
            "Sonic Dash", new int[]{35, 20, 15},
            "Supersonic Instinct", new int[]{140, 95, 70}),
    VOID("Void", 0xD9B3FF, 0x6A2BD9,
            "Shadow Swarm", new int[]{180, 150, 100},
            "Gravitational Burst", new int[]{120, 90, 70},
            "Domain", new int[]{600, 390, 300});

    public final String display;
    /** The star's two colours. Text fades from light to main. */
    public final int light, main;
    public final Color color;
    private final String primary, secondary;
    private final int[] primaryCooldown, secondaryCooldown;
    private String tertiary;
    private int[] tertiaryCooldown;

    StarType(String display, int light, int main, String primary, int[] primaryCooldown,
             String secondary, int[] secondaryCooldown, String tertiary, int[] tertiaryCooldown) {
        this(display, light, main, primary, primaryCooldown, secondary, secondaryCooldown);
        this.tertiary = tertiary;
        this.tertiaryCooldown = tertiaryCooldown;
    }

    public boolean has(Ability ability) {
        return ability != Ability.TERTIARY || tertiary != null;
    }

    StarType(String display, int light, int main, String primary, int[] primaryCooldown,
             String secondary, int[] secondaryCooldown) {
        this.display = display;
        this.light = light;
        this.main = main;
        this.color = Color.fromRGB(main);
        this.primary = primary;
        this.primaryCooldown = primaryCooldown;
        this.secondary = secondary;
        this.secondaryCooldown = secondaryCooldown;
    }

    public String abilityName(Ability ability) {
        return ability == Ability.PRIMARY ? primary : ability == Ability.SECONDARY ? secondary : tertiary;
    }

    /** Cooldown in seconds. A dead star can't use abilities, so it has none. */
    public int cooldown(Ability ability, StarState state) {
        if (state == StarState.DEAD) return 0;
        int[] seconds = ability == Ability.PRIMARY ? primaryCooldown
                : ability == Ability.SECONDARY ? secondaryCooldown : tertiaryCooldown;
        return seconds == null ? 0 : seconds[state.ordinal() - 1];
    }

    /** Null if there is no such star, including ones that have been removed. */
    public static StarType parse(String name) {
        if (name.equalsIgnoreCase("water")) return OCEAN; // old saves
        for (StarType type : values()) {
            if (type.name().equalsIgnoreCase(name)) return type;
        }
        return null;
    }
}
