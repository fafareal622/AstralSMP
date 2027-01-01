package apieced.astralsmp;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.title.Title;
import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.damage.DamageType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlotGroup;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import java.time.Duration;
import java.util.*;

/**
 * Velocity star. Hits timed with the sweeping bar fill a speed meter, and the fuller it is
 * the more perks it gives. A full meter is this star's flow state.
 */
public class VelocityStar implements Star {
    // These must match velocity.rs in pack-builder
    private static final int LEVELS = 48;
    private static final int GAUGE_WIDTH = 87, GAUGE_LEFT = 48;

    private static final int FLASH_TICKS = 5, HITS_TO_FLASHBANG = 3, HIT_REFUND_SECONDS = 3;
    private static final int DASH_TICKS = 4;
    private static final double DASH_BLOCKS = 5, DASH_STEP = DASH_BLOCKS / DASH_TICKS, DASH_REACH = 0.6;
    private static final double RING_RADIUS = 1.5;
    /** How long a dodge hides the player, and the least time between two, so they can't stay hidden. */
    private static final int HIDDEN_TICKS = 6, DODGE_GAP = 12;
    /** How long after a dodge the player can counter it, and how far away the attacker can be. */
    private static final int PARRY_TICKS = 20;
    private static final double PARRY_RANGE = 32;
    /** A counter gives back the damage that was dodged, within these limits. Before armour. */
    private static final double PARRY_LEAST = 4, PARRY_MOST = 20;
    private static final Color GOLD = Color.fromRGB(0xFFB81F), YELLOW = Color.fromRGB(0xFFE95C), WHITE = Color.WHITE;

    private final AstralPlugin plugin;
    private final Combat combat;
    private final Cooldowns cooldowns;
    private final VoidFx fx;
    private final NamespacedKey speedKey;
    private final Map<UUID, Rider> riders = new HashMap<>();

    private final Map<UUID, Integer> hidden = new HashMap<>();

    /** One player's fight. */
    private static class Rider {
        final SpeedMeter meter = new SpeedMeter();
        int flashUntil;
        UUID focus; // who they've been hitting without being hurt
        int focusHits;
        Dash dash;
        int instinctUntil, lastDodge, lastTier;
        UUID attacker; // who the player can counter until parryUntil
        double dodged;
        int parryUntil, lastParry;
        Location trail, image;
    }

    private static class Dash {
        final Vector direction;
        final Location start;
        final double length;
        final Set<UUID> hit = new HashSet<>();
        int step;

        Dash(Location start, Vector direction, double length) {
            this.start = start;
            this.direction = direction;
            this.length = length;
        }

        Location at(double distance) {
            return start.clone().add(direction.clone().multiply(Math.min(distance, length)));
        }
    }

    public VelocityStar(AstralPlugin plugin, Combat combat, Cooldowns cooldowns, VoidFx fx) {
        this.plugin = plugin;
        this.combat = combat;
        this.cooldowns = cooldowns;
        this.fx = fx;
        speedKey = new NamespacedKey(plugin, "velocity_speed");
    }

    private Rider rider(UUID id) {
        return riders.computeIfAbsent(id, k -> new Rider());
    }

    @Override
    public boolean active(UUID id, Ability ability, int now) {
        Rider rider = riders.get(id);
        return rider != null && (ability == Ability.PRIMARY ? rider.dash != null : now < rider.instinctUntil);
    }

    // Hits and the speed meter

    @Override
    public void hit(Player p, LivingEntity victim, int now) {
        Rider rider = rider(p.getUniqueId());
        boolean wasFlowing = rider.meter.inFlow();
        boolean charged = combat.charged(p, now);
        if (!charged && Sweep.onTime(now, p.getPing())) {
            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 0.8f, 0.7f); // too early
        }
        if (charged && Sweep.onTime(now, p.getPing())) {
            rider.flashUntil = now + FLASH_TICKS;
            p.playSound(p.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1f, (float) (1 + rider.meter.value()));
            if (rider.meter.boost()) announceFlow(p);
        }

        if (rider.meter.tier() < 2) {
            rider.focus = null;
        } else {
            cooldowns.reduce(p.getUniqueId(), StarType.VELOCITY, HIT_REFUND_SECONDS);
            if (!victim.getUniqueId().equals(rider.focus)) {
                rider.focus = victim.getUniqueId();
                rider.focusHits = 0;
            }
            if (++rider.focusHits >= HITS_TO_FLASHBANG) {
                rider.focusHits = 0;
                afterHit(victim, () -> flashbang(p, victim));
            } else {
                // counts up to the flashbang
                p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 0.5f, 1.2f + rider.focusHits * 0.3f);
            }
        }
        // The hit that starts flow doesn't strike too
        if (wasFlowing) {
            cooldowns.finish(p.getUniqueId(), StarType.VELOCITY, Ability.PRIMARY);
            afterHit(victim, () -> {
                victim.getWorld().strikeLightningEffect(victim.getLocation());
                combat.hurt(victim, p, plugin.settings().lightningDamage(), DamageType.LIGHTNING_BOLT, Blow.LIGHTNING);
            });
        }
    }

    @Override
    public void enterFlow(Player p, int now) {
        rider(p.getUniqueId()).meter.fill();
        announceFlow(p);
    }

    private static void announceFlow(Player p) {
        p.sendMessage(Text.star(StarType.VELOCITY, "⚡", "You are at maximum velocity"));
        p.playSound(p.getLocation(), Sound.ITEM_TRIDENT_THUNDER, 0.7f, 1.6f);
        p.getWorld().playSound(p.getLocation(), Sound.BLOCK_BEACON_POWER_SELECT, 1f, 1.6f);
        p.getWorld().playSound(p.getLocation(), Sound.ENTITY_BREEZE_CHARGE, 1f, 1.3f);
    }

    /** Extra damage has to wait until the hit that caused it has been dealt. */
    private void afterHit(LivingEntity victim, Runnable action) {
        plugin.getServer().getScheduler().runTask(plugin, () -> {
            if (Combat.targetable(victim)) action.run();
        });
    }

    private void flashbang(Player p, LivingEntity victim) {
        Location eyes = victim.getEyeLocation();
        World world = victim.getWorld();
        world.spawnParticle(Particle.FLASH, eyes, 1, WHITE);
        world.spawnParticle(Particle.ELECTRIC_SPARK, eyes, 40, 0.3, 0.3, 0.3, 0.6);
        world.playSound(eyes, Sound.ENTITY_FIREWORK_ROCKET_LARGE_BLAST, 1.5f, 1.4f);
        world.playSound(eyes, Sound.ENTITY_FIREWORK_ROCKET_TWINKLE, 1f, 1.6f);
        boolean dodges = isDodging(victim);
        combat.hurt(victim, p, plugin.settings().flashbangDamage(), DamageType.SONIC_BOOM, Blow.FLASHBANG);
        if (dodges || !(victim instanceof Player blinded)) return;

        int ticks = plugin.settings().flashbangTicks();
        if (ticks == 0) return;
        blinded.playSound(eyes, Sound.BLOCK_BELL_RESONATE, 1f, 2f); // ringing ears
        if (plugin.settings().resourcePack()) {
            // Fully white at once, then a slow fade
            fx.keepClear(blinded, ticks * 3);
            blinded.showTitle(Title.title(Glyphs.flashbang(), Component.empty(), Title.Times.times(
                    Duration.ZERO, Duration.ofMillis(ticks * 50L), Duration.ofMillis(ticks * 40L))));
        } else {
            Combat.effect(blinded, PotionEffectType.BLINDNESS, ticks * 2, 0);
        }
    }

    @Override
    public void damaged(Player p, UUID attacker, int now) {
        rider(p.getUniqueId()).focusHits = 0;
    }

    // Every tick

    @Override
    public void tick(int now) {
        tickDodges(now);
    }

    @Override
    public void tickPlayer(Player p, int now) {
        Rider rider = rider(p.getUniqueId());
        SpeedMeter meter = rider.meter;
        if (meter.drain(plugin.settings().meterDrainTicks(), plugin.settings().velocityFlowTicks())) {
            p.sendMessage(Text.star(StarType.VELOCITY, "⚡", "Your maximum velocity has ended"));
            p.playSound(p.getLocation(), Sound.BLOCK_BEACON_DEACTIVATE, 0.7f, 1.6f);
        }
        int tier = meter.tier();
        if (tier > rider.lastTier && tier < 3) {
            p.playSound(p.getLocation(), Sound.BLOCK_RESPAWN_ANCHOR_CHARGE, 0.7f, 1.2f + tier * 0.3f);
        } else if (tier < rider.lastTier && rider.lastTier < 3) {
            p.playSound(p.getLocation(), Sound.ENTITY_BREEZE_LAND, 0.6f, 0.8f);
        }
        rider.lastTier = tier;
        if (tier == 3 && now % 40 == 0) {
            p.getWorld().playSound(p.getLocation(), Sound.ENTITY_BREEZE_WHIRL, 0.4f, 1.5f);
        }
        if (tier < 2) rider.focusHits = 0;
        if (now % 10 == 0) {
            // Speed I, then II from a third of the meter, and III during flow
            Combat.effect(p, PotionEffectType.SPEED, 40, meter.inFlow() ? 2 : tier >= 1 ? 1 : 0);
            Combat.effect(p, PotionEffectType.HASTE, 40, tier >= 1 ? 1 : 0);
            if (tier >= 1) Combat.effect(p, PotionEffectType.WEAVING, 40, 0);
        }
        if (tier >= 1) trail(p, rider, tier);
        else rider.trail = null;
        if (tier == 3 && now % 3 == 0) flowImage(p, rider, now);
        else if (tier < 3) rider.image = null;
        if (rider.dash != null) dash(p, rider);
        if (now < rider.instinctUntil) {
            if (!hidden.containsKey(p.getUniqueId())) { // sparks would give away where they are
                instinctRing(p, now);
                sparks(p, now);
            }
            if ((rider.instinctUntil - now) % 20 == 0) {
                p.getWorld().playSound(p.getLocation(), Sound.BLOCK_BEACON_AMBIENT, 1f, 2f);
            }
        } else if (now == rider.instinctUntil) {
            p.getWorld().playSound(p.getLocation(), Sound.BLOCK_BEACON_DEACTIVATE, 0.8f, 1.9f);
        }
    }

    /** During flow state, white and yellow copies of the player stay behind wherever they have just been. */
    private void flowImage(Player p, Rider rider, int now) {
        Location here = p.getLocation(), last = rider.image;
        rider.image = here;
        if (last == null || last.getWorld() != here.getWorld() || p.isInvisible() || p.getGameMode() == GameMode.SPECTATOR) return;
        double moved = last.distanceSquared(here);
        if (moved > 0.04 && moved < 100) fx.afterimage(p, last, now % 6 == 0 ? WHITE : YELLOW);
    }

    /** A white and yellow streak behind the player, with sparks from two thirds up. */
    private void trail(Player p, Rider rider, int tier) {
        Location here = p.getLocation(), last = rider.trail;
        rider.trail = here;
        if (last == null || last.getWorld() != here.getWorld() || p.getGameMode() == GameMode.SPECTATOR) return;
        double moved = last.distance(here);
        if (moved < 0.08 || moved > 8) return; // standing still, or teleported
        World world = p.getWorld();
        Vector step = here.toVector().subtract(last.toVector());
        for (double t = 0; t < 1; t += 0.25) {
            Location point = last.clone().add(step.clone().multiply(t));
            world.spawnParticle(Particle.DUST, point.clone().add(0, 0.35, 0), 1, 0.05, 0.05, 0.05,
                    new Particle.DustOptions(YELLOW, 1.2f));
            world.spawnParticle(Particle.DUST, point.add(0, 0.95, 0), 1, 0.05, 0.05, 0.05,
                    new Particle.DustOptions(WHITE, 1.1f));
        }
        if (tier >= 2) {
            world.spawnParticle(Particle.ELECTRIC_SPARK, last.clone().add(0, 0.8, 0), 5, 0.2, 0.45, 0.2, 0.15);
        }
    }

    // Abilities

    @Override
    public void use(Player p, Ability ability) {
        if (ability == Ability.PRIMARY) {
            startDash(p);
            return;
        }
        int now = plugin.getServer().getCurrentTick();
        int ticks = plugin.settings().instinctTicks();
        rider(p.getUniqueId()).instinctUntil = now + ticks;
        Combat.effect(p, PotionEffectType.SPEED, ticks, 2);
        p.getWorld().playSound(p.getLocation(), Sound.BLOCK_BEACON_ACTIVATE, 1f, 1.8f);
        p.getWorld().playSound(p.getLocation(), Sound.ENTITY_BREEZE_INHALE, 1f, 1.5f);
        p.getWorld().playSound(p.getLocation(), Sound.ENTITY_ILLUSIONER_PREPARE_MIRROR, 0.8f, 1.6f);
        p.getWorld().spawnParticle(Particle.ELECTRIC_SPARK, p.getLocation().add(0, 1, 0), 40, 0.6, 0.8, 0.6, 0.4);
    }

    private void startDash(Player p) {
        Vector direction = p.getLocation().getDirection();
        // Looking down at someone while standing shouldn't dash into the floor
        if (direction.getY() < 0 && p.isOnGround()) direction.setY(0);
        if (direction.lengthSquared() < 0.01) {
            double yaw = Math.toRadians(p.getLocation().getYaw());
            direction = new Vector(-Math.sin(yaw), 0, Math.cos(yaw));
        }
        direction.normalize();
        Location start = p.getLocation().add(0, p.getHeight() / 2, 0);
        RayTraceResult wall = p.getWorld().rayTraceBlocks(start, direction, DASH_BLOCKS, FluidCollisionMode.NEVER, true);
        double length = wall == null ? DASH_BLOCKS : wall.getHitPosition().distance(start.toVector());
        rider(p.getUniqueId()).dash = new Dash(start, direction, length);
        World world = p.getWorld();
        world.playSound(start, Sound.ENTITY_BREEZE_WIND_BURST, 1f, 1.5f);
        world.playSound(start, Sound.ITEM_TRIDENT_THUNDER, 0.6f, 1.9f);
        world.playSound(start, Sound.ENTITY_FIREWORK_ROCKET_LAUNCH, 1f, 1.4f);
        world.spawnParticle(Particle.ELECTRIC_SPARK, start, 30, 0.3, 0.5, 0.3, 0.5);
    }

    /** One tick of dashing. The push is the same every tick, so lag doesn't change how far it goes. */
    private void dash(Player p, Rider rider) {
        Dash dash = rider.dash;
        p.setFallDistance(0);
        if (dash.step >= DASH_TICKS) {
            p.setVelocity(dash.direction.clone().multiply(0.25));
            p.getWorld().playSound(p.getLocation(), Sound.ENTITY_BREEZE_LAND, 0.8f, 1.5f);
            rider.dash = null;
            return;
        }
        p.setVelocity(dash.direction.clone().multiply(DASH_STEP));
        double from = dash.step * DASH_STEP;
        dash.step++;
        if (from >= dash.length) return;
        Location a = dash.at(from), b = dash.at(from + DASH_STEP);
        lightning(a, b);

        double length = a.distance(b);
        BoundingBox near = BoundingBox.of(a, b).expand(2);
        for (var entity : p.getWorld().getNearbyEntities(near)) {
            if (!(entity instanceof LivingEntity e) || e.equals(p) || !Combat.targetable(e)
                    || dash.hit.contains(e.getUniqueId())) continue;
            BoundingBox body = e.getBoundingBox().expand(DASH_REACH);
            if (!body.contains(a.toVector()) && body.rayTrace(a.toVector(), dash.direction, length) == null) continue;
            dash.hit.add(e.getUniqueId());
            explode(e.getLocation().add(0, e.getHeight() / 2, 0));
            combat.hurt(e, p, plugin.settings().dashDamage(), DamageType.PLAYER_ATTACK, Blow.SONIC_DASH);
        }
    }

    /** Six jagged bolts along the dash, in white, yellow and gold. */
    private void lightning(Location a, Location b) {
        World world = a.getWorld();
        Random random = new Random();
        Vector step = b.toVector().subtract(a.toVector());
        for (Color color : new Color[]{WHITE, YELLOW, GOLD, WHITE, YELLOW, GOLD}) {
            Particle.DustOptions dust = new Particle.DustOptions(color, color == WHITE ? 0.9f : 1.3f);
            Vector from = jag(random), to = jag(random);
            for (double t = 0; t < 1; t += 0.07) {
                // a corner halfway makes it look like lightning rather than a line
                Vector bend = t < 0.5 ? from.clone().multiply(1 - t * 2).add(to.clone().multiply(t * 2))
                        : to.clone().multiply(2 - t * 2);
                world.spawnParticle(Particle.DUST, a.clone().add(step.clone().multiply(t)).add(bend), 1, dust);
            }
        }
        world.spawnParticle(Particle.ELECTRIC_SPARK, a, 30, 0.35, 0.6, 0.35, 0.4);
        world.spawnParticle(Particle.END_ROD, a, 6, 0.25, 0.45, 0.25, 0.06);
    }

    private static Vector jag(Random random) {
        return new Vector(random.nextDouble() - 0.5, (random.nextDouble() - 0.5) * 1.6, random.nextDouble() - 0.5);
    }

    private void explode(Location at) {
        World world = at.getWorld();
        world.spawnParticle(Particle.EXPLOSION, at, 2, 0.3, 0.3, 0.3, 0);
        world.spawnParticle(Particle.FLASH, at, 1, YELLOW);
        world.spawnParticle(Particle.ELECTRIC_SPARK, at, 60, 0.3, 0.4, 0.3, 1.2);
        world.spawnParticle(Particle.FIREWORK, at, 25, 0.2, 0.3, 0.2, 0.25);
        world.spawnParticle(Particle.DUST, at, 30, 0.7, 0.7, 0.7, new Particle.DustOptions(GOLD, 1.6f));
        world.playSound(at, Sound.ENTITY_GENERIC_EXPLODE, 0.9f, 1.5f);
        world.playSound(at, Sound.ENTITY_LIGHTNING_BOLT_IMPACT, 0.8f, 1.7f);
        world.playSound(at, Sound.ENTITY_FIREWORK_ROCKET_TWINKLE, 0.7f, 1.8f);
    }

    private void instinctRing(Player p, int now) {
        World world = p.getWorld();
        Location feet = p.getLocation().add(0, 0.15, 0);
        if (now % 2 == 0) {
            for (int i = 0; i < 24; i++) {
                double a = i * Math.PI / 12 + now * 0.08;
                world.spawnParticle(Particle.DUST, ring(feet, a), 1,
                        new Particle.DustOptions(i % 3 == 0 ? GOLD : YELLOW, 1.2f));
            }
        }
        // two sparks chasing each other around it
        for (int i = 0; i < 2; i++) {
            world.spawnParticle(Particle.ELECTRIC_SPARK, ring(feet, now * 0.5 + i * Math.PI), 2, 0.03, 0.1, 0.03, 0.05);
        }
    }

    /** Electricity crackling over the player's body. */
    private void sparks(Player p, int now) {
        World world = p.getWorld();
        Location feet = p.getLocation(), body = p.getLocation().add(0, 1, 0);
        world.spawnParticle(Particle.ELECTRIC_SPARK, body, 8, 0.35, 0.55, 0.35, 0.25);
        if (now % 2 == 0) world.spawnParticle(Particle.FIREWORK, body, 1, 0.3, 0.5, 0.3, 0.04);
        if (now % 3 == 0) {
            // a small jagged arc climbing one side
            Random random = new Random();
            double a = random.nextDouble() * Math.PI * 2, low = random.nextDouble() * 0.9;
            Particle.DustOptions dust = new Particle.DustOptions(random.nextBoolean() ? WHITE : YELLOW, 0.7f);
            for (int i = 0; i < 9; i++) {
                a += (random.nextDouble() - 0.5) * 0.7;
                world.spawnParticle(Particle.DUST, feet.clone().add(Math.cos(a) * 0.5, low + i * 0.11, Math.sin(a) * 0.5),
                        1, dust);
            }
        }
        if (now % 12 == 0) world.playSound(body, Sound.ENTITY_FIREWORK_ROCKET_TWINKLE, 0.25f, 2f);
    }

    private static Location ring(Location feet, double angle) {
        return feet.clone().add(Math.cos(angle) * RING_RADIUS, 0, Math.sin(angle) * RING_RADIUS);
    }

    public boolean isDodging(LivingEntity e) {
        Rider rider = riders.get(e.getUniqueId());
        return rider != null && plugin.getServer().getCurrentTick() < rider.instinctUntil;
    }

    /** Returns true if Supersonic Instinct is active, and makes the player blink out of sight. */
    public boolean dodge(Player p, LivingEntity attacker, double damage, int now) {
        if (!isDodging(p)) return false;
        Rider rider = rider(p.getUniqueId());
        openParry(p, rider, attacker, damage, now);
        if (now - rider.lastDodge < DODGE_GAP) return true;
        rider.lastDodge = now;
        vanish(p, now);
        return true;
    }

    /** Gives the player a second to counter whoever they just dodged. */
    private void openParry(Player p, Rider rider, LivingEntity attacker, double damage, int now) {
        if (attacker == null || attacker.equals(p) || !Combat.targetable(attacker)) return;
        if (now - rider.lastParry < DODGE_GAP) return; // still the hit that was just countered
        boolean open = now < rider.parryUntil, same = open && attacker.getUniqueId().equals(rider.attacker);
        rider.dodged = same ? Math.max(rider.dodged, damage) : damage;
        rider.attacker = attacker.getUniqueId();
        rider.parryUntil = now + PARRY_TICKS;
        if (!open) p.playSound(p.getLocation(), Sound.BLOCK_BEACON_ACTIVATE, 1.2f, 1.6f);
    }

    /** The counter: using Supersonic Instinct again just after a dodge sends the hit back. */
    @Override
    public boolean useAgain(Player p, Ability ability, int now) {
        Rider rider = riders.get(p.getUniqueId());
        if (ability != Ability.SECONDARY || rider == null || now >= rider.parryUntil) return false;
        rider.parryUntil = 0;
        if (!(plugin.getServer().getEntity(rider.attacker) instanceof LivingEntity attacker) || !Combat.targetable(attacker)
                || attacker.getWorld() != p.getWorld()
                || attacker.getLocation().distanceSquared(p.getLocation()) > PARRY_RANGE * PARRY_RANGE) return false;
        rider.lastParry = now;
        if (hidden.remove(p.getUniqueId()) != null) reappear(p);

        Location from = p.getLocation().add(0, p.getHeight() * 0.6, 0);
        Location to = attacker.getLocation().add(0, attacker.getHeight() / 2, 0);
        World world = p.getWorld();
        // The sounds of the Auratus gem's parry
        world.playSound(from, Sound.ITEM_SHIELD_BLOCK, 1.4f, 1.3f);
        world.playSound(from, Sound.BLOCK_AMETHYST_BLOCK_RESONATE, 1.4f, 0.8f);
        world.playSound(to, Sound.BLOCK_CHAIN_PLACE, 1.4f, 0.5f);
        int pieces = Math.clamp((int) Math.ceil(from.distance(to) / 2), 1, 8);
        Vector step = to.toVector().subtract(from.toVector()).multiply(1.0 / pieces);
        for (int i = 0; i < pieces; i++) {
            lightning(from.clone().add(step.clone().multiply(i)), from.clone().add(step.clone().multiply(i + 1)));
        }
        world.spawnParticle(Particle.FLASH, to, 1, YELLOW);
        world.spawnParticle(Particle.ELECTRIC_SPARK, to, 50, 0.3, 0.4, 0.3, 1);

        boolean dodges = isDodging(attacker);
        combat.hurt(attacker, p, Math.clamp(rider.dodged, PARRY_LEAST, PARRY_MOST), DamageType.PLAYER_ATTACK, Blow.PARRY);
        if (!dodges && !attacker.isDead()) {
            Vector away = attacker.getLocation().toVector().subtract(p.getLocation().toVector()).setY(0);
            if (away.lengthSquared() > 0.0001) attacker.setVelocity(away.normalize().multiply(0.9).setY(0.4));
        }
        p.sendMessage(Text.star(StarType.VELOCITY, "⚡", "Attack countered"));
        return true;
    }

    // State and the bar

    /** Gone in a burst of light for a moment. The player doesn't move. */
    private void vanish(Player p, int now) {
        if (hidden.put(p.getUniqueId(), now + HIDDEN_TICKS) == null) {
            for (Player viewer : plugin.getServer().getOnlinePlayers()) {
                if (!viewer.equals(p)) viewer.hidePlayer(plugin, p);
            }
        }
        Combat.effect(p, PotionEffectType.INVISIBILITY, HIDDEN_TICKS, 0);
        World world = p.getWorld();
        Location body = p.getLocation().add(0, 1, 0);
        world.spawnParticle(Particle.ELECTRIC_SPARK, body, 45, 0.3, 0.6, 0.3, 0.8);
        world.spawnParticle(Particle.FIREWORK, body, 18, 0.15, 0.4, 0.15, 0.15);
        world.spawnParticle(Particle.CLOUD, body, 12, 0.25, 0.5, 0.25, 0.04);
        world.spawnParticle(Particle.DUST, body, 25, 0.25, 0.5, 0.25, new Particle.DustOptions(YELLOW, 1.3f));
        world.spawnParticle(Particle.DUST, body, 15, 0.25, 0.5, 0.25, new Particle.DustOptions(WHITE, 1.1f));
        world.playSound(body, Sound.ENTITY_BREEZE_DEFLECT, 0.9f, 1.5f);
        world.playSound(body, Sound.ENTITY_ILLUSIONER_MIRROR_MOVE, 0.9f, 1.7f);
    }

    private void reappear(Player p) {
        for (Player viewer : this.plugin.getServer().getOnlinePlayers()) {
            viewer.showPlayer(this.plugin, p);
        }

        Location body = p.getLocation().add(0.0, 1.0, 0.0);
        p.getWorld().spawnParticle(Particle.ELECTRIC_SPARK, body, 25, 0.3, 0.7, 0.3, 0.2);
        p.getWorld().spawnParticle(Particle.DUST, body, 25, 0.3, 0.7, 0.3, new Particle.DustOptions(YELLOW, 1.2F));
        p.getWorld().playSound(body, Sound.ENTITY_BREEZE_SLIDE, 0.8F, 1.8F);
    }

    private void tickDodges(int now) {
        this.hidden.entrySet().removeIf(entry -> {
            Player p = this.plugin.getServer().getPlayer(entry.getKey());
            if (p != null && now < entry.getValue()) {
                return false;
            } else {
                if (p != null) {
                    this.reappear(p);
                }

                return true;
            }
        });
    }

    @Override
    public void shutdown() {
        this.hidden.keySet().forEach(id -> {
            Player p = this.plugin.getServer().getPlayer(id);
            if (p != null) {
                this.reappear(p);
            }
        });
        this.hidden.clear();
    }

    @Override
    public void reset(Player p) {
        if (hidden.remove(p.getUniqueId()) != null) reappear(p);
        Rider rider = riders.remove(p.getUniqueId());
        AttributeInstance speed = p.getAttribute(Attribute.MOVEMENT_SPEED);
        if (speed != null) speed.removeModifier(speedKey);
        if (rider != null && rider.meter.inFlow()) {
            p.sendMessage(Text.star(StarType.VELOCITY, "⚡", "Your maximum velocity has ended"));
        }
    }

    @Override
    public boolean inFlow(UUID id) {
        Rider rider = riders.get(id);
        return rider != null && rider.meter.inFlow();
    }

    @Override
    public boolean barChanged(UUID id, int now) {
        return plugin.data().powered(id) != null; // the sweep never stops
    }

    @Override
    public Component bar(UUID id, int now) {
        boolean dead = plugin.data().powered(id) == null;
        Rider rider = rider(id);
        boolean flow = rider.meter.inFlow();
        int look = now < rider.flashUntil ? 2 : flow ? 1 : 0;
        int level = (int) Math.round(rider.meter.value() * LEVELS);
        return Component.empty()
                .append(Glyphs.image(Glyphs.VELOCITY_BAR + look * Sweep.STEPS + (dead ? 0 : Sweep.step(now))))
                .append(Glyphs.shift(GAUGE_LEFT - Glyphs.BAR_WIDTH))
                .append(Glyphs.image(Glyphs.VELOCITY_GAUGE + (flow ? LEVELS + 1 : 0) + level))
                .append(Glyphs.shift(Glyphs.BAR_WIDTH - GAUGE_LEFT - GAUGE_WIDTH));
    }

    @Override
    public String plainBar(UUID id, int now) {
        Rider rider = rider(id);
        // 16 steps: the line is in the middle, the block is the sweep
        StringBuilder out = new StringBuilder("▱".repeat(Sweep.STEPS));
        out.setCharAt(Sweep.step(now), '▰');
        out.insert(Sweep.STEPS / 2, Sweep.touching(now) ? '◆' : '│');
        return out + " " + Math.round(rider.meter.value() * 100) + "%"
                + (rider.meter.inFlow() ? " " + Text.smallCaps("max") : "");
    }
}
