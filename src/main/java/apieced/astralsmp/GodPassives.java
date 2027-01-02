package apieced.astralsmp;

import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

/** Effects that last for as long as the full God armour is worn. Stronger ones from elsewhere take over while they last. */
final class GodPassives {
    private static final int SPEED = 0, SPECIAL_SPEED = 1, STRENGTH = 1; // one less than the level shown

    private GodPassives() {
    }

    /** Call often, also for players without the armour: that is what ends its effects. */
    static void update(Player p, boolean worn, boolean special) {
        set(p, PotionEffectType.FIRE_RESISTANCE, worn ? 0 : -1);
        set(p, PotionEffectType.SPEED, !worn ? -1 : special ? SPECIAL_SPEED : SPEED);
        set(p, PotionEffectType.STRENGTH, worn ? STRENGTH : -1);
    }

    /** An amplifier below 0 means none. Only the armour gives endless effects that are ambient, so those are its own. */
    private static void set(Player p, PotionEffectType type, int amplifier) {
        PotionEffect now = p.getPotionEffect(type);
        if (now != null && now.isInfinite() && now.isAmbient() && now.getAmplifier() != amplifier) {
            p.removePotionEffect(type);
            now = p.getPotionEffect(type);
        }
        if (amplifier < 0 || now != null && (now.getAmplifier() > amplifier || now.getAmplifier() == amplifier && now.isInfinite())) return;
        Combat.effect(p, type, PotionEffect.INFINITE_DURATION, amplifier);
    }
}
