package apieced.astralsmp;

import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * What the full God armour does, with /astral ability quaternary: for a few seconds time slows down for everything
 * around where it was used, and the wearer leaves neon afterimages behind wherever they go.
 */
public class Special implements Listener {
    /** Ticks between two afterimages, and how far the player has to have moved for one. */
    private static final int EVERY = 2;
    private static final double MOVED = 0.2, TELEPORTED = 10;
    /** Ticks between two looks at who should have the effects of the armour. */
    private static final int PASSIVES = 5;

    private final AstralPlugin plugin;
    private final GodArmor armor;
    private final SlowTime slowTime;
    private final Afterimages images;
    private final VoidRunes runes;
    private final Map<UUID, Run> running = new HashMap<>();
    private final Map<UUID, Integer> ready = new HashMap<>(); // the tick when it can be used again

    private static class Run {
        final int start, end;
        final Stride stride = new Stride();
        Location last;
        Afterimages.Stance stance; // where the next afterimage goes, once the player has left it
        final Bubble bubble;
        int left;

        Run(int start, int ticks, Location at, Bubble bubble) {
            this.bubble = bubble;
            this.start = start;
            this.end = start + ticks;
            this.last = at;
        }
    }

    public Special(AstralPlugin plugin, GodArmor armor) {
        this.plugin = plugin;
        this.armor = armor;
        slowTime = new SlowTime(plugin);
        images = new Afterimages(plugin);
        runes = new VoidRunes(plugin, armor);
        plugin.getServer().getPluginManager().registerEvents(slowTime, plugin);
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }

    public void use(Player p) {
        UUID id = p.getUniqueId();
        if (!armor.wornBy(p)) {
            p.sendMessage(Text.error("You need to wear the full God armor set"));
            return;
        }
        if (p.isDead() || p.getGameMode() == GameMode.SPECTATOR || plugin.animation().isRunning(id)) {
            p.sendMessage(Text.error("You can't use that right now"));
            return;
        }
        if (plugin.stars().isHeld(p)) return;
        int now = plugin.getServer().getCurrentTick();
        int wait = ready.getOrDefault(id, now) - now;
        if (wait > 0) {
            p.sendMessage(Text.error("Special is ready in " + (wait + 19) / 20 + "s"));
            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 1f, 0.7f);
            return;
        }
        int cooldown = plugin.settings().specialCooldownTicks();
        ready.put(id, now + cooldown);
        running.put(id, new Run(now, plugin.settings().specialTicks(), p.getLocation(), new Bubble(plugin, p)));
        p.sendMessage(Text.chrome("»", "Special used · " + cooldown / 20 + "s cooldown"));
        start(p);
    }

    /** For /astral rcd. */
    public void clearCooldown(Player p) {
        ready.remove(p.getUniqueId());
    }

    public void tick() {
        int now = plugin.getServer().getCurrentTick();
        running.entrySet().removeIf(entry -> {
            Player p = plugin.getServer().getPlayer(entry.getKey());
            Run run = entry.getValue();
            if (p == null) {
                run.bubble.remove();
                return true;
            }
            if (now >= run.end || p.isDead() || p.getGameMode() == GameMode.SPECTATOR || !armor.wornBy(p)) {
                stop(p, run.bubble);
                return true;
            }
            step(p, run, now);
            return false;
        });
        List<Player> wearers = new ArrayList<>();
        List<Bubble> bubbles = new ArrayList<>();
        running.forEach((id, run) -> {
            wearers.add(plugin.getServer().getPlayer(id));
            bubbles.add(run.bubble);
        });
        slowTime.tick(wearers, bubbles, now);
        images.tick();
        runes.tick();
        if (now % PASSIVES == 0) {
            for (Player p : plugin.getServer().getOnlinePlayers()) {
                if (!p.isDead()) GodPassives.update(p, armor.wornBy(p), running.containsKey(p.getUniqueId()));
            }
        }
        ready.entrySet().removeIf(entry -> {
            if (now < entry.getValue()) return false;
            Player p = plugin.getServer().getPlayer(entry.getKey());
            if (p != null && armor.wornBy(p)) {
                p.sendMessage(Text.chrome("✔", "Special is ready"));
                p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_CHIME, 0.6f, 1.6f);
            }
            return true;
        });
    }

    private void step(Player p, Run run, int now) {
        Location here = p.getLocation();
        boolean same = run.last.getWorld() == here.getWorld();
        if (same && !p.isInvisible()) streaks(run.last, here, p.getHeight(), now);
        run.stride.move(same ? Math.hypot(here.getX() - run.last.getX(), here.getZ() - run.last.getZ()) : 0);
        run.last = here;
        World world = p.getWorld();
        Location spine = here.clone().add(0, p.getHeight() * 0.6, 0);
        int age = now - run.start;
        run.bubble.tick(age);
        Location ground = run.bubble.ground();
        // Kept low or behind the wearer, so that nothing gets in the way of their own view
        if (now % 3 == 0) world.spawnParticle(Particle.ELECTRIC_SPARK, spine, 3, 0.2, 0.35, 0.2, 0.1);
        if (now % 4 == 0) world.spawnParticle(Particle.REVERSE_PORTAL, here.clone().add(0, 0.2, 0), 4, 0.3, 0.05, 0.3, 0.02);
        if (now % 5 == 0) ground.getWorld().spawnParticle(Particle.GLOW, ground, 3, SlowTime.REACH / 2, 1.5, SlowTime.REACH / 2, 0);
        if (age % 20 == 10) {
            circle(ground, 0.5, 1, 20, age / 20);
            ground.getWorld().playSound(ground, Sound.ENTITY_WARDEN_HEARTBEAT, 1f, 1.4f);
        }
        if (age % 30 == 20) world.playSound(here, Sound.BLOCK_BEACON_AMBIENT, 1.2f, 0.5f);
        int left = run.end - now;
        if (left <= 60 && left % 20 == 0) p.playSound(here, Sound.BLOCK_NOTE_BLOCK_HAT, 1f, 1.8f); // about to end
        if ((now - run.start) % EVERY != 0) return;

        // The image is of where the player just was, so that it stands behind them and not inside them
        Afterimages.Stance before = run.stance;
        run.stance = Afterimages.Stance.of(p, run.stride);
        if (before == null || before.feet().getWorld() != world || p.isInvisible()) return;
        double moved = before.feet().distanceSquared(here);
        if (moved < MOVED * MOVED || moved > TELEPORTED * TELEPORTED) {
            if (moved < MOVED * MOVED) run.stance = before; // slow steps add up
            return;
        }
        images.leave(p, before, run.left++);
    }

    private void start(Player p) {
        World world = p.getWorld();
        Location at = p.getLocation(), body = at.clone().add(0, 1, 0);
        world.playSound(at, Sound.BLOCK_BEACON_POWER_SELECT, 1.2f, 2f);
        world.playSound(at, Sound.ITEM_TRIDENT_RIPTIDE_3, 0.8f, 1.7f);
        world.playSound(at, Sound.ENTITY_WARDEN_SONIC_CHARGE, 1f, 1.8f);
        world.playSound(at, Sound.BLOCK_RESPAWN_ANCHOR_DEPLETE, 1f, 0.5f);
        world.spawnParticle(Particle.FLASH, body, 1, Afterimages.color(0));
        world.spawnParticle(Particle.ELECTRIC_SPARK, body, 50, 0.3, 0.6, 0.3, 0.8);
        world.spawnParticle(Particle.SONIC_BOOM, body, 1, 0, 0, 0, 0);
        world.spawnParticle(Particle.GUST_EMITTER_SMALL, at, 1, 0, 0, 0, 0);
        world.spawnParticle(Particle.REVERSE_PORTAL, body, 80, 0.2, 0.5, 0.2, 0.25);
        world.spawnParticle(Particle.END_ROD, body, 40, 0.1, 0.3, 0.1, 0.25);
        world.spawnParticle(Particle.FIREWORK, body, 40, 0.1, 0.3, 0.1, 0.3);
        world.playSound(at, Sound.ENTITY_WARDEN_SONIC_BOOM, 0.7f, 1.8f);
        circle(at, 0.08, 1, 80, 0);
        circle(at, 0.04, 0.6, 40, 3);
    }

    /** A wave in neon colours along the ground, between two sizes of the area where time is slow. 1 is its real size. */
    private static void circle(Location middle, double from, double to, int points, int colour) {
        for (int i = 0; i < points; i++) {
            double a = i * 2 * Math.PI / points, x = Math.cos(a) * SlowTime.REACH, z = Math.sin(a) * SlowTime.REACH;
            Location start = middle.clone().add(x * from, 0.2, z * from), end = middle.clone().add(x * to, 0.2, z * to);
            middle.getWorld().spawnParticle(Particle.TRAIL, start, 1, 0, 0, 0, 0,
                    new Particle.Trail(end, Afterimages.color(colour + i * 8 / points), 14));
        }
    }

    /** Lines of light along the way they have just come, like a long exposure. */
    private static void streaks(Location from, Location to, double height, int now) {
        double moved = from.distanceSquared(to);
        if (moved < 0.01 || moved > TELEPORTED * TELEPORTED) return;
        for (int i = 0; i < 3; i++) {
            Location at = from.clone().add(0, height * (0.15 + 0.3 * i), 0);
            from.getWorld().spawnParticle(Particle.DUST, at, 2, 0.08, 0.05, 0.08, 0, new Particle.DustOptions(Afterimages.color(now / 2 + i * 3), 0.8f));
        }
        if (now % 2 == 0) from.getWorld().spawnParticle(Particle.END_ROD, from.clone().add(0, height * 0.5, 0), 1, 0.15, 0.3, 0.15, 0.01);
    }

    /** Hits burst into neon sparks while it is on. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onHit(EntityDamageByEntityEvent event) {
        if (!(event.getDamager() instanceof Player p) || !running.containsKey(p.getUniqueId())
                || !(event.getEntity() instanceof LivingEntity victim) || plugin.combat().isAbilityDamage()) return;
        World world = victim.getWorld();
        Location body = victim.getLocation().add(0, victim.getHeight() * 0.6, 0);
        for (int i = 0; i < 16; i++) {
            Location to = body.clone().add(Vector.getRandom().subtract(new Vector(0.5, 0.5, 0.5)).multiply(4));
            world.spawnParticle(Particle.TRAIL, body, 1, 0, 0, 0, 0, new Particle.Trail(to, Afterimages.color(i), 10));
        }
        world.spawnParticle(Particle.ENCHANTED_HIT, body, 12, 0.3, 0.4, 0.3, 0.4);
        world.spawnParticle(Particle.ELECTRIC_SPARK, body, 15, 0.2, 0.3, 0.2, 0.6);
        world.playSound(body, Sound.BLOCK_AMETHYST_BLOCK_BREAK, 1f, 1.6f);
    }

    private void stop(Player p, Bubble bubble) {
        bubble.close();
        World world = p.getWorld();
        Location at = p.getLocation();
        world.playSound(at, Sound.BLOCK_BEACON_DEACTIVATE, 1f, 1.7f);
        world.playSound(at, Sound.BLOCK_RESPAWN_ANCHOR_DEPLETE, 0.7f, 1.6f);
        world.spawnParticle(Particle.ELECTRIC_SPARK, at.clone().add(0, 1, 0), 25, 0.3, 0.6, 0.3, 0.3);
        // Time rushes back in
        circle(bubble.ground(), 1, 0.05, 60, 0);
        world.spawnParticle(Particle.PORTAL, at.clone().add(0, 1, 0), 60, 0.2, 0.4, 0.2, 1.5);
        world.spawnParticle(Particle.GUST, at.clone().add(0, 1, 0), 1, 0, 0, 0, 0);
        p.sendMessage(Text.chrome("»", "Special has ended"));
    }

    public void shutdown() {
        running.values().forEach(run -> run.bubble.remove());
        plugin.getServer().getOnlinePlayers().forEach(p -> GodPassives.update(p, false, false));
        running.clear();
        slowTime.shutdown();
        images.shutdown();
        runes.shutdown();
    }
}
