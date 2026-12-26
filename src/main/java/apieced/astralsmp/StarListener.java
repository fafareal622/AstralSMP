package apieced.astralsmp;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Sound;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.LivingEntity;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.ItemSpawnEvent;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.CrafterCraftEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import java.util.*;

public class StarListener implements Listener {
    private final AstralPlugin plugin;
    private final Map<UUID, Integer> lastUse = new HashMap<>();

    public StarListener(AstralPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onHit(EntityDamageByEntityEvent event) {
        if (plugin.ocean().abilityDamage()) return;
        // Sweep and thorns damage aren't real hits, so they don't affect combos
        var cause = event.getCause();
        if (cause == EntityDamageEvent.DamageCause.ENTITY_SWEEP_ATTACK
                || cause == EntityDamageEvent.DamageCause.THORNS) return;
        if (!(event.getDamageSource().getCausingEntity() instanceof LivingEntity attacker)) return;
        var victim = event.getEntity();
        if (attacker == victim) return;
        // Fully blocked by a shield
        if (victim instanceof Player v && v.isBlocking() && event.getFinalDamage() == 0) return;

        if (victim instanceof Player v) plugin.bar().struckBy(v, attacker.getUniqueId());
        if (attacker instanceof Player p) {
            if (victim instanceof LivingEntity living && !(victim instanceof ArmorStand)) {
                // Check first, so the hit that starts flow doesn't also drown
                boolean flowing = plugin.bar().inFlow(p.getUniqueId());
                plugin.bar().hit(p, victim.getUniqueId());
                if (flowing) plugin.ocean().drown(living);
            }
            plugin.bar().flash(p);
        }
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent event) {
        Player p = event.getEntity();
        UUID id = p.getUniqueId();
        plugin.animation().cancel(id);
        if (event.isCancelled()) return;
        plugin.bar().reset(id);
        plugin.ocean().stopDrowning(id);
        // Unequipping doesn't protect stardust
        if (plugin.data().owned(id) == null || plugin.data().dust(id) == 0) return;
        plugin.data().setDust(id, plugin.data().dust(id) - 1);
        Item drop = p.getWorld().dropItemNaturally(p.getLocation(), plugin.stardust().create(1));
        drop.setInvulnerable(true); // survives lava and explosions
        drop.setGlowing(true);
        p.sendMessage(Component.text("Your star lost 1 stardust. It is now "
                + StarData.state(plugin.data().dust(id)) + ".", NamedTextColor.RED));
    }

    @EventHandler
    public void onStarDrop(ItemSpawnEvent event) {
        if (plugin.starItem().read(event.getEntity().getItemStack()) != null) {
            event.getEntity().setInvulnerable(true);
            event.getEntity().setUnlimitedLifetime(true);
        }
    }

    @EventHandler
    public void onUse(PlayerInteractEvent event) {
        Action action = event.getAction();
        if (action != Action.RIGHT_CLICK_AIR && action != Action.RIGHT_CLICK_BLOCK) return;
        ItemStack item = event.getItem();
        if (!plugin.stardust().is(item)) return;
        Player p = event.getPlayer();
        // Let chests, doors etc. open normally unless sneaking
        if (event.getClickedBlock() != null && event.getClickedBlock().getType().isInteractable()
                && !p.isSneaking()) return;
        event.setCancelled(true);

        int tick = plugin.getServer().getCurrentTick();
        if (tick - lastUse.getOrDefault(p.getUniqueId(), -10) < 4) return;
        lastUse.put(p.getUniqueId(), tick);

        UUID id = p.getUniqueId();
        if (plugin.data().type(id) == null) {
            p.sendMessage(Component.text("You don't have a star yet.", NamedTextColor.RED));
        } else if (plugin.data().dust(id) >= StarData.MAX) {
            p.sendMessage(Component.text("Your star is already full.", NamedTextColor.YELLOW));
        } else {
            item.setAmount(item.getAmount() - 1);
            plugin.data().setDust(id, plugin.data().dust(id) + 1);
            p.playSound(p.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1f, 1.4f);
            p.sendMessage(Component.text("Your star is now " + StarData.state(plugin.data().dust(id)) + ".",
                    NamedTextColor.AQUA));
        }
    }

    @EventHandler
    public void onCraft(PrepareItemCraftEvent event) {
        for (ItemStack item : event.getInventory().getMatrix()) {
            if (plugin.stardust().is(item) || plugin.starItem().read(item) != null) {
                event.getInventory().setResult(null);
                return;
            }
        }
    }

    @EventHandler
    public void onCrafter(CrafterCraftEvent event) {
        if (event.getBlock().getState() instanceof org.bukkit.block.Crafter crafter) {
            for (ItemStack item : crafter.getInventory().getContents()) {
                if (plugin.stardust().is(item) || plugin.starItem().read(item) != null) event.setCancelled(true);
            }
        }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player p = event.getPlayer();
        if (plugin.data().started() && plugin.data().owned(p.getUniqueId()) == null) {
            plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
                if (p.isOnline() && plugin.data().owned(p.getUniqueId()) == null) {
                    plugin.animation().give(p, plugin.data().leastUsed());
                }
            }, 40);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        plugin.animation().cancel(event.getPlayer().getUniqueId());
        plugin.bar().reset(event.getPlayer().getUniqueId());
    }
}
