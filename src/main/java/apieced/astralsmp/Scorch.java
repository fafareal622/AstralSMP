package apieced.astralsmp;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.damage.DamageType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

/** The Fire star's own fire, which Fire Resistance doesn't stop. Water and Hot Bath put it out. */
public class Scorch implements Listener {
    /** Ticks of normal fire kept on them for the flames. Normal fire only hurts at each multiple of 20. */
    private static final int FLAMES = 15;

    private final Combat combat;
    private final Map<UUID, Burn> burns = new HashMap<>();
    /** Who is being hurt by this fire right now, and by whom. */
    private UUID victim;
    private String culprit;
    private boolean afterburn;

    private static class Burn {
        int age;
        UUID source;
        /** Ticks left of each strength of fire. Only the strongest hurts, so they never add up. */
        final TreeMap<Double, Integer> fires = new TreeMap<>();
    }

    public Scorch(Combat combat) {
        this.combat = combat;
    }

    /** Burns for this long, dealing the damage every second. Fire doesn't stack. */
    public void ignite(LivingEntity target, Player source, int ticks, double damage) {
        if (target.isDead()) return;
        Burn burn = burns.computeIfAbsent(target.getUniqueId(), k -> new Burn());
        burn.fires.merge(damage, ticks, Math::max);
        burn.source = source.getUniqueId();
    }

    /** Damage that nothing reduces: not armour, enchantments, Resistance or Fire Resistance. */
    public void strike(LivingEntity target, Player source, double amount) {
        hurt(target, source, amount, DamageType.STARVE);
    }

    private void hurt(LivingEntity target, Player source, double amount, DamageType type) {
        victim = target.getUniqueId();
        culprit = source == null ? null : source.getName();
        try {
            combat.hurt(target, source, amount, type);
        } finally {
            victim = null;
        }
    }

    /** True while burning deals its damage. Someone already on fire can't dodge that. */
    public boolean isAfterburn() {
        return afterburn;
    }

    public void putOut(LivingEntity e) {
        burns.remove(e.getUniqueId());
    }

    public void tick() {
        for (var entry : List.copyOf(burns.entrySet())) {
            Burn burn = entry.getValue();
            if (!(Bukkit.getEntity(entry.getKey()) instanceof LivingEntity e)) {
                burns.remove(entry.getKey());
                continue;
            }
            if (e.isDead() || !Combat.targetable(e) || burn.fires.isEmpty()) {
                putOut(e);
                continue;
            }
            if (e.isInWater()) {
                putOut(e);
                e.getWorld().playSound(e.getLocation(), Sound.ENTITY_GENERIC_EXTINGUISH_FIRE, 0.7f, 1.4f);
                continue;
            }
            e.setFireTicks(Math.max(e.getFireTicks(), FLAMES));
            double damage = burn.fires.lastKey();
            burn.fires.replaceAll((strength, left) -> left - 1);
            burn.fires.values().removeIf(left -> left <= 0);
            if (++burn.age % 4 == 0) {
                double half = e.getHeight() / 2;
                e.getWorld().spawnParticle(Particle.FLAME, e.getLocation().add(0, half, 0), 4,
                        e.getWidth() / 3, half / 2, e.getWidth() / 3, 0.02);
            }
            if (burn.age % 20 != 0) continue;
            afterburn = true;
            try {
                // magic, like burning, goes through armour but not Protection
                hurt(e, Bukkit.getPlayer(burn.source), damage, DamageType.MAGIC);
            } finally {
                afterburn = false;
            }
            e.getWorld().playSound(e.getLocation(), Sound.ENTITY_PLAYER_HURT_ON_FIRE, 0.6f, 1f);
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onDeathMessage(PlayerDeathEvent event) {
        putOut(event.getEntity()); // even if they respawn at once
        if (!event.getEntity().getUniqueId().equals(victim)) return;
        event.deathMessage(Component.text(event.getEntity().getName() + " was burned to ashes"
                + (culprit == null ? "" : " by " + culprit)));
    }

    public void shutdown() {
        burns.clear();
    }
}
