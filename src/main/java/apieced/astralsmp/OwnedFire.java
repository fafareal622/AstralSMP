package apieced.astralsmp;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockFromToEvent;
import org.bukkit.event.block.BlockIgniteEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.util.BoundingBox;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Fire star passive: lava and fire a player placed with a bucket or flint and steel they own hurts others
 * twice as much, wherever it flows or spreads. Placed blocks are forgotten when the server restarts.
 */
public class OwnedFire implements Listener {
    private static final double EXTRA = 2;

    private final AstralPlugin plugin;
    private final Map<Block, UUID> placed = new HashMap<>();
    private final Map<UUID, UUID> alight = new HashMap<>(); // who is on fire because of whom

    public OwnedFire(AstralPlugin plugin) {
        this.plugin = plugin;
    }

    private boolean isFireStar(UUID id) {
        return plugin.data().powered(id) == StarType.FIRE;
    }

    private static boolean burns(Material type) {
        return type == Material.LAVA || type == Material.FIRE || type == Material.SOUL_FIRE;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onLava(PlayerBucketEmptyEvent event) {
        Player p = event.getPlayer();
        placed.remove(event.getBlock());
        if (event.getBucket() == Material.LAVA_BUCKET && isFireStar(p.getUniqueId())
                && plugin.ownership().owns(p, p.getInventory().getItem(event.getHand()))) {
            placed.put(event.getBlock(), p.getUniqueId());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onIgnite(BlockIgniteEvent event) {
        placed.remove(event.getBlock());
        Player p = event.getPlayer();
        if (event.getCause() == BlockIgniteEvent.IgniteCause.FLINT_AND_STEEL && p != null) {
            PlayerInventory held = p.getInventory();
            // the main hand is used first if both have one
            ItemStack flint = held.getItem(held.getItemInMainHand().getType() == Material.FLINT_AND_STEEL
                    ? EquipmentSlot.HAND : EquipmentSlot.OFF_HAND);
            if (flint.getType() == Material.FLINT_AND_STEEL && isFireStar(p.getUniqueId())
                    && plugin.ownership().owns(p, flint)) placed.put(event.getBlock(), p.getUniqueId());
        } else if (event.getIgnitingBlock() != null) {
            inherit(event.getIgnitingBlock(), event.getBlock());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onFlow(BlockFromToEvent event) {
        if (event.getBlock().getType() == Material.LAVA) inherit(event.getBlock(), event.getToBlock());
    }

    private void inherit(Block from, Block to) {
        UUID owner = placed.get(from);
        if (owner != null) placed.put(to, owner);
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onBurn(EntityDamageEvent event) {
        Entity e = event.getEntity();
        UUID owner = null;
        if (event.getCause() == DamageCause.LAVA || event.getCause() == DamageCause.FIRE) {
            owner = ownerAt(e);
            if (owner != null) alight.put(e.getUniqueId(), owner);
            else alight.remove(e.getUniqueId());
        } else if (event.getCause() == DamageCause.FIRE_TICK) {
            owner = alight.get(e.getUniqueId());
        }
        if (owner == null || owner.equals(e.getUniqueId()) || !isFireStar(owner)) return;
        event.setDamage(event.getDamage() * EXTRA);
        Player culprit = Bukkit.getPlayer(owner);
        if (culprit != null && e instanceof LivingEntity burned) burned.setKiller(culprit); // a kill by it is theirs
    }

    /** Whose fire or lava this was last burned by, or null. */
    public UUID culprit(UUID burned) {
        return alight.get(burned);
    }

    /** Whoever placed the fire or lava this is touching. */
    private UUID ownerAt(Entity e) {
        if (placed.isEmpty()) return null;
        BoundingBox box = e.getBoundingBox();
        World world = e.getWorld();
        for (int x = (int) Math.floor(box.getMinX()); x <= Math.floor(box.getMaxX()); x++) {
            for (int y = (int) Math.floor(box.getMinY()); y <= Math.floor(box.getMaxY()); y++) {
                for (int z = (int) Math.floor(box.getMinZ()); z <= Math.floor(box.getMaxZ()); z++) {
                    Block block = world.getBlockAt(x, y, z);
                    UUID owner = placed.get(block);
                    if (owner != null && burns(block.getType())) return owner;
                }
            }
        }
        return null;
    }

    public void tick(int now) {
        if (now % 20 == 0) {
            alight.keySet().removeIf(id -> {
                Entity e = Bukkit.getEntity(id);
                return e == null || e.getFireTicks() <= 0;
            });
        }
        if (now % 200 == 0) {
            // burnt out, scooped up or built over. Asking about an unloaded chunk would load it
            placed.keySet().removeIf(block -> block.getWorld().isChunkLoaded(block.getX() >> 4, block.getZ() >> 4)
                    && !burns(block.getType()));
        }
    }
}
