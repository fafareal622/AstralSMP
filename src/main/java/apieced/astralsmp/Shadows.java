package apieced.astralsmp;

import io.papermc.paper.event.player.PrePlayerAttackEntityEvent;
import org.bukkit.*;
import org.bukkit.damage.DamageType;
import org.bukkit.entity.*;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.*;
import org.bukkit.event.player.*;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.util.*;
import java.util.function.Consumer;

/** Shadow Swarm and the three stages of Gravitational Burst. */
public class Shadows implements Listener {
    private static final int SWARM_TICKS = 300, FREEZE_TICKS = 100, HOLE_TICKS = 120;
    /** A wisp bites this often. It spends the last ticks before that swooping in, and the first after it tearing out behind. */
    private static final int BITE_EVERY = 20, SWOOP_TICKS = 8, TEAR_TICKS = 4;
    private static final double BITE_DAMAGE = 2, PUSH_DAMAGE = 3, HOLE_DAMAGE = 5;
    /** Someone who can't get out of a force field is only hurt again after this long. */
    private static final int PUSH_AGAIN = 20;
    private static final double WISP_DISTANCE = 1.7, COSMIC_RADIUS = 6, HOLE_RADIUS = 8;
    private static final Color GREY = Color.fromRGB(0x6E6E78);

    private final AstralPlugin plugin;
    private final Combat combat;
    private final VoidFx fx;
    private final Consumer<UUID> reward;
    private final List<Wisp> wisps = new ArrayList<>(), biting = new ArrayList<>();
    private final Map<UUID, Field> fields = new HashMap<>();
    private final Map<UUID, Frozen> frozen = new HashMap<>();
    private final List<Push> pushes = new ArrayList<>();
    private final List<Hole> holes = new ArrayList<>();
    private final List<Wave> waves = new ArrayList<>();
    private final Set<UUID> consumed = new HashSet<>();

    private static class Wisp {
        UUID owner, victim;
        Interaction hitbox;
        ItemDisplay body;
        int age, slot;
        Vector from; // where it began to swoop, seen from the chest it is heading for. Null if it isn't swooping
        int tearing; // ticks left of flying out of their back
    }

    private static class Field {
        int until, nextPush;
        Location last;
        final Atom atom;
        final Map<UUID, Integer> hurt = new HashMap<>(); // when those it has pushed can be hurt again

        Field(Atom atom) {
            this.atom = atom;
        }
    }

    private record Push(UUID owner, LivingEntity victim) {}

    private static class Frozen {
        int until;
        Location at;
        List<BlockDisplay> figure;
        boolean hadAi, wasInvisible, couldFly;
    }

    private static class Hole {
        UUID owner;
        Location center;
        ItemDisplay core;
        int age;
        final Map<UUID, Boolean> couldFly = new HashMap<>();
    }

    private static class Wave {
        Location center;
        int age;
    }

    public Shadows(AstralPlugin plugin, Combat combat, VoidFx fx, Consumer<UUID> reward) {
        this.plugin = plugin;
        this.combat = combat;
        this.fx = fx;
        this.reward = reward;
    }

    private int now() {
        return plugin.getServer().getCurrentTick();
    }

    /** True health damage: armour, enchantments and Resistance don't reduce it. */
    private void force(LivingEntity target, UUID culprit, double amount, DamageType type, Blow blow) {
        consumed.add(target.getUniqueId());
        try {
            combat.hurt(target, Bukkit.getPlayer(culprit), culprit, amount, type, blow);
        } finally {
            consumed.remove(target.getUniqueId());
        }
    }

    private ItemStack item(String model, Material fallback) {
        ItemStack item = new ItemStack(fallback);
        ItemMeta meta = item.getItemMeta();
        Models.apply(plugin, meta, model);
        item.setItemMeta(meta);
        return item;
    }

    private static Transformation size(float scale, float spin) {
        return new Transformation(new Vector3f(), new AxisAngle4f(spin, 0, 1, 0), new Vector3f(scale),
                new AxisAngle4f());
    }

    /** Whether this player's wisps are still out. */
    public boolean swarming(UUID caster) {
        return wisps.stream().anyMatch(w -> w.owner.equals(caster));
    }

    /** Whether this player's force field or black hole is still going. */
    public boolean bursting(UUID caster) {
        return fields.containsKey(caster) || holes.stream().anyMatch(h -> h.owner.equals(caster));
    }

    // Shadow Swarm

    public void swarm(Player caster, Player victim) {
        if (victim == null) return;
        for (int i = 0; i < 3; i++) {
            Wisp wisp = new Wisp();
            wisp.owner = caster.getUniqueId();
            wisp.victim = victim.getUniqueId();
            wisp.slot = i;
            Location start = caster.getLocation().add(0, 1.2, 0);
            start.setYaw(0);
            start.setPitch(0);
            wisp.hitbox = start.getWorld().spawn(start, Interaction.class, h -> {
                h.setInteractionWidth(0.8f);
                h.setInteractionHeight(0.8f);
                h.setPersistent(false);
                h.addScoreboardTag(Combat.GHOST);
            });
            wisp.body = start.getWorld().spawn(start, ItemDisplay.class, d -> {
                d.setItemStack(item("wisp", Material.WITHER_SKELETON_SKULL));
                d.setBillboard(Display.Billboard.CENTER);
                d.setPersistent(false);
                d.setTeleportDuration(2);
                d.setBrightness(new Display.Brightness(12, 12));
                d.setTransformation(size(0.8f, 0));
                d.addScoreboardTag(Combat.GHOST);
            });
            wisps.add(wisp);
        }
        caster.getWorld().playSound(caster.getLocation(), Sound.ENTITY_VEX_CHARGE, 1f, 0.6f);
        caster.getWorld().playSound(caster.getLocation(), Sound.BLOCK_SCULK_SHRIEKER_SHRIEK, 0.6f, 1.4f);
        caster.getWorld().playSound(caster.getLocation(), Sound.PARTICLE_SOUL_ESCAPE, 2f, 0.7f);
        caster.getWorld().spawnParticle(Particle.SCULK_SOUL, caster.getLocation().add(0, 1, 0), 25, 0.5, 0.6, 0.5, 0.05);
        victim.sendMessage(Text.star(StarType.VOID, "◉", "You are being watched"));
        victim.playSound(victim.getLocation(), Sound.ENTITY_WARDEN_NEARBY_CLOSEST, 1f, 0.8f);
    }

    /** Returns true when the wisp is finished. */
    private boolean drift(Wisp w) {
        Player victim = Bukkit.getPlayer(w.victim);
        if (victim == null || victim.isDead() || !w.hitbox.isValid() || w.age++ >= SWARM_TICKS
                || !victim.getWorld().equals(w.hitbox.getWorld())) {
            w.body.getWorld().playSound(w.body.getLocation(), Sound.PARTICLE_SOUL_ESCAPE, 1.5f, 0.6f);
            remove(w);
            return true;
        }
        // Each wisp wants to be behind the player, but drifts there slowly, so a quick turn catches it
        double yaw = Math.toRadians(victim.getLocation().getYaw());
        Vector behind = new Vector(Math.sin(yaw), 0, -Math.cos(yaw)).rotateAroundY((w.slot - 1) * 1.2);
        Location goal = victim.getLocation().add(behind.multiply(WISP_DISTANCE))
                .add(0, 1.2 + Math.sin(w.age * 0.12 + w.slot * 2) * 0.3, 0);
        Location here = w.body.getLocation(), chest = victim.getLocation().add(0, victim.getHeight() * 0.6, 0);
        int swoop = w.age % BITE_EVERY - (BITE_EVERY - SWOOP_TICKS);
        if (swoop == 0 && isTurnOf(w) && Combat.targetable(victim)) {
            w.from = here.toVector().subtract(chest.toVector());
            look(w, "wisp_bite", 1.1f, SWOOP_TICKS);
            solid(w, false);
            here.getWorld().playSound(here, Sound.ENTITY_VEX_CHARGE, 0.8f, 0.8f);
        }
        if (w.from != null) {
            boolean there = w.age % BITE_EVERY == 0;
            goal = chest.add(swoop(w.from, yaw, w.slot == 2 ? -1 : 1, there ? 1 : (double) swoop / SWOOP_TICKS));
            if (there) {
                w.from = null;
                w.tearing = TEAR_TICKS;
                biting.add(w);
            }
        } else if (here.distanceSquared(goal) < 144) {
            goal = here.clone().add(goal.toVector().subtract(here.toVector()).multiply(w.tearing > 0 ? 0.35 : 0.09));
            if (w.tearing > 0 && --w.tearing == 0) {
                look(w, "wisp", 0.8f, 6);
                solid(w, true);
            }
        }
        goal.setYaw(0);
        goal.setPitch(0);
        w.body.teleport(goal);
        w.hitbox.teleport(goal.clone().add(0, -0.4, 0));
        World world = goal.getWorld();
        // not over its teeth
        if (w.from == null) world.spawnParticle(Particle.DUST, goal, 4, 0.15, 0.15, 0.15, new Particle.DustOptions(VoidFx.BLACK, 1.3f));
        if (w.from != null || w.tearing > 0) {
            for (int i = 0; i < 3; i++) { // a streak behind it
                Location at = here.clone().subtract(goal.toVector().subtract(here.toVector()).multiply(i / 2.0));
                world.spawnParticle(Particle.DUST, at, 2, 0.06, 0.06, 0.06, new Particle.DustOptions(i == 1 ? VoidFx.LILAC : VoidFx.VIOLET, 1.1f));
            }
        }
        if (w.age % 4 == 0) {
            world.spawnParticle(Particle.DUST, goal, 2, 0.25, 0.25, 0.25, new Particle.DustOptions(VoidFx.VIOLET, 0.9f));
            world.spawnParticle(Particle.SCULK_SOUL, goal, 1, 0.1, 0.1, 0.1, 0.01);
        }
        // the three take turns whispering, each from where it is
        if (w.age % 60 == w.slot * 20 + 10) world.playSound(goal, Sound.ENTITY_VEX_AMBIENT, 0.7f, 0.5f);
        Combat.effect(victim, PotionEffectType.GLOWING, 10, 0);
        fx.watched(victim);
        return false;
    }

    /** The wisps that are left take turns, so that there is one bite each time however many they are. */
    private boolean isTurnOf(Wisp w) {
        List<Wisp> swarm = wisps.stream().filter(o -> o.owner.equals(w.owner) && o.victim.equals(w.victim)).toList();
        return swarm.get(w.age / BITE_EVERY % swarm.size()) == w;
    }

    /**
     * The way from behind someone around their side and into their chest from the front, so that they see it coming.
     * All of it is seen from the chest. Time runs from 0 to 1.
     */
    static Vector swoop(Vector from, double yaw, int side, double time) {
        double t = Math.pow(time, 1.5); // faster and faster
        Vector ahead = new Vector(-Math.sin(yaw), 0, Math.cos(yaw)), beside = new Vector(Math.cos(yaw), 0, Math.sin(yaw));
        Vector bend = ahead.clone().multiply(2.2).add(beside.multiply(2.6 * side)).setY(0.8);
        return from.clone().multiply((1 - t) * (1 - t)).add(bend.multiply(2 * t * (1 - t))).add(ahead.multiply(0.35 * t * t));
    }

    private void look(Wisp w, String model, float scale, int ticks) {
        w.body.setItemStack(item(model, Material.WITHER_SKELETON_SKULL));
        w.body.setInterpolationDelay(0);
        w.body.setInterpolationDuration(ticks);
        w.body.setTransformation(size(scale, 0));
    }

    /** While it bites nobody can hit it, as it would get in the way of hits on whoever it is biting. */
    private static void solid(Wisp w, boolean solid) {
        w.hitbox.setInteractionWidth(solid ? 0.8f : 0);
        w.hitbox.setInteractionHeight(solid ? 0.8f : 0);
    }

    private void bite(Wisp w) {
        Player victim = Bukkit.getPlayer(w.victim);
        if (victim == null || !Combat.targetable(victim)) return;
        World world = victim.getWorld();
        double yaw = Math.toRadians(victim.getLocation().getYaw());
        Vector ahead = new Vector(-Math.sin(yaw), 0, Math.cos(yaw)), beside = new Vector(Math.cos(yaw), 0, Math.sin(yaw));
        Location chest = victim.getLocation().add(0, victim.getHeight() * 0.6, 0);
        // three claw marks across the chest
        for (int mark = -1; mark <= 1; mark++) {
            for (int i = -4; i <= 4; i++) {
                Location at = chest.clone().add(ahead.clone().multiply(0.4))
                        .add(beside.clone().multiply(i * 0.09 + mark * 0.16)).add(0, i * 0.1 - mark * 0.1, 0);
                world.spawnParticle(Particle.DUST, at, 1, 0, 0, 0, 0,
                        new Particle.DustOptions(Math.abs(i) == 4 ? VoidFx.VIOLET : VoidFx.LILAC, Math.abs(i) == 4 ? 0.6f : 0.9f));
            }
        }
        // and what it tore out of them, flying off behind them with it
        for (int i = 0; i < 10; i++) {
            Location to = chest.clone().subtract(ahead.clone().multiply(1.4 + Math.random()))
                    .add(Vector.getRandom().subtract(new Vector(0.5, 0.3, 0.5)).multiply(1.4));
            world.spawnParticle(Particle.TRAIL, chest, 1, 0.1, 0.2, 0.1, 0,
                    new Particle.Trail(to, i % 2 == 0 ? VoidFx.VIOLET : VoidFx.LILAC, 10 + i));
        }
        world.spawnParticle(Particle.DAMAGE_INDICATOR, chest, 3, 0.15, 0.1, 0.15, 0.15);
        // behind them, as souls in front of their eyes would hide everything
        world.spawnParticle(Particle.SCULK_SOUL, chest.clone().subtract(ahead.clone().multiply(1.1)), 5, 0.2, 0.3, 0.2, 0.03);
        world.playSound(chest, Sound.ENTITY_PHANTOM_BITE, 1f, 0.8f);
        world.playSound(chest, Sound.PARTICLE_SOUL_ESCAPE, 1.5f, 1.2f);
        force(victim, w.owner, BITE_DAMAGE, DamageType.STARVE, Blow.SHADOW_SWARM);
    }

    private void remove(Wisp w) {
        w.hitbox.remove();
        w.body.remove();
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onWispHit(PrePlayerAttackEntityEvent event) {
        for (Wisp wisp : wisps) {
            if (!wisp.hitbox.equals(event.getAttacked())) continue;
            event.setCancelled(true);
            Player killer = event.getPlayer();
            if (killer.getUniqueId().equals(wisp.owner) || frozen.containsKey(killer.getUniqueId())) return;
            wisps.remove(wisp);
            Location at = wisp.body.getLocation();
            at.getWorld().spawnParticle(Particle.SCULK_SOUL, at, 20, 0.2, 0.2, 0.2, 0.1);
            at.getWorld().spawnParticle(Particle.SQUID_INK, at, 25, 0.1, 0.1, 0.1, 0.15);
            at.getWorld().playSound(at, Sound.ENTITY_VEX_DEATH, 1f, 0.6f);
            at.getWorld().playSound(at, Sound.BLOCK_SCULK_CATALYST_BLOOM, 1.5f, 0.8f);
            remove(wisp);
            reward.accept(wisp.owner);
            UUID owner = wisp.owner;
            plugin.getServer().getScheduler().runTask(plugin, () -> {
                if (Combat.targetable(killer)) force(killer, owner, 3, DamageType.STARVE, Blow.SHADOW_SWARM);
            });
            return;
        }
    }

    // Stage one: the force field

    public void field(Player p, int ticks) {
        Field field = new Field(new Atom(plugin));
        field.until = now() + ticks;
        Field old = fields.put(p.getUniqueId(), field);
        if (old != null) old.atom.remove();
        p.getWorld().playSound(p.getLocation(), Sound.BLOCK_END_PORTAL_FRAME_FILL, 1f, 0.5f);
        p.getWorld().playSound(p.getLocation(), Sound.BLOCK_RESPAWN_ANCHOR_SET_SPAWN, 0.8f, 0.6f);
        p.getWorld().spawnParticle(Particle.REVERSE_PORTAL, p.getLocation().add(0, 1, 0), 60, 0.6, 0.8, 0.6, 0.2);
    }

    private void shield(Player p, Field field, int now) {
        Location at = p.getLocation();
        // Afterimages trail behind, black and grey by turns
        if (now % 3 == 0) {
            if (field.last != null && field.last.getWorld().equals(at.getWorld())
                    && field.last.distanceSquared(at) > 0.09 && !p.isInvisible()) {
                fx.afterimage(p, field.last, now % 6 == 0 ? VoidFx.BLACK : GREY);
            }
            field.last = at;
        }
        World world = p.getWorld();
        if (now % 2 == 0) {
            world.spawnParticle(Particle.DUST, at.clone().add(0, 1, 0), 5, 0.3, 0.6, 0.3,
                    new Particle.DustOptions(GREY, 1.1f));
        }
        if (now % 20 == 0) world.playSound(at, Sound.BLOCK_RESPAWN_ANCHOR_AMBIENT, 1f, 0.6f);
        field.atom.tick(p, field.until - now);
        boolean pushed = false;
        for (Entity e : p.getNearbyEntities(1.5, 1.5, 1.5)) {
            if (e instanceof Display || e instanceof Interaction || e.equals(p)
                    || e.getScoreboardTags().contains(Combat.GHOST)
                    || e instanceof Player other && other.getGameMode() == GameMode.SPECTATOR) continue;
            Vector away = e.getLocation().toVector().subtract(at.toVector()).setY(0);
            if (away.lengthSquared() < 0.01) away = at.getDirection().setY(0);
            if (away.lengthSquared() < 0.01) away = new Vector(1, 0, 0);
            e.setVelocity(away.normalize().multiply(0.75).setY(0.25));
            pushed = true;
            if (e instanceof LivingEntity victim && Combat.targetable(victim) && now >= field.hurt.getOrDefault(e.getUniqueId(), 0)) {
                field.hurt.put(e.getUniqueId(), now + PUSH_AGAIN);
                pushes.add(new Push(p.getUniqueId(), victim));
            }
        }
        if (pushed && now >= field.nextPush) {
            field.nextPush = now + 8;
            world.playSound(at, Sound.ENTITY_BREEZE_DEFLECT, 0.8f, 0.5f);
        }
    }

    /** The velocity they were given stays. */
    private void crush(Push push) {
        LivingEntity victim = push.victim;
        if (!Combat.targetable(victim)) return;
        Location body = victim.getLocation().add(0, victim.getHeight() * 0.6, 0);
        World world = victim.getWorld();
        world.spawnParticle(Particle.DUST, body, 12, 0.25, 0.35, 0.25, new Particle.DustOptions(VoidFx.LILAC, 1.1f));
        world.spawnParticle(Particle.ELECTRIC_SPARK, body, 12, 0.2, 0.3, 0.2, 0.4);
        world.playSound(body, Sound.BLOCK_AMETHYST_BLOCK_BREAK, 1f, 0.6f);
        force(victim, push.owner, PUSH_DAMAGE, DamageType.MAGIC, Blow.COSMIC_FORCE);
    }

    // Stage two: cosmic force

    public void cosmicForce(Player caster) {
        Location center = caster.getLocation().add(0, 1, 0);
        World world = center.getWorld();
        Wave wave = new Wave();
        wave.center = center;
        waves.add(wave);
        world.spawnParticle(Particle.SONIC_BOOM, center, 1);
        world.spawnParticle(Particle.EXPLOSION_EMITTER, center, 1);
        world.playSound(center, Sound.ENTITY_WARDEN_SONIC_BOOM, 2f, 0.5f);
        world.playSound(center, Sound.BLOCK_END_PORTAL_SPAWN, 1f, 1.8f);
        world.playSound(center, Sound.ENTITY_GENERIC_EXPLODE, 1.2f, 0.5f);
        for (Entity e : world.getNearbyEntities(center, COSMIC_RADIUS, COSMIC_RADIUS, COSMIC_RADIUS)) {
            if (!(e instanceof LivingEntity target) || e.equals(caster) || !Combat.targetable(target)
                    || e.getScoreboardTags().contains(Combat.GHOST)
                    || e.getLocation().add(0, 1, 0).distanceSquared(center) > COSMIC_RADIUS * COSMIC_RADIUS) continue;
            force(target, caster.getUniqueId(), 5, DamageType.STARVE, Blow.COSMIC_FORCE);
            if (!target.isDead()) freeze(target);
        }
    }

    private void freeze(LivingEntity e) {
        thaw(e.getUniqueId());
        Frozen f = new Frozen();
        f.until = now() + FREEZE_TICKS;
        f.at = e.getLocation();
        f.figure = fx.silhouette(e, Material.BLACK_CONCRETE);
        f.wasInvisible = e.isInvisible();
        e.setVelocity(new Vector());
        if (e instanceof Player p) {
            f.couldFly = p.getAllowFlight();
            p.setAllowFlight(true); // so a player frozen mid-air isn't kicked for floating
            for (Player viewer : plugin.getServer().getOnlinePlayers()) {
                if (!viewer.equals(p)) viewer.hidePlayer(plugin, p);
            }
            fx.frozen(p, FREEZE_TICKS);
        } else {
            f.hadAi = e.hasAI();
            e.setAI(false);
            e.setInvisible(true);
        }
        frozen.put(e.getUniqueId(), f);
        e.getWorld().playSound(f.at, Sound.ENTITY_PLAYER_HURT_FREEZE, 1f, 0.5f);
        e.getWorld().playSound(f.at, Sound.BLOCK_SCULK_SHRIEKER_SHRIEK, 0.5f, 0.6f);
    }

    private void thaw(UUID id) {
        Frozen f = frozen.remove(id);
        if (f == null) return;
        f.figure.forEach(Entity::remove);
        f.at.getWorld().playSound(f.at, Sound.BLOCK_GLASS_BREAK, 1f, 0.6f);
        f.at.getWorld().playSound(f.at, Sound.PARTICLE_SOUL_ESCAPE, 1.5f, 0.8f);
        if (!(Bukkit.getEntity(id) instanceof LivingEntity e)) return;
        if (e instanceof Player p) {
            p.setAllowFlight(f.couldFly);
            for (Player viewer : plugin.getServer().getOnlinePlayers()) viewer.showPlayer(plugin, p);
        } else {
            e.setAI(f.hadAi);
            e.setInvisible(f.wasInvisible);
        }
    }

    public boolean isFrozen(Entity e) {
        return frozen.containsKey(e.getUniqueId());
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent event) {
        if (!isFrozen(event.getPlayer()) || !event.hasChangedPosition()) return;
        Location held = event.getFrom().clone();
        held.setYaw(event.getTo().getYaw());
        held.setPitch(event.getTo().getPitch());
        event.setTo(held);
    }

    /** Frozen things can't be hurt, except by abilities that force their damage. */
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent event) {
        if (isFrozen(event.getEntity()) && !consumed.contains(event.getEntity().getUniqueId())) {
            event.setCancelled(true);
        } else if (event instanceof EntityDamageByEntityEvent hit && isFrozen(hit.getDamager())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onHeal(EntityRegainHealthEvent event) {
        if (isFrozen(event.getEntity())) event.setCancelled(true);
    }

    @EventHandler
    public void onInteract(PlayerInteractEvent event) {
        if (isFrozen(event.getPlayer())) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onConsume(PlayerItemConsumeEvent event) {
        if (isFrozen(event.getPlayer())) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent event) {
        var cause = event.getCause();
        if (isFrozen(event.getPlayer()) && (cause == PlayerTeleportEvent.TeleportCause.ENDER_PEARL
                || cause == PlayerTeleportEvent.TeleportCause.CONSUMABLE_EFFECT)) {
            event.setCancelled(true);
        }
    }

    // Stage three: the black hole

    public void blackHole(Player caster) {
        Hole hole = new Hole();
        hole.owner = caster.getUniqueId();
        hole.center = caster.getLocation().add(0, 5, 0);
        hole.center.setYaw(0);
        hole.center.setPitch(0);
        hole.core = hole.center.getWorld().spawn(hole.center, ItemDisplay.class, d -> {
            d.setItemStack(item("black_hole", Material.BLACK_CONCRETE));
            d.setPersistent(false);
            d.setBrightness(new Display.Brightness(15, 15));
            d.setViewRange(4f);
            d.setInterpolationDuration(10);
            d.setTransformation(size(0.2f, 0));
            // the pack draws a smooth ball on a square that has to face the camera, and turns its clouds itself
            if (plugin.settings().resourcePack()) d.setBillboard(Display.Billboard.CENTER);
            d.addScoreboardTag(Combat.GHOST);
        });
        holes.add(hole);
        hole.center.getWorld().playSound(hole.center, Sound.ENTITY_WITHER_SPAWN, 0.5f, 0.6f);
        hole.center.getWorld().playSound(hole.center, Sound.BLOCK_END_PORTAL_SPAWN, 1.5f, 0.5f);
    }

    /** Returns true when the black hole has closed. */
    private boolean devour(Hole h) {
        Player owner = Bukkit.getPlayer(h.owner);
        World world = h.center.getWorld();
        if (owner == null || h.age >= HOLE_TICKS) {
            collapse(h);
            return true;
        }
        if (h.age % 10 == 1) {
            // grows as it opens, and turns for as long as it lasts
            h.core.setInterpolationDelay(0);
            h.core.setTransformation(size(3.2f, plugin.settings().resourcePack() ? 0 : (h.age / 10 + 1) * 1.3f));
        }
        // An accretion disc spiralling inwards, tilted a little
        for (int arm = 0; arm < 4; arm++) {
            for (int k = 0; k < 7; k++) {
                double r = 1.8 + k * 0.42;
                double a = h.age * 0.28 + arm * Math.PI / 2 - k * 0.5;
                Location at = h.center.clone().add(Math.cos(a) * r, Math.cos(a) * r * 0.22, Math.sin(a) * r);
                world.spawnParticle(Particle.DUST, at, 1, new Particle.DustOptions(
                        k < 2 ? VoidFx.LILAC : k < 5 ? VoidFx.VIOLET : VoidFx.BLACK, 1.6f));
            }
        }
        world.spawnParticle(Particle.REVERSE_PORTAL, h.center, 20, 0.8, 0.8, 0.8, 0.25);
        if (h.age % 3 == 0) world.spawnParticle(Particle.PORTAL, h.center, 40, 0.2, 0.2, 0.2, 3);
        if (h.age % 20 == 0) world.playSound(h.center, Sound.ENTITY_WARDEN_HEARTBEAT, 2.5f, 0.6f);
        if (h.age % 40 == 5) world.playSound(h.center, Sound.BLOCK_PORTAL_AMBIENT, 1.5f, 0.5f);

        for (Player p : List.copyOf(world.getPlayers())) {
            if (p.getUniqueId().equals(h.owner) || !Combat.targetable(p)) continue;
            Vector to = h.center.toVector().subtract(p.getLocation().add(0, 1, 0).toVector());
            double distance = to.length();
            if (distance > HOLE_RADIUS + 1 || Math.hypot(to.getX(), to.getZ()) > HOLE_RADIUS) continue;
            h.couldFly.putIfAbsent(p.getUniqueId(), p.getAllowFlight());
            p.setAllowFlight(true);
            if (distance > 0.4) {
                p.setVelocity(p.getVelocity().multiply(0.4).add(to.multiply(Math.min(0.34, distance * 0.2) / distance)));
            } else {
                p.setVelocity(new Vector(0, 0.05, 0));
            }
            p.setFallDistance(0);
            if (h.age % 20 == 10) {
                force(p, h.owner, HOLE_DAMAGE, DamageType.MAGIC, Blow.BLACK_HOLE);
                world.playSound(p.getLocation(), Sound.ENTITY_PHANTOM_BITE, 1f, 0.5f);
                if (!p.isDead()) fx.curse(p, h.owner);
            }
        }
        h.age++;
        return false;
    }

    private void collapse(Hole h) {
        h.core.remove();
        h.couldFly.forEach((id, could) -> {
            Player p = Bukkit.getPlayer(id);
            if (p == null) return;
            p.setAllowFlight(could);
            p.setFallDistance(0);
        });
        World world = h.center.getWorld();
        world.spawnParticle(Particle.SONIC_BOOM, h.center, 1);
        world.spawnParticle(Particle.REVERSE_PORTAL, h.center, 200, 0.3, 0.3, 0.3, 0.8);
        world.playSound(h.center, Sound.ENTITY_ENDERMAN_TELEPORT, 2f, 0.5f);
        world.playSound(h.center, Sound.ENTITY_WARDEN_SONIC_BOOM, 1.5f, 0.6f);
        world.playSound(h.center, Sound.ENTITY_GENERIC_EXPLODE, 1f, 0.5f);
    }

    public void tick(int now) {
        wisps.removeIf(this::drift);
        // Only now, as a death changes the list of wisps
        List<Wisp> bites = List.copyOf(biting);
        biting.clear();
        bites.forEach(this::bite);
        fields.entrySet().removeIf(entry -> {
            Player p = Bukkit.getPlayer(entry.getKey());
            if (p == null || p.isDead() || now >= entry.getValue().until) {
                entry.getValue().atom.remove();
                if (p != null) p.getWorld().playSound(p.getLocation(), Sound.BLOCK_RESPAWN_ANCHOR_DEPLETE, 0.8f, 0.7f);
                return true;
            }
            shield(p, entry.getValue(), now);
            return false;
        });
        // Only now, as a death changes the force fields
        List<Push> crushed = List.copyOf(pushes);
        pushes.clear();
        crushed.forEach(this::crush);
        for (var entry : new ArrayList<>(frozen.entrySet())) {
            Frozen f = entry.getValue();
            Entity e = Bukkit.getEntity(entry.getKey());
            if (now >= f.until || e == null || e.isDead()) thaw(entry.getKey());
            else e.setVelocity(new Vector());
        }
        for (Hole hole : new ArrayList<>(holes)) {
            if (devour(hole)) holes.remove(hole);
        }
        waves.removeIf(this::spread);
    }

    /** A shell of light rolling outwards from a cosmic force. */
    private boolean spread(Wave wave) {
        double radius = ++wave.age * 0.6;
        World world = wave.center.getWorld();
        for (int i = 0; i < 90; i++) {
            double y = 1 - 2 * (i + 0.5) / 90;
            double ring = Math.sqrt(1 - y * y), a = i * 2.39996 + wave.age * 0.2;
            Location at = wave.center.clone().add(Math.cos(a) * ring * radius, y * radius, Math.sin(a) * ring * radius);
            world.spawnParticle(Particle.DUST, at, 1, new Particle.DustOptions(
                    i % 3 == 0 ? VoidFx.LILAC : i % 3 == 1 ? VoidFx.VIOLET : VoidFx.BLACK, 2f));
        }
        world.spawnParticle(Particle.END_ROD, wave.center, 8, radius / 2, radius / 3, radius / 2, 0.02);
        return radius >= COSMIC_RADIUS;
    }

    /** Ends everything a player cast, and everything cast on them. */
    public void forget(Player p) {
        UUID id = p.getUniqueId();
        wisps.removeIf(w -> {
            if (!w.owner.equals(id) && !w.victim.equals(id)) return false;
            remove(w);
            return true;
        });
        Field field = fields.remove(id);
        if (field != null) field.atom.remove();
        thaw(id);
        holes.removeIf(h -> {
            if (!h.owner.equals(id)) return false;
            collapse(h);
            return true;
        });
    }

    public void shutdown() {
        wisps.forEach(this::remove);
        wisps.clear();
        new ArrayList<>(frozen.keySet()).forEach(this::thaw);
        holes.forEach(this::collapse);
        holes.clear();
        fields.values().forEach(field -> field.atom.remove());
        fields.clear();
    }
}
