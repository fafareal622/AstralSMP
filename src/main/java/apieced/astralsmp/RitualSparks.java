package apieced.astralsmp;

import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;

import java.util.concurrent.ThreadLocalRandom;

/**
 * The sparks and sounds around a ritual beacon, in the colours of the nine blocks it stands on. Nothing here needs the
 * beacon or its blocks to still be there.
 */
final class RitualSparks {
    /** When the beam fires, and when a summoning bursts. */
    private static final int FIRE = 30, FULL = 270;
    /** In half steps from the lowest pitch. Four chords that lead into each other, and a scale that climbs. */
    private static final int[][] CHORDS = {{0, 7, 16, 19}, {9, 16, 21, 24}, {5, 12, 17, 21}, {7, 14, 19, 23}};
    private static final int[] SCALE = {0, 4, 7, 9, 12, 14, 16, 19, 24};
    /** How often a new chord comes. Must match the beacon's pulse. */
    private static final int PULSE = 100;

    private RitualSparks() {
    }

    /** The blocks wake one by one and send their light winding into the beacon. Then the beam fires. */
    static void opening(Block beacon, int age) {
        World world = beacon.getWorld();
        Location top = top(beacon);
        if (age == 0) {
            world.playSound(top, Sound.ENTITY_WARDEN_SONIC_CHARGE, 2f, 1.2f);
            world.playSound(top, Sound.BLOCK_RESPAWN_ANCHOR_CHARGE, 2f, 0.6f);
        }
        if (age < FIRE) {
            for (int i = 0; i < 9; i++) {
                int start = i * 2;
                if (age < start) continue;
                Ore ore = ore(beacon, i);
                Location from = surface(beacon, i);
                if (age == start) {
                    world.spawnParticle(Particle.BLOCK, from, 18, 0.3, 0.15, 0.3, 0.1, ore.block.createBlockData());
                    world.spawnParticle(Particle.DUST_PILLAR, from, 8, 0.25, 0, 0.25, 0.1, ore.block.createBlockData());
                    world.playSound(from, Sound.BLOCK_NOTE_BLOCK_CHIME, 2f, pitch(SCALE[i]));
                    world.playSound(from, Sound.BLOCK_NOTE_BLOCK_BELL, 1f, pitch(SCALE[i]));
                }
                // winds inwards, up over the edge and down into the beacon, and all nine arrive together
                double p = (age - start) / (double) (FIRE - start);
                double a = i * Math.PI * 2 / 9 + p * p * 8;
                double r = 3.2 * (1 - p) + 0.15;
                Location head = top.clone().add(Math.cos(a) * r, Math.sin(p * Math.PI) * 2.2 - 0.9 * (1 - p), Math.sin(a) * r);
                world.spawnParticle(Particle.DUST, head, 3, 0.05, 0.05, 0.05, 0, new Particle.DustOptions(ore.color, 1.5f));
                if ((age + i) % 2 == 0) trail(from, head, ore.color, 12, false);
            }
            if (age % 3 == 0) world.spawnParticle(Particle.ELECTRIC_SPARK, top, 2 + age / 3, 0.35, 0.3, 0.35, 0.05);
            return;
        }
        if (age == FIRE) {
            world.spawnParticle(Particle.FLASH, top.clone().add(0, 0.8, 0), 1, 0, 0, 0, 0, Color.WHITE, true);
            world.spawnParticle(Particle.FIREWORK, top, 60, 0.2, 0.3, 0.2, 0.25);
            world.spawnParticle(Particle.END_ROD, top, 40, 0.15, 0.6, 0.15, 0.18);
            ring(beacon, 99, 0.8, 11, 26, true);
            world.playSound(top, Sound.ITEM_MACE_SMASH_GROUND_HEAVY, 3f, 0.5f);
            world.playSound(top, Sound.ENTITY_GENERIC_EXPLODE, 2f, 0.5f);
            world.playSound(top, Sound.ENTITY_WARDEN_SONIC_BOOM, 2f, 0.7f);
            world.playSound(top, Sound.BLOCK_BEACON_POWER_SELECT, 3f, 0.8f);
        } else if (age == FIRE + 7 || age == FIRE + 14) {
            ring(beacon, 54, 0.8, age == FIRE + 7 ? 8 : 5, 24, false);
        }
        // Light shooting up the beam, thinning out
        for (int i = age % 2; i < 9; i += age < FIRE + 15 ? 1 : 2) {
            double a = i * Math.PI * 2 / 9 + age * 0.35;
            trail(around(top, a, 0.7, 0), around(top, a + 2.5, 1.1, 26), ore(beacon, i).color, 18, true);
        }
        Ore ore = ore(beacon, age % 9);
        world.spawnParticle(Particle.DUST_COLOR_TRANSITION, top.clone().add(0, 3, 0), 6, 1.6, 1.8, 1.6, 0,
                new Particle.DustTransition(ore.color, Color.WHITE, 1f));
    }

    /** Glints, sparks and a wave with every pulse. Fewer than ten particle packets a tick on average. */
    static void steady(Block beacon, int age) {
        World world = beacon.getWorld();
        Location top = top(beacon);
        var random = ThreadLocalRandom.current();
        if (age == 0) {
            ring(beacon, 72, 0.9, 7.5, 24, false);
            world.playSound(top, Sound.BLOCK_AMETHYST_BLOCK_RESONATE, 0.8f, 0.7f);
        }
        if (age < 12 && age % 3 == 0) { // the notes of the chord one after another
            int[] chord = CHORDS[(int) ((world.getGameTime() - age) / PULSE % CHORDS.length)];
            world.playSound(top, Sound.BLOCK_NOTE_BLOCK_CHIME, 0.7f, pitch(chord[age / 3]));
            world.playSound(top, Sound.BLOCK_NOTE_BLOCK_HARP, 0.5f, pitch(chord[age / 3]));
        }

        // Each block lets a glint float up every third tick
        for (int i = age % 3; i < 9; i += 3) {
            Location from = surface(beacon, i).add(random.nextDouble(-0.4, 0.4), 0, random.nextDouble(-0.4, 0.4));
            Location to = from.clone().add(random.nextDouble(-0.4, 0.4), random.nextDouble(1.2, 3), random.nextDouble(-0.4, 0.4));
            trail(from, to, ore(beacon, i).color, random.nextInt(25, 50), false);
        }
        if (age % 4 == 0) {
            int i = random.nextInt(9);
            Ore ore = ore(beacon, i);
            Location at = surface(beacon, i);
            world.spawnParticle(Particle.BLOCK, at, 4, 0.35, 0.05, 0.35, 0, ore.block.createBlockData());
            world.spawnParticle(Particle.DUST_COLOR_TRANSITION, at, 3, 0.4, 0.2, 0.4, 0,
                    new Particle.DustTransition(Color.WHITE, ore.color, 0.8f));
        }
        if (age % 5 == 0) world.spawnParticle(Particle.END_ROD, top, 1, 0.5, 0.3, 0.5, 0.02);

        // A spark leaps from one block to another
        if (age % 14 == 7) {
            int from = random.nextInt(9), to = (from + random.nextInt(1, 9)) % 9;
            arc(surface(beacon, from), surface(beacon, to), ore(beacon, from).color, ore(beacon, to).color, 1.2);
            world.playSound(top, Sound.BLOCK_AMETHYST_BLOCK_HIT, 0.6f, 1.4f + random.nextFloat() * 0.5f);
        }
        // And lightning runs up the beam
        if (age % 50 == 30) {
            Color color = ore(beacon, random.nextInt(9)).color;
            double turn = random.nextDouble(Math.PI * 2);
            for (int k = 0; k < 16; k++) {
                Location at = around(top, turn + k * 0.5, random.nextDouble(0.5, 0.9), k * 0.6);
                trail(at, around(top, turn + k * 0.5 + 0.9, 0.9, k * 0.6 + 1.6), color, 10 + k, false);
                if (k % 2 == 0) world.spawnParticle(Particle.ELECTRIC_SPARK, at, 2, 0.05, 0.1, 0.05, 0.02);
            }
            world.playSound(top, Sound.ITEM_TRIDENT_RETURN, 0.5f, 1.7f);
        }
    }

    /** The light of the nine blocks flows up into what is forming above the beacon, more and more of it. */
    static void summoning(Block beacon, int age) {
        if (age >= FULL) return;
        World world = beacon.getWorld();
        Location heart = top(beacon).add(0, 3, 0);
        var random = ThreadLocalRandom.current();
        double p = age / (double) FULL;
        int streams = 2 + (int) (p * 7);
        for (int k = 0; k < streams; k++) {
            int i = (age + k) % 9;
            Location from = surface(beacon, i).add(random.nextDouble(-0.3, 0.3), 0, random.nextDouble(-0.3, 0.3));
            Location to = heart.clone().add(random.nextDouble(-0.2, 0.2), random.nextDouble(-0.2, 0.2), random.nextDouble(-0.2, 0.2));
            trail(from, to, ore(beacon, i).color, 26 - (int) (p * 14), false);
        }
        // Waves running inwards, closer and closer together
        if (age % (age < 110 ? 40 : age < 215 ? 25 : 12) == 0) {
            ring(beacon, 45, 7, 1.2, 18, false);
            world.playSound(heart, Sound.BLOCK_BEACON_AMBIENT, 2f, (float) (0.6 + p));
        }
        // Lightning holds it in place at the end
        if (age >= 150 && age % (age < 215 ? 12 : 5) == 0) {
            int i = random.nextInt(9);
            Color color = ore(beacon, i).color;
            arc(surface(beacon, i), heart, color, Color.WHITE, 0.8);
            world.playSound(heart, Sound.BLOCK_AMETHYST_BLOCK_HIT, 1.2f, (float) (0.8 + p));
        }
    }

    /** Nine fans of light, one for each block. */
    static void burst(Block beacon) {
        World world = beacon.getWorld();
        Location heart = top(beacon).add(0, 3, 0);
        var random = ThreadLocalRandom.current();
        for (int i = 0; i < 9; i++) {
            Color color = ore(beacon, i).color;
            for (int k = 0; k < 14; k++) {
                double a = (i + random.nextDouble(-0.35, 0.35)) * Math.PI * 2 / 9;
                double rise = random.nextDouble(-0.25, 1.1), far = random.nextDouble(5, 10);
                Location to = around(heart, a, Math.cos(rise) * far, Math.sin(rise) * far);
                trail(heart, to, color, random.nextInt(16, 34), true);
            }
            // what the fan leaves behind, sinking through the air
            world.spawnParticle(Particle.DUST_COLOR_TRANSITION, around(heart, i * Math.PI * 2 / 9, 4, 1.5), 16, 1.2, 1.2, 1.2, 0,
                    new Particle.DustTransition(Color.WHITE, color, 1.6f));
        }
        world.spawnParticle(Particle.FLASH, heart, 1, 0, 0, 0, 0, Color.WHITE, true);
        world.spawnParticle(Particle.END_ROD, heart, 60, 0.3, 0.3, 0.3, 0.35);
        ring(beacon, 99, 0.8, 13, 30, true);
        world.playSound(heart, Sound.ENTITY_FIREWORK_ROCKET_TWINKLE, 4f, 0.9f);
        world.playSound(heart, Sound.ITEM_MACE_SMASH_GROUND_HEAVY, 3f, 0.6f);
        for (int note : CHORDS[0]) world.playSound(heart, Sound.BLOCK_NOTE_BLOCK_BELL, 2f, pitch(note));
    }

    /** The light comes down as glitter. The blocks may be gone by now, so this goes by their places. */
    static void closing(Block beacon) {
        World world = beacon.getWorld();
        Location top = top(beacon);
        var random = ThreadLocalRandom.current();
        Ore[] ores = Ore.values();
        for (int i = 0; i < ores.length; i++) {
            Color color = ores[i].color;
            for (int k = 0; k < 7; k++) {
                double a = random.nextDouble(Math.PI * 2), high = random.nextDouble(2, 14);
                trail(around(top, a, 0.5, high), around(top, a + 1, random.nextDouble(1.5, 5), -0.8), color, random.nextInt(20, 55), true);
            }
            Location along = top.clone().add(0, 1 + i * 0.9, 0);
            world.spawnParticle(Particle.FALLING_DUST, along, 6, 0.5, 0.5, 0.5, 0, ores[i].block.createBlockData());
            world.spawnParticle(Particle.DUST_COLOR_TRANSITION, along, 8, 0.6, 0.6, 0.6, 0,
                    new Particle.DustTransition(color, Color.fromRGB(0x15101C), 1.3f));
        }
        world.spawnParticle(Particle.END_ROD, top.clone().add(0, 4, 0), 30, 0.4, 3, 0.4, 0.03);
        world.playSound(top, Sound.BLOCK_AMETHYST_CLUSTER_BREAK, 2f, 0.6f);
        world.playSound(top, Sound.BLOCK_CONDUIT_DEACTIVATE, 2f, 0.7f);
        for (int note : CHORDS[1]) world.playSound(top, Sound.BLOCK_NOTE_BLOCK_CHIME, 1.5f, pitch(note - 9));
    }

    /** The middle of the beacon's top. */
    private static Location top(Block beacon) {
        return beacon.getLocation().add(0.5, 1, 0.5);
    }

    /** Which ore is under the beacon here, row by row. */
    private static Ore ore(Block beacon, int i) {
        Ore ore = Ore.of(beacon.getRelative(i % 3 - 1, -1, i / 3 - 1).getType());
        return ore != null ? ore : Ore.values()[i];
    }

    /** Just above that block. The one in the middle has the beacon on top of it, so its light comes out of that. */
    private static Location surface(Block beacon, int i) {
        return beacon.getLocation().add(i % 3 - 0.5, i == 4 ? 1.05 : 0.05, i / 3 - 0.5);
    }

    private static Location around(Location middle, double angle, double radius, double up) {
        return middle.clone().add(Math.cos(angle) * radius, up, Math.sin(angle) * radius);
    }

    /** A wave in nine colours over the ground, from one radius to another. The particles move by themselves. */
    private static void ring(Block beacon, int points, double from, double to, int ticks, boolean far) {
        Location ground = top(beacon).add(0, -0.85, 0);
        for (int k = 0; k < points; k++) {
            double a = k * Math.PI * 2 / points;
            trail(around(ground, a, from, 0), around(ground, a + 0.35, to, 0), ore(beacon, k * 9 / points).color, ticks, far);
        }
    }

    /** A jagged line of sparks that bends upwards, going from one colour to the other. */
    private static void arc(Location from, Location to, Color first, Color last, double bend) {
        World world = from.getWorld();
        var random = ThreadLocalRandom.current();
        int points = 10;
        for (int k = 0; k <= points; k++) {
            double p = k / (double) points, loose = Math.sin(p * Math.PI);
            Location at = from.clone().add(
                    (to.getX() - from.getX()) * p + random.nextDouble(-0.12, 0.12) * loose,
                    (to.getY() - from.getY()) * p + bend * loose + random.nextDouble(-0.12, 0.12) * loose,
                    (to.getZ() - from.getZ()) * p + random.nextDouble(-0.12, 0.12) * loose);
            world.spawnParticle(Particle.DUST, at, 1, 0, 0, 0, 0, new Particle.DustOptions(mix(first, last, p), 0.7f));
            if (k % 2 == 0) world.spawnParticle(Particle.ELECTRIC_SPARK, at, 1, 0.02, 0.02, 0.02, 0.01);
        }
    }

    private static Color mix(Color a, Color b, double p) {
        return Color.fromRGB((int) (a.getRed() + (b.getRed() - a.getRed()) * p),
                (int) (a.getGreen() + (b.getGreen() - a.getGreen()) * p),
                (int) (a.getBlue() + (b.getBlue() - a.getBlue()) * p));
    }

    /** One glowing particle that drifts to a spot and goes out there. Far ones can be seen from much further away. */
    private static void trail(Location from, Location to, Color color, int ticks, boolean far) {
        from.getWorld().spawnParticle(Particle.TRAIL, from, 1, 0, 0, 0, 0, new Particle.Trail(to, color, ticks), far);
    }

    /** From 0 to 24 half steps above the lowest pitch a note can have. */
    private static float pitch(int steps) {
        return (float) Math.pow(2, (steps - 12) / 12.0);
    }
}
