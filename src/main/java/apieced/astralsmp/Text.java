package apieced.astralsmp;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;

import java.util.ArrayList;
import java.util.List;

/** The look of everything the plugin says: small capitals that fade between two colours. */
public final class Text {
    private static final String SMALL_CAPS = "ᴀʙᴄᴅᴇꜰɢʜɪᴊᴋʟᴍɴᴏᴘǫʀꜱᴛᴜᴠᴡxʏᴢ";
    /** How many letters fit on a line of lore before it is broken. */
    static final int LORE_WIDTH = 48;

    private Text() {}

    public static String smallCaps(String text) {
        StringBuilder out = new StringBuilder(text.length());
        for (char c : text.toCharArray()) {
            char lower = c >= 'A' && c <= 'Z' ? (char) (c + 32) : c;
            out.append(lower >= 'a' && lower <= 'z' ? SMALL_CAPS.charAt(lower - 'a') : c);
        }
        return out.toString();
    }

    /** Small capitals fading from one colour to the other. */
    public static Component fade(String text, int from, int to) {
        String caps = smallCaps(text);
        TextColor start = TextColor.color(from), end = TextColor.color(to);
        TextComponent.Builder out = Component.text().decoration(TextDecoration.ITALIC, false);
        for (int i = 0; i < caps.length(); i++) {
            float t = caps.length() == 1 ? 0 : i / (float) (caps.length() - 1);
            out.append(Component.text(caps.charAt(i), TextColor.lerp(t, start, end)));
        }
        return out.build();
    }

    /**
     * A chat line. Anything between `backticks` is shown as typed, in white: use it for
     * player names and commands, which have to stay readable.
     */
    private static Component line(String icon, String text, int from, int to) {
        TextComponent.Builder out = Component.text()
                .append(Component.text(icon + " ", TextColor.color(to), TextDecoration.BOLD));
        String[] parts = text.split("`", -1);
        for (int i = 0; i < parts.length; i++) {
            if (parts[i].isEmpty()) continue;
            out.append(i % 2 == 1 ? Component.text(parts[i], NamedTextColor.WHITE) : fade(parts[i], from, to));
        }
        return out.build();
    }

    public static Component info(String text) {
        return line("✦", text, 0xE3B5FF, 0x8F8BFF);
    }

    public static Component error(String text) {
        return line("✖", text, 0xFFB0A0, 0xFF4D5E);
    }

    /** News about a player's own star, in its colours. */
    public static Component star(StarType type, String icon, String text) {
        return line(icon, text, type.light, type.main);
    }

    /** News about the God armour, in its colours. */
    public static Component chrome(String icon, String text) {
        return line(icon, text, 0x3DF5FF, 0xFF4FD8);
    }

    /** Part of an item's lore that has to be typed exactly like this. */
    public static Component typed(String text) {
        return Component.text(text, NamedTextColor.WHITE).decoration(TextDecoration.ITALIC, false);
    }

    /**
     * Lore that is broken into lines, with the words between `backticks` in this colour.
     * After a bullet, the lines that follow are indented. An amount stays with what it counts.
     */
    public static List<Component> lore(String text, int color) {
        TextColor strong = TextColor.color(color);
        String indent = text.startsWith("• ") ? "  " : "";
        List<Component> lines = new ArrayList<>();
        TextComponent.Builder line = Component.text().decoration(TextDecoration.ITALIC, false);
        boolean marked = false;
        int length = 0;
        for (String word : text.replaceAll("(?<=[0-9½]) (?=\\p{L})", "\u00A0").split(" ")) {
            int size = word.replace("`", "").length();
            if (length > 0 && length + 1 + size > LORE_WIDTH) {
                lines.add(line.build());
                line = Component.text().decoration(TextDecoration.ITALIC, false).append(Component.text(indent));
                length = indent.length();
            } else if (length > 0) {
                line.append(Component.space());
                length++;
            }
            String[] parts = word.split("`", -1);
            for (int i = 0; i < parts.length; i++) {
                if (i > 0) marked = !marked;
                if (parts[i].isEmpty()) continue;
                line.append(Component.text(smallCaps(parts[i].replace('\u00A0', ' ')), marked || word.equals("•") ? strong : NamedTextColor.GRAY));
            }
            length += size;
        }
        lines.add(line.build());
        return lines;
    }

    /** For item names and lore. */
    public static Component grey(String text) {
        return Component.text(smallCaps(text), NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false);
    }
}
