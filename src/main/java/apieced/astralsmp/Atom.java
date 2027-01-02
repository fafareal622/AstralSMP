package apieced.astralsmp;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * Three tilted rings around a player's body, like the orbits of an atom, each with something bright racing round it.
 * With the pack a ring is one model (see atom() in art.py) that turns. Without it, they are drawn with dust.
 */
final class Atom {
    private static final int RINGS = 3, EVERY = 2;
    static final float RADIUS = 1.35f;
    private static final float TILT = (float) Math.toRadians(65), SPEED = 0.3f, DRIFT = 0.03f;
    private static final int OPENING = 8;

    private final AstralPlugin plugin;
    private final List<ItemDisplay> rings = new ArrayList<>(); // empty without the pack
    private int age;

    Atom(AstralPlugin plugin) {
        this.plugin = plugin;
    }

    /** Call every tick. The rings close during the last few. */
    void tick(Player p, int left) {
        Location middle = p.getLocation().add(0, p.getHeight() * 0.58, 0);
        middle.setYaw(0);
        middle.setPitch(0);
        float open = Math.clamp(Math.min(age, left) / (float) OPENING, 0.05f, 1);
        if (!plugin.settings().resourcePack()) {
            dust(middle, open);
        } else {
            if (rings.stream().anyMatch(d -> !d.isValid() || d.getWorld() != p.getWorld())) remove();
            if (rings.isEmpty()) {
                for (int i = 0; i < RINGS; i++) rings.add(spawn(middle, i, open));
            }
            for (int i = 0; i < RINGS; i++) {
                ItemDisplay d = rings.get(i);
                d.teleport(middle);
                if (age % EVERY != 0) continue;
                d.setInterpolationDelay(0);
                d.setInterpolationDuration(EVERY);
                d.setTransformation(shape(i, open));
            }
        }
        age++;
    }

    private ItemDisplay spawn(Location at, int ring, float open) {
        return at.getWorld().spawn(at, ItemDisplay.class, d -> {
            ItemStack item = new ItemStack(Material.AMETHYST_BLOCK);
            ItemMeta meta = item.getItemMeta();
            Models.apply(plugin, meta, "atom");
            item.setItemMeta(meta);
            d.setItemStack(item);
            d.setPersistent(false);
            d.setBrightness(new Display.Brightness(15, 15));
            d.setTeleportDuration(2);
            d.addScoreboardTag(Combat.GHOST);
            d.setTransformation(shape(ring, open));
        });
    }

    /** The model's radius is one block. */
    private Transformation shape(int ring, float open) {
        return new Transformation(new Vector3f(), turn(ring, age), new Vector3f(RADIUS * open), new Quaternionf());
    }

    /** A ring turns about its own middle, and all of them together slowly about the player. */
    private static Quaternionf turn(int ring, int age) {
        float around = (float) (ring * 2 * Math.PI / RINGS);
        return new Quaternionf().rotateY(around + age * DRIFT).rotateX(TILT).rotateY(age * SPEED);
    }

    /** Where the bright spot of a ring is, or the place this far behind it in radians. */
    static Vector3f spot(int ring, int age, float behind) {
        return turn(ring, age).rotateY(-behind).transform(new Vector3f(0, 0, RADIUS));
    }

    private void dust(Location middle, float open) {
        for (int ring = 0; ring < RINGS; ring++) {
            for (int k = 0; k < 6; k++) {
                Vector3f at = spot(ring, age, k * 0.15f).mul(open);
                middle.getWorld().spawnParticle(Particle.DUST, middle.clone().add(at.x, at.y, at.z), 1, 0, 0, 0, 0,
                        new Particle.DustOptions(k == 0 ? VoidFx.LILAC : k < 4 ? VoidFx.VIOLET : VoidFx.BLACK, k == 0 ? 1.3f : 0.7f));
            }
        }
    }

    void remove() {
        rings.forEach(Display::remove);
        rings.clear();
    }
}
