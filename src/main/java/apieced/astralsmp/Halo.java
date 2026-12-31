package apieced.astralsmp;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Particle.DustOptions;
import org.bukkit.World;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

/** Small copies of a player's star circling above their head. */
public class Halo {
   private static final int COUNT = 4;
   private static final double RADIUS = 0.55;
   private final AstralPlugin plugin;
   private final Map<UUID, Ring> rings = new HashMap<>();
   private int tick;

   private static class Ring {
      StarType type;
      final List<ItemDisplay> stars = new ArrayList<>();
   }

   public Halo(AstralPlugin plugin) {
      this.plugin = plugin;
   }

   public void tick() {
      this.tick++;
      if (!this.plugin.getConfig().getBoolean("halo", true)) {
         return;
      }

      for (Player p : this.plugin.getServer().getOnlinePlayers()) {
         StarType type = this.plugin.data().powered(p.getUniqueId());
         if (type == null || p.isDead() || p.getGameMode() == GameMode.SPECTATOR || p.isInvisible()
               || p.hasPotionEffect(PotionEffectType.INVISIBILITY) || this.plugin.animation().isRunning(p.getUniqueId())) {
            this.remove(p.getUniqueId());
         } else {
            this.update(p, type);
         }
      }

      // Players who have left
      new ArrayList<>(this.rings.keySet()).forEach(id -> {
         if (this.plugin.getServer().getPlayer(id) == null) {
            this.remove(id);
         }
      });
   }

   private void update(Player p, StarType type) {
      Ring ring = this.rings.get(p.getUniqueId());
      World world = p.getWorld();
      if (ring != null && (ring.type != type
            || ring.stars.stream().anyMatch(d -> !d.isValid() || !d.getWorld().equals(world)))) {
         this.remove(p.getUniqueId());
         ring = null;
      }

      Location centre = p.getEyeLocation().add(0.0, 0.58, 0.0);
      centre.setYaw(0.0F);
      centre.setPitch(0.0F);
      if (ring == null) {
         ring = new Ring();
         ring.type = type;

         for (int i = 0; i < COUNT; i++) {
            ring.stars.add(world.spawn(centre, ItemDisplay.class, d -> {
               d.setItemStack(this.plugin.starItem().create(type));
               d.setBillboard(Display.Billboard.CENTER);
               d.setPersistent(false);
               d.setTeleportDuration(2);
               d.setBrightness(new Display.Brightness(15, 15));
               d.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f(0.28F), new AxisAngle4f()));
            }));
         }

         this.rings.put(p.getUniqueId(), ring);
      }

      for (int i = 0; i < ring.stars.size(); i++) {
         double a = this.tick * 0.11 + i * Math.PI * 2.0 / COUNT;
         Location at = centre.clone().add(Math.cos(a) * RADIUS, Math.sin(this.tick * 0.15 + i * 1.6) * 0.06, Math.sin(a) * RADIUS);
         ring.stars.get(i).teleport(at);
         if (this.tick % 3 == 0) {
            this.style(type, centre, a, at, i);
         }
      }
   }

   private void style(StarType type, Location centre, double angle, Location at, int i) {
      World world = at.getWorld();
      // A short wake behind each star
      Location wake = centre.clone().add(Math.cos(angle - 0.45) * RADIUS, 0.0, Math.sin(angle - 0.45) * RADIUS);
      if (type == StarType.OCEAN) {
         world.spawnParticle(Particle.DUST, wake, 1, 0.03, 0.03, 0.03, new DustOptions(Color.fromRGB(0x45C8F5), 0.6F));
         if ((this.tick + i * 6) % 24 == 0) {
            world.spawnParticle(Particle.FALLING_WATER, at, 2, 0.05, 0.02, 0.05);
            world.spawnParticle(Particle.BUBBLE_POP, at, 2, 0.08, 0.08, 0.08, 0.01);
         }
      } else if (type == StarType.VOID) {
         world.spawnParticle(Particle.DUST, wake, 1, 0.02, 0.02, 0.02, new DustOptions(Color.fromRGB(0x12061F), 0.9F));
         if ((this.tick + i * 4) % 16 == 0) {
            world.spawnParticle(Particle.REVERSE_PORTAL, at, 4, 0.05, 0.05, 0.05, 0.02);
         }
      } else if (type == StarType.FIRE) {
         world.spawnParticle(Particle.DUST, wake, 1, 0.02, 0.02, 0.02, new DustOptions(Color.fromRGB(0xFF6A1F), 0.7F));
         if ((this.tick + i * 3) % 12 == 0) {
            world.spawnParticle(Particle.SMALL_FLAME, at, 2, 0.05, 0.05, 0.05, 0.01);
         }
      } else {
         world.spawnParticle(Particle.DUST, wake, 1, 0.02, 0.02, 0.02, new DustOptions(Color.fromRGB(0xFFD23F), 0.6F));
         if ((this.tick + i * 3) % 12 == 0) {
            world.spawnParticle(Particle.ELECTRIC_SPARK, at, 3, 0.08, 0.08, 0.08, 0.05);
         }
      }
   }

   public void remove(UUID id) {
      Ring ring = this.rings.remove(id);
      if (ring != null) {
         ring.stars.forEach(ItemDisplay::remove);
      }
   }

   public void shutdown() {
      new ArrayList<>(this.rings.keySet()).forEach(this::remove);
   }
}
