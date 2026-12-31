package apieced.astralsmp;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.title.Title;
import org.bukkit.*;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.time.Duration;
import java.util.*;

/** Screen darkness, shadows on the body and block-display silhouettes. */
public class VoidFx {
    static final Color BLACK = Color.fromRGB(0x08050F), VIOLET = Color.fromRGB(0x6A2BD9),
            LILAC = Color.fromRGB(0xC79BFF);
    private static final int VIGNETTE = 0xE920, WATCHED = 0xE930;

    private final AstralPlugin plugin;
    private final Map<UUID, Screen> screens = new HashMap<>();
    private final Map<UUID, Integer> shrouded = new HashMap<>();
    private final Map<BlockDisplay, Integer> fading = new HashMap<>();

    private static class Screen {
        int veilStart, veilEnd, blackEnd, watchedEnd, sent;
        String shown = "";
    }

    public VoidFx(AstralPlugin plugin) {
        this.plugin = plugin;
    }

    private int now() {
        return plugin.getServer().getCurrentTick();
    }

    private Screen screen(Player p) {
        return screens.computeIfAbsent(p.getUniqueId(), k -> new Screen());
    }

    /** Darkness closing in from the edges. */
    public void veil(Player p, int ticks) {
        Screen s = screen(p);
        if (now() >= s.veilEnd) s.veilStart = now();
        s.veilEnd = Math.max(s.veilEnd, now() + ticks);
    }

    public void black(Player p, int ticks) {
        screen(p).blackEnd = now() + ticks;
    }

    /** Call every tick for as long as the player is being watched. */
    public void watched(Player p) {
        screen(p).watchedEnd = now() + 5;
    }

    /** Wither, a dark screen and shadows clinging to the body. */
    public void curse(LivingEntity victim) {
        Combat.effect(victim, PotionEffectType.WITHER, 40, 0);
        shrouded.put(victim.getUniqueId(), now() + 60);
        if (victim instanceof Player p) veil(p, 60);
        Location body = victim.getLocation().add(0, 1, 0);
        victim.getWorld().spawnParticle(Particle.SQUID_INK, body, 30, 0.2, 0.4, 0.2, 0.08);
        victim.getWorld().spawnParticle(Particle.REVERSE_PORTAL, body, 40, 0.2, 0.4, 0.2, 0.1);
        victim.getWorld().playSound(body, Sound.ENTITY_WARDEN_SONIC_CHARGE, 0.6f, 1.8f);
    }

    public void tick(int now) {
        if (now % 2 == 0) {
            screens.entrySet().removeIf(e -> {
                Player p = plugin.getServer().getPlayer(e.getKey());
                return p == null || draw(p, e.getValue(), now);
            });
        }
        if (now % 3 == 0) {
            shrouded.entrySet().removeIf(e -> {
                if (now >= e.getValue() || !(Bukkit.getEntity(e.getKey()) instanceof LivingEntity body)) return true;
                Location at = body.getLocation().add(0, body.getHeight() / 2, 0);
                body.getWorld().spawnParticle(Particle.DUST, at, 6, 0.3, 0.55, 0.3, new Particle.DustOptions(BLACK, 1.6f));
                body.getWorld().spawnParticle(Particle.DUST, at, 2, 0.35, 0.6, 0.35, new Particle.DustOptions(VIOLET, 0.9f));
                return false;
            });
        }
        fading.entrySet().removeIf(e -> {
            if (now < e.getValue()) return false;
            e.getKey().remove();
            return true;
        });
    }

    /** Returns true once there is nothing left to show. */
    private boolean draw(Player p, Screen s, int now) {
        String key;
        Component title, sub = Component.empty();
        boolean pack = plugin.settings().resourcePack();
        if (now < s.blackEnd) {
            key = "black";
            title = Glyphs.flashbang().color(NamedTextColor.BLACK);
        } else if (now < s.watchedEnd) {
            int variant = now / 8 % 3;
            key = "watched" + variant;
            title = Glyphs.image(VIGNETTE + 4);
            sub = Glyphs.image(WATCHED + variant);
        } else if (now < s.veilEnd) {
            // closes in over 18 ticks, then opens again just before it ends
            int frame = Math.max(0, Math.min(Math.min(5, (now - s.veilStart) / 3), (s.veilEnd - now) / 2));
            key = "veil" + frame;
            title = Glyphs.image(VIGNETTE + frame);
        } else {
            if (!s.shown.isEmpty()) p.clearTitle();
            return true;
        }
        if (!key.equals(s.shown) || now - s.sent >= 20) {
            s.shown = key;
            s.sent = now;
            if (!pack) {
                Combat.effect(p, key.equals("black") ? PotionEffectType.BLINDNESS : PotionEffectType.DARKNESS, 40, 0);
                title = Component.empty();
                sub = key.startsWith("watched")
                        ? Component.text("YOU ARE BEING WATCHED", NamedTextColor.DARK_GRAY) : Component.empty();
            }
            p.showTitle(Title.title(title, sub, Title.Times.times(Duration.ZERO, Duration.ofSeconds(2),
                    Duration.ofMillis(200))));
        }
        return false;
    }

    /**
     * A figure made of block displays, standing where someone stands. People get a head, body,
     * arms and legs; anything else gets a box its own size.
     */
    public List<BlockDisplay> silhouette(LivingEntity of, Material material) {
        return silhouette(of, of.getLocation(), material, 0);
    }

    private List<BlockDisplay> silhouette(LivingEntity of, Location where, Material material, int light) {
        Location at = where.clone();
        at.setPitch(0);
        if (of instanceof Player p) {
            at.setYaw(p.getBodyYaw());
            return List.of(
                    part(at, material, light, -0.27f, 1.38f, -0.27f, 0.54f, 0.54f, 0.54f),
                    part(at, material, light, -0.27f, 0.68f, -0.15f, 0.54f, 0.74f, 0.30f),
                    part(at, material, light, -0.53f, 0.66f, -0.14f, 0.27f, 0.76f, 0.28f),
                    part(at, material, light, 0.26f, 0.66f, -0.14f, 0.27f, 0.76f, 0.28f),
                    part(at, material, light, -0.27f, 0.0f, -0.14f, 0.265f, 0.70f, 0.28f),
                    part(at, material, light, 0.005f, 0.0f, -0.14f, 0.265f, 0.70f, 0.28f));
        }
        float w = (float) of.getWidth() + 0.05f, h = (float) of.getHeight() + 0.05f;
        return List.of(part(at, material, light, -w / 2, 0, -w / 2, w, h, w));
    }

    private BlockDisplay part(Location at, Material material, int light, float x, float y, float z, float w, float h, float d) {
        return at.getWorld().spawn(at, BlockDisplay.class, b -> {
            b.setBlock(material.createBlockData());
            b.setPersistent(false);
            b.setBrightness(new Display.Brightness(light, light));
            b.addScoreboardTag(Combat.GHOST);
            b.setTransformation(new Transformation(new Vector3f(x, y, z), new AxisAngle4f(),
                    new Vector3f(w, h, d), new AxisAngle4f()));
        });
    }

    /** A copy of the player left behind for a few ticks. Light 0 is a shadow, 15 glows. */
    public void afterimage(LivingEntity of, Location at, Material material, int light, int life) {
        for (BlockDisplay display : silhouette(of, at, material, light)) fading.put(display, now() + life);
    }

    public void clear(Player p) {
        shrouded.remove(p.getUniqueId());
        if (screens.remove(p.getUniqueId()) != null) p.clearTitle();
    }

    public void shutdown() {
        fading.keySet().forEach(BlockDisplay::remove);
        fading.clear();
        screens.clear();
    }
}
