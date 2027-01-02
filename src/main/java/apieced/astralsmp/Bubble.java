package apieced.astralsmp;

import org.bukkit.Color;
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

import java.util.List;

/**
 * The clear ball, rippling like water, around the area where {@link SlowTime} works. It stays where it was made.
 * The pack's item shader draws it on the inside of a box (see ball.glsl). Without the pack, rings of dust run over
 * it instead.
 */
final class Bubble {
    /** How long it takes to shrink away, in ticks. Must match ball.glsl. */
    static final int CLOSING = 10;
    /** Half the size of the box. Must match corners.glsl. */
    private static final float HALF = 11;
    private static final int DAY = 24000;

    private final AstralPlugin plugin;
    private final ItemDisplay box; // null without the pack
    private final Location middle;

    Bubble(AstralPlugin plugin, Player p) {
        this.plugin = plugin;
        middle = p.getLocation().add(0, 1, 0);
        middle.setYaw(0); // the box must never be turned
        middle.setPitch(0);
        box = !plugin.settings().resourcePack() ? null : p.getWorld().spawn(middle, ItemDisplay.class, d -> {
            d.setPersistent(false);
            d.setBrightness(new Display.Brightness(15, 15));
            d.addScoreboardTag(Combat.GHOST);
            d.setTransformationMatrix(new Matrix4f().scale(HALF * 2));
            d.setItemStack(item(false));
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

    /** The shader needs to know when it began to open or close, which the tint tells it. */
    private ItemStack item(boolean closing) {
        ItemStack item = new ItemStack(Material.GLASS);
        ItemMeta meta = item.getItemMeta();
        Models.apply(plugin, meta, "bubble");
        var data = meta.getCustomModelDataComponent();
        data.setColors(List.of(Color.fromRGB(tint((int) (middle.getWorld().getGameTime() % DAY), closing))));
        meta.setCustomModelDataComponent(data);
        item.setItemMeta(meta);
        return item;
    }

    /** Spread out so that a colour that is off by one still says the same. Must match corners.glsl. */
    static int tint(int tick, boolean closing) {
        int high = (tick >> 12) + (closing ? 8 : 0);
        return (high * 4 + 2) << 16 | ((tick >> 6 & 63) * 4 + 2) << 8 | (tick & 63) * 4 + 2;
    }

    /** Call every tick. The pack draws the ball by itself, so this is only for the rings. */
    void tick(int age) {
        if (box != null) return;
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
        box.setItemStack(item(true));
        plugin.getServer().getScheduler().runTaskLater(plugin, box::remove, CLOSING);
    }

    void remove() {
        if (box != null) box.remove();
    }
}
