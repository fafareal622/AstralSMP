package apieced.astralsmp;

import io.papermc.paper.event.entity.EntityKnockbackEvent;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.Creeper;
import org.bukkit.entity.Entity;
import org.bukkit.entity.FallingBlock;
import org.bukkit.entity.Fireball;
import org.bukkit.entity.Ghast;
import org.bukkit.entity.Item;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Phantom;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.TNTPrimed;
import org.bukkit.entity.ThrowableProjectile;
import org.bukkit.entity.ThrownExpBottle;
import org.bukkit.entity.ThrownPotion;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Time runs five times slower for everything near someone whose {@link Special} is on, apart from themselves. */
public class SlowTime implements Listener {
    /** Blocks in every direction from the middle of the wearer. Must match ball.glsl. */
    static final double REACH = 10;
    private static final int SLOWER = 5;
    /** The fastest someone can glide, in blocks a tick. */
    private static final double GLIDE = 0.35;
    /** On mobs that only think now and then, so that one saved like that can be woken up when it is loaded again. */
    private static final String DAZED = "astral_dazed";

    private record Change(Attribute attribute, double factor) {}

    /**
     * Together these make walking, jumping, sprint-jumping and falling all about five times slower, with jumps as high
     * as ever. The extra drag keeps people from flying along while they hang in the air, and slows the ground a bit too.
     */
    private static final List<Change> CHANGES = List.of(
            new Change(Attribute.MOVEMENT_SPEED, 0.3), new Change(Attribute.FLYING_SPEED, 0.2),
            new Change(Attribute.GRAVITY, 0.1), new Change(Attribute.JUMP_STRENGTH, 0.55),
            new Change(Attribute.AIR_DRAG_MODIFIER, 5), new Change(Attribute.ATTACK_SPEED, 0.2),
            new Change(Attribute.BLOCK_BREAK_SPEED, 0.2));

    private final AstralPlugin plugin;
    private final NamespacedKey key;
    private final Map<UUID, Slowed> slowed = new HashMap<>();
    private List<Player> wearers = List.of();

    private static class Slowed {
        final Entity entity;
        SlowFlight flight; // null for anything alive
        double power;      // how hard a fireball drives itself
        boolean dazed;
        Location last;

        Slowed(Entity entity) {
            this.entity = entity;
        }
    }

    public SlowTime(AstralPlugin plugin) {
        this.plugin = plugin;
        key = new NamespacedKey(plugin, "slow_time");
    }

    /** Call every tick with everyone whose Special is on. */
    void tick(List<Player> wearers, int now) {
        this.wearers = wearers;
        if (wearers.isEmpty() && slowed.isEmpty()) return;
        Set<UUID> near = new HashSet<>();
        for (Player wearer : wearers) {
            for (Entity e : wearer.getNearbyEntities(REACH, REACH + 1, REACH)) {
                if (!inside(wearer, e) || !affects(e) || !near.add(e.getUniqueId())) continue;
                Slowed s = slowed.get(e.getUniqueId());
                if (s == null) catchIt(e);
                else if (s.flight != null) fly(s);
                else live(s, now);
            }
        }
        slowed.entrySet().removeIf(entry -> {
            if (near.contains(entry.getKey())) return false;
            release(entry.getValue());
            return true;
        });
    }

    /** Whether any part of it is in the ball around the wearer. */
    private static boolean inside(Player wearer, Entity e) {
        Vector middle = Bubble.around(wearer).toVector();
        BoundingBox box = e.getBoundingBox();
        Vector nearest = new Vector(Math.clamp(middle.getX(), box.getMinX(), box.getMaxX()),
                Math.clamp(middle.getY(), box.getMinY(), box.getMaxY()), Math.clamp(middle.getZ(), box.getMinZ(), box.getMaxZ()));
        return nearest.distanceSquared(middle) <= REACH * REACH;
    }

    /** Everyone whose own Special is on keeps their speed, and so do what they ride and what they shoot. */
    private boolean affects(Entity e) {
        if (e.getScoreboardTags().contains(Combat.GHOST)) return false;
        for (Player wearer : wearers) {
            if (e.equals(wearer) || e.equals(wearer.getVehicle())) return false;
            if (e instanceof Projectile shot && wearer.equals(shot.getShooter())) return false;
        }
        if (e instanceof LivingEntity living) return Combat.targetable(living);
        return flies(e) && !landed(e);
    }

    private static boolean flies(Entity e) {
        return e instanceof AbstractArrow || e instanceof ThrowableProjectile || e instanceof Fireball
                || e instanceof Item || e instanceof FallingBlock || e instanceof TNTPrimed;
    }

    private static boolean landed(Entity e) {
        return e instanceof AbstractArrow arrow ? arrow.isInBlock() : e instanceof Item && (e.isOnGround() || e.isInWater());
    }

    private void catchIt(Entity e) {
        Slowed s = new Slowed(e);
        slowed.put(e.getUniqueId(), s);
        if (e instanceof LivingEntity living) {
            for (Change change : CHANGES) {
                if (change.attribute == Attribute.AIR_DRAG_MODIFIER && (e instanceof Ghast || e instanceof Phantom)) continue; // thinking less slows them enough
                AttributeInstance value = living.getAttribute(change.attribute);
                if (value == null) continue;
                value.removeModifier(key);
                value.addTransientModifier(new AttributeModifier(key, change.factor - 1, AttributeModifier.Operation.MULTIPLY_SCALAR_1));
            }
            if (e instanceof Mob mob && mob.isAware()) {
                s.dazed = true;
                mob.addScoreboardTag(DAZED);
            }
            return;
        }
        s.flight = new SlowFlight(e.getVelocity(), SLOWER);
        if (e instanceof Fireball ball) {
            s.power = ball.getAcceleration().length();
            if (s.power > 0) ball.setAcceleration(new Vector()); // it would add full speed every tick
        }
        e.setVelocity(s.flight.slowed());
    }

    private void fly(Slowed s) {
        Entity e = s.entity;
        if (e.isOnGround()) {
            s.flight = new SlowFlight(e.getVelocity(), SLOWER); // nothing pulls it down any more
        } else {
            if (e instanceof Fireball) s.flight.drive(e.getVelocity(), s.power);
            else s.flight.step(e.getVelocity(), gravity(e));
            e.setVelocity(s.flight.slowed());
        }
        if (e instanceof TNTPrimed tnt && skips(tnt.getTicksLived())) tnt.setFuseTicks(tnt.getFuseTicks() + 1);
    }

    /** What the game takes off its upward speed every tick. */
    private static double gravity(Entity e) {
        if (!e.hasGravity()) return 0;
        if (e instanceof AbstractArrow || e instanceof ThrownPotion) return 0.05;
        if (e instanceof ThrownExpBottle) return 0.07;
        return e instanceof ThrowableProjectile ? 0.03 : 0.04;
    }

    private static boolean skips(int tick) {
        return tick % SLOWER != 0;
    }

    private void live(Slowed s, int now) {
        LivingEntity e = (LivingEntity) s.entity;
        if (now % 8 == 0) {
            e.getWorld().spawnParticle(Particle.DUST, e.getLocation().add(0, e.getHeight() / 2, 0), 3,
                    e.getWidth() / 2, e.getHeight() / 3, e.getWidth() / 2, 0, new Particle.DustOptions(Afterimages.color(now / 8), 0.8f));
        }
        if (e instanceof Player p) plugin.stars().fx().rainbow(p);
        // Mobs only think one tick in five, which slows their attacks too
        if (s.dazed) ((Mob) e).setAware(!skips(now));
        if (e instanceof Creeper creeper && skips(now) && creeper.getFuseTicks() > 0) creeper.setFuseTicks(creeper.getFuseTicks() - 1);
        // Nothing but their own speed moves someone who is gliding
        Location here = e.getLocation();
        if (e instanceof Player p && p.isGliding() && s.last != null && s.last.getWorld() == here.getWorld()) {
            Vector moved = here.toVector().subtract(s.last.toVector());
            if (moved.length() > GLIDE * 1.2) p.setVelocity(moved.normalize().multiply(GLIDE));
        }
        s.last = here;
    }

    private void release(Slowed s) {
        Entity e = s.entity;
        if (e instanceof LivingEntity living) {
            for (Change change : CHANGES) {
                AttributeInstance value = living.getAttribute(change.attribute);
                if (value != null) value.removeModifier(key);
            }
            if (s.dazed) wake((Mob) e);
            return;
        }
        if (!e.isValid() || landed(e)) return;
        Vector speed = s.flight.real();
        if (e instanceof Fireball ball && s.power > 0 && speed.lengthSquared() > 0) {
            ball.setAcceleration(speed.clone().normalize().multiply(s.power));
        }
        e.setVelocity(speed);
    }

    private static void wake(Mob mob) {
        mob.setAware(true);
        mob.removeScoreboardTag(DAZED);
    }

    /** Anything shot inside is slow from the start. Otherwise it would hit someone close by at once. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onLaunch(ProjectileLaunchEvent event) {
        Projectile shot = event.getEntity();
        for (Player wearer : wearers) {
            if (wearer.getWorld() != shot.getWorld() || !inside(wearer, shot)) continue;
            if (affects(shot) && !slowed.containsKey(shot.getUniqueId())) catchIt(shot);
            return;
        }
    }

    /** With so little gravity, a normal hit would send them into the sky. */
    @EventHandler(ignoreCancelled = true)
    public void onKnockback(EntityKnockbackEvent event) {
        if (!slowed.containsKey(event.getEntity().getUniqueId())) return;
        Vector push = event.getKnockback();
        event.setKnockback(push.clone().setY(push.getY() * 0.5));
    }

    @EventHandler
    public void onLoad(EntitiesLoadEvent event) {
        for (Entity e : event.getEntities()) {
            if (e instanceof Mob mob && mob.getScoreboardTags().contains(DAZED) && !slowed.containsKey(mob.getUniqueId())) wake(mob);
        }
    }

    void shutdown() {
        slowed.values().forEach(this::release);
        slowed.clear();
        wearers = List.of();
    }
}
