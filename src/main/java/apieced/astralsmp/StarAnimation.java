package apieced.astralsmp;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.title.Title;
import org.bukkit.*;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;
import java.util.*;

public class StarAnimation {
    private final AstralPlugin plugin;
    private final Map<UUID, BukkitRunnable> running = new HashMap<>();
    private final Map<UUID, List<ItemDisplay>> stars = new HashMap<>();

    public StarAnimation(AstralPlugin plugin) {
        this.plugin = plugin;
    }

    public boolean isRunning(UUID id) {
        return running.containsKey(id);
    }

    /** Saves the star straight away, then plays the reveal. */
    public void give(Player p, StarType chosen) {
        UUID id = p.getUniqueId();
        cancel(id);
        plugin.data().setType(id, chosen);
        if (p.isDead()) return;

        List<ItemDisplay> list = new ArrayList<>();
        for (StarType type : StarType.values()) {
            list.add(p.getWorld().spawn(p.getLocation().add(0, 1, 0), ItemDisplay.class, d -> {
                d.setItemStack(new ItemStack(Material.NETHER_STAR));
                d.setBillboard(Display.Billboard.CENTER);
                d.setGlowing(true);
                d.setGlowColorOverride(type.color);
                d.setPersistent(false);
                d.setTeleportDuration(2);
                d.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(),
                        new Vector3f(0.6f), new AxisAngle4f()));
            }));
        }
        stars.put(id, list);

        int length = Math.max(2, plugin.getConfig().getInt("animation-seconds", 5)) * 20;
        BukkitRunnable task = new BukkitRunnable() {
            int tick;
            double angle;

            @Override
            public void run() {
                if (!p.isOnline() || tick >= length) {
                    boolean finished = p.isOnline();
                    StarAnimation.this.cancel(id);
                    if (finished) reveal(p, chosen);
                    return;
                }
                double progress = tick / (double) length;
                angle += 0.12 + progress * 0.35; // speeds up
                double radius = progress < 0.8 ? 1.6 : 1.6 * (1 - progress) / 0.2;
                for (int i = 0; i < list.size(); i++) {
                    double a = angle + i * Math.PI * 2 / list.size();
                    Location loc = p.getLocation().add(Math.cos(a) * radius,
                            1.1 + Math.sin(a * 2) * 0.3, Math.sin(a) * radius);
                    loc.setYaw(0);
                    loc.setPitch(0);
                    list.get(i).teleport(loc);
                    p.getWorld().spawnParticle(Particle.DUST, loc, 4, 0.08, 0.08, 0.08,
                            new Particle.DustOptions(StarType.values()[i].color, 1f));
                }
                p.getWorld().spawnParticle(Particle.END_ROD, p.getLocation().add(0, 1, 0), 1, 0.6, 0.8, 0.6, 0.01);
                if (tick % 5 == 0) {
                    p.getWorld().playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_CHIME, 0.8f,
                            (float) (0.6 + progress * 1.4));
                }
                tick++;
            }
        };
        running.put(id, task);
        task.runTaskTimer(plugin, 0, 1);
    }

    private void reveal(Player p, StarType type) {
        Location loc = p.getLocation().add(0, 1, 0);
        p.getWorld().spawnParticle(Particle.DUST, loc, 150, 0.8, 1, 0.8, new Particle.DustOptions(type.color, 1.8f));
        p.getWorld().spawnParticle(Particle.FIREWORK, loc, 60, 0.2, 0.3, 0.2, 0.2);
        p.getWorld().playSound(loc, Sound.UI_TOAST_CHALLENGE_COMPLETE, 1f, 1f);
        p.showTitle(Title.title(
                Component.text("✦ " + type.display + " Star ✦", TextColor.color(type.color.asRGB())),
                Component.text("Your star has chosen you")));
    }

    public void cancel(UUID id) {
        BukkitRunnable task = running.remove(id);
        if (task != null) task.cancel();
        List<ItemDisplay> list = stars.remove(id);
        if (list != null) list.forEach(ItemDisplay::remove);
    }

    public void cancelAll() {
        new ArrayList<>(running.keySet()).forEach(this::cancel);
    }
}
