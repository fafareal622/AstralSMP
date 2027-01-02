package apieced.astralsmp;

import org.bukkit.Color;
import org.bukkit.FireworkEffect;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Firework;
import org.bukkit.inventory.meta.FireworkMeta;
import org.bukkit.util.Vector;

import java.util.concurrent.ThreadLocalRandom;

/**
 * The sparks and sounds around a ritual beacon, in the colours of the nine blocks it stands on. Nothing here needs the
 * beacon or its blocks to still be there.
 */
final class RitualSparks {
    /** Marks the rockets, which mustn't hurt anyone. */
    static final String ROCKET = "astral_ritual_rocket";
    /** When the beam comes on, and when a summoning bursts. */
    static final int FIRE = 30;
    private static final int FULL = 270;
    /** In half steps from the lowest pitch. Four chords that lead into each other, and a scale that climbs. */
    private static final int[][] CHORDS = {{0, 7, 16, 19}, {9, 16, 21, 24}, {5, 12, 17, 21}, {7, 14, 19, 23}};
    private static final int[] SCALE = {0, 4, 7, 9, 12, 14, 16, 19, 24};
    /** How often a new chord comes. Must match the beacon's pulse. */
    private static final int PULSE = 100;

    private RitualSparks() {
    }

    /** The blocks wake one by one, each with its own effect, and throw it into the beacon. Then the beam fires. */
    static void opening(Block beacon, int age) {
        World world = beacon.getWorld();
        Location top = top(beacon);
        if (age < 0) { // the blocks only smoulder until it is time
            own(ore(beacon, Math.floorMod(age, 9)), surface(beacon, Math.floorMod(age, 9)), 2, 0.3);
            world.spawnParticle(Particle.PORTAL, top, 3, 0.2, 0.2, 0.2, 1);
            if (age % 10 == 0) world.playSound(top, Sound.BLOCK_AMETHYST_BLOCK_RESONATE, 1f, 0.6f);
            return;
        }
        if (age == 0) {
            world.playSound(top, Sound.ENTITY_WARDEN_SONIC_CHARGE, 2f, 1.2f);
            world.playSound(top, Sound.BLOCK_RESPAWN_ANCHOR_CHARGE, 2f, 0.6f);
            world.spawnParticle(Particle.TRIAL_SPAWNER_DETECTION, top, 30, 1.2, 0.3, 1.2, 0.02);
        }
        if (age < FIRE) {
            for (int i = 0; i < 9; i++) {
                int start = i * 2;
                if (age < start) continue;
                Ore ore = ore(beacon, i);
                Location from = surface(beacon, i);
                if (age == start) {
                    own(ore, from, 14, 0.3);
                    world.spawnParticle(Particle.DUST_PILLAR, from, 12, 0.25, 0, 0.25, 0.1, ore.block.createBlockData());
                    world.playSound(from, Sound.BLOCK_NOTE_BLOCK_CHIME, 2f, pitch(SCALE[i]));
                    world.playSound(from, Sound.BLOCK_NOTE_BLOCK_BELL, 1f, pitch(SCALE[i]));
                }
                // over the edge of the beacon and down into it, and all nine arrive together
                double p = (age - start) / (double) (FIRE - start);
                Location head = from.clone().add((top.getX() - from.getX()) * p, (top.getY() - from.getY()) * p + Math.sin(p * Math.PI) * 1.8,
                        (top.getZ() - from.getZ()) * p);
                own(ore, head, 2, 0.06);
                if ((age + i) % 3 == 0) trail(from, head, ore.color, 12, false);
            }
            // drawn in from all around, more and more of it
            world.spawnParticle(Particle.PORTAL, top, 4 + age / 2, 0.2, 0.2, 0.2, 1.5);
            if (age % 3 == 0) world.spawnParticle(Particle.ELECTRIC_SPARK, top, 2 + age / 3, 0.35, 0.3, 0.35, 0.05);
            return;
        }
        if (age == FIRE) {
            world.spawnParticle(Particle.FLASH, top.clone().add(0, 0.8, 0), 1, 0, 0, 0, 0, Color.WHITE, true);
            world.spawnParticle(Particle.GUST_EMITTER_LARGE, top, 1, 0, 0, 0, 0);
            world.spawnParticle(Particle.TOTEM_OF_UNDYING, top, 120, 0.2, 0.4, 0.2, 0.6);
            world.spawnParticle(Particle.FIREWORK, top, 80, 0.2, 0.3, 0.2, 0.3);
            world.spawnParticle(Particle.END_ROD, top, 50, 0.15, 0.6, 0.15, 0.2);
            world.spawnParticle(Particle.LAVA, top, 16, 0.3, 0.1, 0.3, 0);
            ring(beacon, 99, 0.8, 11, 26, true);
            wave(beacon, Particle.CLOUD, 40, 0.45);
            for (int i = 0; i < 9; i++) rocket(beacon, i, 20 + i);
            world.playSound(top, Sound.ITEM_MACE_SMASH_GROUND_HEAVY, 3f, 0.5f);
            world.playSound(top, Sound.ENTITY_GENERIC_EXPLODE, 2f, 0.5f);
            world.playSound(top, Sound.ENTITY_WARDEN_SONIC_BOOM, 2f, 0.7f);
            world.playSound(top, Sound.BLOCK_BEACON_POWER_SELECT, 3f, 0.8f);
        } else if (age == FIRE + 7 || age == FIRE + 14) {
            ring(beacon, 54, 0.8, age == FIRE + 7 ? 8 : 5, 24, false);
        }
        // Sonic booms one above the other, as the beam breaks through the sky
        if (age < FIRE + 20 && age % 2 == 0) {
            world.spawnParticle(Particle.SONIC_BOOM, top.clone().add(0, 1 + (age - FIRE) * 1.6, 0), 1, 0, 0, 0, 0, null, true);
        }
        // Light shooting straight up along the beam, thinning out
        for (int i = age % 2; i < 9; i += age < FIRE + 15 ? 1 : 2) {
            double a = i * Math.PI * 2 / 9;
            trail(around(top, a, 0.7, 0), around(top, a, 0.9, 26), ore(beacon, i).color, 18, true);
        }
        climb(top, 3, 0.6);
        idle(beacon, age);
    }

    /** What goes on all the time, and a wave with every pulse. About fifteen particle packets a tick on average. */
    static void steady(Block beacon, int age) {
        World world = beacon.getWorld();
        Location top = top(beacon);
        var random = ThreadLocalRandom.current();
        long pulse = (world.getGameTime() - age) / PULSE;
        if (age == 0) {
            ring(beacon, 72, 0.9, 7.5, 24, false);
            wave(beacon, Particle.CLOUD, 24, 0.28);
            world.spawnParticle(Particle.GUST, top.clone().add(0, 0.3, 0), 1, 0, 0, 0, 0);
            world.spawnParticle(Particle.TOTEM_OF_UNDYING, top, 45, 0.2, 0.3, 0.2, 0.4);
            world.spawnParticle(Particle.FIREWORK, top, 25, 0.2, 0.5, 0.2, 0.15);
            if (pulse % 4 == 2) rocket(beacon, random.nextInt(9), 24);
            world.playSound(top, Sound.BLOCK_AMETHYST_BLOCK_RESONATE, 0.8f, 0.7f);
        }
        if (age < 12 && age % 3 == 0) { // the notes of the chord one after another
            int[] chord = CHORDS[(int) (pulse % CHORDS.length)];
            world.playSound(top, Sound.BLOCK_NOTE_BLOCK_CHIME, 0.7f, pitch(chord[age / 3]));
            world.playSound(top, Sound.BLOCK_NOTE_BLOCK_HARP, 0.5f, pitch(chord[age / 3]));
            world.spawnParticle(Particle.NOTE, around(top, age * 0.9, 1, 0.5), 0, chord[age / 3] / 24.0, 0, 0, 1);
        }
        idle(beacon, age);

        // Every block takes a turn at showing off
        if (age % 11 == 5) {
            int i = (int) ((pulse * 9 + age / 11) % 9);
            own(ore(beacon, i), surface(beacon, i), 16, 0.35);
            world.spawnParticle(Particle.DUST_PILLAR, surface(beacon, i), 10, 0.25, 0, 0.25, 0.1, ore(beacon, i).block.createBlockData());
        }
        // A spark leaps from one block to another
        if (age % 14 == 7) {
            int from = random.nextInt(9), to = (from + random.nextInt(1, 9)) % 9;
            arc(surface(beacon, from), surface(beacon, to), ore(beacon, from).color, ore(beacon, to).color, 1.2);
            world.playSound(top, Sound.BLOCK_AMETHYST_BLOCK_HIT, 0.6f, 1.4f + random.nextFloat() * 0.5f);
        }
        // And a charge shoots straight up the beam
        if (age % 50 == 30) {
            for (int k = 0; k < 12; k++) world.spawnParticle(Particle.ELECTRIC_SPARK, top.clone().add(0, k * 0.9, 0), 6, 0.35, 0.3, 0.35, 0.3);
            climb(top, 14, 0.9);
            world.playSound(top, Sound.ITEM_TRIDENT_RETURN, 0.5f, 1.7f);
        }
    }

    /** The effects that never stop: the blocks' own, sparks climbing the beam, letters flying in and a haze on the ground. */
    private static void idle(Block beacon, int age) {
        World world = beacon.getWorld();
        Location top = top(beacon);
        var random = ThreadLocalRandom.current();
        own(ore(beacon, age % 9), surface(beacon, age % 9), 3, 0.35);
        own(ore(beacon, (age + 4) % 9), surface(beacon, (age + 4) % 9), 3, 0.35);
        climb(top, age % 2 + 1, 0.25);
        for (int k = 0; k < 3; k++) { // ENCHANT flies from (position + offset) to the position
            double a = random.nextDouble(Math.PI * 2), r = random.nextDouble(2.5, 5.5);
            world.spawnParticle(Particle.ENCHANT, top.clone().add(0, random.nextDouble(0.5, 3), 0), 0,
                    Math.cos(a) * r, random.nextDouble(-1.5, 1.5), Math.sin(a) * r, 1);
        }
        if (age % 2 == 0) world.spawnParticle(Particle.REVERSE_PORTAL, top, 5, 0.3, 0.2, 0.3, 0.04);
        if (age % 3 == 0) world.spawnParticle(Particle.DRAGON_BREATH, around(top, random.nextDouble(Math.PI * 2), random.nextDouble(2.5, 4.2), -0.85),
                2, 0.3, 0.02, 0.3, 0.005, 1f);
        if (age % 5 == 0) world.spawnParticle(Particle.TOTEM_OF_UNDYING, top, 3, 0.2, 0.2, 0.2, 0.25);
        if (age % 6 == 0) world.spawnParticle(Particle.GLOW, top.clone().add(0, 2, 0), 4, 2.2, 1.5, 2.2, 0);
        if (age % 10 == 0) world.spawnParticle(Particle.FIREFLY, top.clone().add(0, 1, 0), 3, 4, 1, 4, 0);
    }

    /** The light of the nine blocks flows up into what is forming above the beacon, more and more of it. */
    static void summoning(Block beacon, int age) {
        if (age >= FULL) return;
        World world = beacon.getWorld();
        Location heart = top(beacon).add(0, 3, 0);
        var random = ThreadLocalRandom.current();
        idle(beacon, age);
        double p = age / (double) FULL;
        int streams = 2 + (int) (p * 7);
        for (int k = 0; k < streams; k++) {
            int i = (age + k) % 9;
            Location from = surface(beacon, i).add(random.nextDouble(-0.3, 0.3), 0, random.nextDouble(-0.3, 0.3));
            Location to = heart.clone().add(random.nextDouble(-0.2, 0.2), random.nextDouble(-0.2, 0.2), random.nextDouble(-0.2, 0.2));
            trail(from, to, ore(beacon, i).color, 26 - (int) (p * 14), false);
        }
        // Everything around is pulled in, and souls and flames rise from the ground
        world.spawnParticle(Particle.PORTAL, heart, 3 + (int) (p * 20), 0.2, 0.2, 0.2, 1 + p * 2);
        if (age % 6 == 0) world.spawnParticle(Particle.SCULK_SOUL, top(beacon).add(0, -0.8, 0), 1 + (int) (p * 4), 2, 0, 2, 0.04);
        if (age % 2 == 0) {
            Particle[] fires = {Particle.FLAME, Particle.SOUL_FIRE_FLAME, Particle.COPPER_FIRE_FLAME};
            for (Particle fire : fires) {
                fly(world, fire, around(top(beacon), random.nextDouble(Math.PI * 2), random.nextDouble(1.8, 4.5), -0.9), 0, 0.02 + p * 0.08, 0);
            }
        }
        // Waves running inwards, closer and closer together
        if (age % (age < 110 ? 40 : age < 215 ? 25 : 12) == 0) {
            ring(beacon, 45, 7, 1.2, 18, false);
            world.spawnParticle(Particle.TOTEM_OF_UNDYING, heart, 20, 0.2, 0.2, 0.2, 0.3 + p * 0.3);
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

    /** Nine fans of light and nine rockets, one for each block. */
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
            Location fan = around(heart, i * Math.PI * 2 / 9, 4, 1.5);
            own(ore(beacon, i), fan, 20, 0.9);
            world.spawnParticle(Particle.DUST_COLOR_TRANSITION, fan, 16, 1.2, 1.2, 1.2, 0, new Particle.DustTransition(Color.WHITE, color, 1.6f));
            rocket(beacon, i, 16 + i * 2);
        }
        world.spawnParticle(Particle.FLASH, heart, 1, 0, 0, 0, 0, Color.WHITE, true);
        world.spawnParticle(Particle.SONIC_BOOM, heart, 1, 0, 0, 0, 0, null, true);
        world.spawnParticle(Particle.GUST_EMITTER_LARGE, heart, 1, 0, 0, 0, 0);
        world.spawnParticle(Particle.TOTEM_OF_UNDYING, heart, 200, 0.3, 0.3, 0.3, 0.9);
        world.spawnParticle(Particle.END_ROD, heart, 80, 0.3, 0.3, 0.3, 0.35);
        world.spawnParticle(Particle.DRAGON_BREATH, heart, 60, 0.3, 0.3, 0.3, 0.15, 1f);
        world.spawnParticle(Particle.LAVA, heart, 25, 0.4, 0.3, 0.4, 0);
        ring(beacon, 99, 0.8, 13, 30, true);
        wave(beacon, Particle.CLOUD, 48, 0.55);
        wave(beacon, Particle.SOUL_FIRE_FLAME, 36, 0.35);
        world.playSound(heart, Sound.ITEM_TOTEM_USE, 1.5f, 1.2f);
        world.playSound(heart, Sound.ENTITY_FIREWORK_ROCKET_TWINKLE, 4f, 0.9f);
        world.playSound(heart, Sound.ITEM_MACE_SMASH_GROUND_HEAVY, 3f, 0.6f);
        for (int note : CHORDS[0]) world.playSound(heart, Sound.BLOCK_NOTE_BLOCK_BELL, 2f, pitch(note));
    }

    /** The light comes down as glitter, ash and smoke. The blocks may be gone by now, so this goes by their places. */
    static void closing(Block beacon) {
        World world = beacon.getWorld();
        Location top = top(beacon);
        var random = ThreadLocalRandom.current();
        Ore[] ores = Ore.values();
        for (int i = 0; i < ores.length; i++) {
            Color color = ores[i].color;
            for (int k = 0; k < 7; k++) {
                double a = random.nextDouble(Math.PI * 2), high = random.nextDouble(2, 14);
                trail(around(top, a, 0.5, high), around(top, a, random.nextDouble(1.5, 5), -0.8), color, random.nextInt(20, 55), true);
            }
            own(ores[i], surface(beacon, i), 8, 0.4);
            Location along = top.clone().add(0, 1 + i * 0.9, 0);
            world.spawnParticle(Particle.FALLING_DUST, along, 6, 0.5, 0.5, 0.5, 0, ores[i].block.createBlockData());
            world.spawnParticle(Particle.DUST_COLOR_TRANSITION, along, 8, 0.6, 0.6, 0.6, 0,
                    new Particle.DustTransition(color, Color.fromRGB(0x15101C), 1.3f));
        }
        world.spawnParticle(Particle.END_ROD, top.clone().add(0, 4, 0), 30, 0.4, 3, 0.4, 0.03);
        world.spawnParticle(Particle.WHITE_ASH, top.clone().add(0, 3, 0), 150, 2.5, 2.5, 2.5, 0);
        world.spawnParticle(Particle.SCULK_SOUL, top, 12, 0.8, 0.2, 0.8, 0.05);
        world.spawnParticle(Particle.CAMPFIRE_COSY_SMOKE, top, 8, 0.25, 0.1, 0.25, 0.02);
        world.spawnParticle(Particle.POOF, top, 25, 0.5, 0.3, 0.5, 0.05);
        world.playSound(top, Sound.BLOCK_AMETHYST_CLUSTER_BREAK, 2f, 0.6f);
        world.playSound(top, Sound.BLOCK_CONDUIT_DEACTIVATE, 2f, 0.7f);
        for (int note : CHORDS[1]) world.playSound(top, Sound.BLOCK_NOTE_BLOCK_CHIME, 1.5f, pitch(note - 9));
    }

    /** The effect Minecraft itself has for this block, or the one that suits it best. */
    static void own(Ore ore, Location at, int count, double spread) {
        World world = at.getWorld();
        switch (ore) {
            case GOLD -> world.spawnParticle(Particle.WAX_ON, at, count, spread, spread / 2, spread, 6);
            case IRON -> world.spawnParticle(Particle.ELECTRIC_SPARK, at, count, spread, spread / 2, spread, 0.25);
            case DIAMOND -> world.spawnParticle(Particle.GLOW, at, count, spread, spread / 2, spread, 0.1);
            case REDSTONE -> world.spawnParticle(Particle.DUST, at, count, spread, spread / 2, spread, 0, new Particle.DustOptions(ore.color, 1.2f));
            case LAPIS -> {
                world.spawnParticle(Particle.ENCHANT, at, count, 0, 0, 0, 0.5 + spread);
                world.spawnParticle(Particle.NAUTILUS, at, 1 + count / 3, 0, 0, 0, 0.5 + spread);
            }
            case COAL -> {
                world.spawnParticle(Particle.FLAME, at, count, spread, spread / 2, spread, 0.02);
                world.spawnParticle(Particle.SMOKE, at, count, spread, spread / 2, spread, 0.01);
            }
            case COPPER -> {
                world.spawnParticle(Particle.COPPER_FIRE_FLAME, at, count, spread, spread / 2, spread, 0.02);
                world.spawnParticle(Particle.SCRAPE, at, 1 + count / 3, spread, spread / 2, spread, 4);
            }
            case EMERALD -> world.spawnParticle(Particle.HAPPY_VILLAGER, at, count, spread, spread / 2, spread, 0);
            case NETHERITE -> {
                world.spawnParticle(Particle.SOUL_FIRE_FLAME, at, count, spread, spread / 2, spread, 0.02);
                if (count > 2) world.spawnParticle(Particle.SOUL, at, count / 3, spread, 0, spread, 0.03);
            }
        }
    }

    /** One particle that flies this way. */
    private static void fly(World world, Particle particle, Location at, double x, double y, double z) {
        world.spawnParticle(particle, at, 0, x, y, z, 1);
    }

    /** End rod sparks flying straight up around the beam. */
    private static void climb(Location top, int count, double speed) {
        var random = ThreadLocalRandom.current();
        for (int k = 0; k < count; k++) {
            fly(top.getWorld(), Particle.END_ROD, around(top, random.nextDouble(Math.PI * 2), random.nextDouble(0.45, 0.8), 0.1),
                    0, speed * random.nextDouble(0.7, 1.3), 0);
        }
    }

    /** Particles rushing outwards over the ground. */
    private static void wave(Block beacon, Particle particle, int count, double speed) {
        for (int k = 0; k < count; k++) {
            double a = k * Math.PI * 2 / count;
            fly(beacon.getWorld(), particle, around(top(beacon), a, 1.6, -0.8), Math.cos(a) * speed, 0.01, Math.sin(a) * speed);
        }
    }

    /** A real firework in the colour of a block, going up from it. Ritual keeps it from hurting anyone. */
    private static void rocket(Block beacon, int i, int ticks) {
        Ore ore = ore(beacon, i);
        FireworkEffect effect = FireworkEffect.builder().with(i % 2 == 0 ? FireworkEffect.Type.BALL_LARGE : FireworkEffect.Type.BURST)
                .withColor(ore.color).withFade(Color.WHITE).trail(true).flicker(true).build();
        beacon.getWorld().spawn(surface(beacon, i), Firework.class, f -> {
            FireworkMeta meta = f.getFireworkMeta();
            meta.addEffect(effect);
            f.setFireworkMeta(meta);
            f.setTicksToDetonate(ticks); // after the meta, which sets a time of its own
            f.setVelocity(new Vector(i % 3 - 1, 0, i / 3 - 1).multiply(0.02).setY(0.05));
            f.setPersistent(false);
            f.addScoreboardTag(ROCKET);
        });
    }

    /** The middle of the beacon's top. */
    private static Location top(Block beacon) {
        return beacon.getLocation().add(0.5, 1, 0.5);
    }

    /** Which ore is under the beacon here, row by row. */
    static Ore ore(Block beacon, int i) {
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
