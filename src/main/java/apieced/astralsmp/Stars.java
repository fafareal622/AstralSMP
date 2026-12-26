package apieced.astralsmp;

import net.kyori.adventure.text.Component;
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

    public Stars(AstralPlugin plugin) {
        this.plugin = plugin;
        Combat combat = plugin.combat();
        velocity = new VelocityStar(plugin, combat, cooldowns);
        stars.put(StarType.OCEAN, new OceanStar(plugin, combat, velocity::isDodging));
        stars.put(StarType.VELOCITY, velocity);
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
        if (cooldowns.secondsLeft(id, type, ability) > 0) {
            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 1f, 0.7f);
            return;
        }
        int seconds = type.cooldown(ability, plugin.data().state(id));
        cooldowns.start(id, type, ability, seconds);
        p.sendMessage(Text.star(type, "»", type.abilityName(ability) + " used · " + seconds + "s cooldown"));
        stars.get(type).use(p, ability);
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
        }
        stars.values().forEach(star -> star.tick(now));
        for (Player p : plugin.getServer().getOnlinePlayers()) {
            StarType type = plugin.data().type(p.getUniqueId());
            if (type == null) continue;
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
        if (plugin.settings().resourcePack() && Math.max(primary, secondary) < Glyphs.TIMER_LIMIT) {
            p.sendActionBar(Component.empty().append(star.bar(id, now()))
                    .append(Glyphs.cooldowns(type, primary, secondary)));
        } else {
            p.sendActionBar(Component.text(plain(primary) + "  " + star.plainBar(id, now()) + "  " + plain(secondary),
                    TextColor.color(type.main)));
        }
    }

    /** Zero means ready, negative means the star has no dust. */
    private int time(UUID id, StarType type, Ability ability) {
        return plugin.data().dust(id) == 0 ? -1 : cooldowns.secondsLeft(id, type, ability);
    }

    static String plain(int seconds) {
        if (seconds < 0) return "---";
        if (seconds == 0) return Text.smallCaps("ready");
        return seconds / 60 + ":" + (seconds % 60 < 10 ? "0" : "") + seconds % 60;
    }

    private int now() {
        return plugin.getServer().getCurrentTick();
    }

    public void shutdown() {
        plugin.getServer().getOnlinePlayers().forEach(this::reset);
        stars.values().forEach(Star::shutdown);
    }
}
