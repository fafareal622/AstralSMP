package apieced.astralsmp;

import apieced.astralsmp.CombatRules.Rule;
import com.destroystokyo.paper.event.player.PlayerLaunchProjectileEvent;
import io.papermc.paper.event.entity.EntityLungeEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Enemy;
import org.bukkit.entity.EnderPearl;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.Cancellable;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityResurrectEvent;
import org.bukkit.event.entity.EntityToggleGlideEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerPortalEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRiptideEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.event.player.PlayerToggleFlightEvent;
import org.bukkit.inventory.MainHand;

import java.time.Duration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Marks players as in combat, limits what they can do until it is over, and punishes those who leave before then. */
public class CombatTag implements Listener {
    /** Teleports shorter than this are not an escape. Holding someone in place also counts as a teleport. */
    private static final double ESCAPE = 8;

    private static class Tag {
        int until;
        /** Who they last fought, or null for a mob. */
        UUID rival;
        boolean lunged;
    }

    private final AstralPlugin plugin;
    private final Map<UUID, Tag> tags = new HashMap<>();
    private final Map<UUID, Tag> leaving = new HashMap<>(); // only while their punishment is carried out
    private final Map<UUID, Integer> warned = new HashMap<>();
    private final Set<UUID> punished = new HashSet<>();

    public CombatTag(AstralPlugin plugin) {
        this.plugin = plugin;
    }

    private CombatRules rules() {
        return plugin.combatRules();
    }

    private static int now() {
        return Bukkit.getCurrentTick();
    }

    public boolean isTagged(UUID id) {
        return ticksLeft(id) > 0;
    }

    private int ticksLeft(UUID id) {
        Tag tag = tags.get(id);
        return tag == null ? 0 : Math.max(0, tag.until - now());
    }

    // Getting tagged

    /** One player did something to another. Who is tagged for it depends on the rules. */
    public void fight(Player attacker, Player victim, Rule how) {
        if (attacker.equals(victim) || !rules().on(how)) return;
        if (rules().on(Rule.ATTACKER)) tag(attacker, victim.getUniqueId());
        if (rules().on(Rule.VICTIM)) tag(victim, attacker.getUniqueId());
    }

    private void tag(Player p, UUID rival) {
        if (!rules().enabled() || p.isDead() || p.getGameMode() == GameMode.CREATIVE || p.getGameMode() == GameMode.SPECTATOR) return;
        boolean fresh = !isTagged(p.getUniqueId());
        Tag tag = tags.computeIfAbsent(p.getUniqueId(), k -> new Tag());
        tag.until = now() + rules().seconds() * 20;
        if (rival != null || fresh) tag.rival = rival;
        if (fresh) {
            p.sendMessage(Text.error("You are in combat with `" + name(tag) + "`. Don't leave until it is over"));
            p.playSound(p.getLocation(), Sound.ITEM_TRIDENT_HIT_GROUND, 0.6f, 0.7f);
            if (rules().on(Rule.ELYTRA) && p.isGliding()) p.setGliding(false);
            if (rules().on(Rule.FLIGHT) && p.isFlying()) p.setFlying(false);
        }
        show(p);
    }

    private static String name(Tag tag) {
        return tag.rival == null ? "a mob" : String.valueOf(Bukkit.getOfflinePlayer(tag.rival).getName());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent event) {
        Entity hurt = event.getEntity();
        Combat.Strike strike = plugin.combat().strike();
        if (strike != null && strike.victim().equals(hurt.getUniqueId())) {
            Player caster = strike.culprit() == null ? null : Bukkit.getPlayer(strike.culprit());
            if (caster != null && hurt instanceof Player victim) fight(caster, victim, Rule.ABILITIES);
            else if (caster != null && hurt instanceof Enemy && rules().on(Rule.MOBS)) tag(caster, null);
            return;
        }
        if (event.getDamage() <= 0) return;
        Entity cause = event.getDamageSource().getCausingEntity();
        if (cause instanceof Player attacker && hurt instanceof Player victim) {
            fight(attacker, victim, how(event));
        } else if (rules().on(Rule.MOBS)) {
            if (cause instanceof Enemy && hurt instanceof Player victim) tag(victim, null);
            else if (cause instanceof Player attacker && hurt instanceof Enemy) tag(attacker, null);
        }
    }

    private static Rule how(EntityDamageEvent event) {
        Entity direct = event.getDamageSource().getDirectEntity();
        if (direct != null && direct.getScoreboardTags().contains(FireStar.BALL)) return Rule.ABILITIES;
        if (direct instanceof Projectile) return Rule.PROJECTILES;
        return switch (event.getCause()) {
            case ENTITY_EXPLOSION, BLOCK_EXPLOSION -> Rule.EXPLOSIONS;
            case MAGIC -> Rule.PROJECTILES; // the cloud of a lingering potion
            default -> Rule.HITS;
        };
    }

    public void tick(int now) {
        for (var entry : List.copyOf(tags.entrySet())) {
            Player p = Bukkit.getPlayer(entry.getKey());
            int left = entry.getValue().until - now;
            if (p == null) {
                tags.remove(entry.getKey());
            } else if (left <= 0 || !rules().enabled()) {
                end(p);
            } else if (left % 10 == 0) {
                show(p);
            }
        }
    }

    private void end(Player p) {
        if (tags.remove(p.getUniqueId()) == null) return;
        p.sendMessage(Text.info("You are out of combat"));
        p.playSound(p.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.8f, 1.2f);
        show(p);
    }

    // The mark beside the hotbar

    /** What goes after the finished star bar. It adds no width. */
    public Component overlay(Player p) {
        int left = ticksLeft(p.getUniqueId());
        if (left <= 0) return Component.empty();
        return Glyphs.combatMark(left, rules().seconds() * 20, p.getMainHand() == MainHand.LEFT);
    }

    /** The same for playing without the resource pack. */
    public Component plainOverlay(Player p) {
        int left = ticksLeft(p.getUniqueId());
        return left <= 0 ? Component.empty() : Component.text("  ⚔ " + (left + 19) / 20 + "s", NamedTextColor.RED);
    }

    private void show(Player p) {
        if (plugin.data().type(p.getUniqueId()) != null) {
            plugin.stars().show(p); // the star's bar carries the mark along
        } else if (!plugin.animation().isRunning(p.getUniqueId())) {
            p.sendActionBar(!isTagged(p.getUniqueId()) ? Component.empty() : plugin.settings().resourcePack()
                    ? Component.empty().append(Glyphs.shift(Glyphs.BAR_WIDTH)).append(overlay(p)) : plainOverlay(p));
        }
    }

    // What they can't do

    /** Whether being in combat stops this player from doing something. If so, they are told. */
    public boolean stops(Player p, Rule limit) {
        if (!isTagged(p.getUniqueId()) || !rules().on(limit)) return false;
        if (now() - warned.getOrDefault(p.getUniqueId(), -20) >= 20) {
            warned.put(p.getUniqueId(), now());
            p.sendMessage(Text.error("You can't do that in combat · " + (ticksLeft(p.getUniqueId()) + 19) / 20 + "s left"));
            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.8f, 0.7f);
        }
        return true;
    }

    private void limit(Cancellable event, Player p, Rule limit) {
        if (stops(p, limit)) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onLaunch(PlayerLaunchProjectileEvent event) {
        if (!(event.getProjectile() instanceof EnderPearl) || !stops(event.getPlayer(), Rule.PEARLS)) return;
        event.setShouldConsume(false);
        event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onConsume(PlayerItemConsumeEvent event) {
        if (event.getItem().getType() == Material.CHORUS_FRUIT) limit(event, event.getPlayer(), Rule.CHORUS);
    }

    @EventHandler(ignoreCancelled = true)
    public void onGlide(EntityToggleGlideEvent event) {
        if (event.isGliding() && event.getEntity() instanceof Player p) limit(event, p, Rule.ELYTRA);
    }

    @EventHandler(ignoreCancelled = true)
    public void onRiptide(PlayerRiptideEvent event) {
        limit(event, event.getPlayer(), Rule.RIPTIDE);
    }

    /** Every jab of the spear would lunge, so they are only told once a fight. */
    @EventHandler(ignoreCancelled = true)
    public void onLunge(EntityLungeEvent event) {
        if (!(event.getEntity() instanceof Player p) || !isTagged(p.getUniqueId()) || !rules().on(Rule.LUNGES)) return;
        event.setCancelled(true);
        Tag tag = tags.get(p.getUniqueId());
        if (tag.lunged) return;
        tag.lunged = true;
        p.sendMessage(Text.error("Your spear can't lunge in combat"));
    }

    @EventHandler(ignoreCancelled = true)
    public void onFlight(PlayerToggleFlightEvent event) {
        if (event.isFlying()) limit(event, event.getPlayer(), Rule.FLIGHT);
    }

    @EventHandler(ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent event) {
        switch (event.getCause()) {
            case COMMAND, PLUGIN -> {
                boolean near = event.getFrom().getWorld() == event.getTo().getWorld()
                        && event.getFrom().distanceSquared(event.getTo()) < ESCAPE * ESCAPE;
                if (!near) limit(event, event.getPlayer(), Rule.TELEPORTS);
            }
            case NETHER_PORTAL, END_PORTAL, END_GATEWAY -> limit(event, event.getPlayer(), Rule.PORTALS);
            default -> {}
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onPortal(PlayerPortalEvent event) {
        limit(event, event.getPlayer(), Rule.PORTALS);
    }

    @EventHandler(ignoreCancelled = true)
    public void onCommand(PlayerCommandPreprocessEvent event) {
        Player p = event.getPlayer();
        if (p.hasPermission("astral.admin") || rules().allows(event.getMessage().substring(1))) return;
        limit(event, p, Rule.COMMANDS);
    }

    @EventHandler(ignoreCancelled = true)
    public void onOpen(InventoryOpenEvent event) {
        if (event.getInventory().getType() == InventoryType.ENDER_CHEST && event.getPlayer() instanceof Player p) {
            limit(event, p, Rule.ENDER_CHESTS);
        }
    }

    /** Without a totem this event comes cancelled already. */
    @EventHandler(ignoreCancelled = true)
    public void onTotem(EntityResurrectEvent event) {
        if (event.getEntity() instanceof Player p) limit(event, p, Rule.TOTEMS);
    }

    @EventHandler(ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        limit(event, event.getPlayer(), Rule.BUILDING);
    }

    @EventHandler(ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        limit(event, event.getPlayer(), Rule.BUILDING);
    }

    // The end, one way or another

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDeath(PlayerDeathEvent event) {
        tags.remove(event.getEntity().getUniqueId());
    }

    /** Whether this player is dying for having left. */
    public boolean isLeaving(UUID id) {
        return leaving.containsKey(id);
    }

    /** What the chat says about it, or null if nobody is told. */
    public Component leavingMessage(Player p) {
        Tag tag = leaving.get(p.getUniqueId());
        return tag == null || !rules().on(Rule.ANNOUNCE) ? null
                : Component.text(p.getName() + " left while fighting " + name(tag));
    }

    /** Before the rest of the plugin forgets about them. */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onQuit(PlayerQuitEvent event) {
        Player p = event.getPlayer();
        UUID id = p.getUniqueId();
        boolean fighting = isTagged(id);
        Tag tag = tags.remove(id);
        warned.remove(id);
        if (!fighting || p.isDead() || p.getGameMode() == GameMode.CREATIVE || Bukkit.isStopping()) return;
        boolean counts = switch (event.getReason()) {
            case DISCONNECTED -> true;
            case KICKED -> rules().on(Rule.KICKS);
            case TIMED_OUT, ERRONEOUS_STATE -> rules().on(Rule.CRASHES);
        };
        if (!counts) return;
        leaving.put(id, tag);
        try {
            punish(p, tag);
        } finally {
            leaving.remove(id);
        }
    }

    private void punish(Player p, Tag tag) {
        UUID id = p.getUniqueId();
        if (rules().on(Rule.DIE)) {
            Player rival = tag.rival == null ? null : Bukkit.getPlayer(tag.rival);
            if (rival != null) p.setKiller(rival); // the kill is theirs
            p.setHealth(0); // KillCredit sets the death message
            punished.add(id);
        } else {
            Component message = leavingMessage(p);
            if (message != null) Bukkit.broadcast(message);
        }
        int dust = plugin.data().owned(id) == null ? 0 : Math.min(rules().dust(), plugin.data().dust(id));
        if (dust > 0) {
            plugin.data().setDust(id, plugin.data().dust(id) - dust);
            Item drop = p.getWorld().dropItemNaturally(p.getLocation(), plugin.stardust().create(dust));
            drop.setInvulnerable(true);
            drop.setGlowing(true);
            punished.add(id);
        }
        if (rules().banMinutes() > 0) {
            p.ban("You left during combat", Duration.ofMinutes(rules().banMinutes()), "AstralSMP", false); // they have already gone
        }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        if (punished.remove(event.getPlayer().getUniqueId())) {
            event.getPlayer().sendMessage(Text.error("You left during combat, so you were punished"));
        }
    }
}
