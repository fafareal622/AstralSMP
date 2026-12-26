package apieced.astralsmp;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.damage.DamageSource;
import org.bukkit.damage.DamageType;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.inventory.EquipmentSlotGroup;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;
import java.util.*;

/** Ocean star: passives, flow state, drowning hits, Water Vortex and Hot Bath. */
public class OceanStar implements Listener {
    public static final String VORTEX = "vortex", BATH = "bath";
    // Cooldown seconds by stardust: index 1 damaged, 2 lighted, 3 shining
    private static final int[] VORTEX_COOLDOWN = {0, 150, 105, 75};
    private static final int[] BATH_COOLDOWN = {0, 105, 80, 60};
    private static final double VORTEX_RADIUS = 2.5, BATH_RADIUS = 3.5;

    private final AstralPlugin plugin;
    private final NamespacedKey aquaKey;
    private final Map<UUID, Drown> drowning = new HashMap<>();
    private final List<Vortex> vortices = new ArrayList<>();
    private final List<Bath> baths = new ArrayList<>();
    private final Random random = new Random();
    private boolean abilityDamage;

    private static class Drown {
        int ticks, left;
    }

    private static class Vortex {
        UUID owner;
        Location center;
        int age;
        final Map<UUID, Integer> lastHit = new HashMap<>();
    }

    private static class Bath {
        UUID owner;
        Location center;
        int age;
    }

    public OceanStar(AstralPlugin plugin) {
        this.plugin = plugin;
        this.aquaKey = new NamespacedKey(plugin, "ocean_aqua_affinity");
    }

    /** True while an ability is dealing damage, so it isn't counted as a combo hit. */
    public boolean abilityDamage() {
        return abilityDamage;
    }

    private boolean isOcean(Player p) {
        return plugin.data().type(p.getUniqueId()) == StarType.OCEAN && plugin.data().dust(p.getUniqueId()) > 0;
    }

    @EventHandler
    public void onSwap(PlayerSwapHandItemsEvent event) {
        Player p = event.getPlayer();
        if (!isOcean(p)) return; // a dying or unequipped star swaps hands as normal
        event.setCancelled(true);
        use(p, p.isSneaking() ? BATH : VORTEX);
    }

    public void use(Player p, String ability) {
        UUID id = p.getUniqueId();
        if (!isOcean(p) || p.isDead() || p.getGameMode() == GameMode.SPECTATOR) {
            p.sendMessage(Component.text("You can't use that right now.", NamedTextColor.RED));
            return;
        }
        if (plugin.cooldowns().secondsLeft(id, ability) > 0) {
            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 1f, 0.7f);
            return;
        }
        int dust = plugin.data().dust(id);
        if (ability.equals(VORTEX)) {
            Vortex v = new Vortex();
            v.owner = id;
            Vector forward = p.getLocation().getDirection().setY(0);
            if (forward.lengthSquared() < 0.01) { // looking straight up or down
                double yaw = Math.toRadians(p.getLocation().getYaw());
                forward = new Vector(-Math.sin(yaw), 0, Math.cos(yaw));
            }
            // The near edge of the 5x5 starts 2 blocks in front
            v.center = p.getLocation().add(forward.normalize().multiply(2 + VORTEX_RADIUS));
            vortices.add(v);
            plugin.cooldowns().start(id, VORTEX, VORTEX_COOLDOWN[dust]);
            p.getWorld().playSound(v.center, Sound.ITEM_TRIDENT_RIPTIDE_3, 1f, 0.7f);
        } else {
            Bath b = new Bath();
            b.owner = id;
            b.center = p.getLocation();
            baths.add(b);
            plugin.cooldowns().start(id, BATH, BATH_COOLDOWN[dust]);
            p.getWorld().playSound(b.center, Sound.ENTITY_GENERIC_SPLASH, 1f, 0.8f);
        }
        plugin.bar().show(p);
    }

    /** A hit landed during flow state: the target drowns for 3 seconds. */
    public void drown(LivingEntity victim) {
        Drown d = drowning.computeIfAbsent(victim.getUniqueId(), k -> new Drown());
        d.left = 60;
    }

    public void stopDrowning(UUID victim) {
        drowning.remove(victim);
    }

    public void tick() {
        int now = plugin.getServer().getCurrentTick();
        for (Player p : plugin.getServer().getOnlinePlayers()) {
            if (now % 20 == 0) passives(p);
            if (plugin.bar().inFlow(p.getUniqueId()) && !p.isDead()) flow(p, now);
        }
        tickDrowning();
        vortices.removeIf(this::tickVortex);
        baths.removeIf(this::tickBath);
    }

    private void passives(Player p) {
        AttributeInstance speed = p.getAttribute(Attribute.SUBMERGED_MINING_SPEED);
        AttributeModifier aqua = new AttributeModifier(aquaKey, 4.0,
                AttributeModifier.Operation.MULTIPLY_SCALAR_1, EquipmentSlotGroup.ANY);
        if (speed != null) speed.removeModifier(aqua);
        if (!isOcean(p)) return;
        effect(p, PotionEffectType.WATER_BREATHING, 300, 0);
        ItemStack helmet = p.getInventory().getHelmet();
        boolean enchanted = helmet != null && helmet.containsEnchantment(Enchantment.AQUA_AFFINITY);
        if (speed != null && !enchanted) speed.addTransientModifier(aqua);
    }

    private void flow(Player p, int now) {
        if (now % 10 == 0) {
            effect(p, PotionEffectType.DOLPHINS_GRACE, 40, 0);
            effect(p, PotionEffectType.SPEED, 40, 1);
            effect(p, PotionEffectType.WEAVING, 40, 0);
            effect(p, PotionEffectType.CONDUIT_POWER, 40, 0);
        }
        if (now % 2 == 0) {
            Location body = p.getLocation().add(0, 1, 0);
            p.getWorld().spawnParticle(Particle.DUST, body, 6, 0.3, 0.55, 0.3,
                    new Particle.DustOptions(Color.fromRGB(0x45C8F5), 1.1f));
            p.getWorld().spawnParticle(Particle.FALLING_WATER, body, 4, 0.35, 0.5, 0.35);
            p.getWorld().spawnParticle(Particle.SPLASH, p.getLocation().add(0, 0.2, 0), 4, 0.3, 0.1, 0.3);
        }
    }

    private void tickDrowning() {
        // Loop over a copy: a death from drowning removes its entry while we're looping
        for (var entry : new ArrayList<>(drowning.entrySet())) {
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
                e.getWorld().spawnParticle(Particle.DUST, head, 4, 0.3, 0.3, 0.3,
                        new Particle.DustOptions(Color.fromRGB(0x12477F), 1.4f));
            }
            if (e instanceof Player victim) victim.setRemainingAir(0);
            if (d.ticks % 20 == 0) {
                hurt(e, null, plugin.getConfig().getDouble("drown-damage", 2), DamageType.DROWN);
                e.getWorld().playSound(e.getLocation(), Sound.ENTITY_PLAYER_HURT_DROWN, 1f, 1f);
            }
            if (d.left <= 0) drowning.remove(entry.getKey());
        }
    }

    /** Returns true when the vortex has finished. */
    private boolean tickVortex(Vortex v) {
        Player owner = Bukkit.getPlayer(v.owner);
        if (owner == null || v.age >= 60) return true;
        World world = v.center.getWorld();
        for (int arm = 0; arm < 4; arm++) {
            for (double r = 0.3; r <= VORTEX_RADIUS; r += 0.3) {
                double a = v.age * 0.35 + arm * Math.PI / 2 + r * 1.8;
                Location point = v.center.clone().add(Math.cos(a) * r, 0.1 + r * r * 0.18, Math.sin(a) * r);
                world.spawnParticle(Particle.DUST, point, 1, new Particle.DustOptions(
                        Color.fromRGB(arm % 2 == 0 ? 0x8EF0FF : 0x2E8FE0), 1.2f));
            }
        }
        world.spawnParticle(Particle.SPLASH, v.center, 15, 0.6, 0.2, 0.6);
        world.spawnParticle(Particle.BUBBLE_POP, v.center.clone().add(0, 0.5, 0), 6, 0.4, 0.4, 0.4, 0.02);
        if (v.age % 12 == 0) world.playSound(v.center, Sound.BLOCK_BUBBLE_COLUMN_WHIRLPOOL_INSIDE, 2f, 1f);

        for (var entity : world.getNearbyEntities(v.center, VORTEX_RADIUS, 2.5, VORTEX_RADIUS)) {
            if (!(entity instanceof LivingEntity e) || entity instanceof ArmorStand
                    || entity.getUniqueId().equals(v.owner) || !targetable(e)) continue;
            Vector to = v.center.toVector().subtract(e.getLocation().toVector()).setY(0);
            double distance = to.length();
            double fall = Math.min(e.getVelocity().getY(), 0.05);
            Vector pull = new Vector(0, 0, 0);
            if (distance > 0.2) {
                Vector in = to.multiply(1 / distance);
                Vector around = new Vector(-in.getZ(), 0, in.getX()).multiply(0.25 * Math.min(1, distance));
                pull = in.clone().multiply(Math.min(0.14, distance * 0.1)).add(around);
            }
            e.setVelocity(pull.setY(fall));
            if (v.age - v.lastHit.getOrDefault(e.getUniqueId(), -20) >= 20) {
                v.lastHit.put(e.getUniqueId(), v.age);
                hurt(e, owner, plugin.getConfig().getDouble("vortex-damage", 8), DamageType.PLAYER_ATTACK);
                effect(e, PotionEffectType.SLOWNESS, 140, 0);
                effect(e, PotionEffectType.MINING_FATIGUE, 200, 0);
            }
        }
        v.age++;
        return false;
    }

    private boolean tickBath(Bath b) {
        Player owner = Bukkit.getPlayer(b.owner);
        int length = plugin.getConfig().getInt("hot-bath-seconds", 10) * 20;
        if (owner == null || b.age >= length) return true;
        World world = b.center.getWorld();
        if (b.age % 2 == 0) {
            for (int i = 0; i < 48; i++) {
                double a = i * Math.PI * 2 / 48 + b.age * 0.03;
                Location edge = b.center.clone().add(Math.cos(a) * BATH_RADIUS, 0.15, Math.sin(a) * BATH_RADIUS);
                world.spawnParticle(Particle.DUST, edge, 1,
                        new Particle.DustOptions(Color.fromRGB(0x45C8F5), 1.4f));
            }
            for (int i = 0; i < 14; i++) {
                double a = random.nextDouble() * Math.PI * 2;
                double r = Math.sqrt(random.nextDouble()) * BATH_RADIUS;
                Location spot = b.center.clone().add(Math.cos(a) * r, 0.1, Math.sin(a) * r);
                world.spawnParticle(Particle.SPLASH, spot, 3, 0.15, 0, 0.15);
                if (i < 3) world.spawnParticle(Particle.CLOUD, spot, 0, 0, 1, 0, 0.04); // steam
            }
        }
        if (b.age % 20 == 0) {
            Set<UUID> trusted = plugin.data().trusted(b.owner);
            for (Player p : world.getPlayers()) {
                Location at = p.getLocation();
                double dx = at.getX() - b.center.getX(), dz = at.getZ() - b.center.getZ();
                double dy = at.getY() - b.center.getY();
                if (dx * dx + dz * dz > BATH_RADIUS * BATH_RADIUS || dy < -1.5 || dy > 2.5 || !targetable(p)) continue;
                if (p.getUniqueId().equals(b.owner) || trusted.contains(p.getUniqueId())) {
                    effect(p, PotionEffectType.DOLPHINS_GRACE, 60, 0);
                    effect(p, PotionEffectType.WEAVING, 60, 0);
                    // Re-applying regeneration too often would make it heal faster than normal
                    PotionEffect regen = p.getPotionEffect(PotionEffectType.REGENERATION);
                    if (regen == null || regen.getDuration() <= 20) effect(p, PotionEffectType.REGENERATION, 100, 0);
                } else {
                    // Sonic boom damage ignores armour and protection
                    hurt(p, owner, plugin.getConfig().getDouble("hot-bath-damage", 3), DamageType.SONIC_BOOM);
                }
            }
        }
        b.age++;
        return false;
    }

    private boolean targetable(LivingEntity e) {
        return !e.isDead() && !(e instanceof Player p
                && (p.getGameMode() == GameMode.CREATIVE || p.getGameMode() == GameMode.SPECTATOR));
    }

    private void effect(LivingEntity e, PotionEffectType type, int ticks, int amplifier) {
        e.addPotionEffect(new PotionEffect(type, ticks, amplifier, true, false, true));
    }

    /** Damage without knockback or interfering with hit immunity from normal combat. */
    private void hurt(LivingEntity target, Player source, double amount, DamageType type) {
        int immunity = target.getNoDamageTicks();
        double last = target.getLastDamage();
        Vector velocity = target.getVelocity();
        target.setNoDamageTicks(0);
        DamageSource.Builder builder = DamageSource.builder(type);
        if (source != null) builder.withCausingEntity(source).withDirectEntity(source);
        abilityDamage = true;
        try {
            target.damage(amount, builder.build());
        } finally {
            abilityDamage = false;
        }
        if (!target.isDead()) {
            target.setNoDamageTicks(immunity);
            target.setLastDamage(last);
            target.setVelocity(velocity);
        }
    }

    public void shutdown() {
        AttributeModifier aqua = new AttributeModifier(aquaKey, 4.0,
                AttributeModifier.Operation.MULTIPLY_SCALAR_1, EquipmentSlotGroup.ANY);
        for (Player p : plugin.getServer().getOnlinePlayers()) {
            AttributeInstance speed = p.getAttribute(Attribute.SUBMERGED_MINING_SPEED);
            if (speed != null) speed.removeModifier(aqua);
        }
    }
}
