package apieced.astralsmp;

import net.kyori.adventure.text.Component;
import org.bukkit.*;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import java.util.*;

/** Void star: every third clean hit curses, and the bar it fills pays for the abilities. */
public class VoidStar implements Star {
    // These must match art.py in pack-builder
    static final int BAR = 0xE400, LEVELS = 50, PHASES = 4;
    private static final double SWARM_RANGE = 10;
    private static final int[] FIELD = {120, 90, 70}, COSMIC = {170, 140, 110}, BLACK_HOLE = {230, 190, 150};

    private final AstralPlugin plugin;
    private final Combat combat;
    private final VoidFx fx;
    private final Shadows shadows;
    private final Domain domain;
    private final Map<UUID, Rider> riders = new HashMap<>();

    private static class Rider {
        final VoidMeter meter = new VoidMeter();
        int hits;
    }

    public VoidStar(AstralPlugin plugin, Combat combat, VoidFx fx) {
        this.plugin = plugin;
        this.combat = combat;
        this.fx = fx;
        this.shadows = new Shadows(plugin, combat, fx, this::reward);
        this.domain = new Domain(plugin, shadows);
        plugin.getServer().getPluginManager().registerEvents(shadows, plugin);
        plugin.getServer().getPluginManager().registerEvents(domain, plugin);
    }

    public Shadows shadows() {
        return shadows;
    }

    private Rider rider(UUID id) {
        return riders.computeIfAbsent(id, k -> new Rider());
    }

    @Override
    public boolean active(UUID id, Ability ability, int now) {
        return switch (ability) {
            case PRIMARY -> shadows.swarming(id);
            case SECONDARY -> shadows.bursting(id);
            case TERTIARY -> domain.isOpen(id);
        };
    }

    private void fill(UUID id, double amount) {
        VoidMeter meter = rider(id).meter;
        int before = meter.tier();
        meter.add(amount);
        Player p = plugin.getServer().getPlayer(id);
        if (p == null) return;
        p.playSound(p.getLocation(), Sound.BLOCK_SCULK_CHARGE, 0.6f, (float) (0.7 + meter.value()));
        if (meter.tier() > before && meter.tier() < 3) { // the next stage of the burst is ready
            p.playSound(p.getLocation(), Sound.BLOCK_RESPAWN_ANCHOR_CHARGE, 0.8f, 0.6f + meter.tier() * 0.2f);
        } else if (meter.tier() > before) {
            p.sendMessage(Text.star(StarType.VOID, "✦", "The void is full"));
            p.playSound(p.getLocation(), Sound.ENTITY_WARDEN_ROAR, 0.5f, 1.6f);
            p.playSound(p.getLocation(), Sound.BLOCK_END_PORTAL_SPAWN, 0.4f, 1.8f);
        }
    }

    /** A wisp was destroyed: its sender is paid for it. */
    private void reward(UUID owner) {
        if (riders.containsKey(owner)) fill(owner, 0.10);
    }

    @Override
    public void hit(Player p, LivingEntity victim, int now) {
        Rider rider = rider(p.getUniqueId());
        if (!combat.charged(p, now)) return;
        if (++rider.hits < 3) {
            p.playSound(p.getLocation(), Sound.BLOCK_SCULK_SENSOR_CLICKING, 0.7f, 0.6f + rider.hits * 0.3f);
            return;
        }
        rider.hits = 0;
        fx.curse(victim);
        fill(p.getUniqueId(), victim instanceof Player ? 0.10 : 0.02);
    }

    @Override
    public void damaged(Player p, UUID attacker, int now) {
        rider(p.getUniqueId()).hits = 0;
    }

    @Override
    public void tickPlayer(Player p, int now) {
        VoidMeter meter = rider(p.getUniqueId()).meter;
        meter.tick();
        if (meter.tier() == 3 && now % 4 == 0 && !p.isInvisible()) {
            p.getWorld().spawnParticle(Particle.REVERSE_PORTAL, p.getLocation().add(0, 1, 0), 6, 0.35, 0.6, 0.35, 0.02);
        }
    }

    @Override
    public void tick(int now) {
        shadows.tick(now);
        domain.tick(now);
        fx.tick(now);
    }

    /** The player within 10 blocks who is closest to where the caster is looking. */
    private Player target(Player caster) {
        Vector look = caster.getEyeLocation().getDirection();
        Player best = null;
        double closest = Double.MAX_VALUE;
        for (Player p : caster.getWorld().getPlayers()) {
            if (p.equals(caster) || !Combat.targetable(p)
                    || p.getLocation().distanceSquared(caster.getLocation()) > SWARM_RANGE * SWARM_RANGE) continue;
            Vector to = p.getEyeLocation().subtract(caster.getEyeLocation()).toVector();
            double angle = to.lengthSquared() < 0.01 ? 0 : look.angle(to);
            if (angle < closest) {
                closest = angle;
                best = p;
            }
        }
        return best;
    }

    @Override
    public String blocked(Player p, Ability ability) {
        int tier = rider(p.getUniqueId()).meter.tier();
        return switch (ability) {
            case PRIMARY -> target(p) == null ? "No player within 10 blocks" : null;
            case SECONDARY -> tier == 0 ? "Your bar needs to be at least 30%" : null;
            case TERTIARY -> tier < 3 ? "Your bar needs to be full"
                    : domain.tooClose(p.getLocation()) ? "Another domain is too close" : null;
        };
    }

    /** The secondary costs more, and takes longer to come back, the fuller the bar is. */
    @Override
    public int cooldownSeconds(Player p, Ability ability, int normal) {
        if (ability != Ability.SECONDARY) return normal;
        int state = plugin.data().state(p.getUniqueId()).ordinal() - 1;
        int tier = rider(p.getUniqueId()).meter.tier();
        return (tier == 3 ? BLACK_HOLE : tier == 2 ? COSMIC : FIELD)[state];
    }

    @Override
    public void use(Player p, Ability ability) {
        VoidMeter meter = rider(p.getUniqueId()).meter;
        switch (ability) {
            case PRIMARY -> shadows.swarm(p, target(p));
            case SECONDARY -> {
                switch (meter.tier()) {
                    case 3 -> {
                        shadows.blackHole(p);
                        meter.spend(1);
                    }
                    case 2 -> {
                        shadows.cosmicForce(p);
                        meter.spend(0.65);
                    }
                    default -> {
                        shadows.field(p, 80, true);
                        meter.spend(0.30);
                    }
                }
            }
            case TERTIARY -> {
                domain.open(p);
                meter.spend(1);
            }
        }
    }

    @Override
    public void reset(Player p) {
        riders.remove(p.getUniqueId());
        shadows.forget(p);
        domain.closeOwnedBy(p.getUniqueId());
        fx.clear(p);
    }

    @Override
    public boolean inFlow(UUID id) {
        return false;
    }

    @Override
    public boolean barChanged(UUID id, int now) {
        Rider rider = riders.get(id);
        return now % 3 == 0 || rider != null && rider.meter.shown() != rider.meter.value();
    }

    @Override
    public Component bar(UUID id, int now) {
        VoidMeter meter = rider(id).meter;
        int level = (int) Math.round(meter.shown() * LEVELS);
        int index = meter.draining() ? (LEVELS + 1) * PHASES + level : level * PHASES + now / 3 % PHASES;
        return Glyphs.image(BAR + index);
    }

    @Override
    public String plainBar(UUID id, int now) {
        return "◉ " + Math.round(rider(id).meter.shown() * 100) + "%";
    }

    @Override
    public void shutdown() {
        domain.shutdown();
        shadows.shutdown();
        fx.shutdown();
    }
}
