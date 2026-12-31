package apieced.astralsmp;

import io.papermc.paper.event.player.PrePlayerAttackEntityEvent;
import net.kyori.adventure.text.Component;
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
    private static final double WISP_DISTANCE = 1.7, COSMIC_RADIUS = 6, HOLE_RADIUS = 8;

    private final AstralPlugin plugin;
    private final Combat combat;
    private final VoidFx fx;
    private final Consumer<UUID> reward;
    private final List<Wisp> wisps = new ArrayList<>();
    private final Map<UUID, Field> fields = new HashMap<>();
    private final Map<UUID, Frozen> frozen = new HashMap<>();
    private final List<Hole> holes = new ArrayList<>();
    private final List<Wave> waves = new ArrayList<>();
    private final Set<UUID> consumed = new HashSet<>();

    private static class Wisp {
        UUID owner, victim;
        Interaction hitbox;
        ItemDisplay body;
        int age, slot;
    }

    private static class Field {
        int until, nextPush;
        boolean repel;
        Location last;
    }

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
    private void force(LivingEntity target, Player source, double amount, DamageType type) {
        consumed.add(target.getUniqueId());
        try {
            combat.hurt(target, source, amount, type);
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

    /** Whether this player's force field or black hole is still going. A domain's field doesn't count. */
    public boolean bursting(UUID caster) {
        Field field = fields.get(caster);
        return field != null && field.repel || holes.stream().anyMatch(h -> h.owner.equals(caster));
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
        Location here = w.body.getLocation();
        if (here.distanceSquared(goal) < 144) {
            goal = here.clone().add(goal.toVector().subtract(here.toVector()).multiply(0.09));
        }
        goal.setYaw(0);
        goal.setPitch(0);
        w.body.teleport(goal);
        w.hitbox.teleport(goal.clone().add(0, -0.4, 0));
        World world = goal.getWorld();
        world.spawnParticle(Particle.DUST, goal, 4, 0.15, 0.15, 0.15, new Particle.DustOptions(VoidFx.BLACK, 1.3f));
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
                if (Combat.targetable(killer)) force(killer, Bukkit.getPlayer(owner), 3, DamageType.STARVE);
            });
            return;
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onDeathMessage(PlayerDeathEvent event) {
        if (consumed.contains(event.getEntity().getUniqueId())) {
            event.deathMessage(Component.text(event.getEntity().getName() + " was consumed by the void"));
        }
    }

    // Stage one: the force field, also worn inside a domain

    public void field(Player p, int ticks, boolean repel) {
        Field field = new Field();
        field.until = now() + ticks;
        field.repel = repel;
        fields.put(p.getUniqueId(), field);
        p.getWorld().playSound(p.getLocation(), Sound.BLOCK_END_PORTAL_FRAME_FILL, 1f, 0.5f);
        p.getWorld().playSound(p.getLocation(), Sound.BLOCK_RESPAWN_ANCHOR_SET_SPAWN, 0.8f, 0.6f);
        p.getWorld().spawnParticle(Particle.REVERSE_PORTAL, p.getLocation().add(0, 1, 0), 60, 0.6, 0.8, 0.6, 0.2);
    }

    public void endField(UUID id) {
        fields.remove(id);
    }

    private void shield(Player p, Field field, int now) {
        Location at = p.getLocation();
        // Afterimages trail behind, black and grey by turns
        if (now % 3 == 0) {
            if (field.last != null && field.last.getWorld().equals(at.getWorld())
                    && field.last.distanceSquared(at) > 0.09 && !p.isInvisible()) {
                fx.afterimage(p, field.last,
                        now % 6 == 0 ? Material.BLACK_STAINED_GLASS : Material.GRAY_STAINED_GLASS, 0, 9);
            }
            field.last = at;
        }
        World world = p.getWorld();
        if (now % 2 == 0) {
            world.spawnParticle(Particle.DUST, at.clone().add(0, 1, 0), 5, 0.3, 0.6, 0.3,
                    new Particle.DustOptions(Color.fromRGB(0x6E6E78), 1.1f));
        }
        if (!field.repel) return;
        if (now % 20 == 0) world.playSound(at, Sound.BLOCK_RESPAWN_ANCHOR_AMBIENT, 1f, 0.6f);
        if (now % 2 == 0) {
            for (int i = 0; i < 18; i++) {
                double a = i * Math.PI / 9 + now * 0.15;
                double lift = 1 + Math.sin(a * 2 + now * 0.2) * 0.9;
                world.spawnParticle(Particle.DUST, at.clone().add(Math.cos(a) * 1.5, lift, Math.sin(a) * 1.5), 1,
                        new Particle.DustOptions(i % 3 == 0 ? VoidFx.VIOLET : VoidFx.BLACK, 1.5f));
            }
        }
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
        }
        if (pushed && now >= field.nextPush) {
            field.nextPush = now + 8;
            world.playSound(at, Sound.ENTITY_BREEZE_DEFLECT, 0.8f, 0.5f);
        }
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
            force(target, caster, 5, DamageType.STARVE);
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
            h.core.setTransformation(size(3.2f, (h.age / 10 + 1) * 1.3f));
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
                force(p, owner, 3, DamageType.MAGIC);
                world.playSound(p.getLocation(), Sound.ENTITY_PHANTOM_BITE, 1f, 0.5f);
                if (!p.isDead()) fx.curse(p);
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
        fields.entrySet().removeIf(entry -> {
            Player p = Bukkit.getPlayer(entry.getKey());
            if (p == null || p.isDead() || now >= entry.getValue().until) {
                if (p != null) p.getWorld().playSound(p.getLocation(), Sound.BLOCK_RESPAWN_ANCHOR_DEPLETE, 0.8f, 0.7f);
                return true;
            }
            shield(p, entry.getValue(), now);
            return false;
        });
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
        fields.remove(id);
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
        fields.clear();
    }
}
