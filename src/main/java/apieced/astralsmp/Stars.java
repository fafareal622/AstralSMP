package apieced.astralsmp;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.GameMode;
import org.bukkit.Sound;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import java.util.EnumMap;
import java.util.Map;
import java.util.UUID;

/** Passes what happens to each player on to their star, and keeps the action bar up to date. */
public class Stars {
    private final AstralPlugin plugin;
    private final Cooldowns cooldowns = new Cooldowns();
    private final Map<StarType, Star> stars = new EnumMap<>(StarType.class);
    private final VelocityStar velocity;
    private final VoidStar voidStar;
    private final Flourish flourish;

    public Stars(AstralPlugin plugin) {
        this.plugin = plugin;
        Combat combat = plugin.combat();
        velocity = new VelocityStar(plugin, combat, cooldowns);
        stars.put(StarType.OCEAN, new OceanStar(plugin, combat, velocity::isDodging));
        stars.put(StarType.VELOCITY, velocity);
        VoidFx fx = new VoidFx(plugin);
        voidStar = new VoidStar(plugin, combat, fx);
        stars.put(StarType.VOID, voidStar);
        flourish = new Flourish(fx);
    }

    /** The star this player can use right now, or null. */
    private Star active(Player p) {
        StarType type = plugin.data().powered(p.getUniqueId());
        return type == null ? null : stars.get(type);
    }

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
        if (voidStar.shadows().isFrozen(p)) return;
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

    /** Supersonic Instinct: whether this player just avoided a hit. */
    public boolean dodge(Player p) {
        return velocity.dodge(p, now());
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
            p.sendMessage(Text.star(ready.star(), "✔", ready.star().abilityName(ready.ability()) + " is ready"));
            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_CHIME, 0.6f, 1.6f);
            p.playSound(p.getLocation(), switch (ready.star()) {
                case OCEAN -> Sound.BLOCK_CONDUIT_ACTIVATE;
                case VELOCITY -> Sound.BLOCK_BEACON_POWER_SELECT;
                case VOID -> Sound.BLOCK_RESPAWN_ANCHOR_CHARGE;
            }, 0.4f, 1.6f);
        }
        stars.values().forEach(star -> star.tick(now));
        flourish.tick();
        for (Player p : plugin.getServer().getOnlinePlayers()) {
            StarType type = plugin.data().type(p.getUniqueId());
            if (type == null) continue;
            plugin.combat().sample(p);
            Star star = stars.get(type);
            if (plugin.data().powered(p.getUniqueId()) != null && !p.isDead()) star.tickPlayer(p, now);
            if (now % 10 == 0 || star.barChanged(p.getUniqueId(), now)) show(p);
        }
    }

    public void show(Player p) {
        UUID id = p.getUniqueId();
        StarType type = plugin.data().type(id);
        if (type == null || plugin.animation().isRunning(id)) return;
        Star star = stars.get(type);
        int primary = time(id, type, Ability.PRIMARY), secondary = time(id, type, Ability.SECONDARY);
        boolean third = type.has(Ability.TERTIARY);
        int tertiary = third ? time(id, type, Ability.TERTIARY) : 0;
        if (plugin.settings().resourcePack()
                && Math.max(tertiary, Math.max(primary, secondary)) <= Glyphs.TIMER_LIMIT) {
            p.sendActionBar(Component.empty().append(star.bar(id, now())).append(third
                    ? Glyphs.cooldowns(type, primary, secondary, tertiary)
                    : Glyphs.cooldowns(type, primary, secondary)));
        } else {
            // timer images stop at 600 seconds, so anything longer is shown as text
            TextComponent.Builder text = Component.text().append(label(primary))
                    .append(Component.text("  " + star.plainBar(id, now()) + "  ", TextColor.color(type.main)))
                    .append(label(secondary));
            if (third) text.append(Component.text("  ")).append(label(tertiary));
            p.sendActionBar(text.build());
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
    }
}
