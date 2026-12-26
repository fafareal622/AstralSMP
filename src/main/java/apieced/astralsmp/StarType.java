package apieced.astralsmp;

import org.bukkit.Color;

/** Add new stars here. Order must match STARS in make_pack.py. */
public enum StarType {
    OCEAN("Ocean", Color.fromRGB(0x2E9BFF)),
    FIRE("Fire", Color.fromRGB(0xFF5A1F)),
    EARTH("Earth", Color.fromRGB(0x5FB043)),
    AIR("Air", Color.fromRGB(0xD8F4FF));

    public final String display;
    public final Color color;

    StarType(String display, Color color) {
        this.display = display;
        this.color = color;
    }

    public static StarType parse(String name) {
        if (name.equalsIgnoreCase("water")) return OCEAN; // old saves
        for (StarType type : values()) {
            if (type.name().equalsIgnoreCase(name)) return type;
        }
        return null;
    }
}
