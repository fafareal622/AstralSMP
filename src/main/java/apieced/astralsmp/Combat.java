package apieced.astralsmp;

import org.bukkit.GameMode;
import org.bukkit.damage.DamageSource;
import org.bukkit.damage.DamageType;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

/** Damage and effects shared by the stars. */
public class Combat {
    private boolean abilityDamage;

    /** True while an ability is dealing damage, so it isn't counted as a hit by the player. */
    public boolean isAbilityDamage() {
        return abilityDamage;
    }

    public static boolean targetable(LivingEntity e) {
        return e.isValid() && !e.isDead() && !(e instanceof ArmorStand) && !(e instanceof Player p
                && (p.getGameMode() == GameMode.CREATIVE || p.getGameMode() == GameMode.SPECTATOR));
    }

    public static void effect(LivingEntity e, PotionEffectType type, int ticks, int amplifier) {
        e.addPotionEffect(new PotionEffect(type, ticks, amplifier, true, false, true));
    }

    /** Damage without knockback or interfering with hit immunity from normal combat. The source can be null. */
    public void hurt(LivingEntity target, Player source, double amount, DamageType type) {
        if (amount <= 0) return;
        int immunity = target.getNoDamageTicks();
        double last = target.getLastDamage();
        Vector velocity = target.getVelocity();
        target.setNoDamageTicks(0);
        DamageSource.Builder builder = DamageSource.builder(type);
        if (source != null) builder.withCausingEntity(source).withDirectEntity(source);
        abilityDamage = true;
        try {
            target.damage(amount, builder.build());
        } finally {
            abilityDamage = false;
        }
        if (!target.isDead()) {
            target.setNoDamageTicks(immunity);
            target.setLastDamage(last);
            target.setVelocity(velocity);
        }
    }
}
