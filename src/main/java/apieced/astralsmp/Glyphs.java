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
    private static final int TIMER = 0xEA00, FLASHBANG = 0xE910;
    static final int TIMER_LIMIT = 600; // 0:01 through 9:59, then the disabled label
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
        int width = 9 + 2 + 29; // icon, gap and timer, including bitmap advances
        return Component.empty().append(shift(-BAR_WIDTH + 6))
                .append(cooldown(star, icon, primary))
                .append(shift(BAR_WIDTH - 12 - 2 * width))
                .append(cooldown(star, icon + 1, secondary))
                .append(shift(6));
    }

    private static int icon(StarType star) {
        // the Void star's three icons live apart, clear of the old READY character at U+E904
        return star == StarType.VOID ? VOID_ICONS : ICONS + star.ordinal() * 2;
    }

    /** Three cooldowns, for a star with a tertiary ability: left, middle and right. */
    public static Component cooldowns(StarType star, int primary, int secondary, int tertiary) {
        int icon = icon(star), width = 9 + 2 + 29, middle = (BAR_WIDTH - width) / 2, right = BAR_WIDTH - 6 - width;
        return Component.empty().append(shift(-BAR_WIDTH + 6))
                .append(cooldown(star, icon, primary))
                .append(shift(middle - 6 - width))
                .append(cooldown(star, icon + 1, secondary))
                .append(shift(right - middle - width))
                .append(cooldown(star, icon + 2, tertiary))
                .append(shift(6));
    }

    private static Component cooldown(StarType star, int icon, int seconds) {
        Component time = image(TIMER + (seconds < 0 ? TIMER_LIMIT : seconds));
        if (seconds == 0) time = time.color(TextColor.color(star.light));
        return Component.empty().append(image(icon)).append(shift(2)).append(time);
    }
}
