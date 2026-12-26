package apieced.astralsmp;

import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.ShadowColor;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import java.util.*;

/** Combo bar, flow state timer and cooldown line, all in the action bar. */
public class StarBar {
    private static final Key FONT = Key.key("astral", "bar");
    public static final int MAX_STAGE = 5;
    // These three must match make_pack.py
    private static final int FRAMES = 10, LEVELS = 30, PHASES = 8;
    private static final int BAR_WIDTH = 183;

    private final AstralPlugin plugin;
    private final Map<UUID, UUID> target = new HashMap<>();
    private final Map<UUID, Integer> stage = new HashMap<>();
    private final Map<UUID, Integer> animStart = new HashMap<>();
    private final Map<UUID, Integer> flashUntil = new HashMap<>();
    private final Map<UUID, Integer> flowEnd = new HashMap<>();

    public StarBar(AstralPlugin plugin) {
        this.plugin = plugin;
    }

    public boolean inFlow(UUID id) {
        return flowEnd.containsKey(id);
    }

    private int flowTicks() {
        return Math.max(1, plugin.getConfig().getInt("flow-seconds", 15)) * 20;
    }

    /** Player landed a hit. A different entity starts a new combo. */
    public void hit(Player p, UUID victim) {
        UUID id = p.getUniqueId();
        if (!plugin.data().isPowered(id) || inFlow(id)) return;
        int shown = stage.getOrDefault(id, 0);
        boolean sameTarget = victim.equals(target.put(id, victim));
        int next = Math.min(MAX_STAGE, (sameTarget ? shown : 0) + 1);
        stage.put(id, next);
        if (next > shown) animStart.put(id, now());
        else animStart.remove(id);
        if (next == MAX_STAGE && plugin.data().type(id) == StarType.OCEAN) {
            flowEnd.put(id, now() + FRAMES + flowTicks());
            p.playSound(p.getLocation(), Sound.ITEM_TRIDENT_RIPTIDE_1, 1f, 1.2f);
        }
    }

    /** Ends the combo if this attacker is the one being comboed. Flow state is not interrupted. */
    public void struckBy(Player p, UUID attacker) {
        if (!inFlow(p.getUniqueId()) && attacker.equals(target.get(p.getUniqueId()))) {
            reset(p.getUniqueId());
            show(p);
        }
    }

    public void reset(UUID id) {
        target.remove(id);
        stage.remove(id);
        animStart.remove(id);
        flowEnd.remove(id);
    }

    public void flash(Player p) {
        flashUntil.put(p.getUniqueId(), now() + 4);
        show(p);
    }

    public void tick() {
        int now = now();
        for (Player p : plugin.getServer().getOnlinePlayers()) {
            UUID id = p.getUniqueId();
            Integer end = flowEnd.get(id);
            if (end != null && (now >= end || !plugin.data().isPowered(id)
                    || plugin.data().type(id) != StarType.OCEAN)) {
                reset(id);
                show(p);
                continue;
            }
            Integer start = animStart.get(id);
            if (start != null) {
                if (now - start >= FRAMES) animStart.remove(id);
                show(p);
            } else if ((end != null && now % 2 == 0) || now % 10 == 0
                    || flashUntil.getOrDefault(id, -1) == now) {
                show(p);
            }
        }
    }

    private int now() {
        return plugin.getServer().getCurrentTick();
    }

    private int glyphIndex(UUID id) {
        int now = now();
        int current = plugin.data().isPowered(id) ? stage.getOrDefault(id, 0) : 0;
        boolean flash = now < flashUntil.getOrDefault(id, 0);
        Integer start = animStart.get(id);
        if (start != null && current > 0 && now - start < FRAMES) {
            return 12 + (current - 1) * FRAMES + (now - start);
        }
        Integer end = flowEnd.get(id);
        if (end != null) {
            int level = (int) Math.ceil((end - now) * (double) LEVELS / flowTicks());
            level = Math.max(1, Math.min(LEVELS, level));
            int flowBase = 12 + MAX_STAGE * FRAMES;
            return flash ? flowBase + LEVELS * PHASES + level - 1
                    : flowBase + (level - 1) * PHASES + (now / 2) % PHASES;
        }
        return flash ? 6 + current : current;
    }

    public void show(Player p) {
        UUID id = p.getUniqueId();
        StarType type = plugin.data().type(id);
        if (type == null || plugin.animation().isRunning(id)) return;

        String vortex = null, bath = null;
        if (type == StarType.OCEAN) {
            vortex = time(id, OceanStar.VORTEX);
            bath = time(id, OceanStar.BATH);
        }

        if (!plugin.getConfig().getBoolean("use-resource-pack", true)) {
            int current = plugin.data().isPowered(id) ? stage.getOrDefault(id, 0) : 0;
            String text = type.display + " " + (inFlow(id) ? "FLOW"
                    : "\u25ac".repeat(current) + "\u25ad".repeat(MAX_STAGE - current));
            if (vortex != null) text = "Vortex " + vortex + "  " + text + "  Bath " + bath;
            p.sendActionBar(Component.text(text, TextColor.color(type.color.asRGB())));
            return;
        }

        char glyph = (char) (0xE000 + type.ordinal() * 0x200 + glyphIndex(id));
        Component line = Component.empty().append(Component.text(String.valueOf(glyph))
                .font(FONT).color(NamedTextColor.WHITE).shadowColor(ShadowColor.shadowColor(0)));

        if (vortex != null) {
            // Lay the cooldowns over the bar, left and right, keeping the total width the same
            int left = 11 + width(vortex), right = 11 + width(bath);
            line = line.append(shift(-BAR_WIDTH + 6))
                    .append(cooldown('\uE900', vortex))
                    .append(shift(BAR_WIDTH - 12 - left - right))
                    .append(cooldown('\uE901', bath))
                    .append(shift(6));
        }
        p.sendActionBar(line);
    }

    private String time(UUID id, String ability) {
        if (plugin.data().dust(id) == 0) return "---";
        int s = plugin.cooldowns().secondsLeft(id, ability);
        return s == 0 ? "Ready" : (s / 60) + ":" + String.format("%02d", s % 60);
    }

    private Component cooldown(char icon, String text) {
        return Component.empty()
                .append(Component.text(String.valueOf(icon)).font(FONT).color(NamedTextColor.WHITE))
                .append(shift(2))
                .append(Component.text(text,
                        text.equals("Ready") ? TextColor.color(0x8EF0FF) : NamedTextColor.WHITE));
    }

    /** Pixel width in the default font, for the few characters used above. */
    private int width(String text) {
        int w = 0;
        for (char c : text.toCharArray()) w += c == ':' ? 2 : 6;
        return w;
    }

    /** Moves the cursor sideways using the pack's space characters (powers of two). */
    private Component shift(int pixels) {
        StringBuilder s = new StringBuilder();
        int base = pixels < 0 ? 0xF830 : 0xF820;
        int n = Math.abs(pixels);
        while (n >= 128) {
            s.append((char) (base + 7));
            n -= 128;
        }
        for (int i = 6; i >= 0; i--) {
            if ((n & (1 << i)) != 0) s.append((char) (base + i));
        }
        return Component.text(s.toString()).font(FONT);
    }
}
