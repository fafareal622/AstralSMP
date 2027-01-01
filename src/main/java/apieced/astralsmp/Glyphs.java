package apieced.astralsmp;

import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.ShadowColor;
import net.kyori.adventure.text.format.TextColor;

/** Characters from the resource pack. The numbers here must match main.rs in pack-builder. */
public final class Glyphs {
    public static final int BAR_WIDTH = 183;
    public static final int OCEAN = 0xE000;
    public static final int VELOCITY_BAR = 0xE200, VELOCITY_METER = 0xE240, VELOCITY_GAUGE = 0xE2B0;
    /** Two icons per star, in the order of StarType. */
    private static final int ICONS = 0xE900;
    private static final int VOID_ICONS = 0xE940, FIRE_ICONS = 0xE944, BLOOD_ICONS = 0xE947;
    // The Void bar's layers. Backs and segments come as a left and a right half, with the draining
    // segments second. The core has four frames, then four for a full bar.
    static final int VOID_LEVELS = 50, VOID_FRAMES = 16;
    private static final int VOID_BACK = 0xE550, VOID_CORE = 0xE402, VOID_PERCENT = 0xE410, VOID_SEGMENT = 0xE480;
    // The Fire bar's layers, as halves like the Void bar's apart from the small bar. Its last four are for a full one
    private static final int FIRE_BACK = 0xE610, FIRE_FRAME = 0xE620, FIRE_SLIDE = 0xE5E0, FIRE_FILL = 0xE590, FIRE_FLASH = 0xE598, FIRE_METER = 0xE5A0;
    // The Blood bar's layers. The filling has 101 levels, four times over so that it flows, as halves
    private static final int BLOOD_BACK = 0xED00, BLOOD_FRAME = 0xED02, BLOOD_SPARK = 0xED04, BLOOD_FLASH = 0xED10,
            BLOOD_DROP = 0xED20, BIO_HEARTS = 0xED40, BLOOD_FILL = 0xEE00;
    private static final int TIMER = 0xEA00, FLASHBANG = 0xE910;
    /** The longest cooldown the pack can show, in seconds. The labels for no dust and in use follow it. */
    static final int TIMER_LIMIT = 600;
    /** What a cooldown is when it isn't a number of seconds. Zero is ready. */
    static final int NO_DUST = -1, ACTIVE = -2;
    /** Icon, gap and timer, including the pixel Minecraft adds after each. */
    private static final int LABEL = 9 + 1 + 32;
    private static final int FORWARD = 0xF820, BACK = 0xF830;
    private static final Key FONT = Key.key("astral", "bar");

    private Glyphs() {}

    /** An image in its own colours, without a text shadow. */
    public static Component image(int code) {
        return Component.text((char) code, NamedTextColor.WHITE).font(FONT).shadowColor(ShadowColor.shadowColor(0));
    }

    /** Pure white, big enough to cover the screen when shown as a title. */
    public static Component flashbang() {
        return image(FLASHBANG);
    }

    /** Moves what comes next sideways, using the pack's spaces (powers of two). */
    public static Component shift(int pixels) {
        StringBuilder out = new StringBuilder();
        int first = pixels < 0 ? BACK : FORWARD;
        int left = Math.abs(pixels);
        for (; left >= 128; left -= 128) out.append((char) (first + 7));
        for (int i = 6; i >= 0; i--) {
            if ((left & 1 << i) != 0) out.append((char) (first + i));
        }
        return Component.text(out.toString()).font(FONT);
    }

    /** Lays a star's two or three cooldowns over a finished bar, spread evenly, without changing the total width. */
    public static Component cooldowns(StarType star, int... states) {
        int edge = star == StarType.BLOOD ? 24 : states.length > 2 ? 18 : 6; // clear of the horns and flames at the ends
        TextComponent.Builder out = Component.text().append(shift(-BAR_WIDTH));
        int at = 0;
        for (int i = 0; i < states.length; i++) {
            int left = edge + i * (BAR_WIDTH - 2 * edge - LABEL) / (states.length - 1);
            out.append(shift(left - at)).append(cooldown(icon(star) + i, states[i]));
            at = left + LABEL;
        }
        return out.append(shift(BAR_WIDTH - at)).build();
    }

    private static int icon(StarType star) {
        // the Void star's icons live apart, clear of the old READY character at U+E904
        return switch (star) {
            case OCEAN, VELOCITY -> ICONS + star.ordinal() * 2;
            case VOID -> VOID_ICONS;
            case FIRE -> FIRE_ICONS;
            case BLOOD -> BLOOD_ICONS;
        };
    }

    /**
     * The Void bar: smoke, black hole and empty track, the lit segment, the core, then how full it is in words.
     *
     * @param filled from 0 to 1
     * @param frame which of the {@link #VOID_FRAMES} to show
     */
    static Component voidBar(double filled, boolean draining, int frame) {
        int segment = VOID_SEGMENT + 2 * ((int) Math.round(filled * VOID_LEVELS) + (draining ? VOID_LEVELS + 1 : 0));
        int percent = (int) Math.round(filled * 100);
        int core = 74, number = 77; // where these start, so that both are centred
        return Component.empty().append(halves(VOID_BACK + 2 * frame))
                .append(shift(-BAR_WIDTH)).append(halves(segment))
                .append(shift(core - BAR_WIDTH)).append(image(VOID_CORE + frame % 4 + (percent == 100 ? 4 : 0)))
                .append(shift(number - core - 35)) // 35 and 29 are how wide the two are
                .append(image(VOID_PERCENT + percent).color(TextColor.lerp((float) filled,
                        TextColor.color(0xE3B5FF), TextColor.color(0xECD65C))))
                .append(shift(BAR_WIDTH - number - 29));
    }

    /**
     * The Fire bar: flames and both empty bars, the main bar in the colour of the moment, its flash, the frame over it,
     * then the small bar.
     *
     * @param level how full the small bar is, from 0 to 50
     */
    static Component fireBar(int level, boolean blazing, int now) {
        Heat heat = Heat.last(now);
        TextColor color = heat.color();
        int meter = 39, width = 105, flash = Heat.flash(now), slide = Heat.slide(now); // where the small bar starts, and its width
        TextComponent.Builder bar = Component.text().append(halves(FIRE_BACK))
                .append(shift(-BAR_WIDTH)).append(halves(FIRE_FILL, color));
        if (heat == Heat.RED) {
            // back to white by way of orange, so that the bar always reads white, orange, red
            slideIn(bar, slide * 20 / 17, Heat.ORANGE);
            slideIn(bar, (slide - 3) * 20 / 17, Heat.WHITE);
        } else {
            slideIn(bar, slide, heat.next());
        }
        if (flash >= 0) {
            // brighter than the colour, but still telling which one it is
            bar.append(shift(-BAR_WIDTH)).append(halves(FIRE_FLASH + 2 * flash, TextColor.lerp(0.35f, color, NamedTextColor.WHITE)));
        }
        return bar.append(shift(-BAR_WIDTH)).append(halves(FIRE_FRAME))
                .append(shift(meter - BAR_WIDTH)).append(image(FIRE_METER + (blazing ? 51 + now / 3 % 4 : level)))
                .append(shift(BAR_WIDTH - meter - width)).build();
    }

    /**
     * The Blood bar: the empty bar, the blood in it, its rails and horns, the flash, the star in the middle, then how full it is.
     *
     * @param level from 0 to 100
     * @param racing whether the star pulses fast
     * @param flash which frame of the flash to show, or -1
     */
    static Component bloodBar(int level, int now, boolean racing, int flash) {
        int flow = now / 3 % 4, spark = 77, number = 77, width = 29; // both are as wide, and centred
        TextComponent.Builder bar = Component.text().append(halves(BLOOD_BACK))
                .append(shift(-BAR_WIDTH)).append(halves(BLOOD_FILL + 202 * flow + 2 * level))
                .append(shift(-BAR_WIDTH)).append(halves(BLOOD_FRAME));
        if (flash >= 0) bar.append(shift(-BAR_WIDTH)).append(halves(BLOOD_FLASH + 2 * flash));
        return bar.append(shift(spark - BAR_WIDTH)).append(image(BLOOD_SPARK + heartbeat(now, racing) + (level == 100 ? 4 : 0)))
                .append(shift(number - spark - width))
                .append(image(VOID_PERCENT + level).color(TextColor.lerp(level / 100f,
                        TextColor.color(0xFFB3B3), TextColor.color(0xFF3B46))))
                .append(shift(BAR_WIDTH - number - width)).build();
    }

    /** How big the star in the middle is, from 0 to 3: two quick beats, then a rest. */
    static int heartbeat(int now, boolean racing) {
        int at = now % (racing ? 12 : 24);
        return switch (at) {
            case 0, 2, 5, 7 -> 2;
            case 1 -> 3;
            case 6 -> racing ? 3 : 2;
            case 3, 8 -> 1;
            default -> 0;
        };
    }

    /** Blood falling onto the middle of a finished bar. It adds no width. */
    static Component bloodDrop(int frame) {
        int left = 71, width = 41;
        return Component.empty().append(shift(left - BAR_WIDTH)).append(image(BLOOD_DROP + frame))
                .append(shift(BAR_WIDTH - left - width));
    }

    /**
     * Dark red hardcore hearts, drawn exactly over the player's own, which start where the bar does. It adds no width.
     *
     * @param halves from 0 to 20
     */
    static Component bioHearts(int halves) {
        int width = 82;
        return Component.empty().append(shift(-BAR_WIDTH)).append(image(BIO_HEARTS + Math.clamp(halves, 0, 20)))
                .append(shift(BAR_WIDTH - width));
    }

    /** Lays a colour over the bar that has been coming in from the left for this many of its 20 steps. */
    private static void slideIn(TextComponent.Builder bar, int step, Heat heat) {
        if (step <= 0) return;
        int image = step < 20 ? FIRE_SLIDE + 2 * (step - 1) : FIRE_FILL;
        bar.append(shift(-BAR_WIDTH)).append(halves(image, heat.color()));
    }

    /** An image as wide as the bar, which is too wide for Minecraft in one piece. */
    private static Component halves(int left) {
        return halves(left, NamedTextColor.WHITE);
    }

    private static Component halves(int left, TextColor color) {
        return Component.empty().append(image(left).color(color)).append(shift(-1)).append(image(left + 1).color(color));
    }

    private static Component cooldown(int icon, int state) {
        int label = state == ACTIVE ? TIMER_LIMIT + 2 : state < 0 ? TIMER_LIMIT + 1 : state;
        return Component.empty().append(image(icon)).append(shift(1)).append(image(TIMER + label).color(color(state)));
    }

    /** Green when ready, yellow while in use, red while recharging. */
    static NamedTextColor color(int state) {
        return state == 0 ? NamedTextColor.GREEN : state == ACTIVE ? NamedTextColor.YELLOW
                : state < 0 ? NamedTextColor.GRAY : NamedTextColor.RED;
    }
}
