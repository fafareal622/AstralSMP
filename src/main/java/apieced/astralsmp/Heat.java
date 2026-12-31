package apieced.astralsmp;

import net.kyori.adventure.text.format.TextColor;

/**
 * The colour of the Fire star's bar, which decides what its abilities do. It goes from white to orange
 * to red and round again, each sliding in from the left, and flashes each time it arrives at one. Everyone's is in step with the server.
 */
public enum Heat {
    WHITE(0xFFFFFF), ORANGE(0xFF8A1E), RED(0xA50E12);

    /** Ticks from one flash to the next, and how many of them the colour stays before the next slides in. */
    static final int STAGE = 30, HOLD = 10;
    /** Ticks each of the three frames of a flash lasts. */
    static final int FLASH = 2;

    final int rgb;

    Heat(int rgb) {
        this.rgb = rgb;
    }

    /** The colour that fills more than half of the bar. */
    static Heat at(int tick) {
        int early = (STAGE - HOLD) / 2;
        return values()[Math.floorMod(tick + early, STAGE * 3) / STAGE];
    }

    /** The same for a player whose screen is behind by their ping, up to half a second. */
    static Heat seen(int tick, int pingMillis) {
        return at(tick - Math.clamp(Math.round(pingMillis / 50f), 0, 10));
    }

    /** The colour that flashed last. */
    static Heat last(int tick) {
        return values()[Math.floorMod(tick, STAGE * 3) / STAGE];
    }

    Heat next() {
        return values()[(ordinal() + 1) % 3];
    }

    /** How many ticks the next colour has been sliding in for, or 0 while the last one stays. */
    static int slide(int tick) {
        return Math.max(0, Math.floorMod(tick, STAGE) - HOLD);
    }

    TextColor color() {
        return TextColor.color(rgb);
    }

    /** 0 to 2 while it flashes, brightest first, or -1. */
    static int flash(int tick) {
        int into = Math.floorMod(tick, STAGE);
        return into < 3 * FLASH ? into / FLASH : -1;
    }
}
