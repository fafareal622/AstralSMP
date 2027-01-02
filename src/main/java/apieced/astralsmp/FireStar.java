package apieced.astralsmp;

import io.papermc.paper.event.player.PrePlayerAttackEntityEvent;
import net.kyori.adventure.text.Component;
import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Predicate;

/** Fire star. The colour of its bar decides what Ember Wave and Ignition Burst do, and a full small bar gives a Fireball. */
public class FireStar implements Star, Listener {
    private static final int LEVELS = 50; // must match fire_meter in art.py
    private static final double CHARGE = 0.5;

    // Ember Wave, by colour: blocks, degrees, seconds of fire and damage
    private static final double[] REACH = {4, 6, 8}, SPREAD = {40, 60, 80}, DAMAGE = {2, 5, 8};
    private static final int[] BURN_SECONDS = {4, 6, 8};
    private static final int WAVE_TICKS = 10;

    private static final int WINDUP = 50, BURST_BURN = 80;
    private static final double BURST_RADIUS = 3.5, BURST_FIRE = 3;

    private static final int BEAM_TICKS = 80, BEAM_STUN = 30, BEAM_BURN = 60;
    private static final double BEAM_LENGTH = 12, BEAM_DAMAGE = 2;
    /** How far below its real path the beam is drawn, and half of how high it looks. */
    private static final double LOWER = 0.9, FLAT = 0.3;

    private static final int BALL_TICKS = 300;
    /** A charged creeper's explosion, and a ghast fireball's acceleration. */
    private static final float BALL_POWER = 6;
    private static final double BALL_SPEED = 0.1;
    static final String BALL = "astral_fireball";

    private static final Color EMBER = Color.fromRGB(0xFF7A18), GOLD = Color.fromRGB(0xFFC43C),
            HOT = Color.fromRGB(0xFFF6CE), DEEP = Color.fromRGB(0xC41E0E);

    private final AstralPlugin plugin;
    private final Scorch scorch;
    private final Stun stun;
    private final Weapons weapons;
    private final Predicate<LivingEntity> dodging;
    private final Map<UUID, Rider> riders = new HashMap<>();
    private final List<Wave> waves = new ArrayList<>();
    private final Map<UUID, Integer> bursts = new HashMap<>(); // ticks of windup so far
    private final Map<UUID, Beam> beams = new HashMap<>();
    private final Map<UUID, Ball> balls = new HashMap<>();
    private final List<LargeFireball> flying = new ArrayList<>();
    private final Map<UUID, UUID> directHits = new HashMap<>(); // fireball to whoever it flew into

    private static class Rider {
        double meter, shown;
    }

    private static class Wave {
        UUID owner;
        Location start;
        Vector ahead;
        Heat heat;
        int age;
        final Set<UUID> hit = new HashSet<>();
    }

    private static class Beam {
        int age;
        final Map<UUID, Integer> lastHit = new HashMap<>();
    }

    private static class Ball {
        ItemDisplay body;
        Interaction hitbox;
        int age;
    }

    public FireStar(AstralPlugin plugin, Scorch scorch, Stun stun, Predicate<LivingEntity> dodging) {
        this.plugin = plugin;
        this.scorch = scorch;
        this.stun = stun;
        this.dodging = dodging;
        weapons = new Weapons(plugin);
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }

    private Rider rider(UUID id) {
        return riders.computeIfAbsent(id, k -> new Rider());
    }

    private static Particle.DustOptions dust(Color color, double size) {
        return new Particle.DustOptions(color, (float) size);
    }

    private static Color tint(Heat heat) {
        return heat == Heat.WHITE ? HOT : heat == Heat.ORANGE ? EMBER : DEEP;
    }

    // The bars

    /** Fills the small bar. A full one is this star's flow state. */
    private void charge(Player p, double amount) {
        Rider rider = rider(p.getUniqueId());
        boolean before = rider.meter >= 1;
        rider.meter = Math.min(1, rider.meter + amount);
        if (before || rider.meter < 1) return;
        p.sendMessage(Text.star(StarType.FIRE, "✹", "Fireball is ready to use"));
        p.getWorld().playSound(p.getLocation(), Sound.ENTITY_BLAZE_AMBIENT, 1f, 0.6f);
        p.getWorld().playSound(p.getLocation(), Sound.ITEM_FIRECHARGE_USE, 1f, 0.6f);
        p.getWorld().playSound(p.getLocation(), Sound.BLOCK_RESPAWN_ANCHOR_CHARGE, 1f, 1.2f);
        p.getWorld().spawnParticle(Particle.LAVA, p.getLocation().add(0, 1, 0), 25, 0.4, 0.6, 0.4);
    }

    @Override
    public boolean inFlow(UUID id) {
        Rider rider = riders.get(id);
        return rider != null && rider.meter >= 1;
    }

    @Override
    public void enterFlow(Player p, int now) {
        charge(p, 1);
    }

    @Override
    public boolean barChanged(UUID id, int now) {
        return plugin.data().powered(id) != null; // the colours never stop
    }

    @Override
    public Component bar(UUID id, int now) {
        double shown = rider(id).shown;
        return Glyphs.fireBar((int) Math.round(shown * LEVELS), shown >= 1, now);
    }

    @Override
    public String plainBar(UUID id, int now) {
        return "✹ " + Text.smallCaps(Heat.at(now).name()) + " " + Math.round(rider(id).shown * 100) + "%";
    }

    // Passives

    @Override
    public void hit(Player p, LivingEntity victim, int now) {}

    @Override
    public void damaged(Player p, UUID attacker, int now) {}

    @Override
    public void tickPlayer(Player p, int now) {
        Rider rider = rider(p.getUniqueId());
        rider.shown = rider.shown < rider.meter ? Math.min(rider.meter, rider.shown + 0.02)
                : Math.max(rider.meter, rider.shown - 0.05);
        if (now % 20 == 0) Combat.effect(p, PotionEffectType.FIRE_RESISTANCE, 300, 0);
        if (now % 10 == 0) weapons.lendFire(p.getInventory().getItemInMainHand());
        if (rider.meter >= 1 && now % 3 == 0 && !p.isInvisible()) {
            Location body = p.getLocation().add(0, 1, 0);
            p.getWorld().spawnParticle(Particle.FLAME, body, 3, 0.35, 0.6, 0.35, 0.02);
            p.getWorld().spawnParticle(Particle.DUST, body, 3, 0.35, 0.6, 0.35, dust(GOLD, 1));
            if (now % 40 == 0) p.getWorld().playSound(body, Sound.BLOCK_FIRE_AMBIENT, 1f, 0.8f);
        }
    }

    /** For everyone without this star: gives back the fire on a weapon that a Fire star held before them. */
    public void takeFire(Player p) {
        weapons.takeFire(p.getInventory().getItemInMainHand());
    }

    @EventHandler(ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent event) {
        ItemStack item = event.getItemDrop().getItemStack();
        weapons.takeFire(item);
        event.getItemDrop().setItemStack(item);
    }

    @EventHandler(ignoreCancelled = true)
    public void onDeath(PlayerDeathEvent event) {
        event.getDrops().forEach(weapons::takeFire);
    }

    // Abilities

    @Override
    public String blocked(Player p, Ability ability) {
        return ability == Ability.TERTIARY && !inFlow(p.getUniqueId()) ? "Your small bar needs to be full" : null;
    }

    @Override
    public boolean active(UUID id, Ability ability, int now) {
        return switch (ability) {
            case PRIMARY -> waves.stream().anyMatch(w -> w.owner.equals(id));
            case SECONDARY -> bursts.containsKey(id) || beams.containsKey(id);
            case TERTIARY -> balls.containsKey(id);
        };
    }

    @Override
    public void use(Player p, Ability ability) {
        Heat heat = Heat.seen(plugin.getServer().getCurrentTick(), p.getPing());
        switch (ability) {
            case PRIMARY -> emberWave(p, heat);
            case SECONDARY -> {
                switch (heat) {
                    case WHITE -> startBurst(p);
                    case ORANGE -> startBeam(p);
                    case RED -> stoke(p);
                }
            }
            case TERTIARY -> {
                rider(p.getUniqueId()).meter = 0;
                summonBall(p);
            }
        }
    }

    @Override
    public void tick(int now) {
        waves.removeIf(this::tickWave);
        for (UUID id : List.copyOf(bursts.keySet())) tickBurst(id);
        for (UUID id : List.copyOf(beams.keySet())) tickBeam(id);
        for (UUID id : List.copyOf(balls.keySet())) tickBall(id);
        flying.removeIf(ball -> !ball.isValid());
        flying.forEach(ball -> blaze(ball.getLocation()));
    }

    // Ember Wave

    private void emberWave(Player p, Heat heat) {
        Wave wave = new Wave();
        wave.owner = p.getUniqueId();
        wave.start = p.getLocation();
        wave.heat = heat;
        wave.ahead = p.getLocation().getDirection().setY(0);
        if (wave.ahead.lengthSquared() < 0.01) { // looking straight up or down
            double yaw = Math.toRadians(p.getLocation().getYaw());
            wave.ahead = new Vector(-Math.sin(yaw), 0, Math.cos(yaw));
        }
        wave.ahead.normalize();
        waves.add(wave);
        World world = p.getWorld();
        Location mouth = p.getLocation().add(0, 1, 0).add(wave.ahead);
        float low = 1.2f - heat.ordinal() * 0.25f; // deeper the hotter it gets
        world.playSound(mouth, Sound.ENTITY_BLAZE_SHOOT, 1.2f, low);
        world.playSound(mouth, Sound.ITEM_FIRECHARGE_USE, 1f, low * 0.8f);
        world.playSound(mouth, Sound.ENTITY_BREEZE_WIND_BURST, 0.7f, low * 0.7f);
        if (heat == Heat.RED) world.playSound(mouth, Sound.ENTITY_GENERIC_EXPLODE, 0.7f, 1.3f);
        world.spawnParticle(Particle.FLASH, mouth, 1, tint(heat));
        world.spawnParticle(Particle.LAVA, mouth, 10 + heat.ordinal() * 10, 0.3, 0.3, 0.3);
        world.spawnParticle(Particle.FLAME, mouth, 40, 0.3, 0.4, 0.3, 0.12);
        world.spawnParticle(Particle.LARGE_SMOKE, mouth, 12, 0.3, 0.3, 0.3, 0.05);
    }

    /** Returns true when the wave has gone as far as it goes. */
    private boolean tickWave(Wave w) {
        int heat = w.heat.ordinal();
        double front = REACH[heat] * ++w.age / WAVE_TICKS;
        drawWave(w, front);
        Player owner = Bukkit.getPlayer(w.owner);
        if (owner == null) return true;
        World world = w.start.getWorld();
        for (Entity entity : world.getNearbyEntities(w.start, REACH[heat] + 1, 3.5, REACH[heat] + 1)) {
            if (!(entity instanceof LivingEntity e) || e.equals(owner) || w.hit.contains(e.getUniqueId())
                    || !Combat.targetable(e)) continue;
            Vector to = e.getLocation().toVector().subtract(w.start.toVector());
            double up = to.getY(), distance = to.setY(0).length(), half = e.getWidth() / 2;
            if (up < -2 || up > 2.5 || distance - half > front) continue;
            if (!inWave(distance, distance < 0.01 ? 0 : Math.toDegrees(w.ahead.angle(to)), half, w.heat)) continue;
            if (!e.hasLineOfSight(w.start.clone().add(0, 1, 0))) continue; // behind a wall
            w.hit.add(e.getUniqueId());
            boolean dodges = dodging.test(e);
            scorch.strike(e, owner, DAMAGE[heat], Blow.EMBER_WAVE);
            if (dodges || plugin.stars().isFrozen(e)) continue;
            scorch.ignite(e, owner, BURN_SECONDS[heat] * 20, 1, Blow.EMBER_WAVE);
            Location body = e.getLocation().add(0, e.getHeight() / 2, 0);
            world.spawnParticle(Particle.FLAME, body, 40, 0.3, 0.5, 0.3, 0.1);
            world.spawnParticle(Particle.LAVA, body, 8, 0.2, 0.3, 0.2);
            world.playSound(body, Sound.ENTITY_PLAYER_HURT_ON_FIRE, 1f, 0.8f);
        }
        return w.age >= WAVE_TICKS;
    }

    /** Whether the wave reaches something this far away, this many degrees off its middle and this wide. */
    static boolean inWave(double distance, double degrees, double halfWidth, Heat heat) {
        int i = heat.ordinal();
        if (distance - halfWidth > REACH[i]) return false;
        double reachIn = distance <= halfWidth ? 180 : Math.toDegrees(Math.asin(halfWidth / distance));
        return degrees - reachIn <= SPREAD[i] / 2;
    }

    private static void drawWave(Wave w, double front) {
        World world = w.start.getWorld();
        int heat = w.heat.ordinal();
        double half = Math.toRadians(SPREAD[heat] / 2), step = Math.max(0.04, 0.32 / Math.max(1, front));
        double height = 0.6 + heat * 0.35 + 0.5 * w.age / WAVE_TICKS;
        Particle.DustTransition fire = new Particle.DustTransition(tint(w.heat), DEEP, 1.8f);
        var random = ThreadLocalRandom.current();
        for (double a = -half; a <= half; a += step) {
            Vector out = w.ahead.clone().rotateAroundY(a);
            Location foot = w.start.clone().add(out.clone().multiply(front)).add(0, 0.1, 0);
            // a wall of fire leaning forwards, with embers thrown ahead of it
            world.spawnParticle(Particle.FLAME, foot.clone().add(0, height / 2, 0), 3, 0.12, height / 3, 0.12, 0.02);
            world.spawnParticle(Particle.DUST_COLOR_TRANSITION, foot.clone().add(0, height / 2, 0), 2, 0.15, height / 3, 0.15, fire);
            world.spawnParticle(Particle.FLAME, foot.clone().add(0, height, 0), 0, out.getX(), 0.35, out.getZ(), 0.16);
            // and a burning trail behind
            world.spawnParticle(Particle.SMALL_FLAME, w.start.clone().add(out.multiply(front * random.nextDouble())).add(0, 0.15, 0),
                    1, 0.1, 0.05, 0.1, 0.01);
            if (random.nextInt(4) == 0) world.spawnParticle(Particle.LAVA, foot, 1);
            if (random.nextInt(3) == 0) world.spawnParticle(Particle.LARGE_SMOKE, foot.clone().add(0, height, 0), 1, 0.1, 0.1, 0.1, 0.02);
        }
        if (w.age % 3 == 0) {
            world.playSound(w.start.clone().add(w.ahead.clone().multiply(front)), Sound.BLOCK_FIRE_AMBIENT, 1.5f, 0.7f);
        }
    }

    // Ignition Burst on white: a vortex, then a sphere of flame

    private void startBurst(Player p) {
        bursts.put(p.getUniqueId(), 0);
        p.getWorld().playSound(p.getLocation(), Sound.ENTITY_BREEZE_INHALE, 1.2f, 0.6f);
        p.getWorld().playSound(p.getLocation(), Sound.BLOCK_BEACON_ACTIVATE, 0.8f, 0.6f);
    }

    private void tickBurst(UUID id) {
        Player p = Bukkit.getPlayer(id);
        if (p == null || p.isDead()) {
            bursts.remove(id);
            return;
        }
        int age = bursts.merge(id, 1, Integer::sum);
        if (age < WINDUP) {
            drawVortex(p, age);
            return;
        }
        bursts.remove(id);
        Location center = p.getLocation().add(0, 1, 0);
        World world = p.getWorld();
        for (int i = 0; i < 200; i++) { // the shell, flying outwards from the middle
            double y = 1 - 2 * (i + 0.5) / 200, ring = Math.sqrt(1 - y * y), a = i * 2.39996;
            Vector out = new Vector(Math.cos(a) * ring, y, Math.sin(a) * ring);
            world.spawnParticle(Particle.FLAME, center, 0, out.getX(), out.getY(), out.getZ(), 0.32);
            if (i % 2 == 0) world.spawnParticle(Particle.DUST, center.clone().add(out.multiply(BURST_RADIUS)), 1,
                    dust(i % 4 == 0 ? HOT : EMBER, 2));
        }
        world.spawnParticle(Particle.FLASH, center, 2, HOT);
        world.spawnParticle(Particle.EXPLOSION, center, 6, 1.2, 1.2, 1.2);
        world.spawnParticle(Particle.LAVA, center, 60, 1.5, 1, 1.5);
        world.spawnParticle(Particle.LARGE_SMOKE, center, 50, 1.6, 1.2, 1.6, 0.05);
        world.playSound(center, Sound.ENTITY_GENERIC_EXPLODE, 1.5f, 0.8f);
        world.playSound(center, Sound.ENTITY_BLAZE_SHOOT, 1.5f, 0.5f);
        world.playSound(center, Sound.ENTITY_BREEZE_WIND_BURST, 1.2f, 0.6f);
        for (Entity entity : world.getNearbyEntities(center, BURST_RADIUS + 1, BURST_RADIUS + 1, BURST_RADIUS + 1)) {
            if (!(entity instanceof LivingEntity e) || e.equals(p) || !Combat.targetable(e)
                    || nearest(e.getBoundingBox(), center.toVector()).distance(center.toVector()) > BURST_RADIUS
                    || dodging.test(e) || plugin.stars().isFrozen(e)) continue;
            scorch.ignite(e, p, BURST_BURN, BURST_FIRE, Blow.IGNITION_BURST);
            knockBack(e, center);
        }
    }

    /** As hard as a hit from a sword with Knockback III: the push of any hit, then half a block a tick for each level. */
    private static void knockBack(LivingEntity e, Location from) {
        double x = from.getX() - e.getLocation().getX(), z = from.getZ() - e.getLocation().getZ();
        if (x * x + z * z < 1e-4) x = 1;
        e.knockback(0.4, x, z);
        e.knockback(1.5, x, z);
        e.setVelocity(e.getVelocity()); // so that a player's own game is told about it
    }

    private static Vector nearest(BoundingBox box, Vector to) {
        return new Vector(Math.clamp(to.getX(), box.getMinX(), box.getMaxX()),
                Math.clamp(to.getY(), box.getMinY(), box.getMaxY()), Math.clamp(to.getZ(), box.getMinZ(), box.getMaxZ()));
    }

    private static void drawVortex(Player p, int age) {
        World world = p.getWorld();
        Location feet = p.getLocation().add(0, 0.1, 0);
        double part = age / (double) WINDUP, spin = age * (0.25 + part * 0.35);
        for (int arm = 0; arm < 4; arm++) {
            for (int k = 0; k < 9; k++) {
                // wide at the bottom, narrowing upwards, and drawn tighter as it gets ready
                double up = k / 8.0, r = (BURST_RADIUS - up * 2.4) * (1 - part * 0.55);
                double a = spin + arm * Math.PI / 2 + up * 2.6;
                Location at = feet.clone().add(Math.cos(a) * r, up * 3.4, Math.sin(a) * r);
                world.spawnParticle(Particle.DUST, at, 1, dust(k % 3 == 0 ? HOT : k % 3 == 1 ? GOLD : EMBER, 1.5));
                if ((k + age) % 3 == 0) {
                    world.spawnParticle(Particle.FLAME, at, 0, -Math.sin(a), 0.4, Math.cos(a), 0.12);
                }
            }
        }
        // the edge of the burst to come, so others can see where not to stand
        for (int i = 0; i < 16; i++) {
            double a = i * Math.PI / 8 - age * 0.1;
            world.spawnParticle(Particle.SMALL_FLAME, feet.clone().add(Math.cos(a) * BURST_RADIUS, 0, Math.sin(a) * BURST_RADIUS),
                    1, 0, 0, 0, 0);
        }
        world.spawnParticle(Particle.SMOKE, feet.clone().add(0, 1.5, 0), 4, 0.8, 1, 0.8, 0.02);
        if (age % 6 == 0) world.playSound(feet, Sound.ITEM_FIRECHARGE_USE, 0.5f, (float) (0.5 + part * 1.3));
        if (age % 10 == 0) world.playSound(feet, Sound.ENTITY_BREEZE_WHIRL, 0.8f, (float) (0.6 + part));
    }

    // Ignition Burst on orange: a beam

    private void startBeam(Player p) {
        beams.put(p.getUniqueId(), new Beam());
        stun.holdCaster(p, BEAM_TICKS);
        World world = p.getWorld();
        world.playSound(p.getLocation(), Sound.ENTITY_WARDEN_SONIC_BOOM, 0.8f, 1.5f);
        world.playSound(p.getLocation(), Sound.ENTITY_BLAZE_SHOOT, 1.5f, 0.5f);
        world.playSound(p.getLocation(), Sound.ITEM_FIRECHARGE_USE, 1.2f, 0.5f);
    }

    private void tickBeam(UUID id) {
        Beam beam = beams.get(id);
        Player p = Bukkit.getPlayer(id);
        if (p == null || p.isDead() || beam.age >= BEAM_TICKS) {
            beams.remove(id);
            stun.release(id);
            if (p != null) p.getWorld().playSound(p.getLocation(), Sound.BLOCK_FIRE_EXTINGUISH, 1f, 0.7f);
            return;
        }
        World world = p.getWorld();
        Location start = p.getEyeLocation().subtract(0, 0.35, 0);
        Vector ahead = start.getDirection();
        RayTraceResult wall = world.rayTraceBlocks(start, ahead, BEAM_LENGTH, FluidCollisionMode.NEVER, true);
        double length = wall == null ? BEAM_LENGTH : wall.getHitPosition().distance(start.toVector());
        drawBeam(start, ahead, length, beam.age);
        if (beam.age % 8 == 0) {
            world.playSound(start, Sound.ENTITY_BLAZE_BURN, 1.5f, 0.6f);
            world.playSound(start, Sound.BLOCK_FIRE_AMBIENT, 2f, 0.6f);
        }

        BoundingBox around = BoundingBox.of(start, start.clone().add(ahead.clone().multiply(length))).expand(2.5);
        for (Entity entity : world.getNearbyEntities(around)) {
            if (!(entity instanceof LivingEntity e) || e.equals(p) || !Combat.targetable(e)
                    || beam.age - beam.lastHit.getOrDefault(e.getUniqueId(), -20) < 20) continue;
            double along = Math.clamp(e.getBoundingBox().getCenter().subtract(start.toVector()).dot(ahead), 0, length);
            Vector axis = start.toVector().add(ahead.clone().multiply(along));
            if (nearest(e.getBoundingBox(), axis).distance(axis) > beamRadius(along)) continue;
            beam.lastHit.put(e.getUniqueId(), beam.age);
            boolean dodges = dodging.test(e);
            scorch.strike(e, p, BEAM_DAMAGE, Blow.IGNITION_BURST);
            if (dodges || e.isDead() || plugin.stars().isFrozen(e)) continue;
            stun.hold(e, BEAM_STUN);
            scorch.ignite(e, p, BEAM_BURN, 1, Blow.IGNITION_BURST);
            world.spawnParticle(Particle.LAVA, e.getLocation().add(0, 0.2, 0), 4, 0.3, 0.1, 0.3);
            world.playSound(e.getLocation(), Sound.ENTITY_PLAYER_HURT_ON_FIRE, 1f, 0.7f);
        }
        beam.age++;
    }

    /** Even for most of its length, then spreading at the tip. */
    static double beamRadius(double along) {
        double tip = Math.max(0, along / BEAM_LENGTH - 0.65) / 0.35;
        return 0.8 + tip * 1.1;
    }

    private static void drawBeam(Location start, Vector ahead, double length, int age) {
        World world = start.getWorld();
        Vector side = ahead.clone().crossProduct(new Vector(0, 1, 0));
        side = side.lengthSquared() < 0.01 ? new Vector(1, 0, 0) : side.normalize();
        Vector up = side.clone().crossProduct(ahead);
        for (double d = 1; d <= length; d += 0.5) {
            Location middle = lowered(start.clone().add(ahead.clone().multiply(d)));
            double r = beamRadius(d), spread = r * 0.4;
            world.spawnParticle(Particle.FLAME, middle, 4, spread, FLAT * 0.4, spread, 0.015);
            world.spawnParticle(Particle.DUST, middle, 2, spread * 0.4, FLAT * 0.2, spread * 0.4, dust(HOT, 1.4));
            // two strands coiled around it
            for (int i = 0; i < 2; i++) {
                double a = d * 1.1 - age * 0.6 + i * Math.PI;
                world.spawnParticle(Particle.DUST, middle.clone().add(side.clone().multiply(Math.cos(a) * r))
                        .add(up.clone().multiply(Math.sin(a) * FLAT)), 1, dust(i == 0 ? EMBER : DEEP, 1.3));
            }
        }
        Location tip = lowered(start.clone().add(ahead.clone().multiply(length)));
        double r = beamRadius(length) * 0.5;
        world.spawnParticle(Particle.FLAME, tip, 14, r, FLAT * 0.4, r, 0.03);
        if (age % 4 == 0) world.spawnParticle(Particle.LAVA, tip, 1, r, 0, r);
    }

    /** The beam is drawn at knee height, or just above the ground if that is higher, so that nobody is hidden behind it. */
    private static Location lowered(Location at) {
        RayTraceResult floor = at.getWorld().rayTraceBlocks(at, new Vector(0, -1, 0), LOWER + FLAT, FluidCollisionMode.NEVER, true);
        double room = floor == null ? LOWER : at.getY() - floor.getHitPosition().getY() - FLAT;
        return at.subtract(0, Math.clamp(room, 0, LOWER), 0);
    }

    /** Nothing but the void and /kill hurts the player while their beam is burning. */
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent event) {
        if (beams.containsKey(event.getEntity().getUniqueId()) && event.getCause() != DamageCause.VOID
                && event.getCause() != DamageCause.KILL) event.setCancelled(true);
    }

    // Ignition Burst on red: charges the small bar

    private void stoke(Player p) {
        charge(p, CHARGE);
        World world = p.getWorld();
        Location body = p.getLocation().add(0, 1, 0);
        for (int i = 0; i < 40; i++) { // embers drawn in from all around
            double a = i * Math.PI / 20;
            world.spawnParticle(Particle.FLAME, body.clone().add(Math.cos(a) * 2, 0, Math.sin(a) * 2), 0,
                    -Math.cos(a), 0.1, -Math.sin(a), 0.13);
        }
        world.spawnParticle(Particle.DUST, body, 30, 0.4, 0.7, 0.4, dust(DEEP, 1.5));
        world.playSound(body, Sound.BLOCK_RESPAWN_ANCHOR_CHARGE, 1f, 0.8f);
        world.playSound(body, Sound.ENTITY_BLAZE_BURN, 1f, 0.8f);
    }

    // Fireball

    private void summonBall(Player p) {
        Location eyes = p.getEyeLocation();
        RayTraceResult wall = p.getWorld().rayTraceBlocks(eyes, eyes.getDirection(), 3, FluidCollisionMode.NEVER, true);
        double away = wall == null ? 2.5 : Math.max(0.8, wall.getHitPosition().distance(eyes.toVector()) - 0.6);
        Location at = eyes.clone().add(eyes.getDirection().multiply(away));
        at.setYaw(0);
        at.setPitch(0);
        Ball ball = new Ball();
        // Looks the same as a real fireball, which would go off as soon as someone touched it
        ball.body = at.getWorld().spawn(at, ItemDisplay.class, d -> {
            d.setItemStack(new ItemStack(Material.FIRE_CHARGE));
            d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.GROUND);
            d.setBillboard(Display.Billboard.CENTER);
            d.setPersistent(false);
            d.setBrightness(new Display.Brightness(15, 15));
            d.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f(3), new AxisAngle4f()));
            d.addScoreboardTag(Combat.GHOST);
        });
        ball.hitbox = at.getWorld().spawn(at.clone().subtract(0, 0.6, 0), Interaction.class, h -> {
            h.setInteractionWidth(1.2f);
            h.setInteractionHeight(1.2f);
            h.setPersistent(false);
            h.addScoreboardTag(Combat.GHOST);
        });
        removeBall(balls.put(p.getUniqueId(), ball));
        World world = at.getWorld();
        world.playSound(at, Sound.ENTITY_GHAST_WARN, 1f, 0.8f);
        world.playSound(at, Sound.ITEM_FIRECHARGE_USE, 1.2f, 0.6f);
        world.spawnParticle(Particle.FLASH, at, 1, GOLD);
        world.spawnParticle(Particle.FLAME, at, 80, 0.3, 0.3, 0.3, 0.12);
        world.spawnParticle(Particle.LAVA, at, 20, 0.3, 0.3, 0.3);
        p.sendMessage(Text.star(StarType.FIRE, "✹", "Punch the fireball to launch it"));
    }

    private void tickBall(UUID id) {
        Ball ball = balls.get(id);
        Player p = Bukkit.getPlayer(id);
        if (p == null || p.isDead() || !ball.hitbox.isValid() || !ball.body.isValid() || ball.age >= BALL_TICKS) {
            Location at = ball.body.getLocation();
            at.getWorld().spawnParticle(Particle.LARGE_SMOKE, at, 40, 0.3, 0.3, 0.3, 0.05);
            at.getWorld().playSound(at, Sound.BLOCK_FIRE_EXTINGUISH, 1f, 0.7f);
            removeBall(balls.remove(id));
            return;
        }
        Location at = ball.body.getLocation();
        World world = at.getWorld();
        if (ball.age % 2 == 0) {
            world.spawnParticle(Particle.FLAME, at, 4, 0.35, 0.35, 0.35, 0.02);
            for (int i = 0; i < 3; i++) { // three sparks in orbit, each at its own tilt
                double a = ball.age * 0.25 + i * Math.PI * 2 / 3;
                Vector out = new Vector(Math.cos(a), 0, Math.sin(a)).multiply(0.95).rotateAroundX(i * 1.05);
                world.spawnParticle(Particle.DUST, at.clone().add(out), 2, 0.03, 0.03, 0.03, dust(i == 0 ? GOLD : EMBER, 1.2));
            }
        }
        // hurries up for the last three seconds
        int pace = ball.age > BALL_TICKS - 60 ? 5 : 20;
        if (ball.age % pace == 0) {
            world.spawnParticle(Particle.LAVA, at, 3, 0.2, 0.2, 0.2);
            world.playSound(at, Sound.BLOCK_FIRE_AMBIENT, 1.2f, pace == 5 ? 1.4f : 0.8f);
        }
        ball.age++;
    }

    private static void removeBall(Ball ball) {
        if (ball == null) return;
        ball.body.remove();
        ball.hitbox.remove();
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onPunch(PrePlayerAttackEntityEvent event) {
        for (var entry : balls.entrySet()) {
            if (!entry.getValue().hitbox.equals(event.getAttacked())) continue;
            event.setCancelled(true);
            Player p = event.getPlayer();
            if (!p.getUniqueId().equals(entry.getKey()) || stun.isHeld(p) || plugin.stars().isFrozen(p)) return;
            Location at = entry.getValue().body.getLocation();
            removeBall(balls.remove(entry.getKey()));
            launch(p, at);
            return;
        }
    }

    private void launch(Player p, Location at) {
        Vector ahead = p.getEyeLocation().getDirection();
        World world = at.getWorld();
        flying.add(world.spawn(at.clone().setDirection(ahead), LargeFireball.class, f -> {
            f.setShooter(p);
            f.setYield(BALL_POWER);
            f.setIsIncendiary(true);
            f.setPersistent(false);
            f.addScoreboardTag(BALL);
            f.setAcceleration(ahead.clone().multiply(BALL_SPEED));
            f.setVelocity(ahead.clone().multiply(BALL_SPEED));
        }));
        world.playSound(at, Sound.ENTITY_GHAST_SHOOT, 1.5f, 0.8f);
        world.playSound(at, Sound.ENTITY_PLAYER_ATTACK_STRONG, 1f, 0.7f);
        world.spawnParticle(Particle.GUST, at, 1);
        world.spawnParticle(Particle.FLAME, at, 50, 0.3, 0.3, 0.3, 0.15);
    }

    private static void blaze(Location at) {
        World world = at.getWorld();
        world.spawnParticle(Particle.FLAME, at, 8, 0.25, 0.25, 0.25, 0.03);
        world.spawnParticle(Particle.DUST, at, 5, 0.3, 0.3, 0.3, dust(EMBER, 1.8));
        world.spawnParticle(Particle.LARGE_SMOKE, at, 2, 0.15, 0.15, 0.15, 0.01);
    }

    /** Before the explosion, so that it knows who was hit directly. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBallHit(ProjectileHitEvent event) {
        Projectile ball = event.getEntity();
        if (!ball.getScoreboardTags().contains(BALL)) return;
        if (event.getHitEntity() != null) {
            directHits.put(ball.getUniqueId(), event.getHitEntity().getUniqueId());
            plugin.getServer().getScheduler().runTask(plugin, () -> directHits.remove(ball.getUniqueId()));
        }
        Location at = ball.getLocation();
        at.getWorld().spawnParticle(Particle.FLASH, at, 2, GOLD);
        at.getWorld().spawnParticle(Particle.LAVA, at, 80, 2, 1.5, 2);
        at.getWorld().spawnParticle(Particle.FLAME, at, 200, 1.5, 1.5, 1.5, 0.25);
        at.getWorld().spawnParticle(Particle.CAMPFIRE_COSY_SMOKE, at, 30, 2, 1, 2, 0.03);
        at.getWorld().playSound(at, Sound.ENTITY_BLAZE_DEATH, 2f, 0.5f);
    }

    /** A blast this big would normally kill, so it is scaled down to what a direct hit should deal. */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onBallDamage(EntityDamageByEntityEvent event) {
        if (!event.getDamager().getScoreboardTags().contains(BALL)) return;
        if (event.getCause() == DamageCause.PROJECTILE) {
            event.setCancelled(true); // the touch itself, which would make the target immune to the blast
            return;
        }
        double full = plugin.settings().fireballDamage();
        boolean direct = event.getEntity().getUniqueId().equals(directHits.get(event.getDamager().getUniqueId()));
        event.setDamage(direct ? full : full * blastPart(event.getDamage(),
                event.getEntity() instanceof Player ? event.getEntity().getWorld().getDifficulty() : Difficulty.NORMAL));
    }

    /** How much of the strongest possible blast this is, from 0 to 1. Only players are hurt more or less by difficulty. */
    static double blastPart(double damage, Difficulty difficulty) {
        double normal = switch (difficulty) {
            case EASY -> damage <= 2 ? damage : (damage - 1) * 2;
            case HARD -> damage / 1.5;
            default -> damage;
        };
        return Math.clamp(normal / (7 * 2 * BALL_POWER + 1), 0, 1);
    }

    // Cleaning up

    @Override
    public void reset(Player p) {
        UUID id = p.getUniqueId();
        for (ItemStack item : p.getInventory().getContents()) weapons.takeFire(item);
        bursts.remove(id);
        if (beams.remove(id) != null) stun.release(id);
        removeBall(balls.remove(id));
        if (riders.remove(id) == null) return;
        PotionEffect immune = p.getPotionEffect(PotionEffectType.FIRE_RESISTANCE);
        // leave one from a potion or the God armour alone
        if (immune != null && immune.isAmbient() && !immune.isInfinite() && immune.getDuration() <= 300) p.removePotionEffect(PotionEffectType.FIRE_RESISTANCE);
    }

    @Override
    public void shutdown() {
        balls.values().forEach(FireStar::removeBall);
        balls.clear();
        beams.clear();
        bursts.clear();
        waves.clear();
    }
}
