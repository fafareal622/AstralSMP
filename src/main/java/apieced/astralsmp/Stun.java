package apieced.astralsmp;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Holds someone in place. They can look around, fall, be hurt and eat, but not walk, jump, hit or use anything else. */
public class Stun implements Listener {
    private final Combat combat;
    private final Map<UUID, Integer> held = new HashMap<>();
    /** Those held by an ability of their own, who can't eat either. */
    private final Set<UUID> casting = new HashSet<>();

    public Stun(Combat combat) {
        this.combat = combat;
    }

    /** Doesn't stack: the later end wins. */
    public void hold(LivingEntity e, int ticks) {
        held.merge(e.getUniqueId(), Bukkit.getCurrentTick() + ticks, Math::max);
        e.leaveVehicle();
        e.setVelocity(new Vector(0, Math.min(0, e.getVelocity().getY()), 0));
        if (!(e instanceof Player)) Combat.effect(e, PotionEffectType.SLOWNESS, ticks, 9);
    }

    /** Holds someone while they use an ability of their own. */
    public void holdCaster(Player p, int ticks) {
        hold(p, ticks);
        casting.add(p.getUniqueId());
    }

    public void release(UUID id) {
        held.remove(id);
        casting.remove(id);
    }

    public boolean isHeld(Entity e) {
        Integer until = held.get(e.getUniqueId());
        return until != null && Bukkit.getCurrentTick() < until;
    }

    public void tick(int now) {
        held.values().removeIf(until -> now >= until);
        casting.retainAll(held.keySet());
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent event) {
        if (event instanceof PlayerTeleportEvent || !isHeld(event.getPlayer())) return;
        Location from = event.getFrom(), to = event.getTo();
        if (from.getX() == to.getX() && from.getZ() == to.getZ() && to.getY() <= from.getY()) return;
        Location stay = to.clone();
        stay.setX(from.getX());
        stay.setZ(from.getZ());
        stay.setY(Math.min(from.getY(), to.getY()));
        event.setTo(stay);
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onHit(EntityDamageByEntityEvent event) {
        if (!combat.isAbilityDamage() && isHeld(event.getDamager())) event.setCancelled(true);
    }

    @EventHandler
    public void onInteract(PlayerInteractEvent event) {
        Player p = event.getPlayer();
        if (!isHeld(p)) return;
        if (event.getAction().isRightClick() && event.getItem() != null && event.getItem().getType().isEdible()
                && !casting.contains(p.getUniqueId())) {
            event.setUseInteractedBlock(Event.Result.DENY); // only the food, not the chest or door behind it
        } else {
            event.setCancelled(true);
        }
    }

    /** Some food can be planted. */
    @EventHandler(ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        if (isHeld(event.getPlayer())) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent event) {
        var cause = event.getCause();
        if (isHeld(event.getPlayer()) && (cause == PlayerTeleportEvent.TeleportCause.ENDER_PEARL
                || cause == PlayerTeleportEvent.TeleportCause.CONSUMABLE_EFFECT)) event.setCancelled(true);
    }
}
