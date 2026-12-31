package apieced.astralsmp;

import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.block.TileState;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.type.Light;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.*;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerBucketFillEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import java.io.File;
import java.io.IOException;
import java.util.*;

/**
 * The Void star's domain: a sealed black sphere with an End sky for a floor. Every block it
 * replaces is written to disk first, so the world is put back even after a crash.
 */
public class Domain implements Listener {
    private static final int TICKS = 400;
    private static final double INSIDE = 4.9, SHELL = 6.0;

    private final AstralPlugin plugin;
    private final Shadows shadows;
    private final File file;
    private final List<Sphere> spheres = new ArrayList<>();
    private boolean moving;

    private static class Sphere {
        UUID owner;
        Location center; // the middle of the block the caster stood in
        int until;
        final Map<Block, BlockData> before = new LinkedHashMap<>();
        final Set<UUID> inside = new HashSet<>();
    }

    public Domain(AstralPlugin plugin, Shadows shadows) {
        this.plugin = plugin;
        this.shadows = shadows;
        this.file = new File(plugin.getDataFolder(), "domains.yml");
        recover();
    }

    public boolean tooClose(Location at) {
        return spheres.stream().anyMatch(s -> s.center.getWorld().equals(at.getWorld())
                && s.center.distanceSquared(at) < 14 * 14);
    }

    public boolean isOpen(UUID owner) {
        return spheres.stream().anyMatch(s -> s.owner.equals(owner));
    }

    public void open(Player caster) {
        Block feet = caster.getLocation().getBlock();
        World world = feet.getWorld();
        Sphere s = new Sphere();
        s.owner = caster.getUniqueId();
        s.center = feet.getLocation().add(0.5, 0, 0.5);
        s.until = plugin.getServer().getCurrentTick() + TICKS;
        Map<Block, BlockData> after = new LinkedHashMap<>();
        BlockData barrier = Material.BARRIER.createBlockData(), portal = Material.END_PORTAL.createBlockData(),
                black = Material.BLACK_CONCRETE.createBlockData();
        Light glow = (Light) Material.LIGHT.createBlockData();
        glow.setLevel(7);

        for (int dx = -6; dx <= 6; dx++) {
            for (int dy = -3; dy <= 6; dy++) {
                for (int dz = -6; dz <= 6; dz++) {
                    int y = feet.getY() + dy;
                    if (y < world.getMinHeight() || y >= world.getMaxHeight()) continue;
                    double flat = Math.sqrt(dx * dx + dz * dz), far = Math.sqrt(flat * flat + dy * dy);
                    BlockData place = null;
                    if (dy == -1 && flat <= 5.4) place = barrier;        // the unseen floor
                    else if (dy == -2 && flat <= 5.4) place = portal;    // the sky seen through it
                    else if (dy == -3 && flat <= 5.4) place = black;
                    else if (dy >= -2 && far >= INSIDE && far < SHELL) place = black;
                    else if (dy == 3 && Math.abs(dx) % 3 == 0 && Math.abs(dz) % 3 == 0 && far < INSIDE) place = glow;
                    if (place == null) continue;
                    Block block = feet.getRelative(dx, dy, dz);
                    // Containers keep their contents, and bedrock stays bedrock
                    if (block.getState() instanceof TileState || block.getType() == Material.BEDROCK
                            || block.getType() == Material.END_PORTAL_FRAME
                            || (place == glow && !block.getType().isAir())) continue;
                    s.before.put(block, block.getBlockData());
                    after.put(block, place);
                }
            }
        }
        spheres.add(s);
        save(); // before a single block changes
        for (Player p : world.getPlayers()) {
            if (p.getGameMode() == GameMode.SPECTATOR) continue;
            double distance = middle(p).distance(s.center);
            if (distance < INSIDE) s.inside.add(p.getUniqueId());
            else if (distance < SHELL) { // standing where the wall will be: pulled in
                move(p, s.center.clone().setDirection(p.getLocation().getDirection()));
                s.inside.add(p.getUniqueId());
            }
        }
        after.forEach((block, data) -> block.setBlockData(data, false));
        shadows.field(caster, TICKS, false);
        world.playSound(s.center, Sound.ENTITY_WARDEN_EMERGE, 2f, 0.6f);
        world.playSound(s.center, Sound.BLOCK_END_PORTAL_SPAWN, 2f, 0.6f);
        world.playSound(s.center, Sound.ENTITY_WITHER_SPAWN, 0.6f, 0.5f);
        world.playSound(s.center, Sound.BLOCK_IRON_DOOR_CLOSE, 2f, 0.5f); // sealed in
        world.spawnParticle(Particle.REVERSE_PORTAL, s.center.clone().add(0, 2, 0), 400, 2, 2, 2, 0.3);
    }

    private static Location middle(Player p) {
        return p.getLocation().add(0, 0.9, 0);
    }

    private void move(Player p, Location to) {
        moving = true;
        try {
            p.teleport(to);
        } finally {
            moving = false;
        }
    }

    public void tick(int now) {
        for (Sphere s : new ArrayList<>(spheres)) {
            Player owner = Bukkit.getPlayer(s.owner);
            if (owner == null || now >= s.until) {
                close(s);
                continue;
            }
            World world = s.center.getWorld();
            if (now % 10 == 0) {
                Combat.effect(owner, PotionEffectType.SPEED, 40, 2);
                world.playSound(s.center, Sound.BLOCK_PORTAL_AMBIENT, 0.25f, 0.5f);
            }
            int left = s.until - now;
            if (left % 60 == 0) world.playSound(s.center, Sound.ENTITY_WARDEN_AMBIENT, 0.5f, 0.5f);
            // cracking for the last three seconds
            if (left <= 60 && left % 20 == 0) {
                world.playSound(s.center, Sound.BLOCK_GLASS_HIT, 2f, 0.5f);
                world.playSound(s.center, Sound.BLOCK_RESPAWN_ANCHOR_DEPLETE, 1f, 1.7f - left / 100f);
            }
            for (int i = 0; i < 2; i++) {
                double a = now * 0.12 + i * Math.PI;
                world.spawnParticle(Particle.DUST, s.center.clone().add(Math.cos(a) * 4.2, 0.1, Math.sin(a) * 4.2), 3,
                        0.15, 0.05, 0.15, new Particle.DustOptions(VoidFx.VIOLET, 1.4f));
            }
            world.spawnParticle(Particle.END_ROD, s.center.clone().add(0, 2, 0), 1, 2.5, 1.5, 2.5, 0.005);
            world.spawnParticle(Particle.REVERSE_PORTAL, s.center.clone().add(0, 0.2, 0), 6, 2.8, 0.1, 2.8, 0.03);

            // Nothing leaves and nothing gets in, however it moved
            for (Player p : List.copyOf(world.getPlayers())) {
                if (p.getGameMode() == GameMode.SPECTATOR || p.isDead()) continue;
                Vector out = middle(p).toVector().subtract(s.center.toVector());
                double distance = out.length();
                if (s.inside.contains(p.getUniqueId())) {
                    if (distance > SHELL - 0.6) move(p, s.center.clone().setDirection(p.getLocation().getDirection()));
                } else if (distance < SHELL) {
                    Vector flat = out.setY(0);
                    if (flat.lengthSquared() < 0.01) flat = new Vector(1, 0, 0);
                    Location outside = s.center.clone().add(flat.normalize().multiply(SHELL + 1.2));
                    outside.setY(p.getY());
                    for (int up = 0; up < 8 && !(outside.getBlock().isPassable()
                            && outside.getBlock().getRelative(0, 1, 0).isPassable()); up++) outside.add(0, 1, 0);
                    move(p, outside.setDirection(p.getLocation().getDirection()));
                }
            }
        }
    }

    private void close(Sphere s) {
        spheres.remove(s);
        s.before.forEach((block, data) -> block.setBlockData(data, false));
        shadows.endField(s.owner);
        World world = s.center.getWorld();
        world.playSound(s.center, Sound.BLOCK_GLASS_BREAK, 2f, 0.5f);
        world.playSound(s.center, Sound.ENTITY_WARDEN_DIG, 1.5f, 1.2f);
        world.playSound(s.center, Sound.ENTITY_ENDERMAN_TELEPORT, 1.5f, 0.5f);
        world.spawnParticle(Particle.SQUID_INK, s.center.clone().add(0, 2, 0), 300, 3, 2, 3, 0.1);
        save();
    }

    public void closeOwnedBy(UUID owner) {
        for (Sphere s : new ArrayList<>(spheres)) {
            if (s.owner.equals(owner)) close(s);
        }
    }

    public void shutdown() {
        new ArrayList<>(spheres).forEach(this::close);
    }

    private void save() {
        YamlConfiguration yaml = new YamlConfiguration();
        int n = 0;
        for (Sphere s : spheres) {
            String path = "domain" + n++;
            yaml.set(path + ".world", s.center.getWorld().getName());
            yaml.set(path + ".blocks", s.before.entrySet().stream().map(e -> e.getKey().getX() + ";"
                    + e.getKey().getY() + ";" + e.getKey().getZ() + ";" + e.getValue().getAsString()).toList());
        }
        try {
            if (spheres.isEmpty()) {
                if (file.exists() && !file.delete()) plugin.getLogger().warning("Couldn't delete domains.yml");
            } else {
                yaml.save(file);
            }
        } catch (IOException e) {
            plugin.getLogger().severe("Couldn't save domains.yml: " + e.getMessage());
        }
    }

    /** Puts back anything a domain was still holding when the server stopped. */
    private void recover() {
        if (!file.exists()) return;
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
        for (String key : yaml.getKeys(false)) {
            World world = Bukkit.getWorld(yaml.getString(key + ".world", ""));
            if (world == null) {
                plugin.getLogger().severe("A domain's world isn't loaded; domains.yml has been kept");
                return;
            }
            for (String line : yaml.getStringList(key + ".blocks")) {
                String[] part = line.split(";", 4);
                world.getBlockAt(Integer.parseInt(part[0]), Integer.parseInt(part[1]), Integer.parseInt(part[2]))
                        .setBlockData(Bukkit.createBlockData(part[3]), false);
            }
        }
        if (!file.delete()) plugin.getLogger().warning("Couldn't delete domains.yml");
    }

    private boolean sealed(Block block) {
        for (Sphere s : spheres) {
            if (s.center.getWorld().equals(block.getWorld()) && (s.before.containsKey(block)
                    || block.getLocation().add(0.5, 0.5, 0.5).distanceSquared(s.center) < SHELL * SHELL)) return true;
        }
        return false;
    }

    private void guard(Cancellable event, Block block) {
        if (sealed(block)) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onBreak(BlockBreakEvent event) {
        guard(event, event.getBlock());
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onPlace(BlockPlaceEvent event) {
        guard(event, event.getBlock());
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onFlow(BlockFromToEvent event) {
        guard(event, event.getToBlock());
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onEmpty(PlayerBucketEmptyEvent event) {
        guard(event, event.getBlock());
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onFill(PlayerBucketFillEvent event) {
        guard(event, event.getBlock());
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onEntityChange(EntityChangeBlockEvent event) {
        guard(event, event.getBlock());
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onExplode(EntityExplodeEvent event) {
        event.blockList().removeIf(this::sealed);
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onBlockExplode(BlockExplodeEvent event) {
        event.blockList().removeIf(this::sealed);
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onExtend(BlockPistonExtendEvent event) {
        if (event.getBlocks().stream().anyMatch(b -> sealed(b) || sealed(b.getRelative(event.getDirection())))
                || sealed(event.getBlock().getRelative(event.getDirection()))) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onRetract(BlockPistonRetractEvent event) {
        if (event.getBlocks().stream().anyMatch(this::sealed)) event.setCancelled(true);
    }

    /** No pearls or commands through the wall, in either direction. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent event) {
        if (moving) return;
        for (Sphere s : spheres) {
            World world = s.center.getWorld();
            boolean from = event.getFrom().getWorld().equals(world)
                    && s.inside.contains(event.getPlayer().getUniqueId());
            boolean to = event.getTo().getWorld().equals(world)
                    && event.getTo().clone().add(0, 0.9, 0).distance(s.center) < SHELL;
            if (from != to) event.setCancelled(true);
        }
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent event) {
        spheres.forEach(s -> s.inside.remove(event.getEntity().getUniqueId()));
    }
}
