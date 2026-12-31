package apieced.astralsmp;

import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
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
    private static final int VOID_ICONS = 0xE940;
    // The Void bar's layers. Backs and segments come as a left and a right half, with the draining
    // segments second. The core has four frames, then four for a full bar.
    static final int VOID_LEVELS = 50, VOID_FRAMES = 16;
    private static final int VOID_BACK = 0xE550, VOID_CORE = 0xE402, VOID_PERCENT = 0xE410, VOID_SEGMENT = 0xE480;
    /** Copies of the Void star's middle icon and of the timers that sit higher, clear of the black hole. */
    private static final int RAISED_ICON = 0xE943, RAISED_TIMER = 0xEC60;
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

    /** Lays both cooldowns over a finished bar, one at each end, without changing the total width. */
    public static Component cooldowns(StarType star, int primary, int secondary) {
        int icon = icon(star);
        int width = LABEL;
        return Component.empty().append(shift(-BAR_WIDTH + 6))
                .append(cooldown(icon, primary))
                .append(shift(BAR_WIDTH - 12 - 2 * width))
                .append(cooldown(icon + 1, secondary))
                .append(shift(6));
    }

    private static int icon(StarType star) {
        // the Void star's three icons live apart, clear of the old READY character at U+E904
        return star == StarType.VOID ? VOID_ICONS : ICONS + star.ordinal() * 2;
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

    /** An image as wide as the bar, which is too wide for Minecraft in one piece. */
    private static Component halves(int left) {
        return Component.empty().append(image(left)).append(shift(-1)).append(image(left + 1));
    }

    /** The Void star's three cooldowns: left, above the middle, and right. */
    public static Component cooldowns(StarType star, int primary, int secondary, int tertiary) {
        int icon = icon(star), width = LABEL, middle = (BAR_WIDTH - width) / 2, right = BAR_WIDTH - 6 - width;
        return Component.empty().append(shift(-BAR_WIDTH + 6))
                .append(cooldown(icon, primary))
                .append(shift(middle - 6 - width))
                .append(cooldown(RAISED_ICON, RAISED_TIMER, secondary))
                .append(shift(right - middle - width))
                .append(cooldown(icon + 2, tertiary))
                .append(shift(6));
    }

    private static Component cooldown(int icon, int state) {
        return cooldown(icon, TIMER, state);
    }

    private static Component cooldown(int icon, int timers, int state) {
        int label = state == ACTIVE ? TIMER_LIMIT + 2 : state < 0 ? TIMER_LIMIT + 1 : state;
        return Component.empty().append(image(icon)).append(shift(1)).append(image(timers + label).color(color(state)));
    }

    /** Green when ready, yellow while in use, red while recharging. */
    static NamedTextColor color(int state) {
        return state == 0 ? NamedTextColor.GREEN : state == ACTIVE ? NamedTextColor.YELLOW
                : state < 0 ? NamedTextColor.GRAY : NamedTextColor.RED;
    }
}
