package apieced.astralsmp;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TranslatableComponent;
import org.bukkit.Bukkit;
import org.bukkit.damage.DamageSource;
import org.bukkit.damage.DamageType;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Names the player and the ability or passive behind a death in its message. */
public class KillCredit implements Listener {
    /** How long after an ability a fall, fire or anything else still counts as its doing, in ticks. */
    private static final int MEMORY = 200;

    private record Mark(UUID killer, Blow blow, int until) {}

    private final AstralPlugin plugin;
    private final Map<UUID, Mark> recent = new HashMap<>(), curses = new HashMap<>();

    public KillCredit(AstralPlugin plugin) {
        this.plugin = plugin;
    }

    /** An ability did something to this player, whether or not it hurt. */
    public void note(UUID victim, UUID killer, Blow blow) {
        recent.put(victim, new Mark(killer, blow, Bukkit.getCurrentTick() + MEMORY));
    }

    /** The Void star's withering, which Minecraft doesn't blame on anyone. */
    public void curse(UUID victim, UUID killer, int ticks) {
        curses.put(victim, new Mark(killer, Blow.CURSE, Bukkit.getCurrentTick() + ticks));
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent event) {
        Combat.Strike strike = plugin.combat().strike();
        if (strike == null || strike.culprit() == null || !(event.getEntity() instanceof Player p)
                || !strike.victim().equals(p.getUniqueId())) return;
        note(strike.victim(), strike.culprit(), strike.blow());
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDeath(PlayerDeathEvent event) {
        Player p = event.getEntity();
        Mark last = current(recent.remove(p.getUniqueId())), curse = current(curses.remove(p.getUniqueId()));
        if (plugin.combatTag().isLeaving(p.getUniqueId())) {
            event.deathMessage(plugin.combatTag().leavingMessage(p));
            return;
        }
        Component message = event.deathMessage();
        if (message == null) return;
        Mark killer = killer(p, event.getDamageSource(), curse);
        if (killer != null) {
            event.deathMessage(killer.blow().death(p.getName(), name(killer.killer())));
        } else if (last != null && !(event.getDamageSource().getCausingEntity() instanceof LivingEntity) && !credits(message)) {
            event.deathMessage(message.append(Component.text(" after ")).append(last.blow().credit(name(last.killer()))));
        }
    }

    /** Who dealt the killing blow with their star, or null. */
    private Mark killer(Player p, DamageSource source, Mark curse) {
        UUID id = p.getUniqueId();
        Combat.Strike strike = plugin.combat().strike();
        if (strike != null && strike.victim().equals(id)) {
            return strike.culprit() == null ? null : new Mark(strike.culprit(), strike.blow(), 0);
        }
        Entity direct = source.getDirectEntity();
        if (direct != null && direct.getScoreboardTags().contains(FireStar.BALL)
                && source.getCausingEntity() instanceof Player owner && !owner.equals(p)) {
            return new Mark(owner.getUniqueId(), Blow.FIREBALL, 0);
        }
        UUID summoner = plugin.stars().fishies().owner(source.getCausingEntity());
        if (summoner != null && !summoner.equals(id)) return new Mark(summoner, Blow.FISHIES, 0);
        DamageType type = source.getDamageType();
        if (type == DamageType.WITHER) return curse;
        if (type == DamageType.LAVA || type == DamageType.IN_FIRE || type == DamageType.ON_FIRE) {
            UUID owner = plugin.stars().burnedBy(id);
            if (owner != null && !owner.equals(id)) return new Mark(owner, Blow.OWNED_FIRE, 0);
        }
        return null;
    }

    /** Whether Minecraft already names someone, as in "fell from a high place whilst trying to escape Alex". */
    private static boolean credits(Component message) {
        return message instanceof TranslatableComponent text && text.arguments().size() > 1;
    }

    private static Mark current(Mark mark) {
        return mark == null || Bukkit.getCurrentTick() > mark.until() ? null : mark;
    }

    private static String name(UUID id) {
        return String.valueOf(Bukkit.getOfflinePlayer(id).getName());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        recent.remove(event.getPlayer().getUniqueId());
        curses.remove(event.getPlayer().getUniqueId());
    }
}
