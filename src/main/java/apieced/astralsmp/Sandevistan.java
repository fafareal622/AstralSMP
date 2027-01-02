package apieced.astralsmp;

import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * What the full God armour does, with /ability quaternary: for a few seconds time slows down for everything around
 * the wearer, who leaves neon afterimages behind wherever they go.
 */
public class Sandevistan {
    /** Ticks between two afterimages, and how far the player has to have moved for one. */
    private static final int EVERY = 2;
    private static final double MOVED = 0.2, TELEPORTED = 10;

    private final AstralPlugin plugin;
    private final GodArmor armor;
    private final SlowTime slowTime;
    private final Afterimages images;
    private final Map<UUID, Run> running = new HashMap<>();
    private final Map<UUID, Integer> ready = new HashMap<>(); // the tick when it can be used again

    private static class Run {
        final int start, end;
        final Stride stride = new Stride();
        Location last;
        Afterimages.Stance stance; // where the next afterimage goes, once the player has left it
        int left;

        Run(int start, int ticks, Location at) {
            this.start = start;
            this.end = start + ticks;
            this.last = at;
        }
    }

    public Sandevistan(AstralPlugin plugin, GodArmor armor) {
        this.plugin = plugin;
        this.armor = armor;
        slowTime = new SlowTime(plugin);
        images = new Afterimages(plugin);
        plugin.getServer().getPluginManager().registerEvents(slowTime, plugin);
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
            p.sendMessage(Text.error("Sandevistan is ready in " + (wait + 19) / 20 + "s"));
            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 1f, 0.7f);
            return;
        }
        int cooldown = plugin.settings().sandevistanCooldownTicks();
        ready.put(id, now + cooldown);
        running.put(id, new Run(now, plugin.settings().sandevistanTicks(), p.getLocation()));
        p.sendMessage(Text.chrome("»", "Sandevistan used · " + cooldown / 20 + "s cooldown"));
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
            if (p == null) return true;
            Run run = entry.getValue();
            if (now >= run.end || p.isDead() || p.getGameMode() == GameMode.SPECTATOR || !armor.wornBy(p)) {
                stop(p);
                return true;
            }
            step(p, run, now);
            return false;
        });
        List<Player> wearers = new ArrayList<>();
        for (UUID id : running.keySet()) wearers.add(plugin.getServer().getPlayer(id));
        slowTime.tick(wearers, now);
        images.tick();
        ready.entrySet().removeIf(entry -> {
            if (now < entry.getValue()) return false;
            Player p = plugin.getServer().getPlayer(entry.getKey());
            if (p != null && armor.wornBy(p)) {
                p.sendMessage(Text.chrome("✔", "Sandevistan is ready"));
                p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_CHIME, 0.6f, 1.6f);
            }
            return true;
        });
    }

    private void step(Player p, Run run, int now) {
        Location here = p.getLocation();
        boolean same = run.last.getWorld() == here.getWorld();
        run.stride.move(same ? Math.hypot(here.getX() - run.last.getX(), here.getZ() - run.last.getZ()) : 0);
        run.last = here;
        World world = p.getWorld();
        Location spine = here.clone().add(0, p.getHeight() * 0.6, 0);
        if (now % 3 == 0) world.spawnParticle(Particle.ELECTRIC_SPARK, spine, 2, 0.2, 0.35, 0.2, 0.1);
        if ((now - run.start) % 30 == 20) world.playSound(here, Sound.BLOCK_BEACON_AMBIENT, 1.2f, 0.5f);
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
        // Runs out to the edge of the square where time is slow
        for (int i = 0; i < 80; i++) {
            double along = i % 20 - 9.5, edge = SlowTime.REACH;
            double x = i < 20 ? along : i < 40 ? edge : i < 60 ? -along : -edge;
            double z = i < 20 ? -edge : i < 40 ? along : i < 60 ? edge : -along;
            Location from = at.clone().add(x * 0.08, 0.2, z * 0.08), to = at.clone().add(x, 0.2, z);
            Color color = Afterimages.color(i / 10);
            world.spawnParticle(Particle.TRAIL, from, 1, 0, 0, 0, 0, new Particle.Trail(to, color, 14));
        }
    }

    private void stop(Player p) {
        World world = p.getWorld();
        Location at = p.getLocation();
        world.playSound(at, Sound.BLOCK_BEACON_DEACTIVATE, 1f, 1.7f);
        world.playSound(at, Sound.BLOCK_RESPAWN_ANCHOR_DEPLETE, 0.7f, 1.6f);
        world.spawnParticle(Particle.ELECTRIC_SPARK, at.clone().add(0, 1, 0), 25, 0.3, 0.6, 0.3, 0.3);
        p.sendMessage(Text.chrome("»", "Sandevistan has ended"));
    }

    public void shutdown() {
        running.clear();
        slowTime.shutdown();
        images.shutdown();
    }
}
