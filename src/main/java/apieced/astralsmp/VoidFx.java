package apieced.astralsmp;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.title.Title;
import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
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

/** Dark or glowing screen edges, the heartbeat, shadows on the body, afterimages and block-display silhouettes. */
public class VoidFx {
    static final Color BLACK = Color.fromRGB(0x08050F), VIOLET = Color.fromRGB(0x6A2BD9),
            LILAC = Color.fromRGB(0xC79BFF);
    /** Six images, each darker at the edges than the last. The middle of the screen always stays clear. */
    private static final int VIGNETTE = 0xE920, DARKEST = 5, CURSED = 3, WATCHED = 1;
    /** Four strengths of light around the edges, tinted with a star's colour. */
    private static final int GLOW = 0xE926, PULSE = 7;
    /** Head, body, arms and legs of an afterimage: sideways, up, spread sideways, spread up, particles. */
    private static final double[][] FIGURE = {{0, 1.64, 0.12, 0.12, 12}, {0, 1.06, 0.13, 0.19, 16},
            {-0.38, 1.06, 0.06, 0.19, 8}, {0.38, 1.06, 0.06, 0.19, 8},
            {-0.14, 0.36, 0.06, 0.19, 9}, {0.14, 0.36, 0.06, 0.19, 9}};

    private final AstralPlugin plugin;
    private final Map<UUID, Screen> screens = new HashMap<>();
    private final Map<UUID, Integer> shrouded = new HashMap<>();

    private static class Screen {
        int veilStart, veilEnd, frozenEnd, watchedStart, watchedEnd, glowEnd, keepEnd, sent;
        StarType glow;
        int shown = -1;
        Float walkSpeed; // the player's own, while the heartbeat is changing it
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

    /** The edges of the screen darken for a moment. */
    public void veil(Player p, int ticks) {
        Screen s = screen(p);
        if (now() >= s.veilEnd) s.veilStart = now();
        s.veilEnd = Math.max(s.veilEnd, now() + ticks);
    }

    /** The darkest edges, for as long as the player is frozen. */
    public void frozen(Player p, int ticks) {
        screen(p).frozenEnd = now() + ticks;
    }

    /** Call every tick for as long as the player is being watched. */
    public void watched(Player p) {
        Screen s = screen(p);
        if (now() >= s.watchedEnd) s.watchedStart = now();
        s.watchedEnd = now() + 5;
    }

    /** Light around the edges in the star's colour. Call every tick for as long as it should last. */
    public void glow(Player p, StarType star) {
        if (!plugin.settings().resourcePack()) return; // there is nothing else to draw it with
        Screen s = screen(p);
        s.glow = star;
        s.glowEnd = now() + 5;
    }

    /** Leaves the screen alone while it shows something else, such as a flashbang. */
    public void keepClear(Player p, int ticks) {
        screen(p).keepEnd = now() + ticks;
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
        victim.getWorld().playSound(body, Sound.ENTITY_WITHER_SHOOT, 0.35f, 0.6f);
        victim.getWorld().playSound(body, Sound.BLOCK_SCULK_SPREAD, 1f, 0.7f);
    }

    public void tick(int now) {
        screens.entrySet().removeIf(e -> {
            Player p = plugin.getServer().getPlayer(e.getKey());
            if (p == null) return true;
            beat(p, e.getValue(), now);
            return now % 2 == 0 && draw(p, e.getValue(), now);
        });
        if (now % 3 == 0) {
            shrouded.entrySet().removeIf(e -> {
                if (now >= e.getValue() || !(Bukkit.getEntity(e.getKey()) instanceof LivingEntity body)) return true;
                Location at = body.getLocation().add(0, body.getHeight() / 2, 0);
                body.getWorld().spawnParticle(Particle.DUST, at, 6, 0.3, 0.55, 0.3, new Particle.DustOptions(BLACK, 1.6f));
                body.getWorld().spawnParticle(Particle.DUST, at, 2, 0.35, 0.6, 0.35, new Particle.DustOptions(VIOLET, 0.9f));
                return false;
            });
        }
    }

    /** The whole view throbs in time with a heartbeat only this player hears. */
    private void beat(Player p, Screen s, int now) {
        if (now >= s.watchedEnd) {
            calm(p, s);
            return;
        }
        int at = Math.floorMod(now - s.watchedStart, Heartbeat.PERIOD);
        if (at == 0) p.playSound(p, Sound.ENTITY_WARDEN_HEARTBEAT, 1f, 0.8f);
        else if (at == Heartbeat.SECOND) p.playSound(p, Sound.ENTITY_WARDEN_HEARTBEAT, 0.7f, 1f);
        if (s.walkSpeed == null) s.walkSpeed = p.getWalkSpeed();
        zoom(p, Heartbeat.walkSpeed(s.walkSpeed, Heartbeat.strength(at)));
    }

    /**
     * Zooms the view without changing how fast the player moves. Setting the walk speed also sets
     * the movement speed attribute, so that is put straight back.
     */
    private static void zoom(Player p, float walkSpeed) {
        if (p.getWalkSpeed() == walkSpeed) return;
        AttributeInstance speed = p.getAttribute(Attribute.MOVEMENT_SPEED);
        double real = speed == null ? 0 : speed.getBaseValue();
        p.setWalkSpeed(walkSpeed);
        if (speed != null) speed.setBaseValue(real);
    }

    private static void calm(Player p, Screen s) {
        if (s.walkSpeed == null) return;
        zoom(p, s.walkSpeed);
        s.walkSpeed = null;
    }

    /** Returns true once there is nothing left to show. */
    private boolean draw(Player p, Screen s, int now) {
        if (now < s.keepEnd) {
            s.shown = -1;
            return false;
        }
        int frame;
        if (now < s.frozenEnd) {
            frame = DARKEST;
        } else if (now < s.watchedEnd) {
            double beat = Heartbeat.strength(now - s.watchedStart);
            frame = WATCHED + (int) Math.round(beat * (DARKEST - 1 - WATCHED));
        } else if (now < s.veilEnd) {
            // darkens over 8 ticks, then clears again just before it ends
            frame = Math.max(0, Math.min(Math.min(CURSED, (now - s.veilStart) / 2), (s.veilEnd - now) / 2));
        } else if (now < s.glowEnd) {
            int beat = now / PULSE % 6; // up through the four strengths and down again
            frame = 10 + 10 * s.glow.ordinal() + (beat < 4 ? beat : 6 - beat);
        } else {
            if (s.shown >= 0) p.clearTitle();
            return true;
        }
        if (frame == s.shown && now - s.sent < 20) return false;
        s.shown = frame;
        s.sent = now;
        if (plugin.settings().resourcePack()) {
            Component edges = frame < 10 ? Glyphs.image(VIGNETTE + frame)
                    : Glyphs.image(GLOW + frame % 10).color(TextColor.color(s.glow.glow));
            p.showTitle(Title.title(edges, Component.empty(),
                    Title.Times.times(Duration.ZERO, Duration.ofSeconds(2), Duration.ofMillis(200))));
        } else {
            // the edges can't be drawn without the pack
            Combat.effect(p, PotionEffectType.DARKNESS, 40, 0);
        }
        return false;
    }

    /**
     * A figure made of block displays, standing where someone stands. People get a head, body,
     * arms and legs; anything else gets a box its own size.
     */
    public List<BlockDisplay> silhouette(LivingEntity of, Material material) {
        Location at = of.getLocation();
        at.setPitch(0);
        if (of instanceof Player p) {
            at.setYaw(p.getBodyYaw());
            return List.of(
                    part(at, material, -0.27f, 1.38f, -0.27f, 0.54f, 0.54f, 0.54f),
                    part(at, material, -0.27f, 0.68f, -0.15f, 0.54f, 0.74f, 0.30f),
                    part(at, material, -0.53f, 0.66f, -0.14f, 0.27f, 0.76f, 0.28f),
                    part(at, material, 0.26f, 0.66f, -0.14f, 0.27f, 0.76f, 0.28f),
                    part(at, material, -0.27f, 0.0f, -0.14f, 0.265f, 0.70f, 0.28f),
                    part(at, material, 0.005f, 0.0f, -0.14f, 0.265f, 0.70f, 0.28f));
        }
        float w = (float) of.getWidth() + 0.05f, h = (float) of.getHeight() + 0.05f;
        return List.of(part(at, material, -w / 2, 0, -w / 2, w, h, w));
    }

    private BlockDisplay part(Location at, Material material, float x, float y, float z, float w, float h, float d) {
        return at.getWorld().spawn(at, BlockDisplay.class, b -> {
            b.setBlock(material.createBlockData());
            b.setPersistent(false);
            b.setBrightness(new Display.Brightness(0, 0));
            b.addScoreboardTag(Combat.GHOST);
            b.setTransformation(new Transformation(new Vector3f(x, y, z), new AxisAngle4f(),
                    new Vector3f(w, h, d), new AxisAngle4f()));
        });
    }

    /** A figure of coloured dust in the shape of the player, which fades within a second or two. */
    public void afterimage(Player of, Location at, Color color) {
        Particle.DustOptions dust = new Particle.DustOptions(color, 1f);
        double yaw = Math.toRadians(of.getBodyYaw()), cos = Math.cos(yaw), sin = Math.sin(yaw);
        for (double[] part : FIGURE) {
            // the arms and legs are to the sides of wherever the body faces
            Location middle = at.clone().add(cos * part[0], part[1], sin * part[0]);
            double wide = part[2], deep = 0.06;
            at.getWorld().spawnParticle(Particle.DUST, middle, (int) part[4],
                    Math.hypot(cos * wide, sin * deep), part[3], Math.hypot(sin * wide, cos * deep), dust);
        }
    }

    public void clear(Player p) {
        shrouded.remove(p.getUniqueId());
        Screen s = screens.remove(p.getUniqueId());
        if (s == null) return;
        calm(p, s);
        p.clearTitle();
    }

    public void shutdown() {
        screens.forEach((id, s) -> {
            Player p = plugin.getServer().getPlayer(id);
            if (p != null) calm(p, s);
        });
        screens.clear();
    }
}
