package apieced.astralsmp;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.damage.DamageSource;
import org.bukkit.damage.DamageType;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import java.util.UUID;

/** Damage and effects shared by the stars. */
public class Combat {
    public static final String GHOST = "astral_ghost";
    private final java.util.Map<java.util.UUID, float[]> swings = new java.util.HashMap<>(); // {charge, tick}
    private final java.util.Map<java.util.UUID, Float> sampled = new java.util.HashMap<>();

    /** Called just before a swing lands, while the cooldown still shows its true value. */
    public void swing(Player p, float charge, int now) {
        this.swings.put(p.getUniqueId(), new float[]{charge, now});
    }

    /** Called every tick, for attacks that skip the swing event (such as a spear jab). */
    public void sample(Player p) {
        this.sampled.put(p.getUniqueId(), p.getAttackCooldown());
    }

    /** True if the attack cooldown had recovered when this hit landed. */
    public boolean charged(Player p, int now) {
        float[] swing = this.swings.get(p.getUniqueId());
        if (swing != null && (int) swing[1] == now) {
            return swing[0] >= 0.95F;
        }

        var rate = p.getAttribute(org.bukkit.attribute.Attribute.ATTACK_SPEED);
        double period = 20.0 / Math.max(0.1, rate == null ? 4.0 : rate.getValue());
        return this.sampled.getOrDefault(p.getUniqueId(), 0.0F) >= 0.95 - 1.5 / period;
    }

    /** What a star is hurting right now, for whom and with what. The culprit is null if nobody is to blame. */
    public record Strike(UUID victim, UUID culprit, Blow blow) {}

    private Strike strike;


    /** True while an ability is dealing damage, so it isn't counted as a hit by the player. */
    public boolean isAbilityDamage() {
        return strike != null;
    }

    /** The ability damage being dealt right now, or null. */
    public Strike strike() {
        return strike;
    }

    public static boolean targetable(LivingEntity e) {
        return e.isValid() && !e.isDead() && !(e instanceof ArmorStand) && !e.getScoreboardTags().contains(GHOST) && !(e instanceof Player p
                && (p.getGameMode() == GameMode.CREATIVE || p.getGameMode() == GameMode.SPECTATOR));
    }

    /** The player this close to the caster who is nearest to where they are looking, or null. */
    public static Player nearestToCrosshair(Player caster, double range) {
        Vector look = caster.getEyeLocation().getDirection();
        Player best = null;
        double closest = Double.MAX_VALUE;
        for (Player p : caster.getWorld().getPlayers()) {
            if (p.equals(caster) || !targetable(p)
                    || p.getLocation().distanceSquared(caster.getLocation()) > range * range) continue;
            Vector to = p.getEyeLocation().subtract(caster.getEyeLocation()).toVector();
            double angle = to.lengthSquared() < 0.01 ? 0 : look.angle(to);
            if (angle < closest) {
                closest = angle;
                best = p;
            }
        }
        return best;
    }

    public static void effect(LivingEntity e, PotionEffectType type, int ticks, int amplifier) {
        e.addPotionEffect(new PotionEffect(type, ticks, amplifier, true, false, true));
    }

    /** Damage without knockback or interfering with hit immunity from normal combat. */
    public void hurt(LivingEntity target, Player source, double amount, DamageType type, Blow blow) {
        hurt(target, source, source == null ? null : source.getUniqueId(), amount, type, blow);
    }

    /** The same for a culprit who may have left, or who isn't hitting the target directly. The source can be null. */
    public void hurt(LivingEntity target, Player source, UUID culprit, double amount, DamageType type, Blow blow) {
        if (amount <= 0) return;
        int immunity = target.getNoDamageTicks();
        double last = target.getLastDamage();
        Vector velocity = target.getVelocity();
        target.setNoDamageTicks(0);
        DamageSource.Builder builder = DamageSource.builder(type);
        if (source != null) builder.withCausingEntity(source).withDirectEntity(source);
        Player killer = culprit == null ? null : Bukkit.getPlayer(culprit);
        if (source == null && killer != null) target.setKiller(killer); // so that the kill still counts as theirs
        Strike outer = strike;
        strike = new Strike(target.getUniqueId(), culprit, blow);
        try {
            target.damage(amount, builder.build());
        } finally {
            strike = outer;
        }
        if (!target.isDead()) {
            target.setNoDamageTicks(immunity);
            target.setLastDamage(last);
            target.setVelocity(velocity);
        }
    }
}
