package apieced.astralsmp;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;
import org.joml.Matrix4f;

/**
 * The clear ball, rippling like water, around the area where {@link SlowTime} works. It stays where it was made.
 * With the pack it's a model with a moving texture (see area_bubble() in art.py), and without it rings of dust run
 * over it instead.
 */
final class Bubble {
    /** How long it takes to open or shrink away, in ticks. */
    private static final int OPENING = 10;
    private static final float CLOSED = 0.02f;

    private final AstralPlugin plugin;
    private final ItemDisplay box; // null without the pack
    private final Location middle;

    Bubble(AstralPlugin plugin, Player p) {
        this.plugin = plugin;
        middle = p.getLocation().add(0, 1, 0);
        middle.setYaw(0);
        middle.setPitch(0);
        box = !plugin.settings().resourcePack() ? null : p.getWorld().spawn(middle, ItemDisplay.class, d -> {
            d.setPersistent(false);
            d.setBrightness(new Display.Brightness(15, 15));
            d.addScoreboardTag(Combat.GHOST);
            d.setViewRange(2);
            d.setTransformationMatrix(new Matrix4f().scale(CLOSED));
            d.setItemStack(item());
        });
    }

    Location middle() {
        return middle.clone();
    }

    /** Where the player's feet were when it was made. */
    Location ground() {
        return middle.clone().subtract(0, 1, 0);
    }

    /** Whether any part of it is inside. */
    boolean holds(Entity e) {
        if (e.getWorld() != middle.getWorld()) return false;
        BoundingBox body = e.getBoundingBox();
        Vector nearest = new Vector(Math.clamp(middle.getX(), body.getMinX(), body.getMaxX()),
                Math.clamp(middle.getY(), body.getMinY(), body.getMaxY()), Math.clamp(middle.getZ(), body.getMinZ(), body.getMaxZ()));
        return nearest.distanceSquared(middle.toVector()) <= SlowTime.REACH * SlowTime.REACH;
    }

    private ItemStack item() {
        ItemStack item = new ItemStack(Material.GLASS);
        ItemMeta meta = item.getItemMeta();
        Models.apply(plugin, meta, "bubble");
        item.setItemMeta(meta);
        return item;
    }

    /** The model's radius is one block. */
    private void grow(double radius) {
        box.setInterpolationDelay(0);
        box.setInterpolationDuration(OPENING);
        box.setTransformationMatrix(new Matrix4f().scale((float) radius));
    }

    /** Call every tick. */
    void tick(int age) {
        if (box != null) {
            if (age == 2) grow(SlowTime.REACH); // by now everyone has been told about the small one
            return;
        }
        for (int ring = 0; ring < 2; ring++) {
            double down = (age + ring * 20) % 40 / 40.0 * Math.PI, y = Math.cos(down), wide = Math.sin(down);
            int points = 4 + (int) (36 * wide);
            for (int i = 0; i < points; i++) {
                double a = (i + age * 0.3) * 2 * Math.PI / points;
                World world = middle.getWorld();
                world.spawnParticle(Particle.DUST, middle.clone().add(Math.cos(a) * wide * SlowTime.REACH, y * SlowTime.REACH,
                        Math.sin(a) * wide * SlowTime.REACH), 1, 0, 0, 0, 0,
                        new Particle.DustOptions(Afterimages.color(i * 8 / points), 1.3f));
            }
        }
    }

    void close() {
        if (box == null) return;
        grow(CLOSED);
        plugin.getServer().getScheduler().runTaskLater(plugin, box::remove, OPENING);
    }

    void remove() {
        if (box != null) box.remove();
    }
}
