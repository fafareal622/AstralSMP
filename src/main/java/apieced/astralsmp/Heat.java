package apieced.astralsmp;

import net.kyori.adventure.text.format.TextColor;

/**
 * The colour of the Fire star's bar, which decides what its abilities do. It fades from white to orange
 * to red and round again, and flashes each time it arrives at one. Everyone's is in step with the server.
 */
public enum Heat {
    WHITE(0xFFFFFF), ORANGE(0xFF8A1E), RED(0xFF2A1A);

    /** Ticks from one flash to the next, and how many of them the colour stays before fading. */
    static final int STAGE = 30, HOLD = 10;
    /** Ticks each of the three frames of a flash lasts. */
    static final int FLASH = 2;

    final int rgb;

    Heat(int rgb) {
        this.rgb = rgb;
    }

    /** The colour being shown, or fading in, while more than half of it is there. */
    static Heat at(int tick) {
        int early = (STAGE - HOLD) / 2;
        return values()[Math.floorMod(tick + early, STAGE * 3) / STAGE];
    }

    /** The same for a player whose screen is behind by their ping, up to half a second. */
    static Heat seen(int tick, int pingMillis) {
        return at(tick - Math.clamp(Math.round(pingMillis / 50f), 0, 10));
    }

    static TextColor color(int tick) {
        int cycle = Math.floorMod(tick, STAGE * 3), into = cycle % STAGE;
        Heat from = values()[cycle / STAGE], to = values()[(cycle / STAGE + 1) % 3];
        float part = Math.max(0, into - HOLD) / (float) (STAGE - HOLD);
        return TextColor.lerp(part, TextColor.color(from.rgb), TextColor.color(to.rgb));
    }

    /** 0 to 2 while it flashes, brightest first, or -1. */
    static int flash(int tick) {
        int into = Math.floorMod(tick, STAGE);
        return into < 3 * FLASH ? into / FLASH : -1;
    }
}
