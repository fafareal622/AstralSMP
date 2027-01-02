package apieced.astralsmp;

import io.papermc.paper.event.player.PrePlayerAttackEntityEvent;
import org.bukkit.Sound;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.AbstractWindCharge;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Item;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Trident;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.CrafterCraftEvent;
import org.bukkit.event.entity.*;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.event.player.*;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.Material;
import java.util.*;

public class StarListener implements Listener {
    /** Hits without an attacker that Supersonic Instinct still avoids. Falling or drowning aren't hits. */
    private static final Set<DamageCause> DODGEABLE = EnumSet.of(DamageCause.PROJECTILE, DamageCause.BLOCK_EXPLOSION,
            DamageCause.ENTITY_EXPLOSION, DamageCause.LIGHTNING, DamageCause.FALLING_BLOCK, DamageCause.SONIC_BOOM,
            DamageCause.MAGIC, DamageCause.DRAGON_BREATH, DamageCause.THORNS);

    private final AstralPlugin plugin;
    private final Map<UUID, Integer> lastUse = new HashMap<>();

    public StarListener(AstralPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPreAttack(PrePlayerAttackEntityEvent event) {
        plugin.stars().attacking(event.getPlayer(), event.getPlayer().getAttackCooldown());
    }

    @EventHandler
    public void onSwap(PlayerSwapHandItemsEvent event) {
        Player p = event.getPlayer();
        if (plugin.data().powered(p.getUniqueId()) == null) return; // a dead or unequipped star swaps hands as normal
        event.setCancelled(true);
        plugin.stars().use(p, p.isSneaking() ? Ability.SECONDARY : Ability.PRIMARY);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onIncoming(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player p)) return;
        boolean isHit = event instanceof EntityDamageByEntityEvent || DODGEABLE.contains(event.getCause());
        if (!isHit || plugin.stars().isAfterburn()) return;
        LivingEntity attacker = event.getDamageSource().getCausingEntity() instanceof LivingEntity e ? e : null;
        if (plugin.stars().dodge(p, attacker, event.getDamage())) event.setCancelled(true);
    }

    /** Lets arrows fly past a dodging player instead of bouncing off. */
    @EventHandler(ignoreCancelled = true)
    public void onProjectile(ProjectileHitEvent event) {
        if (!(event.getHitEntity() instanceof Player p)) return;
        LivingEntity shooter = event.getEntity().getShooter() instanceof LivingEntity e ? e : null;
        // an arrow hits harder the faster it flies
        double damage = event.getEntity() instanceof AbstractArrow arrow ? arrow.getDamage() * arrow.getVelocity().length() : 0;
        if (plugin.stars().dodge(p, shooter, damage)) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDamaged(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player p) || event.getFinalDamage() <= 0) return;
        boolean realHit = event instanceof EntityDamageByEntityEvent && isRealHit(event.getCause());
        boolean living = event.getDamageSource().getCausingEntity() instanceof LivingEntity;
        plugin.stars().damaged(p, realHit && living ? event.getDamageSource().getCausingEntity().getUniqueId() : null);
    }

    /** Ocean star passive: weapons of the water deal double damage, thrown or in hand. */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onWaterWeapon(EntityDamageByEntityEvent event) {
        if (plugin.combat().isAbilityDamage()) return;
        Player p;
        ItemStack weapon;
        if (event.getDamager() instanceof Trident trident && trident.getShooter() instanceof Player thrower) {
            p = thrower;
            weapon = trident.getItemStack();
        } else if (event.getDamager() instanceof Player attacker && event.getCause() != DamageCause.THORNS) {
            p = attacker;
            weapon = attacker.getInventory().getItemInMainHand();
        } else {
            return;
        }
        if (plugin.data().powered(p.getUniqueId()) == StarType.OCEAN && Weapons.isWater(weapon)) {
            event.setDamage(event.getDamage() * 2);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onHit(EntityDamageByEntityEvent event) {
        if (!isRealHit(event.getCause()) || event.getDamager() instanceof AbstractWindCharge) return;
        if (!(event.getDamageSource().getCausingEntity() instanceof Player p)) return;
        if (!(event.getEntity() instanceof LivingEntity victim) || victim instanceof ArmorStand || victim == p
                || victim.getScoreboardTags().contains(Combat.GHOST)) return;
        // Fully blocked by a shield
        if (victim instanceof Player v && v.isBlocking() && event.getFinalDamage() == 0) return;
        plugin.stars().hit(p, victim);
    }

    /** Abilities, sweeping edge and thorns don't count towards the bars. Neither do wind charges, see onHit. */
    private boolean isRealHit(DamageCause cause) {
        return !plugin.combat().isAbilityDamage()
                && cause != DamageCause.ENTITY_SWEEP_ATTACK && cause != DamageCause.THORNS;
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent event) {
        Player p = event.getEntity();
        UUID id = p.getUniqueId();
        plugin.animation().cancel(id);
        if (event.isCancelled()) return;
        plugin.stars().reset(p);
        ItemStack head = new ItemStack(Material.PLAYER_HEAD);
        SkullMeta skull = (SkullMeta) head.getItemMeta();
        skull.setPlayerProfile(p.getPlayerProfile());
        head.setItemMeta(skull);
        p.getWorld().dropItemNaturally(p.getLocation(), head);
        // Unequipping doesn't protect stardust
        if (plugin.data().owned(id) == null || plugin.data().dust(id) == 0) return;
        plugin.data().setDust(id, plugin.data().dust(id) - 1);
        Item drop = p.getWorld().dropItemNaturally(p.getLocation(), plugin.stardust().create(1));
        drop.setInvulnerable(true); // survives lava and explosions
        drop.setGlowing(true);
        StarState state = plugin.data().state(id);
        p.sendMessage(Text.error("Your star lost 1 stardust. It is now " + state.display
                + (state == StarState.DEAD ? " and has stopped working" : "")));
    }

    /** A star can be taken out of its slot, but not thrown away. Here it stays in its slot or on the cursor. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onThrowFromMenu(InventoryClickEvent event) {
        ItemStack thrown = switch (event.getAction()) {
            case DROP_ALL_CURSOR, DROP_ONE_CURSOR -> event.getCursor();
            case DROP_ALL_SLOT, DROP_ONE_SLOT -> event.getCurrentItem();
            default -> null;
        };
        if (!plugin.starItem().is(thrown)) return;
        event.setCancelled(true);
        event.getWhoClicked().sendMessage(Text.error("You can't drop a star"));
    }

    /** Every other way: the drop key, or closing an inventory with the star on the cursor. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onThrow(PlayerDropItemEvent event) {
        ItemStack item = event.getItemDrop().getItemStack();
        if (!plugin.starItem().is(item)) return;
        Player p = event.getPlayer();
        if (!p.isDead() && p.isConnected() && p.getInventory().firstEmpty() != -1) {
            event.setCancelled(true); // which puts it back into the inventory
            p.sendMessage(Text.error("You can't drop a star"));
            return;
        }
        // Without room the server would lose it, so it goes into the star slot
        UUID id = p.getUniqueId();
        StarType type = plugin.starItem().read(item);
        if (type != null && plugin.data().type(id) == null) {
            event.getItemDrop().remove();
            plugin.data().setType(id, type);
            plugin.stars().reset(p);
            p.sendMessage(Text.star(type, "✦", "Your star went back into its slot"));
        } else {
            event.getItemDrop().setOwner(id); // nobody else can pick it up
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDeathWithStar(PlayerDeathEvent event) {
        if (event.getKeepInventory()) return;
        event.getDrops().removeIf(item -> {
            if (!plugin.starItem().is(item)) return false;
            event.getItemsToKeep().add(item);
            return true;
        });
    }

    @EventHandler
    public void onStarDrop(ItemSpawnEvent event) {
        if (plugin.starItem().is(event.getEntity().getItemStack())) {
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

        UUID id = p.getUniqueId();
        int tick = plugin.getServer().getCurrentTick();
        if (tick - lastUse.getOrDefault(id, -10) < 4) return;
        lastUse.put(id, tick);

        StarType type = plugin.data().type(id);
        int dust = plugin.data().dust(id);
        if (type == null) {
            p.sendMessage(Text.error("You don't have a star equipped"));
        } else if (dust >= StarState.MAX_DUST) {
            p.sendMessage(Text.error("Your star is already full"));
        } else {
            item.setAmount(item.getAmount() - 1);
            plugin.data().setDust(id, dust + 1);
            p.playSound(p.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1f, 1.4f);
            p.sendMessage(Text.star(type, "✦", "Your star is now " + plugin.data().state(id).display
                    + " · " + (dust + 1) + "/" + StarState.MAX_DUST));
        }
    }

    @EventHandler
    public void onCraft(PrepareItemCraftEvent event) {
        for (ItemStack item : event.getInventory().getMatrix()) {
            if (isOurs(item)) {
                event.getInventory().setResult(null);
                return;
            }
        }
    }

    @EventHandler
    public void onCrafter(CrafterCraftEvent event) {
        if (event.getBlock().getState() instanceof org.bukkit.block.Crafter crafter) {
            for (ItemStack item : crafter.getInventory().getContents()) {
                if (isOurs(item)) event.setCancelled(true);
            }
        }
    }

    private boolean isOurs(ItemStack item) {
        return plugin.isStarItem(item);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player p = event.getPlayer();
        if (!plugin.data().started() || plugin.data().owned(p.getUniqueId()) != null) return;
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            if (p.isOnline() && plugin.data().owned(p.getUniqueId()) == null) {
                plugin.animation().give(p, plugin.data().leastUsed());
            }
        }, 40);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        plugin.animation().cancel(event.getPlayer().getUniqueId());
        plugin.stars().reset(event.getPlayer());
        lastUse.remove(event.getPlayer().getUniqueId());
    }
}
