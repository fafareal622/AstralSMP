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
    private static final int READY = 0xE904, READY_WIDTH = 25, FLASHBANG = 0xE910;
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
    public static Component cooldowns(StarType star, String primary, String secondary) {
        int used = cooldownWidth(primary) + cooldownWidth(secondary);
        int icon = ICONS + star.ordinal() * 2;
        return Component.empty().append(shift(-BAR_WIDTH + 6))
                .append(cooldown(star, icon, primary))
                .append(shift(BAR_WIDTH - 12 - used))
                .append(cooldown(star, icon + 1, secondary))
                .append(shift(6));
    }

    private static Component cooldown(StarType star, int icon, String text) {
        Component time = text.isEmpty()
                ? Component.text((char) READY, TextColor.color(star.light)).font(FONT)
                : Component.text(text, NamedTextColor.WHITE).font(FONT);
        return Component.empty().append(image(icon)).append(shift(2)).append(time);
    }

    /** The icon is 9 wide with its gap, then 2 more, then the text. */
    private static int cooldownWidth(String text) {
        if (text.isEmpty()) return 11 + READY_WIDTH;
        return 11 + text.chars().map(c -> c == ':' ? 2 : 6).sum();
    }
}
