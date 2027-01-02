package apieced.astralsmp;

import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Particle.DustOptions;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffectType;

/** Shows which star a player has: water, sparks, shadow, fire or blood circling their legs. */
public class LegRing {
    /** How far from the middle of the legs, and how high above the feet. */
    private static final double RADIUS = 0.62, HEIGHT = 0.4;
    private static final DustOptions WATER = new DustOptions(Color.fromRGB(0x45C8F5), 0.8f),
            FOAM = new DustOptions(Color.fromRGB(0xC8F6FF), 0.5f),
            GOLD = new DustOptions(Color.fromRGB(0xFFD23F), 0.7f),
            SHADOW = new DustOptions(Color.fromRGB(0x0B0414), 1.1f),
            BLOOD = new DustOptions(Color.fromRGB(0xB3001B), 0.9f),
            CLOT = new DustOptions(Color.fromRGB(0x4A0009), 0.7f),
            DUSK = new DustOptions(Color.fromRGB(0x3A1266), 0.7f);

    private static final BlockData DRIP = Material.REDSTONE_BLOCK.createBlockData();

    private final AstralPlugin plugin;
    private int tick;

    public LegRing(AstralPlugin plugin) {
        this.plugin = plugin;
    }

    /** Call every tick. */
    public void tick() {
        tick++;
        if (!plugin.getConfig().getBoolean("halo", true)) return;
        for (Player p : plugin.getServer().getOnlinePlayers()) {
            StarType type = plugin.data().powered(p.getUniqueId());
            if (type == null || p.isDead() || p.getGameMode() == GameMode.SPECTATOR || p.isInvisible()
                    || p.hasPotionEffect(PotionEffectType.INVISIBILITY)
                    || plugin.animation().isRunning(p.getUniqueId())) continue;
            switch (type) {
                case OCEAN -> water(p);
                case VELOCITY -> sparks(p);
                case VOID -> shadow(p);
                case FIRE -> fire(p);
                case BLOOD -> blood(p);
            }
        }
    }

    /** A thin ring of water, drawn by three streams, with drops falling off it. */
    private void water(Player p) {
        for (int i = 0; i < 3; i++) {
            double angle = tick * 0.42 + i * Math.PI * 2 / 3;
            p.getWorld().spawnParticle(Particle.DUST, at(p, angle, RADIUS, 0.04 * Math.sin(angle * 3)), 1, 0, 0, 0, 0, WATER);
            if (tick % 3 == 0) {
                p.getWorld().spawnParticle(Particle.DUST, at(p, angle + 0.2, RADIUS, 0.06), 1, 0, 0, 0, 0, FOAM);
            }
        }
        if (tick % 5 == 0) p.getWorld().spawnParticle(Particle.FALLING_WATER, at(p, random() * Math.PI * 2, RADIUS, 0), 1, 0, 0, 0, 0);
    }

    /** Four fast sparks that jump up and down. */
    private void sparks(Player p) {
        for (int i = 0; i < 4; i++) {
            double angle = tick * 0.55 + i * Math.PI / 2, jump = (random() - 0.5) * 0.3;
            Location at = at(p, angle, RADIUS, jump);
            p.getWorld().spawnParticle(Particle.ELECTRIC_SPARK, at, 1, 0.02, 0.02, 0.02, 0.02);
            if ((tick + i) % 2 == 0) p.getWorld().spawnParticle(Particle.DUST, at, 1, 0, 0, 0, 0, GOLD);
        }
    }

    /** Three slow wisps of darkness with smoke coming off them. */
    private void shadow(Player p) {
        for (int i = 0; i < 3; i++) {
            double angle = -tick * 0.16 + i * Math.PI * 2 / 3;
            Location at = at(p, angle, RADIUS, 0.12 * Math.sin(tick * 0.1 + i * 2));
            p.getWorld().spawnParticle(Particle.DUST, at, 1, 0.03, 0.03, 0.03, 0, tick % 4 == 0 ? DUSK : SHADOW);
            if ((tick + i * 4) % 12 == 0) drift(p, Particle.SMOKE, at, angle, -0.02, 0.005);
        }
    }

    /** Two small flames chasing each other, licking upwards. */
    private void fire(Player p) {
        for (int i = 0; i < 2; i++) {
            double angle = tick * 0.3 + i * Math.PI;
            Location at = at(p, angle, RADIUS, 0.05 * Math.sin(tick * 0.2 + i));
            drift(p, Particle.SMALL_FLAME, at, angle, 0.02, 0.012 + 0.015 * random());
            if ((tick + i * 8) % 16 == 0) drift(p, Particle.SMOKE, at, angle, 0.01, 0.02);
        }
    }

    /** Two thick streams of blood with darker drops behind them, dripping as they go round. */
    private void blood(Player p) {
        for (int i = 0; i < 2; i++) {
            double angle = tick * 0.24 + i * Math.PI, rise = 0.07 * Math.sin(tick * 0.15 + i * 2);
            p.getWorld().spawnParticle(Particle.DUST, at(p, angle, RADIUS, rise), 1, 0.01, 0.01, 0.01, 0, BLOOD);
            p.getWorld().spawnParticle(Particle.DUST, at(p, angle - 0.35, RADIUS, rise - 0.04), 1, 0, 0, 0, 0, CLOT);
            if ((tick + i * 5) % 10 == 0) {
                p.getWorld().spawnParticle(Particle.FALLING_DUST, at(p, angle, RADIUS, rise), 1, 0, 0, 0, 0, DRIP);
            }
        }
    }

    private static Location at(Player p, double angle, double radius, double rise) {
        return p.getLocation().add(Math.cos(angle) * radius, HEIGHT + rise, Math.sin(angle) * radius);
    }

    /** One particle that moves along the circle, and upwards, at these speeds. */
    private static void drift(Player p, Particle particle, Location at, double angle, double along, double up) {
        p.getWorld().spawnParticle(particle, at, 0, -Math.sin(angle) * along, up, Math.cos(angle) * along, 1);
    }

    private static double random() {
        return ThreadLocalRandom.current().nextDouble();
    }
}
