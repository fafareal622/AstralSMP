package apieced.astralsmp;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;
import org.bukkit.event.entity.EntityRegainHealthEvent.RegainReason;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerToggleSneakEvent;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Predicate;

import static apieced.astralsmp.BloodRules.*;

/**
 * Blood star: every third hit draws blood, which makes the Blood Meter glow and fills it if the player sneaks at the brightest moment.
 * Each ability lasts for as long as there is blood in the meter, so only one can be going at a time.
 */
public class BloodStar implements Star, Listener {
    private static final int HITS = 3, FROM_MOB = 5, FROM_PLAYER = 10, FULL = 100;
    /** Ticks blood takes to fly over from whoever was hit. */
    private static final int PULL = 8;
    private static final int RESULT_TICKS = 10, FLASH_TICKS = 14;
    /** The bar's glow as blood arrives, when it can be caught, and once it is lost. */
    private static final TextColor GLOW = TextColor.color(0xFF2638), CATCH = TextColor.color(0xFFD45E), LOST = TextColor.color(0x8A4A52);
    private static final double REACH = 8;

    private static final Color RED = Color.fromRGB(0xC4001D), DARK = Color.fromRGB(0x5A000C), BRIGHT = Color.fromRGB(0xFF3B46),
            PURPLE = Color.fromRGB(0xA02BFF);
    private static final BlockData SPLATTER = Material.REDSTONE_BLOCK.createBlockData();
    private static final Map<PotionEffectType, Integer> ENHANCED = Map.of(PotionEffectType.REGENERATION, 1,
            PotionEffectType.WEAVING, 0, PotionEffectType.RESISTANCE, 0);
    private static final Map<PotionEffectType, Integer> LUST = Map.of(PotionEffectType.STRENGTH, 1,
            PotionEffectType.WEAVING, 0, PotionEffectType.SPEED, 1);

    private final AstralPlugin plugin;
    private final Combat combat;
    private final VoidFx fx;
    private final Predicate<LivingEntity> dodging;
    private final NamespacedKey heartsKey, bioKey, lustKey;
    private final Map<UUID, Rider> riders = new HashMap<>();
    private final List<Pull> pulls = new ArrayList<>();

    private static class Rider {
        int blood, shown, hits, clock, flashUntil;
        Ability active;
        UUID target; // of Heart Accumulation
        boolean gift;
        boolean wasScaled; // the player's own heart display, from before Bio Enhancement
        double oldScale;
        boolean pulling; // blood is on its way to the player
        Drop drop;
        Location trail;
    }

    /** Blood waiting to be caught while the bar glows. Times are in ticks. */
    private static class Drop {
        final int amount;
        int age, result;
        boolean caught;

        Drop(int amount) {
            this.amount = amount;
        }
    }

    /** Blood flying from whoever was hit to the player. */
    private static class Pull {
        UUID owner;
        Location from;
        int amount, age;
    }

    public BloodStar(AstralPlugin plugin, Combat combat, VoidFx fx, Predicate<LivingEntity> dodging) {
        this.plugin = plugin;
        this.combat = combat;
        this.fx = fx;
        this.dodging = dodging;
        heartsKey = new NamespacedKey(plugin, "blood_hearts");
        bioKey = new NamespacedKey(plugin, "blood_bio");
        lustKey = new NamespacedKey(plugin, "blood_lust");
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }

    private Rider rider(UUID id) {
        return riders.computeIfAbsent(id, k -> new Rider());
    }

    private static Particle.DustOptions dust(Color color, double size) {
        return new Particle.DustOptions(color, (float) size);
    }

    private static Location chest(LivingEntity e) {
        return e.getLocation().add(0, e.getHeight() * 0.6, 0);
    }

    private static double random() {
        return ThreadLocalRandom.current().nextDouble();
    }

    /** Blood bursting out of a body. */
    private static void gush(Location at, int amount) {
        World world = at.getWorld();
        world.spawnParticle(Particle.BLOCK, at, amount, 0.2, 0.3, 0.2, 0, SPLATTER);
        world.spawnParticle(Particle.DUST, at, amount / 2, 0.3, 0.4, 0.3, dust(RED, 1.4));
        world.spawnParticle(Particle.DUST, at, amount / 3, 0.35, 0.45, 0.35, dust(DARK, 1.8));
        world.spawnParticle(Particle.FALLING_DUST, at, amount / 4, 0.3, 0.3, 0.3, 0, SPLATTER);
    }

    // The passive

    @Override
    public void hit(Player p, LivingEntity victim, int now) {
        Rider rider = rider(p.getUniqueId());
        if (!combat.charged(p, now)) return;
        // one drop at a time: the third hit waits until the last one is caught or lost
        if (++rider.hits < HITS || rider.pulling || rider.drop != null) {
            if (rider.hits <= HITS) {
                p.playSound(p.getLocation(), Sound.BLOCK_HONEY_BLOCK_HIT, 0.7f, 0.6f + rider.hits * 0.25f);
            }
            return;
        }
        rider.hits = 0;
        rider.pulling = true;
        Pull pull = new Pull();
        pull.owner = p.getUniqueId();
        pull.from = chest(victim);
        pull.amount = victim instanceof Player ? FROM_PLAYER : FROM_MOB;
        pulls.add(pull);
        gush(pull.from, 50);
        World world = p.getWorld();
        world.playSound(pull.from, Sound.ENTITY_SLIME_SQUISH, 1f, 0.5f);
        world.playSound(pull.from, Sound.ENTITY_EVOKER_FANGS_ATTACK, 0.5f, 0.6f);
        world.playSound(pull.from, Sound.ITEM_HONEY_BOTTLE_DRINK, 0.8f, 0.6f);
    }

    @Override
    public void damaged(Player p, UUID attacker, int now) {}

    /** Returns true once the blood has arrived. */
    private boolean tickPull(Pull pull) {
        Player p = Bukkit.getPlayer(pull.owner);
        Rider rider = riders.get(pull.owner);
        if (p == null || rider == null || !rider.pulling) return true;
        if (p.getWorld() != pull.from.getWorld()) {
            rider.pulling = false;
            return true;
        }
        pull.age++;
        Vector way = chest(p).toVector().subtract(pull.from.toVector());
        Vector side = way.getCrossProduct(new Vector(0, 1, 0));
        side = side.lengthSquared() < 0.01 ? new Vector(1, 0, 0) : side.normalize();
        World world = p.getWorld();
        for (int strand = -2; strand <= 2; strand++) {
            for (int back = 0; back < 3; back++) { // each strand has a tail
                double t = Math.clamp((pull.age - back * 0.6) / PULL, 0, 1);
                double bend = Math.sin(t * Math.PI);
                Location at = pull.from.clone().add(way.clone().multiply(t * t))
                        .add(side.clone().multiply(bend * strand * 0.35)).add(0, bend * (0.7 - Math.abs(strand) * 0.25), 0);
                world.spawnParticle(Particle.DUST, at, 2, 0.04, 0.04, 0.04,
                        dust(back == 0 ? BRIGHT : back == 1 ? RED : DARK, 1.5 - back * 0.3));
            }
        }
        if (pull.age % 3 == 0) {
            world.playSound(chest(p), Sound.BLOCK_BUBBLE_COLUMN_BUBBLE_POP, 0.8f, 0.5f + pull.age * 0.05f);
        }
        if (pull.age < PULL) return false;
        gush(chest(p), 16);
        rider.pulling = false;
        rider.drop = new Drop(pull.amount);
        p.playSound(p.getLocation(), Sound.BLOCK_POINTED_DRIPSTONE_DRIP_LAVA, 1f, 0.7f);
        return true;
    }

    /** What the player sees is a little behind the server, and so is what they press. */
    private static int seen(Player p, Drop drop) {
        return drop.age - Math.clamp(p.getPing() / 50, 0, 10);
    }

    @EventHandler(ignoreCancelled = true)
    public void onSneak(PlayerToggleSneakEvent event) {
        Player p = event.getPlayer();
        Rider rider = riders.get(p.getUniqueId());
        if (!event.isSneaking() || rider == null || rider.drop == null || rider.drop.result > 0) return;
        Try result = judge(seen(p, rider.drop));
        if (result != Try.NOTHING) land(p, rider, result == Try.CAUGHT);
    }

    private void land(Player p, Rider rider, boolean caught) {
        rider.drop.caught = caught;
        rider.drop.result = 1;
        Location at = p.getLocation();
        if (!caught) {
            p.playSound(at, Sound.BLOCK_POINTED_DRIPSTONE_DRIP_WATER_INTO_CAULDRON, 1f, 0.5f);
            p.playSound(at, Sound.BLOCK_FIRE_EXTINGUISH, 0.3f, 0.6f);
            return;
        }
        rider.flashUntil = plugin.getServer().getCurrentTick() + FLASH_TICKS;
        p.playSound(at, Sound.BLOCK_POINTED_DRIPSTONE_DRIP_LAVA_INTO_CAULDRON, 1f, 0.9f);
        p.playSound(at, Sound.ITEM_BOTTLE_FILL, 1f, 0.7f);
        p.playSound(at, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.8f, 0.6f + rider.blood * 0.008f);
        p.playSound(at, Sound.ENTITY_WARDEN_HEARTBEAT, 1f, 1.3f);
        p.getWorld().spawnParticle(Particle.DUST, chest(p), 25, 0.35, 0.5, 0.35, dust(BRIGHT, 1.2));
        fill(p, rider, rider.drop.amount);
    }

    private void fill(Player p, Rider rider, int amount) {
        boolean before = rider.blood >= FULL;
        rider.blood = Math.min(FULL, rider.blood + amount);
        if (rider.active != null) effects(p, rider); // more blood, so they last longer
        if (before || rider.blood < FULL) return;
        p.sendMessage(Text.star(StarType.BLOOD, "❤", "The Blood Meter is full"));
        World world = p.getWorld();
        world.playSound(p.getLocation(), Sound.ENTITY_WARDEN_HEARTBEAT, 1.5f, 0.6f);
        world.playSound(p.getLocation(), Sound.ENTITY_RAVAGER_ROAR, 0.5f, 1.5f);
        world.playSound(p.getLocation(), Sound.BLOCK_RESPAWN_ANCHOR_CHARGE, 0.8f, 0.6f);
        gush(chest(p), 60);
        ring(p.getLocation().add(0, 0.15, 0), 1.6, 40, RED);
    }

    // The bar

    @Override
    public boolean inFlow(UUID id) {
        Rider rider = riders.get(id);
        return rider != null && rider.blood >= FULL;
    }

    @Override
    public void enterFlow(Player p, int now) {
        Rider rider = rider(p.getUniqueId());
        rider.flashUntil = now + FLASH_TICKS;
        fill(p, rider, FULL);
    }

    @Override
    public boolean barChanged(UUID id, int now) {
        return plugin.data().powered(id) != null; // the star in the bar never stops pulsing
    }

    @Override
    public Component bar(UUID id, int now) {
        Rider rider = rider(id);
        double glow = 0;
        TextColor light = CATCH;
        if (now < rider.flashUntil) { // caught: a bright flash that fades
            double left = (rider.flashUntil - now) / (double) FLASH_TICKS;
            glow = left * left * (3 - 2 * left);
            light = TextColor.lerp((float) left, GLOW, NamedTextColor.WHITE);
        } else if (rider.drop != null && rider.drop.result == 0) { // red while it rises, gold when it is time to sneak
            glow = BloodRules.glow(rider.drop.age);
            light = TextColor.lerp(Math.clamp((rider.drop.age - CATCH_FROM + 3) / 3f, 0f, 1f), GLOW, CATCH);
        } else if (rider.drop != null && !rider.drop.caught) { // missed: it dies down
            glow = 0.7 * (1 - rider.drop.result / (double) RESULT_TICKS);
            light = LOST;
        }
        return Glyphs.bloodBar(rider.shown, now, rider.active != null, glow, light);
    }

    /** The dark red hearts of Bio Enhancement. */
    @Override
    public Component overlay(UUID id, int now) {
        Rider rider = riders.get(id);
        if (rider == null) return Component.empty();
        Component out = Component.empty();
        Player p = Bukkit.getPlayer(id);
        if (rider.active == Ability.SECONDARY && p != null && !p.isDead()
                && (p.getGameMode() == GameMode.SURVIVAL || p.getGameMode() == GameMode.ADVENTURE)) {
            out = out.append(Glyphs.bioHearts((int) Math.ceil(p.getHealth() / maxHealth(p) * 20)));
        }
        return out;
    }

    @Override
    public String plainBar(UUID id, int now) {
        Rider rider = rider(id);
        boolean catchable = rider.drop != null && rider.drop.result == 0 && rider.drop.age >= CATCH_FROM;
        return "❤ " + rider.shown + "%" + (catchable ? " ⬇ " + Text.smallCaps("sneak") : "");
    }

    // Abilities

    @Override
    public boolean active(UUID id, Ability ability, int now) {
        Rider rider = riders.get(id);
        return rider != null && rider.active == ability;
    }

    @Override
    public String blocked(Player p, Ability ability) {
        Rider rider = rider(p.getUniqueId());
        if (rider.active != null) return StarType.BLOOD.abilityName(rider.active) + " is still using your blood";
        if (ability == Ability.TERTIARY) return rider.blood < FULL ? "Your Blood Meter needs to be full" : null;
        if (rider.blood == 0) return "Your Blood Meter is empty";
        if (ability == Ability.SECONDARY) return null;
        Player target = Combat.nearestToCrosshair(p, REACH);
        if (target == null) return "No player within 8 blocks";
        return !trusts(p, target) && dodging.test(target) ? "That player is dodging" : null;
    }

    private boolean trusts(Player p, Player other) {
        return plugin.data().trusted(p.getUniqueId()).contains(other.getUniqueId());
    }

    @Override
    public void use(Player p, Ability ability) {
        Rider rider = rider(p.getUniqueId());
        rider.active = ability;
        rider.clock = 0;
        switch (ability) {
            case PRIMARY -> accumulate(p, rider, Combat.nearestToCrosshair(p, REACH));
            case SECONDARY -> enhance(p, rider);
            case TERTIARY -> lust(p, rider);
        }
    }

    /** Heart Accumulation: moves hearts from an enemy to the player, or gives some to a friend. */
    private void accumulate(Player p, Rider rider, Player target) {
        int hearts = rider.blood < FULL / 2 ? 2 : 3;
        rider.target = target.getUniqueId();
        rider.gift = trusts(p, target);
        World world = p.getWorld();
        if (rider.gift) {
            change(target, takenKey(p), hearts * 2, AttributeModifier.Operation.ADD_NUMBER);
            target.heal(hearts * 2, RegainReason.MAGIC);
            p.sendMessage(Text.star(StarType.BLOOD, "❤", "You gave `" + target.getName() + "` " + hearts + " hearts"));
            target.sendMessage(Text.star(StarType.BLOOD, "❤", "`" + p.getName() + "` gave you " + hearts + " hearts"));
            world.playSound(target.getLocation(), Sound.BLOCK_BEACON_POWER_SELECT, 0.8f, 1.2f);
            world.spawnParticle(Particle.HEART, chest(target), 12, 0.5, 0.6, 0.5);
        } else {
            double taken = stolen(hearts, maxHealth(target));
            change(target, takenKey(p), -taken, AttributeModifier.Operation.ADD_NUMBER);
            change(p, heartsKey, taken, AttributeModifier.Operation.ADD_NUMBER);
            p.heal(taken, RegainReason.MAGIC);
            String amount = heartsText(taken);
            p.sendMessage(Text.star(StarType.BLOOD, "❤", "You stole " + amount + " from `" + target.getName() + "`"));
            target.sendMessage(Text.star(StarType.BLOOD, "❤", "`" + p.getName() + "` stole " + amount + " from you"));
            world.playSound(target.getLocation(), Sound.ENTITY_PLAYER_HURT, 1f, 0.6f);
            world.playSound(target.getLocation(), Sound.ENTITY_WITHER_HURT, 0.5f, 0.7f);
            world.spawnParticle(Particle.DAMAGE_INDICATOR, chest(target), 15, 0.3, 0.4, 0.3, 0.2);
            fx.veil(target, 30);
            plugin.killCredit().note(target.getUniqueId(), p.getUniqueId(), Blow.HEART_ACCUMULATION);
            plugin.combatTag().fight(p, target, CombatRules.Rule.ABILITIES);
        }
        gush(chest(target), 90);
        gush(chest(p), 40);
        ring(target.getLocation().add(0, 0.15, 0), 1.4, 36, RED);
        ring(p.getLocation().add(0, 0.15, 0), 1.4, 36, DARK);
        world.playSound(p.getLocation(), Sound.ENTITY_EVOKER_CAST_SPELL, 1f, 0.6f);
        world.playSound(p.getLocation(), Sound.ENTITY_WARDEN_HEARTBEAT, 2f, 0.7f);
        world.playSound(target.getLocation(), Sound.BLOCK_HONEY_BLOCK_BREAK, 1f, 0.5f);
    }

    private static String heartsText(double health) {
        double hearts = health / 2;
        return (hearts == Math.rint(hearts) ? String.valueOf((int) hearts) : String.valueOf(hearts)) + (hearts == 1 ? " heart" : " hearts");
    }

    /** Bio Enhancement: every heart is worth two. */
    private void enhance(Player p, Rider rider) {
        double health = p.getHealth();
        change(p, bioKey, 1, AttributeModifier.Operation.MULTIPLY_SCALAR_1);
        p.setHealth(Math.min(maxHealth(p), health * 2));
        rider.wasScaled = p.isHealthScaled();
        rider.oldScale = p.getHealthScale();
        p.setHealthScale(20); // shown as ten hearts
        effects(p, rider);
        World world = p.getWorld();
        Location at = p.getLocation();
        world.playSound(at, Sound.ENTITY_ZOMBIE_VILLAGER_CURE, 0.7f, 0.7f);
        world.playSound(at, Sound.ENTITY_EVOKER_PREPARE_SUMMON, 1f, 0.7f);
        world.playSound(at, Sound.BLOCK_CONDUIT_ACTIVATE, 1f, 0.6f);
        world.playSound(at, Sound.ENTITY_WARDEN_HEARTBEAT, 2f, 0.9f);
        world.spawnParticle(Particle.FLASH, chest(p), 1, PURPLE);
        world.spawnParticle(Particle.DUST, chest(p), 120, 0.6, 0.9, 0.6, dust(PURPLE, 1.6));
        world.spawnParticle(Particle.WITCH, chest(p), 40, 0.5, 0.8, 0.5, 0.2);
        gush(chest(p), 50);
        for (int i = 1; i <= 3; i++) ring(at.clone().add(0, i * 0.6, 0), 1.1, 30, i == 2 ? RED : PURPLE);
    }

    /** Bloodlust: stronger and faster with fewer hearts, and every hit heals. */
    private void lust(Player p, Rider rider) {
        change(p, lustKey, -0.25, AttributeModifier.Operation.MULTIPLY_SCALAR_1);
        rider.trail = p.getLocation();
        effects(p, rider);
        World world = p.getWorld();
        Location at = p.getLocation();
        world.playSound(at, Sound.ENTITY_RAVAGER_ROAR, 1.2f, 0.8f);
        world.playSound(at, Sound.ENTITY_WARDEN_ROAR, 0.7f, 1.3f);
        world.playSound(at, Sound.ENTITY_WITHER_SPAWN, 0.3f, 1.6f);
        world.playSound(at, Sound.ENTITY_WARDEN_HEARTBEAT, 2f, 0.6f);
        world.spawnParticle(Particle.FLASH, chest(p), 1, BRIGHT);
        world.spawnParticle(Particle.SWEEP_ATTACK, chest(p), 8, 0.9, 0.6, 0.9);
        gush(chest(p), 160);
        for (int i = 1; i <= 4; i++) ring(at.clone().add(0, 0.1, 0), i * 0.8, 20 + i * 12, i % 2 == 0 ? DARK : RED);
        // spikes of blood bursting out of the ground
        for (int i = 0; i < 10; i++) {
            double a = i * Math.PI / 5;
            for (double high = 0; high < 1.8; high += 0.2) {
                double out = 1.2 + high * 0.5;
                world.spawnParticle(Particle.DUST, at.clone().add(Math.cos(a) * out, high, Math.sin(a) * out), 1,
                        dust(high > 1.2 ? BRIGHT : RED, 1.7 - high * 0.6));
            }
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent event) {
        if (!(event.getDamageSource().getCausingEntity() instanceof Player p) || p.isDead()) return;
        Rider rider = riders.get(p.getUniqueId());
        if (rider == null || rider.active != Ability.TERTIARY || combat.isAbilityDamage()
                || event.getCause() == DamageCause.THORNS) return;
        if (!(event.getEntity() instanceof LivingEntity victim) || victim instanceof ArmorStand || victim.equals(p)
                || victim.getScoreboardTags().contains(Combat.GHOST)) return;
        double dealt = Math.min(event.getFinalDamage(), victim.getHealth());
        if (dealt <= 0) return;
        p.heal(dealt, RegainReason.MAGIC);
        Location wound = chest(victim);
        World world = wound.getWorld();
        gush(wound, 45);
        world.spawnParticle(Particle.DAMAGE_INDICATOR, wound, 6, 0.3, 0.3, 0.3, 0.2);
        world.spawnParticle(Particle.SWEEP_ATTACK, wound, 1);
        stream(wound, chest(p), 8, BRIGHT);
        world.playSound(wound, Sound.ENTITY_PLAYER_ATTACK_CRIT, 1f, 0.6f);
        world.playSound(wound, Sound.ENTITY_SLIME_SQUISH, 1f, 0.6f);
        p.playSound(p.getLocation(), Sound.ITEM_HONEY_BOTTLE_DRINK, 0.7f, 1.2f);
    }

    // Hearts and effects

    /** Each thief has their own, so that two can steal from the same player. */
    private NamespacedKey takenKey(Player thief) {
        return new NamespacedKey(plugin, "blood_taken_" + thief.getUniqueId());
    }

    private static double maxHealth(LivingEntity e) {
        AttributeInstance max = e.getAttribute(Attribute.MAX_HEALTH);
        return max == null ? 20 : max.getValue();
    }

    /** Changes a player's hearts. It is never saved with them, so a crash can't make it last. */
    private static void change(Player p, NamespacedKey key, double amount, AttributeModifier.Operation operation) {
        restore(p, key);
        AttributeInstance max = p.getAttribute(Attribute.MAX_HEALTH);
        if (max == null || amount == 0) return;
        max.addTransientModifier(new AttributeModifier(key, amount, operation));
        fit(p);
    }

    private static void restore(Player p, NamespacedKey key) {
        AttributeInstance max = p.getAttribute(Attribute.MAX_HEALTH);
        if (max == null || max.getModifier(key) == null) return;
        max.removeModifier(key);
        fit(p);
    }

    private static void fit(Player p) {
        if (!p.isDead() && p.getHealth() > maxHealth(p)) p.setHealth(maxHealth(p));
    }

    private static Map<PotionEffectType, Integer> effectsOf(Ability ability) {
        return ability == Ability.SECONDARY ? ENHANCED : ability == Ability.TERTIARY ? LUST : Map.of();
    }

    /** Gives the ability's effects for exactly as long as the blood lasts. */
    private void effects(Player p, Rider rider) {
        int ticks = Math.max(1, rider.blood * DRAIN_TICKS - rider.clock % DRAIN_TICKS);
        effectsOf(rider.active).forEach((type, amplifier) -> Combat.effect(p, type, ticks, amplifier));
        steadyHearts(p, rider);
    }

    /** Regeneration makes the normal hearts jump, and they would show from behind the dark red ones. */
    private void steadyHearts(Player p, Rider rider) {
        if (rider.active == Ability.SECONDARY && plugin.settings().resourcePack()) {
            p.sendPotionEffectChangeRemove(p, PotionEffectType.REGENERATION);
        }
    }

    /** Stops the ability in use, and puts everyone's hearts back to normal. */
    private void end(Player p, Rider rider) {
        Ability ability = rider.active;
        if (ability == null) return;
        rider.active = null;
        effectsOf(ability).forEach((type, amplifier) -> {
            PotionEffect effect = p.getPotionEffect(type);
            if (effect != null && effect.isAmbient() && effect.getAmplifier() == amplifier) p.removePotionEffect(type);
        });
        World world = p.getWorld();
        switch (ability) {
            case PRIMARY -> {
                restore(p, heartsKey);
                Player target = Bukkit.getPlayer(rider.target);
                if (target != null) {
                    restore(target, takenKey(p));
                    target.sendMessage(Text.star(StarType.BLOOD, "❤", "Your hearts are back to normal"));
                    gush(chest(target), 20);
                }
                rider.target = null;
            }
            case SECONDARY -> {
                if (!p.isDead()) p.setHealth(Math.max(0.5, p.getHealth() / 2)); // the same number of hearts as were showing
                restore(p, bioKey);
                p.setHealthScale(rider.oldScale);
                p.setHealthScaled(rider.wasScaled);
                PotionEffect regeneration = p.getPotionEffect(PotionEffectType.REGENERATION);
                if (regeneration != null) p.sendPotionEffectChange(p, regeneration); // their own, hidden until now
                world.spawnParticle(Particle.DUST, chest(p), 50, 0.5, 0.8, 0.5, dust(PURPLE, 1.2));
            }
            case TERTIARY -> restore(p, lustKey);
        }
        p.sendMessage(Text.star(StarType.BLOOD, "❤", StarType.BLOOD.abilityName(ability) + " has ended"));
        world.playSound(p.getLocation(), Sound.BLOCK_BEACON_DEACTIVATE, 0.8f, 0.7f);
        world.playSound(p.getLocation(), Sound.ENTITY_WARDEN_HEARTBEAT, 1f, 0.5f);
        gush(chest(p), 25);
    }

    /** Someone whose hearts were changed died or left. They come back with their own. */
    private void freeTarget(Player target) {
        riders.forEach((id, rider) -> {
            if (!target.getUniqueId().equals(rider.target)) return;
            restore(target, new NamespacedKey(plugin, "blood_taken_" + id));
        });
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDeath(PlayerDeathEvent event) {
        freeTarget(event.getEntity());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        freeTarget(event.getPlayer());
    }

    // Every tick

    @Override
    public void tick(int now) {
        pulls.removeIf(this::tickPull);
    }

    @Override
    public void tickPlayer(Player p, int now) {
        Rider rider = rider(p.getUniqueId());
        rider.shown += Integer.compare(rider.blood, rider.shown);
        if (rider.drop != null) tickDrop(p, rider);
        if (rider.active != null && ++rider.clock % DRAIN_TICKS == 0 && --rider.blood <= 0) {
            rider.blood = 0;
            end(p, rider);
        }
        if (rider.active == null) {
            if (rider.blood >= FULL && now % 4 == 0 && !p.isInvisible()) {
                p.getWorld().spawnParticle(Particle.DUST, chest(p), 2, 0.35, 0.5, 0.35, dust(RED, 1));
                p.getWorld().spawnParticle(Particle.FALLING_DUST, chest(p), 1, 0.35, 0.3, 0.35, 0, SPLATTER);
            }
            return;
        }
        if (now % 20 == 0) {
            steadyHearts(p, rider);
            // milk doesn't stop an ability
            if (effectsOf(rider.active).keySet().stream().anyMatch(type -> !p.hasPotionEffect(type))) effects(p, rider);
        }
        switch (rider.active) {
            case PRIMARY -> showHearts(p, rider, now);
            case SECONDARY -> showEnhancement(p, now);
            case TERTIARY -> showLust(p, rider, now);
        }
    }

    private void tickDrop(Player p, Rider rider) {
        Drop drop = rider.drop;
        if (drop.result > 0) {
            if (++drop.result > RESULT_TICKS) rider.drop = null;
            return;
        }
        drop.age++;
        if (drop.age == RISE) {
            p.playSound(p.getLocation(), Sound.BLOCK_POINTED_DRIPSTONE_DRIP_WATER, 1f, 0.6f);
            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASEDRUM, 0.8f, 1.2f);
        }
        if (seen(p, drop) > CATCH_UNTIL) land(p, rider, false);
    }

    /** Blood keeps flowing between the two players. */
    private void showHearts(Player p, Rider rider, int now) {
        if (now % 20 == 0) p.getWorld().playSound(p.getLocation(), Sound.ENTITY_WARDEN_HEARTBEAT, 1f, 0.9f);
        Player target = Bukkit.getPlayer(rider.target);
        if (now % 2 == 0 && !p.isInvisible()) {
            double a = now * 0.3;
            p.getWorld().spawnParticle(Particle.DUST, p.getLocation().add(Math.cos(a) * 0.8, 0.3 + now % 20 * 0.08, Math.sin(a) * 0.8),
                    2, 0.02, 0.02, 0.02, dust(BRIGHT, 1.1));
        }
        if (target == null || target.isDead() || target.getWorld() != p.getWorld()
                || target.getLocation().distanceSquared(p.getLocation()) > 24 * 24) return;
        Location from = chest(rider.gift ? p : target), to = chest(rider.gift ? target : p);
        Vector way = to.toVector().subtract(from.toVector());
        for (int i = 0; i < 4; i++) {
            double t = (now % 16 / 16.0 + i / 4.0) % 1, sag = -Math.sin(t * Math.PI) * 0.5;
            Location at = from.clone().add(way.clone().multiply(t)).add(0, sag, 0);
            p.getWorld().spawnParticle(Particle.DUST, at, 2, 0.03, 0.03, 0.03, dust(i % 2 == 0 ? RED : DARK, 1.2));
        }
        if (now % 10 == 0) p.getWorld().spawnParticle(Particle.FALLING_DUST, chest(target), 3, 0.25, 0.3, 0.25, 0, SPLATTER);
    }

    /** Two strands of purple and red turning around the body like DNA. */
    private void showEnhancement(Player p, int now) {
        World world = p.getWorld();
        if (now % 20 == 0) {
            world.playSound(p.getLocation(), Sound.ENTITY_WARDEN_HEARTBEAT, 1f, 1.1f);
            ring(p.getLocation().add(0, 0.1, 0), 1.3, 26, PURPLE);
        }
        if (now % 50 == 0) world.playSound(p.getLocation(), Sound.BLOCK_CONDUIT_AMBIENT, 1f, 0.6f);
        if (p.isInvisible()) return;
        for (int i = 0; i < 4; i++) {
            double high = (now * 0.05 + i * 0.5) % 2, a = now * 0.12 + high * 3;
            for (int strand = 0; strand < 2; strand++) {
                double turn = a + strand * Math.PI;
                world.spawnParticle(Particle.DUST, p.getLocation().add(Math.cos(turn) * 0.75, high, Math.sin(turn) * 0.75),
                        1, dust(strand == 0 ? PURPLE : RED, 1));
            }
            if (i == now % 4) { // the rungs between them
                for (double r = -0.5; r <= 0.5; r += 0.25) {
                    world.spawnParticle(Particle.DUST, p.getLocation().add(Math.cos(a) * r, high, Math.sin(a) * r), 1, dust(BRIGHT, 0.6));
                }
            }
        }
        if (now % 6 == 0) world.spawnParticle(Particle.WITCH, chest(p), 2, 0.4, 0.6, 0.4, 0);
    }

    /** A trail of blood on the ground, and red copies of the player where they have just been. */
    private void showLust(Player p, Rider rider, int now) {
        World world = p.getWorld();
        if (now % 12 == 0) world.playSound(p.getLocation(), Sound.ENTITY_WARDEN_HEARTBEAT, 1.2f, 1.4f);
        if (p.isInvisible()) return;
        Location here = p.getLocation();
        if (rider.trail != null && rider.trail.getWorld() == world && rider.trail.distanceSquared(here) > 0.01) {
            Vector step = here.toVector().subtract(rider.trail.toVector());
            if (step.lengthSquared() < 64) { // not a teleport
                for (double t = 0; t < 1; t += 0.25) {
                    Location at = rider.trail.clone().add(step.clone().multiply(t)).add(0, 0.08, 0);
                    world.spawnParticle(Particle.DUST, at, 2, 0.15, 0.02, 0.15, dust(RED, 1.6));
                    world.spawnParticle(Particle.DUST, at, 1, 0.22, 0.02, 0.22, dust(DARK, 2));
                }
                if (now % 4 == 0) fx.afterimage(p, rider.trail, now % 8 == 0 ? RED : DARK);
            }
        }
        rider.trail = here;
        world.spawnParticle(Particle.DUST, chest(p), 2, 0.3, 0.5, 0.3, dust(random() < 0.3 ? BRIGHT : RED, 1));
        if (now % 3 == 0) world.spawnParticle(Particle.FALLING_DUST, chest(p), 2, 0.3, 0.4, 0.3, 0, SPLATTER);
    }

    private static void ring(Location center, double radius, int points, Color color) {
        for (int i = 0; i < points; i++) {
            double a = i * Math.PI * 2 / points;
            center.getWorld().spawnParticle(Particle.DUST,
                    center.clone().add(Math.cos(a) * radius, 0, Math.sin(a) * radius), 1, dust(color, 1.3));
        }
    }

    private static void stream(Location from, Location to, int points, Color color) {
        Vector way = to.toVector().subtract(from.toVector());
        for (int i = 0; i <= points; i++) {
            double t = i / (double) points;
            from.getWorld().spawnParticle(Particle.DUST,
                    from.clone().add(way.clone().multiply(t)).add(0, Math.sin(t * Math.PI) * 0.3, 0), 2, 0.03, 0.03, 0.03, dust(color, 1.1));
        }
    }

    @Override
    public void reset(Player p) {
        Rider rider = riders.get(p.getUniqueId());
        if (rider == null) return;
        end(p, rider);
        riders.remove(p.getUniqueId());
    }
}
