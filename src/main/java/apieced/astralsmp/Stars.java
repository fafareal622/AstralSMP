package apieced.astralsmp;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.GameMode;
import org.bukkit.Sound;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.Listener;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Passes what happens to each player on to their star, and keeps the action bar up to date. */
public class Stars {
    private final AstralPlugin plugin;
    private final Cooldowns cooldowns = new Cooldowns();
    private final Map<StarType, Star> stars = new EnumMap<>(StarType.class);
    private final VelocityStar velocity;
    private final VoidStar voidStar;
    private final FireStar fire;
    private final Flourish flourish;
    private final VoidFx fx;
    private final Scorch scorch;
    private final Stun stun;
    private final OwnedFire ownedFire;
    private final Fishies fishies;

    public Stars(AstralPlugin plugin) {
        this.plugin = plugin;
        Combat combat = plugin.combat();
        fx = new VoidFx(plugin);
        scorch = new Scorch(combat);
        stun = new Stun(combat);
        ownedFire = new OwnedFire(plugin);
        fishies = new Fishies(plugin);
        for (Listener listener : List.of(scorch, stun, ownedFire, fishies)) {
            plugin.getServer().getPluginManager().registerEvents(listener, plugin);
        }
        velocity = new VelocityStar(plugin, combat, cooldowns, fx);
        stars.put(StarType.OCEAN, new OceanStar(plugin, combat, scorch, fishies, velocity::isDodging));
        stars.put(StarType.VELOCITY, velocity);
        voidStar = new VoidStar(plugin, combat, fx);
        stars.put(StarType.VOID, voidStar);
        fire = new FireStar(plugin, scorch, stun, velocity::isDodging);
        stars.put(StarType.FIRE, fire);
        stars.put(StarType.BLOOD, new BloodStar(plugin, combat, fx, velocity::isDodging));
        flourish = new Flourish(fx);
    }

    /** The star this player can use right now, or null. */
    private Star active(Player p) {
        StarType type = plugin.data().powered(p.getUniqueId());
        return type == null ? null : stars.get(type);
    }

    public VoidFx fx() { return fx; }

    public void use(Player p, Ability ability) {
        UUID id = p.getUniqueId();
        StarType type = plugin.data().type(id);
        if (type == null) {
            p.sendMessage(Text.error("You don't have a star equipped"));
            return;
        }
        if (active(p) == null) {
            p.sendMessage(Text.error("Your star is dead. Feed it stardust"));
            return;
        }
        if (p.isDead() || p.getGameMode() == GameMode.SPECTATOR || plugin.animation().isRunning(id)) {
            p.sendMessage(Text.error("You can't use that right now"));
            return;
        }
        if (!type.has(ability)) {
            p.sendMessage(Text.error("Your star has no " + ability.name().toLowerCase() + " ability"));
            return;
        }
        if (isHeld(p)) return;
        if (stars.get(type).useAgain(p, ability, now())) {
            show(p);
            return;
        }
        if (cooldowns.secondsLeft(id, type, ability) > 0) {
            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 1f, 0.7f);
            p.playSound(p.getLocation(), Sound.BLOCK_FIRE_EXTINGUISH, 0.2f, 1.8f);
            return;
        }
        Star star = stars.get(type);
        String reason = star.blocked(p, ability);
        if (reason != null) {
            p.sendMessage(Text.error(reason));
            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 1f, 0.5f);
            return;
        }
        int seconds = star.cooldownSeconds(p, ability, type.cooldown(ability, plugin.data().state(id)));
        cooldowns.start(id, type, ability, seconds);
        p.sendMessage(Text.star(type, "»", type.abilityName(ability) + " used · " + seconds + "s cooldown"));
        flourish.play(p, type, ability); // first, while the player is still where they cast from
        star.use(p, ability);
        show(p);
    }

    public void hit(Player p, LivingEntity victim) {
        Star star = active(p);
        if (star == null) return;
        star.hit(p, victim, now());
        show(p);
    }

    public void damaged(Player p, UUID attacker) {
        Star star = active(p);
        if (star != null) star.damaged(p, attacker, now());
    }

    /** Remembers the attack cooldown from just before a swing lands. */
    public void attacking(Player p, float charge) {
        plugin.combat().swing(p, charge, now());
    }

    /** Whether the Void star's Cosmic Force is holding this. */
    public boolean isFrozen(Entity e) {
        return voidStar.shadows().isFrozen(e);
    }

    /** Whether an ability is keeping this from moving or doing anything. */
    public boolean isHeld(Entity e) {
        return isFrozen(e) || stun.isHeld(e);
    }

    /** Whether someone is being hurt by a fire they already caught, which can't be dodged any more. */
    public boolean isAfterburn() {
        return scorch.isAfterburn();
    }

    /** Whose fire or lava, placed with something they own, last burned this player. Null if nobody's. */
    public UUID burnedBy(UUID id) {
        return ownedFire.culprit(id);
    }

    public Fishies fishies() {
        return fishies;
    }

    /** Supersonic Instinct: whether this player just avoided a hit. The attacker is null if it wasn't a living thing. */
    public boolean dodge(Player p, LivingEntity attacker, double damage) {
        return velocity.dodge(p, attacker, damage, now());
    }

    /** Call when the player's star changes, or when they die or leave. */
    public void reset(Player p) {
        stars.values().forEach(star -> star.reset(p));
    }

    public void tick() {
        int now = now();
        var ocean = stars.get(StarType.OCEAN);
        for (Cooldowns.Ready ready : cooldowns.tick(ocean::inFlow)) {
            Player p = plugin.getServer().getPlayer(ready.player());
            if (p == null || plugin.data().powered(ready.player()) != ready.star()) continue;
            p.sendMessage(Text.star(ready.star(), "✔", ready.star().abilityName(ready.ability())
                    + (ready.ability() == Ability.TERTIARY && ready.star() == StarType.FIRE ? " cooldown is over" : " is ready")));
            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_CHIME, 0.6f, 1.6f);
            p.playSound(p.getLocation(), switch (ready.star()) {
                case OCEAN -> Sound.BLOCK_CONDUIT_ACTIVATE;
                case VELOCITY -> Sound.BLOCK_BEACON_POWER_SELECT;
                case VOID -> Sound.BLOCK_RESPAWN_ANCHOR_CHARGE;
                case FIRE -> Sound.ITEM_FIRECHARGE_USE;
                case BLOOD -> Sound.ENTITY_WARDEN_HEARTBEAT;
            }, 0.4f, 1.6f);
        }
        stars.values().forEach(star -> star.tick(now));
        flourish.tick();
        scorch.tick();
        stun.tick(now);
        ownedFire.tick(now);
        for (Player p : plugin.getServer().getOnlinePlayers()) {
            StarType type = plugin.data().type(p.getUniqueId()), powered = plugin.data().powered(p.getUniqueId());
            if (powered != StarType.FIRE && now % 10 == 0) fire.takeFire(p);
            if (type == null) continue;
            plugin.combat().sample(p);
            Star star = stars.get(type);
            if (powered != null && !p.isDead()) {
                star.tickPlayer(p, now);
            }
            if (now % 10 == 0 || star.barChanged(p.getUniqueId(), now)) show(p);
        }
    }

    public void show(Player p) {
        UUID id = p.getUniqueId();
        StarType type = plugin.data().type(id);
        if (type == null || plugin.animation().isRunning(id)) return;
        Star star = stars.get(type);
        int[] times = Arrays.stream(Ability.values()).filter(type::has).mapToInt(ability -> time(id, type, ability)).toArray();
        if (plugin.settings().resourcePack() && Arrays.stream(times).max().orElse(0) <= Glyphs.TIMER_LIMIT) {
            p.sendActionBar(Component.empty().append(star.bar(id, now()))
                    .append(Glyphs.cooldowns(type, times)).append(star.overlay(id, now()))
                    .append(plugin.combatTag().overlay(p)));
        } else {
            // timer images stop at 600 seconds, so anything longer is shown as text
            TextComponent.Builder text = Component.text().append(label(times[0]))
                    .append(Component.text("  " + star.plainBar(id, now()) + "  ", TextColor.color(type.main)))
                    .append(label(times[1]));
            if (times.length > 2) text.append(Component.text("  ")).append(label(times[2]));
            p.sendActionBar(text.append(plugin.combatTag().plainOverlay(p)).build());
        }
    }

    /** For /astral flowstate. Returns why it didn't work, or null if it did. */
    public String enterFlow(Player p) {
        StarType type = plugin.data().type(p.getUniqueId());
        if (type == null) return "`" + p.getName() + "` doesn't have a star equipped";
        Star star = active(p);
        if (star == null) return "`" + p.getName() + "`'s star is dead. It needs stardust";
        if (p.isDead() || p.getGameMode() == GameMode.SPECTATOR || plugin.animation().isRunning(p.getUniqueId())) {
            return "`" + p.getName() + "` can't do that right now";
        }
        star.enterFlow(p, now());
        show(p);
        return null;
    }

    /** For /astral rcd: every ability is ready again. */
    public void clearCooldowns(Player p) {
        cooldowns.clear(p.getUniqueId());
        show(p);
    }

    /** Seconds left, 0 for ready, or one of the states in {@link Glyphs}. */
    private int time(UUID id, StarType type, Ability ability) {
        if (plugin.data().dust(id) == 0) return Glyphs.NO_DUST;
        return stars.get(type).active(id, ability, now()) ? Glyphs.ACTIVE : cooldowns.secondsLeft(id, type, ability);
    }

    private static Component label(int state) {
        return Component.text(plain(state), Glyphs.color(state));
    }

    static String plain(int seconds) {
        if (seconds == Glyphs.ACTIVE) return "Active";
        return seconds < 0 ? "---" : seconds == 0 ? "Ready" : seconds + "s";
    }

    private int now() {
        return plugin.getServer().getCurrentTick();
    }

    public void shutdown() {
        plugin.getServer().getOnlinePlayers().forEach(this::reset);
        stars.values().forEach(Star::shutdown);
        scorch.shutdown();
    }
}
