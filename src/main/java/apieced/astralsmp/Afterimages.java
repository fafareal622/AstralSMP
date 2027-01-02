package apieced.astralsmp;

import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;

/** Neon copies of a player in mid-stride, which stay where they were left and fade away. */
public class Afterimages {
    private static final int LIFE = 20;
    /** How far away the player has to be before they see one themselves. Closer ones would fill their view. */
    private static final double CLEAR = 1.6;
    /** How many looks the pack has for each part, from strong to faint. Must match ghost() in art.py. */
    private static final int FADES = 5;
    /** One of the player model's own pixels, in blocks. */
    private static final float PIXEL = 0.9375f / 16;

    /** The colours come one after another. The glass is for playing without the resource pack. */
    private enum Neon {
        CYAN(0x1FF4FF, Material.LIGHT_BLUE_STAINED_GLASS), GREEN(0x2BFF8A, Material.LIME_STAINED_GLASS),
        YELLOW(0xEDFF3A, Material.YELLOW_STAINED_GLASS), ORANGE(0xFFA02E, Material.ORANGE_STAINED_GLASS),
        PINK(0xFF3D86, Material.PINK_STAINED_GLASS), MAGENTA(0xE23DFF, Material.MAGENTA_STAINED_GLASS),
        VIOLET(0x7A4DFF, Material.PURPLE_STAINED_GLASS), BLUE(0x2E8BFF, Material.BLUE_STAINED_GLASS);

        final Color color;
        final Material glass;

        Neon(int rgb, Material glass) {
            this.color = Color.fromRGB(rgb);
            this.glass = glass;
        }

        static Neon of(int i) {
            return values()[Math.floorMod(i, values().length)];
        }
    }

    /** The parts the pack has pictures for. The order must match ghost() in art.py. */
    private enum Part { HEAD, BODY, LIMB }

    /** How a player stood at one moment. Angles are in radians, and the head's are relative to the body. */
    record Stance(Location feet, float headTurn, float headTilt, float leg, float arm, boolean sneaking, boolean lying) {
        static Stance of(Player p, Stride stride) {
            Location feet = p.getLocation();
            float turn = (feet.getYaw() - p.getBodyYaw()) % 360;
            if (turn > 180) turn -= 360;
            if (turn < -180) turn += 360;
            float tilt = (float) Math.toRadians(feet.getPitch());
            feet.setYaw(p.getBodyYaw());
            feet.setPitch(0);
            return new Stance(feet, (float) Math.toRadians(turn), tilt, stride.rightLeg(), stride.rightArm(), p.isSneaking(),
                    p.isGliding() || p.isSwimming() || p.isRiptiding());
        }
    }

    private static class Image {
        final List<ItemDisplay> items = new ArrayList<>();
        final List<Display> all = new ArrayList<>();
        final List<Part> parts = new ArrayList<>();
        final Player of;
        final Location at;
        final Neon neon;
        boolean shown; // to the player themselves
        int age;

        Image(Player of, Location at, Neon neon) {
            this.of = of;
            this.at = at;
            this.neon = neon;
        }
    }

    private final AstralPlugin plugin;
    private final List<Image> images = new ArrayList<>();

    public Afterimages(AstralPlugin plugin) {
        this.plugin = plugin;
    }

    static Color color(int i) {
        return Neon.of(i).color;
    }

    /** Leaves one of this player in this stance. The number picks its colour. */
    void leave(Player of, Stance s, int number) {
        Image image = new Image(of, s.feet, Neon.of(number));
        // Lying flat in the air, with the head towards where they look
        Matrix4f root = !s.lying ? new Matrix4f()
                : new Matrix4f().translate(0, 0.3f, 0).rotateX((float) Math.PI / 2 + s.headTilt).translate(0, -0.9f, 0);
        float lean = s.sneaking ? 0.5f : 0, top = s.sneaking ? 20.8f : 24, shoulder = s.sneaking ? 18.8f : 22;
        float back = s.sneaking ? -4 : 0, tilt = s.lying ? -0.8f : s.headTilt;
        part(image, s, Part.HEAD, new Matrix4f(root).translate(0, (s.sneaking ? 19.8f : 24) * PIXEL, 0)
                .rotateY(-s.headTurn).rotateX(tilt), 4, 8, 8, 8);
        part(image, s, Part.BODY, joint(root, 0, top, 0, lean), -6, 8, 12, 4);
        for (int side = -1; side <= 1; side += 2) { // the right is towards -x
            float swing = -side;
            part(image, s, Part.LIMB, joint(root, side * 6, shoulder, 0, s.arm * swing + (s.sneaking ? 0.4f : 0)), -4, 4, 12, 4);
            part(image, s, Part.LIMB, joint(root, side * 2, 12, back, s.leg * swing), -6, 4, 12, 4);
        }
        images.add(image);
    }

    private static Matrix4f joint(Matrix4f root, float x, float y, float z, float swing) {
        return new Matrix4f(root).translate(x * PIXEL, y * PIXEL, z * PIXEL).rotateX(swing);
    }

    /** A box this many pixels wide, high and deep. Its middle is this far above the joint it turns about. */
    private void part(Image image, Stance s, Part part, Matrix4f joint, float middle, float wide, float high, float deep) {
        Matrix4f box = joint.translate(0, middle * PIXEL, 0).scale(wide * PIXEL, high * PIXEL, deep * PIXEL);
        Display display;
        if (plugin.settings().resourcePack()) {
            ItemDisplay item = s.feet.getWorld().spawn(s.feet, ItemDisplay.class, d -> {
                prepare(d);
                d.setItemStack(item(part, image.neon.color, 0));
                d.setTransformationMatrix(box);
            });
            image.items.add(item);
            image.parts.add(part);
            display = item;
        } else {
            box.translate(-0.5f, -0.5f, -0.5f); // blocks are drawn from their corner, items from their middle
            display = s.feet.getWorld().spawn(s.feet, BlockDisplay.class, d -> {
                prepare(d);
                d.setBlock(image.neon.glass.createBlockData());
                d.setTransformationMatrix(box);
            });
        }
        image.of.hideEntity(plugin, display);
        image.all.add(display);
    }

    private static void prepare(Display d) {
        d.setPersistent(false);
        d.setBrightness(new Display.Brightness(15, 15));
        d.addScoreboardTag(Combat.GHOST);
    }

    /** What the pack draws is picked by a number: the part, and how far it has faded. */
    private ItemStack item(Part part, Color color, int fade) {
        ItemStack item = new ItemStack(Material.GLASS);
        ItemMeta meta = item.getItemMeta();
        Models.apply(plugin, meta, "ghost");
        var data = meta.getCustomModelDataComponent();
        data.setFloats(List.of((float) (part.ordinal() * FADES + fade)));
        data.setColors(List.of(color));
        meta.setCustomModelDataComponent(data);
        item.setItemMeta(meta);
        return item;
    }

    void tick() {
        images.removeIf(image -> {
            image.age++;
            if (image.age >= LIFE) {
                image.all.forEach(Display::remove);
                return true;
            }
            Location here = image.of.getLocation();
            if (!image.shown && image.of.isOnline()
                    && (here.getWorld() != image.at.getWorld() || here.distanceSquared(image.at) > CLEAR * CLEAR)) {
                image.shown = true;
                image.all.forEach(part -> image.of.showEntity(plugin, part));
            }
            int every = LIFE / FADES;
            if (image.age % every == 0) {
                for (int i = 0; i < image.items.size(); i++) {
                    image.items.get(i).setItemStack(item(image.parts.get(i), image.neon.color, image.age / every));
                }
            }
            return false;
        });
    }

    void shutdown() {
        images.forEach(image -> image.all.forEach(Display::remove));
        images.clear();
    }
}
