package apieced.astralsmp;

import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.entity.Display;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.potion.PotionEffectType;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Letters of an enchanting table circling someone for a moment after they put on the full God armour. They spell
 * "void" again and again.
 * The game's own enchanting particles pick their letters at random, so these are texts in its enchanting font.
 * Text can only be seen from its front, which faces outwards, so the wearer's own view stays clear.
 */
final class VoidRunes {
    static final String WORD = "void";
    private static final int TIMES = 4;
    /** One more than the letters leaves a gap between the words. */
    private static final int SLOTS = TIMES * (WORD.length() + 1);
    private static final Key FONT = Key.key("minecraft", "alt");
    private static final int PALE = 0xF1DEFF, VIOLET = 0xA868FF;
    private static final double TURN = 2.4; // degrees each tick
    private static final float RADIUS = 0.95f, SIZE = 1.5f, CLOSED = 0.05f;
    /** How tall a letter of size 1 is, in blocks. */
    private static final float LETTER = 0.2f;
    private static final int OPENING = 10, LIFE = 60;

    private static class Ring {
        final List<TextDisplay> letters = new ArrayList<>();
        int age;
    }

    private final AstralPlugin plugin;
    private final GodArmor armor;
    private final Map<UUID, Ring> rings = new HashMap<>();
    private final Map<UUID, Boolean> worn = new HashMap<>(); // whether everyone online wore the full set a tick ago
    private int tick;

    VoidRunes(AstralPlugin plugin, GodArmor armor) {
        this.plugin = plugin;
        this.armor = armor;
    }

    /** Call every tick. */
    void tick() {
        tick++;
        rings.entrySet().removeIf(entry -> {
            Player p = plugin.getServer().getPlayer(entry.getKey());
            Ring ring = entry.getValue();
            if (p != null && ring.age < LIFE && shows(p) && ring.letters.stream().allMatch(l -> l.isValid() && l.getWorld() == p.getWorld())) return false;
            remove(ring);
            return true;
        });
        worn.keySet().removeIf(id -> plugin.getServer().getPlayer(id) == null);
        for (Player p : plugin.getServer().getOnlinePlayers()) {
            UUID id = p.getUniqueId();
            boolean wears = armor.wornBy(p);
            Boolean before = worn.put(id, wears); // null for someone who has just joined, who may have worn it all along
            if (wears && Boolean.FALSE.equals(before) && shows(p)) rings.put(id, create(p));
            if (rings.containsKey(id)) move(p, rings.get(id));
        }
    }

    /** They must not give away someone who can't be seen. */
    private boolean shows(Player p) {
        if (!armor.wornBy(p) || p.isDead() || p.getGameMode() == GameMode.SPECTATOR || p.isInvisible()
                || p.hasPotionEffect(PotionEffectType.INVISIBILITY) || plugin.animation().isRunning(p.getUniqueId())) return false;
        for (Player viewer : p.getWorld().getPlayers()) {
            if (!viewer.canSee(p)) return false;
        }
        return true;
    }

    private Ring create(Player p) {
        Ring ring = new Ring();
        for (int i = 0; i < TIMES * WORD.length(); i++) {
            int letter = i % WORD.length();
            TextColor color = TextColor.lerp(letter / (WORD.length() - 1f), TextColor.color(PALE), TextColor.color(VIOLET));
            ring.letters.add(p.getWorld().spawn(at(p, i), TextDisplay.class, d -> {
                d.setPersistent(false);
                d.addScoreboardTag(Combat.GHOST);
                d.text(Component.text(WORD.charAt(letter), color).font(FONT));
                d.setBackgroundColor(Color.fromARGB(0));
                d.setBillboard(Display.Billboard.FIXED);
                d.setBrightness(new Display.Brightness(15, 15));
                d.setViewRange(0.6f);
                d.setTeleportDuration(2);
                d.setTransformationMatrix(shape(CLOSED));
            }));
        }
        return ring;
    }

    private void move(Player p, Ring ring) {
        ring.age++;
        for (int i = 0; i < ring.letters.size(); i++) {
            TextDisplay d = ring.letters.get(i);
            if (ring.age == 2) grow(d, 1); // by now everyone has been told about the small ones
            if (ring.age == LIFE - OPENING) grow(d, CLOSED);
            d.teleport(at(p, i));
        }
    }

    private static void grow(TextDisplay d, float open) {
        d.setInterpolationDelay(0);
        d.setInterpolationDuration(OPENING);
        d.setTransformationMatrix(shape(open));
    }

    /** All letters are in the middle of the body, and each is drawn some way out in front of itself. */
    private static Matrix4f shape(float open) {
        return new Matrix4f().translate(0, -LETTER * SIZE * open / 2, RADIUS * open).scale(SIZE * open);
    }

    private Location at(Player p, int i) {
        Location at = p.getLocation().add(0, p.getHeight() * 0.55 + 0.07 * Math.sin(tick * 0.09 + i * 1.1), 0);
        at.setYaw(yaw(i, tick));
        at.setPitch(0);
        return at;
    }

    /** Where a letter faces. Going round this way, they can be read from left to right from outside. */
    static float yaw(int i, int tick) {
        int slot = i + i / WORD.length();
        return (float) (Math.floorMod(tick, 3600) * TURN - slot * 360.0 / SLOTS) % 360;
    }

    private static void remove(Ring ring) {
        ring.letters.forEach(Display::remove);
    }

    void shutdown() {
        rings.values().forEach(VoidRunes::remove);
        rings.clear();
    }
}
