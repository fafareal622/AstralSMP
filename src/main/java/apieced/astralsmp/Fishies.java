package apieced.astralsmp;

import org.bukkit.Difficulty;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Enemy;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityTargetEvent;
import org.bukkit.persistence.PersistentDataType;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/** The Ocean star's third ability: a crowd of sea creatures that leave their summoner and trusted players alone. */
public class Fishies implements Listener {
    private static final int COUNT = 15, REACH = 5, TRIES = 20; // REACH either way makes 10x10
    /** Everything from the sea but the Elder Guardian, which is a boss. */
    private static final List<EntityType> CREATURES = List.of(EntityType.COD, EntityType.SALMON, EntityType.TROPICAL_FISH,
            EntityType.PUFFERFISH, EntityType.SQUID, EntityType.GLOW_SQUID, EntityType.DOLPHIN, EntityType.TURTLE,
            EntityType.AXOLOTL, EntityType.TADPOLE, EntityType.NAUTILUS, EntityType.ZOMBIE_NAUTILUS,
            EntityType.GUARDIAN, EntityType.DROWNED);

    private final AstralPlugin plugin;
    private final NamespacedKey key;

    public Fishies(AstralPlugin plugin) {
        this.plugin = plugin;
        key = new NamespacedKey(plugin, "fishy_owner");
    }

    public void summon(Player p) {
        World world = p.getWorld();
        // monsters vanish at once in Peaceful
        List<EntityType> choices = world.getDifficulty() != Difficulty.PEACEFUL ? CREATURES
                : CREATURES.stream().filter(type -> !Enemy.class.isAssignableFrom(type.getEntityClass())).toList();
        var random = ThreadLocalRandom.current();
        for (int i = 0; i < COUNT; i++) {
            Location at = spot(p);
            at.setYaw(random.nextFloat() * 360);
            Entity fishy = world.spawnEntity(at, choices.get(random.nextInt(choices.size())));
            fishy.getPersistentDataContainer().set(key, PersistentDataType.STRING, p.getUniqueId().toString());
            world.spawnParticle(Particle.SPLASH, at, 30, 0.4, 0.3, 0.4);
            world.spawnParticle(Particle.BUBBLE_POP, at.clone().add(0, 0.5, 0), 10, 0.3, 0.3, 0.3, 0.05);
            world.spawnParticle(Particle.END_ROD, at.clone().add(0, 0.6, 0), 3, 0.3, 0.3, 0.3, 0.03);
        }
        world.playSound(p.getLocation(), Sound.ENTITY_GENERIC_SPLASH, 1f, 0.9f);
        world.playSound(p.getLocation(), Sound.ENTITY_DOLPHIN_SPLASH, 1f, 1f);
        world.playSound(p.getLocation(), Sound.ENTITY_DOLPHIN_PLAY, 1f, 1.1f);
    }

    /** Somewhere random in the area with room to stand or swim, as level with the player as possible. */
    private static Location spot(Player p) {
        var random = ThreadLocalRandom.current();
        for (int i = 0; i < TRIES; i++) {
            Location at = p.getLocation().add(random.nextDouble(-REACH, REACH), 0, random.nextDouble(-REACH, REACH));
            for (int step = 0; step <= 8; step++) {
                int up = step % 2 == 0 ? -step / 2 : (step + 1) / 2; // 0, 1, -1, 2, -2 and so on
                Block block = at.getBlock().getRelative(0, up, 0), below = block.getRelative(0, -1, 0);
                if (!open(block) || !open(block.getRelative(0, 1, 0))) continue;
                if (block.getType() != Material.WATER && (below.isPassable() || below.getType() == Material.MAGMA_BLOCK)) continue;
                return new Location(at.getWorld(), at.getX(), block.getY(), at.getZ());
            }
        }
        return p.getLocation(); // in mid-air, or somewhere very tight
    }

    private static boolean open(Block block) {
        return block.isPassable() && block.getType() != Material.LAVA && block.getType() != Material.FIRE;
    }

    /** Who summoned this creature, or null if it isn't one of these. */
    public UUID owner(Entity e) {
        String id = e == null ? null : e.getPersistentDataContainer().get(key, PersistentDataType.STRING);
        return id == null ? null : UUID.fromString(id);
    }

    private boolean spares(Entity fishy, Entity other) {
        UUID owner = owner(fishy);
        return owner != null && other instanceof Player p
                && (p.getUniqueId().equals(owner) || plugin.data().trusted(owner).contains(p.getUniqueId()));
    }

    @EventHandler(ignoreCancelled = true)
    public void onTarget(EntityTargetEvent event) {
        if (spares(event.getEntity(), event.getTarget())) event.setCancelled(true);
    }

    /** For what needs no target, such as a pufferfish's sting, a guardian's spikes or a stray trident. */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent event) {
        Entity by = event.getDamager() instanceof Projectile shot && shot.getShooter() instanceof Entity shooter
                ? shooter : event.getDamager();
        if (spares(by, event.getEntity())) event.setCancelled(true);
    }
}
