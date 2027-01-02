package apieced.astralsmp;

import com.destroystokyo.paper.event.player.PlayerElytraBoostEvent;
import com.destroystokyo.paper.event.player.PlayerLaunchProjectileEvent;
import io.papermc.paper.event.player.PlayerItemCooldownEvent;
import io.papermc.paper.event.player.PlayerStopUsingItemEvent;
import io.papermc.paper.event.player.PrePlayerAttackEntityEvent;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockIgniteEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;
import org.bukkit.event.entity.EntityPlaceEvent;
import org.bukkit.event.entity.EntityResurrectEvent;
import org.bukkit.event.entity.EntityShootBowEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerBucketFillEvent;
import org.bukkit.event.player.PlayerFishEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerRiptideEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * The cooldowns set with /astral itemcd. They are Minecraft's own, so the item greys out and can't be used.
 * Only hitting and totems need stopping here, because Minecraft allows those during a cooldown.
 */
public class ItemCooldowns implements Listener {
    private final AstralPlugin plugin;
    /** When each player's cooldowns end, because Minecraft forgets them when a player leaves. */
    private final Map<UUID, Map<Material, Integer>> ends = new HashMap<>();
    /** The tick of each player's last hit, because one blow can hurt several at once. */
    private final Map<UUID, Integer> hitAt = new HashMap<>();
    private boolean restoring;

    public ItemCooldowns(AstralPlugin plugin) {
        this.plugin = plugin;
    }

    /** What starts the item's cooldown, to go after "Starts when". Null if the item is never used up or used for anything. */
    static String trigger(Material item) {
        return switch (item) {
            case ENDER_PEARL, WIND_CHARGE, SNOWBALL, EGG, BLUE_EGG, BROWN_EGG, EXPERIENCE_BOTTLE, SPLASH_POTION,
                 LINGERING_POTION -> "you throw it";
            case TRIDENT -> "you throw it or use Riptide";
            case BOW, CROSSBOW -> "you shoot";
            case FIREWORK_ROCKET -> "you launch it or boost with it";
            case FISHING_ROD -> "you reel it in";
            case GOAT_HORN -> "you play it";
            case SHIELD -> "you lower it";
            case TOTEM_OF_UNDYING -> "it saves you. It can't save you again until the cooldown is over";
            case BUCKET -> "you fill it";
            case WATER_BUCKET, LAVA_BUCKET, POWDER_SNOW_BUCKET, COD_BUCKET, SALMON_BUCKET, PUFFERFISH_BUCKET,
                 TROPICAL_FISH_BUCKET, AXOLOTL_BUCKET, TADPOLE_BUCKET, SULFUR_CUBE_BUCKET -> "you empty it";
            case POTION, MILK_BUCKET, OMINOUS_BOTTLE, HONEY_BOTTLE -> "you drink it";
            case FLINT_AND_STEEL, FIRE_CHARGE -> "you light something";
            case END_CRYSTAL, ARMOR_STAND -> "you place it";
            default -> hits(item) ? "you hit with it. It can't hit again until the cooldown is over"
                    : item.isEdible() ? "you eat it"
                    : item.isBlock() || Tag.ITEMS_BOATS.isTagged(item) || item.name().endsWith("MINECART") ? "you place it" : null;
        };
    }

    private static boolean hits(Material item) {
        return item == Material.MACE || Tag.ITEMS_SWORDS.isTagged(item) || Tag.ITEMS_AXES.isTagged(item) || Tag.ITEMS_SPEARS.isTagged(item);
    }

    /** In seconds, or null if the item is left as Minecraft has it. */
    private Integer seconds(Player p, Material item) {
        UUID id = p.getUniqueId();
        CombatRules.Found found = plugin.combatRules().find(item, plugin.data().type(id), plugin.combatTag().isTagged(id));
        return found == null ? null : found.seconds();
    }

    private void start(Player p, Material item) {
        Integer seconds = seconds(p, item);
        if (seconds == null) return;
        int ticks = seconds * 20;
        if (item == Material.SHIELD) ticks = Math.max(ticks, p.getCooldown(item)); // an axe may have disabled it for longer
        p.setCooldown(item, ticks);
        remember(p, item, ticks);
    }

    private void remember(Player p, Material item, int ticks) {
        ends.computeIfAbsent(p.getUniqueId(), k -> new HashMap<>()).put(item, Bukkit.getCurrentTick() + ticks);
    }

    /** Minecraft gives some items a cooldown itself, after everything below, so it has to be replaced. */
    @EventHandler(ignoreCancelled = true)
    public void onOwnCooldown(PlayerItemCooldownEvent event) {
        if (restoring || event.getType() == Material.SHIELD) return;
        Integer seconds = seconds(event.getPlayer(), event.getType());
        if (seconds == null) return;
        event.setCooldown(seconds * 20);
        remember(event.getPlayer(), event.getType(), seconds * 20);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Map<Material, Integer> mine = ends.get(event.getPlayer().getUniqueId());
        if (mine == null) return;
        int now = Bukkit.getCurrentTick();
        mine.values().removeIf(end -> end <= now);
        restoring = true;
        try {
            mine.forEach((item, end) -> event.getPlayer().setCooldown(item, end - now));
        } finally {
            restoring = false;
        }
    }

    // Every way to use an item

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onLaunch(PlayerLaunchProjectileEvent event) {
        start(event.getPlayer(), event.getItemStack().getType());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onShoot(EntityShootBowEvent event) {
        if (event.getEntity() instanceof Player p && event.getBow() != null) start(p, event.getBow().getType());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onConsume(PlayerItemConsumeEvent event) {
        start(event.getPlayer(), event.getItem().getType());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBoost(PlayerElytraBoostEvent event) {
        start(event.getPlayer(), event.getItemStack().getType());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onRiptide(PlayerRiptideEvent event) {
        start(event.getPlayer(), event.getItem().getType());
    }

    @EventHandler
    public void onLower(PlayerStopUsingItemEvent event) {
        if (event.getItem().getType() == Material.SHIELD) start(event.getPlayer(), Material.SHIELD);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onFish(PlayerFishEvent event) {
        switch (event.getState()) {
            case CAUGHT_FISH, CAUGHT_ENTITY, IN_GROUND, REEL_IN -> start(event.getPlayer(), Material.FISHING_ROD);
            default -> {}
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onEmpty(PlayerBucketEmptyEvent event) {
        start(event.getPlayer(), event.getBucket());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onFill(PlayerBucketFillEvent event) {
        start(event.getPlayer(), Material.BUCKET);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        Material item = event.getItemInHand().getType();
        if (item != Material.FLINT_AND_STEEL && item != Material.FIRE_CHARGE) start(event.getPlayer(), item);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlaceEntity(EntityPlaceEvent event) {
        if (event.getPlayer() != null) start(event.getPlayer(), event.getPlayer().getInventory().getItem(event.getHand()).getType());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onIgnite(BlockIgniteEvent event) {
        if (event.getPlayer() == null) return;
        switch (event.getCause()) {
            case FLINT_AND_STEEL -> start(event.getPlayer(), Material.FLINT_AND_STEEL);
            case FIREBALL -> start(event.getPlayer(), Material.FIRE_CHARGE);
            default -> {}
        }
    }

    /** An item that is still cooling down can't hit. */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onAttack(PrePlayerAttackEntityEvent event) {
        if (mustWait(event.getPlayer())) event.setCancelled(true);
    }

    /** The same for a charging spear, which may hit without an attack of its own. */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent event) {
        if (isHit(event) && mustWait((Player) event.getDamager())) event.setCancelled(true);
    }

    private boolean mustWait(Player p) {
        Material held = p.getInventory().getItemInMainHand().getType();
        return hits(held) && plugin.combatRules().has(held) && p.hasCooldown(held)
                && hitAt.getOrDefault(p.getUniqueId(), -1) != Bukkit.getCurrentTick();
    }

    /** Whether a player did this with what they hold, rather than with a star, thorns or the sweep around a hit. */
    private boolean isHit(EntityDamageByEntityEvent event) {
        return event.getDamager() instanceof Player && !plugin.combat().isAbilityDamage()
                && event.getCause() != DamageCause.ENTITY_SWEEP_ATTACK && event.getCause() != DamageCause.THORNS;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onHit(EntityDamageByEntityEvent event) {
        if (!isHit(event)) return;
        Player p = (Player) event.getDamager();
        Material held = p.getInventory().getItemInMainHand().getType();
        if (!hits(held)) return;
        hitAt.put(p.getUniqueId(), Bukkit.getCurrentTick());
        start(p, held);
    }

    /** Runs after combat had its chance to forbid totems. Without a totem this event comes cancelled already. */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onTotem(EntityResurrectEvent event) {
        if (!(event.getEntity() instanceof Player p) || !plugin.combatRules().has(Material.TOTEM_OF_UNDYING)) return;
        if (p.hasCooldown(Material.TOTEM_OF_UNDYING)) event.setCancelled(true);
        else start(p, Material.TOTEM_OF_UNDYING);
    }
}
