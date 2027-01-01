package apieced.astralsmp;

import net.kyori.adventure.text.Component;
import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Lightable;
import org.bukkit.damage.DamageType;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.inventory.EquipmentSlotGroup;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Predicate;

/** Ocean star: combos into a flow state that drowns, Water Vortex, Hot Bath and Fishies. */
public class OceanStar implements Star {
    private static final int MOB_STAGES = 2, PLAYER_STAGES = 3; // half stages
    private static final int DROWN_TICKS = 60, VORTEX_TICKS = 60;
    private static final double VORTEX_RADIUS = 2.5, VORTEX_HEIGHT = 7, BATH_RADIUS = 3.5;
    private static final Color DEEP = Color.fromRGB(0x12477F), SEA = Color.fromRGB(0x2E8FE0),
            SKY = Color.fromRGB(0x45C8F5), FOAM = Color.fromRGB(0x8EF0FF);

    private final AstralPlugin plugin;
    private final Combat combat;
    private final Scorch scorch;
    private final Fishies fishies;
    private final Predicate<LivingEntity> dodging;
    private final AttributeModifier aqua;
    private final Map<UUID, Combo> combos = new HashMap<>();
    private final Map<UUID, Drown> drowning = new HashMap<>();
    private final List<Vortex> vortices = new ArrayList<>();
    private final List<Bath> baths = new ArrayList<>();

    private static class Drown {
        int ticks, left;
        UUID culprit;
    }

    private static class Vortex {
        final UUID owner;
        final Location center;
        int age;
        final Map<UUID, Integer> lastHit = new HashMap<>();

        Vortex(UUID owner, Location center) {
            this.owner = owner;
            this.center = center;
        }
    }

    private static class Bath {
        final UUID owner;
        Location center; // wherever the owner is
        int age;

        Bath(UUID owner, Location center) {
            this.owner = owner;
            this.center = center;
        }
    }

    public OceanStar(AstralPlugin plugin, Combat combat, Scorch scorch, Fishies fishies, Predicate<LivingEntity> dodging) {
        this.plugin = plugin;
        this.combat = combat;
        this.scorch = scorch;
        this.fishies = fishies;
        this.dodging = dodging;
        aqua = new AttributeModifier(new NamespacedKey(plugin, "ocean_aqua_affinity"), 4.0,
                AttributeModifier.Operation.MULTIPLY_SCALAR_1, EquipmentSlotGroup.ANY);
    }

    private Combo combo(UUID id) {
        return combos.computeIfAbsent(id, k -> new Combo());
    }

    @Override
    public void use(Player p, Ability ability) {
        switch (ability) {
            case PRIMARY -> startVortex(p);
            case SECONDARY -> startBath(p);
            case TERTIARY -> fishies.summon(p);
        }
    }

    @Override
    public boolean active(UUID id, Ability ability, int now) {
        return switch (ability) {
            case PRIMARY -> vortices.stream().anyMatch(v -> v.owner.equals(id));
            case SECONDARY -> baths.stream().anyMatch(b -> b.owner.equals(id));
            case TERTIARY -> false; // over at once
        };
    }

    @Override
    public void hit(Player p, LivingEntity victim, int now) {
        Combo combo = combo(p.getUniqueId());
        int before = combo.stage();
        // The hit that starts flow doesn't drown too
        if (combo.inFlow()) {
            Drown drown = drowning.computeIfAbsent(victim.getUniqueId(), k -> new Drown());
            if (drown.ticks == 0) {
                victim.getWorld().playSound(victim.getLocation(), Sound.ENTITY_PLAYER_SPLASH_HIGH_SPEED, 0.7f, 1.3f);
                victim.getWorld().playSound(victim.getLocation(), Sound.BLOCK_BUBBLE_COLUMN_WHIRLPOOL_INSIDE, 1f, 0.8f);
            }
            drown.left = DROWN_TICKS;
            drown.culprit = p.getUniqueId();
        } else if (combat.charged(p, now) && combo.hit(victim.getUniqueId(), victim instanceof Player ? PLAYER_STAGES : MOB_STAGES,
                now, plugin.settings().oceanFlowTicks())) {
            announceFlow(p);
        } else if (combo.stage() > before) {
            // the fuller the bar, the higher the note
            float pitch = 0.8f + combo.stage() * 0.1f;
            p.playSound(p.getLocation(), Sound.BLOCK_BUBBLE_COLUMN_BUBBLE_POP, 1f, pitch);
            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BELL, 0.35f, pitch);
        }
        combo.flash(now);
    }

    @Override
    public void enterFlow(Player p, int now) {
        combo(p.getUniqueId()).startFlow(now, plugin.settings().oceanFlowTicks());
        announceFlow(p);
    }

    private static void announceFlow(Player p) {
        p.sendMessage(Text.star(StarType.OCEAN, "≈", "You are in flow state"));
        p.playSound(p.getLocation(), Sound.ITEM_TRIDENT_RIPTIDE_1, 1f, 1.2f);
        p.getWorld().playSound(p.getLocation(), Sound.BLOCK_CONDUIT_ACTIVATE, 1f, 1.4f);
        p.getWorld().playSound(p.getLocation(), Sound.ENTITY_DOLPHIN_PLAY, 0.7f, 1f);
    }

    @Override
    public void damaged(Player p, UUID attacker, int now) {
        if (attacker != null && combo(p.getUniqueId()).struckBy(attacker)) {
            p.playSound(p.getLocation(), Sound.BLOCK_CONDUIT_DEACTIVATE, 0.6f, 1.8f);
        }
    }

    @Override
    public void tickPlayer(Player p, int now) {
        Combo combo = combo(p.getUniqueId());
        if (combo.flowOver(now)) {
            combos.remove(p.getUniqueId());
            p.sendMessage(Text.star(StarType.OCEAN, "≈", "Your flow state has ended"));
            p.playSound(p.getLocation(), Sound.BLOCK_CONDUIT_DEACTIVATE, 0.7f, 1.3f);
        }
        if (now % 20 == 0) passives(p);
        if (combo.inFlow()) flow(p, now);
    }

    @Override
    public void reset(Player p) {
        boolean flowing = inFlow(p.getUniqueId());
        combos.remove(p.getUniqueId());
        drowning.remove(p.getUniqueId());
        AttributeInstance speed = p.getAttribute(Attribute.SUBMERGED_MINING_SPEED);
        if (speed != null) speed.removeModifier(aqua);
        if (flowing) p.sendMessage(Text.star(StarType.OCEAN, "≈", "Your flow state has ended"));
    }

    @Override
    public boolean inFlow(UUID id) {
        Combo combo = combos.get(id);
        return combo != null && combo.inFlow();
    }

    @Override
    public boolean barChanged(UUID id, int now) {
        Combo combo = combos.get(id);
        return combo != null && combo.changed(now);
    }

    @Override
    public Component bar(UUID id, int now) {
        boolean dead = plugin.data().powered(id) == null;
        return Glyphs.image(Glyphs.OCEAN + (dead ? 0 : combo(id).glyph(now)));
    }

    @Override
    public String plainBar(UUID id, int now) {
        Combo combo = combo(id);
        return combo.inFlow() ? "≈ " + Text.smallCaps("flow") + " ≈"
                : "▬".repeat(combo.stage() / 2) + "▭".repeat(Combo.STAGES - combo.stage() / 2);
    }

    @Override
    public void tick(int now) {
        tickDrowning();
        vortices.removeIf(this::tickVortex);
        baths.removeIf(this::tickBath);
    }

    private void passives(Player p) {
        Combat.effect(p, PotionEffectType.WATER_BREATHING, 300, 0);
        AttributeInstance speed = p.getAttribute(Attribute.SUBMERGED_MINING_SPEED);
        if (speed == null) return;
        speed.removeModifier(aqua);
        ItemStack helmet = p.getInventory().getHelmet();
        boolean enchanted = helmet != null && helmet.containsEnchantment(Enchantment.AQUA_AFFINITY);
        if (!enchanted) speed.addTransientModifier(aqua);
    }

    private void flow(Player p, int now) {
        if (now % 10 == 0) {
            Combat.effect(p, PotionEffectType.DOLPHINS_GRACE, 40, 0);
            Combat.effect(p, PotionEffectType.SPEED, 40, 0);
            Combat.effect(p, PotionEffectType.WEAVING, 40, 0);
            Combat.effect(p, PotionEffectType.CONDUIT_POWER, 40, 0);
        }
        if (now % 40 == 0) p.getWorld().playSound(p.getLocation(), Sound.BLOCK_CONDUIT_AMBIENT_SHORT, 0.8f, 1.2f);
        if (now % 2 == 0) {
            World world = p.getWorld();
            Location body = p.getLocation().add(0, 1, 0);
            world.spawnParticle(Particle.DUST, body, 6, 0.3, 0.55, 0.3, new Particle.DustOptions(SKY, 1.1f));
            world.spawnParticle(Particle.FALLING_WATER, body, 4, 0.35, 0.5, 0.35);
            world.spawnParticle(Particle.SPLASH, p.getLocation().add(0, 0.2, 0), 4, 0.3, 0.1, 0.3);
        }
    }

    private void tickDrowning() {
        // Loop over a copy: a death from drowning removes its entry while we're looping
        for (var entry : List.copyOf(drowning.entrySet())) {
            Drown d = entry.getValue();
            if (!(Bukkit.getEntity(entry.getKey()) instanceof LivingEntity e) || e.isDead()) {
                drowning.remove(entry.getKey());
                continue;
            }
            d.ticks++;
            d.left--;
            if (d.ticks % 3 == 0) {
                Location head = e.getEyeLocation();
                e.getWorld().spawnParticle(Particle.BUBBLE_POP, head, 8, 0.25, 0.3, 0.25, 0.02);
                e.getWorld().spawnParticle(Particle.DRIPPING_WATER, head, 5, 0.3, 0.4, 0.3);
                e.getWorld().spawnParticle(Particle.DUST, head, 4, 0.3, 0.3, 0.3, new Particle.DustOptions(DEEP, 1.4f));
            }
            if (e instanceof Player victim) {
                victim.setRemainingAir(0);
                if (d.ticks % 10 == 5) victim.playSound(victim.getLocation(), Sound.BLOCK_BUBBLE_COLUMN_UPWARDS_INSIDE, 0.7f, 0.7f);
            }
            if (d.ticks % 20 == 0) {
                combat.hurt(e, null, d.culprit, plugin.settings().drownDamage(), DamageType.DROWN, Blow.DROWNING);
                e.getWorld().playSound(e.getLocation(), Sound.ENTITY_PLAYER_HURT_DROWN, 1f, 1f);
            }
            if (d.left <= 0) drowning.remove(entry.getKey());
        }
    }

    private void startVortex(Player p) {
        Vector forward = p.getLocation().getDirection().setY(0);
        if (forward.lengthSquared() < 0.01) { // looking straight up or down
            double yaw = Math.toRadians(p.getLocation().getYaw());
            forward = new Vector(-Math.sin(yaw), 0, Math.cos(yaw));
        }
        // The near edge of the 5x5 starts 2 blocks in front
        Location center = p.getLocation().add(forward.normalize().multiply(2 + VORTEX_RADIUS));
        vortices.add(new Vortex(p.getUniqueId(), center));
        World world = p.getWorld();
        world.spawnParticle(Particle.SPLASH, center, 120, 1.2, 0.3, 1.2);
        world.spawnParticle(Particle.BUBBLE_POP, center, 40, 1.0, 0.3, 1.0, 0.1);
        world.playSound(center, Sound.ITEM_TRIDENT_RIPTIDE_3, 1f, 0.7f);
        world.playSound(center, Sound.BLOCK_CONDUIT_ACTIVATE, 1f, 0.8f);
        world.playSound(center, Sound.ENTITY_PLAYER_SPLASH_HIGH_SPEED, 1f, 0.6f);
    }

    /** Returns true when the vortex has finished. */
    private boolean tickVortex(Vortex v) {
        Player owner = Bukkit.getPlayer(v.owner);
        if (owner == null || v.age >= VORTEX_TICKS) {
            burst(v.center);
            return true;
        }
        drawVortex(v);
        World world = v.center.getWorld();
        if (v.age % 12 == 0) world.playSound(v.center, Sound.BLOCK_BUBBLE_COLUMN_WHIRLPOOL_INSIDE, 2f, 1f);
        // the roar climbs as it spins
        if (v.age % 20 == 10) world.playSound(v.center, Sound.ITEM_TRIDENT_RIPTIDE_2, 0.6f, 0.7f + v.age / 100f);
        if (v.age % 5 == 0) world.playSound(v.center, Sound.BLOCK_AMETHYST_CLUSTER_STEP, 0.8f, 1.2f + v.age / 100f);

        BoundingBox area = BoundingBox.of(v.center, VORTEX_RADIUS, 0, VORTEX_RADIUS)
                .expand(0, 1, 0, 0, VORTEX_HEIGHT, 0);
        for (var entity : world.getNearbyEntities(area)) {
            if (!(entity instanceof LivingEntity e) || e.getUniqueId().equals(v.owner)
                    || v.owner.equals(fishies.owner(e)) || !Combat.targetable(e)) continue;
            boolean dodges = dodging.test(e);
            if (!dodges) pull(v, e);
            if (v.age - v.lastHit.getOrDefault(e.getUniqueId(), -20) >= 20) {
                v.lastHit.put(e.getUniqueId(), v.age);
                // starving ignores armour and Protection
                combat.hurt(e, owner, plugin.settings().vortexDamage(), DamageType.STARVE, Blow.WATER_VORTEX);
                if (dodges) continue;
                world.playSound(e.getLocation(), Sound.ITEM_TRIDENT_HIT, 0.8f, 0.8f);
                world.playSound(e.getLocation(), Sound.ENTITY_PLAYER_SPLASH, 0.7f, 1.2f);
                Combat.effect(e, PotionEffectType.SLOWNESS, 140, 0);
                Combat.effect(e, PotionEffectType.MINING_FATIGUE, 200, 0);
            }
        }
        v.age++;
        return false;
    }

    private void pull(Vortex v, LivingEntity e) {
        Vector in = v.center.toVector().subtract(e.getLocation().toVector()).setY(0);
        double distance = in.length();
        double fall = Math.min(e.getVelocity().getY(), 0.05);
        Vector pull = new Vector();
        if (distance > 0.2) {
            in.multiply(1 / distance);
            Vector around = new Vector(-in.getZ(), 0, in.getX()).multiply(0.25 * Math.min(1, distance));
            pull = in.multiply(Math.min(0.14, distance * 0.1)).add(around);
        }
        e.setVelocity(pull.setY(fall));
    }

    /** A water tornado: it shoots up out of the ground, wide at the top, with a bright core and a crown of foam. */
    private void drawVortex(Vortex v) {
        World world = v.center.getWorld();
        double height = VORTEX_HEIGHT * Math.min(1, (v.age + 1) / 10.0);
        double spin = v.age * 0.45;

        // three sheets of water, dark at the bottom and pale at the top
        for (double y = 0; y <= height; y += 0.35) {
            double part = y / VORTEX_HEIGHT;
            Particle.DustTransition water = new Particle.DustTransition(
                    fade(DEEP, SKY, part), fade(SEA, FOAM, part), (float) (1.1 + part * 0.9));
            for (int arm = 0; arm < 3; arm++) {
                double a = spin + arm * Math.PI * 2 / 3 + y * 0.9;
                world.spawnParticle(Particle.DUST_COLOR_TRANSITION, around(v.center, a, funnel(part), y), 1, water);
            }
        }
        if (v.age % 2 == 0) {
            // a pale double helix inside, turning the other way
            Particle.DustOptions pale = new Particle.DustOptions(Color.fromRGB(0xE8FCFF), 0.9f);
            for (double y = 0; y <= height; y += 0.5) {
                for (int arm = 0; arm < 2; arm++) {
                    double a = -spin * 1.4 + arm * Math.PI - y * 1.2;
                    world.spawnParticle(Particle.DUST, around(v.center, a, funnel(y / VORTEX_HEIGHT) * 0.45, y), 1, pale);
                }
            }
            // ripples running out along the ground
            double ripple = 0.4 + v.age % 14 / 14.0 * (VORTEX_RADIUS + 0.6);
            for (int i = 0; i < 20; i++) {
                world.spawnParticle(Particle.DUST, around(v.center, i * Math.PI / 10, ripple, 0.1), 1,
                        new Particle.DustOptions(FOAM, 1f));
            }
        }
        sparkle(v, height, spin);
        // crown of foam, throwing drops outwards
        double top = funnel(height / VORTEX_HEIGHT);
        for (int i = 0; i < 8; i++) {
            double a = spin * 1.2 + i * Math.PI / 4;
            Location edge = around(v.center, a, top, height);
            world.spawnParticle(Particle.SPLASH, edge, 3, 0.2, 0.1, 0.2);
            if (i % 4 == v.age % 4) {
                world.spawnParticle(Particle.CLOUD, edge, 0, -Math.sin(a), 0.3, Math.cos(a), 0.15);
            }
        }
        world.spawnParticle(Particle.BUBBLE_COLUMN_UP, v.center, 6, 0.3, 0.2, 0.3, 0.1);
        world.spawnParticle(Particle.FALLING_WATER, v.center.clone().add(0, height * 0.6, 0), 8, 1.0, height * 0.3, 1.0);
        world.spawnParticle(Particle.SPLASH, v.center, 15, 0.8, 0.2, 0.8);
    }

    /** Glints caught in the water, two bright ones climbing the funnel, and sparks thrown off the top. */
    private static void sparkle(Vortex v, double height, double spin) {
        World world = v.center.getWorld();
        var random = ThreadLocalRandom.current();
        for (int i = 0; i < 6; i++) {
            double y = random.nextDouble() * height;
            Location glint = around(v.center, random.nextDouble() * Math.PI * 2, funnel(y / VORTEX_HEIGHT) + 0.1, y);
            world.spawnParticle(i % 2 == 0 ? Particle.WAX_OFF : Particle.GLOW, glint, 1, 0, 0, 0, 0);
        }
        for (int i = 0; i < 2; i++) {
            double y = (v.age * 0.3 + i * VORTEX_HEIGHT / 2) % VORTEX_HEIGHT;
            if (y > height) continue;
            world.spawnParticle(Particle.END_ROD, around(v.center, spin * 1.5 + i * Math.PI, funnel(y / VORTEX_HEIGHT) + 0.2, y), 1, 0, 0, 0, 0);
        }
        if (v.age % 3 == 0) {
            double a = random.nextDouble() * Math.PI * 2;
            world.spawnParticle(Particle.FIREWORK, around(v.center, a, funnel(height / VORTEX_HEIGHT), height), 0,
                    Math.cos(a), 0.6, Math.sin(a), 0.15);
        }
    }

    private void burst(Location center) {
        World world = center.getWorld();
        world.spawnParticle(Particle.END_ROD, center.clone().add(0, VORTEX_HEIGHT * 0.5, 0), 40, 1, 2, 1, 0.12);
        world.spawnParticle(Particle.FIREWORK, center.clone().add(0, VORTEX_HEIGHT * 0.5, 0), 40, 1, 2, 1, 0.15);
        for (int i = 0; i < 24; i++) {
            double a = i * Math.PI / 12;
            world.spawnParticle(Particle.CLOUD, around(center, a, 0.6, VORTEX_HEIGHT * 0.5), 0,
                    Math.cos(a), 0.1, Math.sin(a), 0.35);
        }
        world.spawnParticle(Particle.SPLASH, center.clone().add(0, 2, 0), 150, 1.5, 2, 1.5);
        world.playSound(center, Sound.ENTITY_GENERIC_SPLASH, 1.2f, 0.7f);
        world.playSound(center, Sound.BLOCK_CONDUIT_DEACTIVATE, 1f, 0.8f);
    }

    /** Radius of the tornado, from 0 at the bottom to 1 at the top. */
    private static double funnel(double part) {
        return 0.45 + Math.pow(part, 1.3) * (VORTEX_RADIUS + 0.3);
    }

    private static Location around(Location center, double angle, double radius, double up) {
        return center.clone().add(Math.cos(angle) * radius, up, Math.sin(angle) * radius);
    }

    private static Color fade(Color from, Color to, double t) {
        double part = Math.clamp(t, 0, 1);
        return Color.fromRGB(
                (int) (from.getRed() + (to.getRed() - from.getRed()) * part),
                (int) (from.getGreen() + (to.getGreen() - from.getGreen()) * part),
                (int) (from.getBlue() + (to.getBlue() - from.getBlue()) * part));
    }

    private void startBath(Player p) {
        baths.add(new Bath(p.getUniqueId(), p.getLocation()));
        p.getWorld().playSound(p.getLocation(), Sound.ENTITY_GENERIC_SPLASH, 1f, 0.8f);
        p.getWorld().playSound(p.getLocation(), Sound.ITEM_BUCKET_EMPTY, 1f, 0.7f);
        p.getWorld().playSound(p.getLocation(), Sound.BLOCK_FIRE_EXTINGUISH, 0.5f, 0.7f); // steam
    }

    private boolean tickBath(Bath b) {
        Player owner = Bukkit.getPlayer(b.owner);
        if (owner != null && !owner.isDead()) b.center = owner.getLocation();
        World pool = b.center.getWorld();
        if (owner == null || owner.isDead() || b.age >= plugin.settings().bathTicks()) {
            pool.playSound(b.center, Sound.ITEM_BUCKET_FILL, 1f, 0.7f);
            pool.playSound(b.center, Sound.BLOCK_FIRE_EXTINGUISH, 0.4f, 1.3f);
            return true;
        }
        if (b.age % 40 == 20) pool.playSound(b.center, Sound.BLOCK_LAVA_POP, 0.8f, 0.8f);
        if (b.age % 60 == 30) pool.playSound(b.center, Sound.BLOCK_FIRE_EXTINGUISH, 0.2f, 0.6f);
        if (b.age % 2 == 0) drawBath(b);
        if (b.age % 5 == 0) douse(b, owner);
        // Fire immunity for the owner and trusted players while they stand in the water
        if (b.age % 4 == 0) {
            Set<UUID> friends = plugin.data().trusted(b.owner);
            for (Player p : b.center.getWorld().getPlayers()) {
                boolean friend = p.getUniqueId().equals(b.owner) || friends.contains(p.getUniqueId());
                if (!friend || !inBath(b, p.getLocation()) || !Combat.targetable(p)) continue;
                Combat.effect(p, PotionEffectType.FIRE_RESISTANCE, 20, 0);
                p.setFireTicks(0);
            }
        }
        if (b.age % 20 == 0) {
            Set<UUID> trusted = plugin.data().trusted(b.owner);
            for (Player p : List.copyOf(b.center.getWorld().getPlayers())) {
                if (!inBath(b, p.getLocation()) || !Combat.targetable(p)) continue;
                if (p.getUniqueId().equals(b.owner) || trusted.contains(p.getUniqueId())) {
                    Combat.effect(p, PotionEffectType.DOLPHINS_GRACE, 60, 0);
                    Combat.effect(p, PotionEffectType.WEAVING, 60, 0);
                    // Re-applying regeneration too often would make it heal faster than normal
                    PotionEffect regen = p.getPotionEffect(PotionEffectType.REGENERATION);
                    if (regen == null || regen.getDuration() <= 20) {
                        Combat.effect(p, PotionEffectType.REGENERATION, 100, 0);
                        p.playSound(p.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.8f, 1.3f);
                    }
                } else {
                    // Sonic boom damage ignores armour and protection
                    combat.hurt(p, owner, plugin.settings().bathDamage(), DamageType.SONIC_BOOM, Blow.HOT_BATH);
                    pool.playSound(p.getLocation(), Sound.ENTITY_PLAYER_HURT_ON_FIRE, 0.7f, 1f);
                }
            }
        }
        b.age++;
        return false;
    }

    /** Puts out every fire the bath touches, on blocks or on anyone, and turns lava into obsidian. */
    private void douse(Bath b, Player owner) {
        World world = b.center.getWorld();
        for (var entity : world.getNearbyEntities(b.center, BATH_RADIUS, 2.5, BATH_RADIUS)) {
            if (!(entity instanceof LivingEntity e) || !inBath(b, e.getLocation())) continue;
            if (e.getFireTicks() > 0) e.setFireTicks(0);
            scorch.putOut(e);
        }
        Block middle = b.center.getBlock();
        int reach = (int) Math.ceil(BATH_RADIUS);
        boolean hissed = false;
        for (int x = -reach; x <= reach; x++) {
            for (int z = -reach; z <= reach; z++) {
                for (int y = -2; y <= 2; y++) {
                    Block block = middle.getRelative(x, y, z);
                    BlockData after = doused(block);
                    if (after == null || Math.hypot(block.getX() + 0.5 - b.center.getX(),
                            block.getZ() + 0.5 - b.center.getZ()) > BATH_RADIUS + 0.5) continue;
                    // lets protected areas refuse
                    if (!new EntityChangeBlockEvent(owner, block, after).callEvent()) continue;
                    block.setBlockData(after);
                    world.spawnParticle(Particle.CLOUD, block.getLocation().add(0.5, 0.8, 0.5), 4, 0.3, 0.2, 0.3, 0.03);
                    hissed = true;
                }
            }
        }
        if (hissed) world.playSound(b.center, Sound.BLOCK_FIRE_EXTINGUISH, 0.8f, 1f);
    }

    /** What water leaves behind here, or null if there is nothing burning. */
    private static BlockData doused(Block block) {
        Material type = block.getType();
        if (type == Material.LAVA) return Material.OBSIDIAN.createBlockData();
        if (type == Material.FIRE || type == Material.SOUL_FIRE) return Material.AIR.createBlockData();
        if (Tag.CAMPFIRES.isTagged(type) && block.getBlockData() instanceof Lightable fire && fire.isLit()) {
            fire.setLit(false);
            return fire;
        }
        return null;
    }

    private static boolean inBath(Bath b, Location at) {
        double dx = at.getX() - b.center.getX(), dy = at.getY() - b.center.getY(), dz = at.getZ() - b.center.getZ();
        return dx * dx + dz * dz <= BATH_RADIUS * BATH_RADIUS && dy >= -1.5 && dy <= 2.5;
    }

    private static void drawBath(Bath b) {
        World world = b.center.getWorld();
        for (int i = 0; i < 48; i++) {
            world.spawnParticle(Particle.DUST, around(b.center, i * Math.PI / 24 + b.age * 0.03, BATH_RADIUS, 0.15), 1,
                    new Particle.DustOptions(SKY, 1.4f));
        }
        var random = ThreadLocalRandom.current();
        for (int i = 0; i < 14; i++) {
            Location spot = around(b.center, random.nextDouble() * Math.PI * 2,
                    Math.sqrt(random.nextDouble()) * BATH_RADIUS, 0.1);
            world.spawnParticle(Particle.SPLASH, spot, 3, 0.15, 0, 0.15);
            if (i < 3) world.spawnParticle(Particle.CLOUD, spot, 0, 0, 1, 0, 0.04); // steam
        }
    }
}
