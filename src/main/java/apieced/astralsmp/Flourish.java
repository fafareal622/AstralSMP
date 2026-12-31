package apieced.astralsmp;

import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.IntConsumer;

/** Extra spectacle layered over the Ocean and Velocity abilities. It never changes what they do. */
public class Flourish {
    private static final Color GOLD = Color.fromRGB(0xFFB81F), PALE = Color.fromRGB(0xFFF6C8),
            SEA = Color.fromRGB(0x2E9BFF), FOAM = Color.fromRGB(0xBDF6FF);

    private static final Material[] TRAIL = {Material.YELLOW_STAINED_GLASS, Material.ORANGE_STAINED_GLASS,
            Material.WHITE_STAINED_GLASS};

    private final VoidFx fx;
    private final List<Show> shows = new ArrayList<>();

    private static class Show {
        int age;
        final int length;
        final IntConsumer frame;

        Show(int length, IntConsumer frame) {
            this.length = length;
            this.frame = frame;
        }
    }

    public Flourish(VoidFx fx) {
        this.fx = fx;
    }

    public void play(Player p, StarType type, Ability ability) {
        if (type == StarType.OCEAN) {
            if (ability == Ability.PRIMARY) vortex(p);
            else bath(p);
        } else if (type == StarType.VELOCITY) {
            if (ability == Ability.PRIMARY) dash(p);
            else instinct(p);
        }
    }

    public void tick() {
        for (Show show : new ArrayList<>(shows)) {
            show.frame.accept(show.age);
            if (++show.age >= show.length) shows.remove(show);
        }
    }

    private static void ring(World world, Location center, double radius, double turn, int points, Color color, float size) {
        for (int i = 0; i < points; i++) {
            double a = turn + i * Math.PI * 2 / points;
            world.spawnParticle(Particle.DUST, center.clone().add(Math.cos(a) * radius, 0, Math.sin(a) * radius), 1,
                    new Particle.DustOptions(color, size));
        }
    }

    private void vortex(Player p) {
        Vector forward = p.getLocation().getDirection().setY(0);
        if (forward.lengthSquared() < 0.01) forward = new Vector(0, 0, 1);
        Location center = p.getLocation().add(forward.normalize().multiply(4.5));
        World world = center.getWorld();
        world.playSound(center, Sound.ITEM_TRIDENT_THUNDER, 0.5f, 0.6f);
        shows.add(new Show(60, age -> {
            if (age % 2 != 0) return;
            double wave = (age % 20) / 20.0;
            ring(world, center.clone().add(0, 0.15, 0), 1 + wave * 4, 0, 40, FOAM, (float) (1.6 - wave));
            double height = (age % 30) / 30.0 * 8;
            ring(world, center.clone().add(0, height, 0), 1 + height * 0.3, age * 0.2, 14, SEA, 1.3f);
            world.spawnParticle(Particle.NAUTILUS, center.clone().add(0, 3, 0), 14, 1.5, 2, 1.5, 0.6);
            world.spawnParticle(Particle.FISHING, center.clone().add(0, 0.3, 0), 12, 1.8, 0.1, 1.8, 0.05);
            if (age >= 56) world.spawnParticle(Particle.SPLASH, center.clone().add(0, 4, 0), 250, 1.8, 2.5, 1.8, 0.2);
        }));
    }

    private void bath(Player p) {
        Location center = p.getLocation().add(0, 0.12, 0);
        World world = center.getWorld();
        world.spawnParticle(Particle.SPLASH, center, 200, 2, 0.2, 2, 0.1);
        world.playSound(center, Sound.BLOCK_BREWING_STAND_BREW, 1f, 0.7f);
        shows.add(new Show(200, age -> {
            if (age % 3 != 0) return;
            for (int offset : new int[]{0, 15}) {
                double wave = ((age + offset) % 30) / 30.0;
                ring(world, center, 0.3 + wave * 3.2, age * 0.02, 28, FOAM, (float) (1.3 - wave * 0.7));
            }
            world.spawnParticle(Particle.WHITE_SMOKE, center, 8, 2, 0.1, 2, 0.02);
            world.spawnParticle(Particle.BUBBLE_POP, center.clone().add(0, 0.3, 0), 14, 2, 0.2, 2, 0.02);
            world.spawnParticle(Particle.END_ROD, center.clone().add(0, 0.5, 0), 1, 2, 0.3, 2, 0.01);
            if (age % 30 == 0) world.playSound(center, Sound.BLOCK_BUBBLE_COLUMN_UPWARDS_AMBIENT, 1f, 1.3f);
        }));
    }

    private void dash(Player p) {
        World world = p.getWorld();
        Location start = p.getLocation().add(0, 1, 0);
        world.spawnParticle(Particle.SONIC_BOOM, start, 1);
        ring(world, start, 1.2, 0, 30, GOLD, 1.8f);
        UUID id = p.getUniqueId();
        shows.add(new Show(10, age -> {
            Player now = Bukkit.getPlayer(id);
            if (now == null || now.isDead() || now.isInvisible()) return;
            if (age % 2 == 0) fx.afterimage(now, now.getLocation(), Material.YELLOW_STAINED_GLASS, 15, 8);
            Location body = now.getLocation().add(0, 1, 0);
            world.spawnParticle(Particle.END_ROD, body, 6, 0.25, 0.5, 0.25, 0.04);
            world.spawnParticle(Particle.DUST, body, 10, 0.3, 0.6, 0.3, new Particle.DustOptions(PALE, 1.2f));
        }));
    }

    private void instinct(Player p) {
        UUID id = p.getUniqueId();
        Location[] last = {p.getLocation()};
        shows.add(new Show(100, age -> {
            Player now = Bukkit.getPlayer(id);
            if (now == null || now.isDead() || now.isInvisible()) return;
            World world = now.getWorld();
            // Yellow, orange and white copies left behind wherever the player has just been
            if (age % 2 == 0) {
                Location here = now.getLocation();
                if (last[0].getWorld().equals(world) && last[0].distanceSquared(here) > 0.04) {
                    fx.afterimage(now, last[0], TRAIL[age / 2 % TRAIL.length], 15, 10);
                    world.spawnParticle(Particle.DUST, last[0].clone().add(0, 1, 0), 6, 0.2, 0.6, 0.2,
                            new Particle.DustOptions(age % 4 == 0 ? GOLD : Color.fromRGB(0xFF7A1A), 1.3f));
                }
                last[0] = here;
            }
            Location feet = now.getLocation().add(0, 0.1, 0);
            for (int strand = 0; strand < 2; strand++) {
                double a = age * 0.35 + strand * Math.PI;
                world.spawnParticle(Particle.DUST, feet.clone().add(Math.cos(a) * 0.9, (age % 20) * 0.11, Math.sin(a) * 0.9),
                        2, new Particle.DustOptions(strand == 0 ? GOLD : PALE, 1.2f));
            }
            if (age % 20 == 0) {
                ring(world, feet, 2.0, 0, 44, GOLD, 1.0f);
                world.spawnParticle(Particle.ELECTRIC_SPARK, feet.clone().add(0, 1, 0), 30, 1, 0.8, 1, 0.3);
            }
        }));
    }
}
