package apieced.astralsmp;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Particle.DustOptions;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.ItemMergeEvent;
import org.bukkit.event.inventory.InventoryPickupItemEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

/**
 * The stardust summoning ritual: a beacon on a 3x3 of nine different blocks, woken with three player
 * heads. While it burns, a Stardust Summoner and a Star Reroll thrown on top summon one stardust.
 */
public class Ritual implements Listener {
   private static final int SUMMON_TICKS = 300;
   private static final Material[] GLASS = {
      Material.YELLOW_STAINED_GLASS, Material.WHITE_STAINED_GLASS, Material.LIGHT_BLUE_STAINED_GLASS,
      Material.RED_STAINED_GLASS, Material.BLUE_STAINED_GLASS, Material.BLACK_STAINED_GLASS,
      Material.ORANGE_STAINED_GLASS, Material.LIME_STAINED_GLASS, Material.PURPLE_STAINED_GLASS
   };
   // Same order as the glass: gold, iron, diamond, redstone, lapis, coal, copper, emerald, netherite
   private static final int[] BEAM = {0xFFD83D, 0xF2F2F2, 0x5CF4F0, 0xFF2A1F, 0x2F5BFF, 0x3A3A40, 0xF07A3C, 0x2CE86B, 0x7A4A8C};
   private static final Set<Material> COPPER = EnumSet.of(
      Material.COPPER_BLOCK, Material.EXPOSED_COPPER, Material.WEATHERED_COPPER, Material.OXIDIZED_COPPER,
      Material.WAXED_COPPER_BLOCK, Material.WAXED_EXPOSED_COPPER, Material.WAXED_WEATHERED_COPPER, Material.WAXED_OXIDIZED_COPPER);
   private static final DustOptions WISP = new DustOptions(Color.fromRGB(0xD9A8FF), 1.2F);
   private static final DustOptions GLINT = new DustOptions(Color.fromRGB(0xFFFFFF), 0.8F);

   /** As far as a real beacon's beam goes. */
   private static final float SKY = 2048.0F;
   /** Draws from 64 times the normal distance, so flying up doesn't make the light disappear. */
   private static final float ENDLESS = 64.0F;
   /** The spiral is stacked from copies of one turn: blocks for each turn near the ground, and how many. */
   private static final int TURN = 24, TURNS = 16, FAR_TURNS = 4;

   private final AstralPlugin plugin;
   private final NamespacedKey reward;
   private final Map<Block, Session> sessions = new HashMap<>();
   private final Map<UUID, Watched> thrown = new HashMap<>();

   private static class Watched {
      final UUID thrower;
      final int expires;

      Watched(UUID thrower, int expires) {
         this.thrower = thrower;
         this.expires = expires;
      }
   }

   private static class Session {
      Block beacon;
      int left;
      int age;
      final List<BlockDisplay> beam = new ArrayList<>();
      final List<ItemDisplay> spiral = new ArrayList<>();
      Summon summon;
   }

   private static class Summon {
      UUID owner;
      int age;
      ItemDisplay summoner;
      ItemDisplay reroll;
      ItemDisplay wisp;
      final List<ItemDisplay> stars = new ArrayList<>();
   }

   public Ritual(AstralPlugin plugin) {
      this.plugin = plugin;
      this.reward = new NamespacedKey(plugin, "summoned");
   }

   private int now() {
      return this.plugin.getServer().getCurrentTick();
   }

   @EventHandler(ignoreCancelled = true)
   public void onDrop(PlayerDropItemEvent event) {
      ItemStack stack = event.getItemDrop().getItemStack();
      if (stack.getType() == Material.PLAYER_HEAD || this.plugin.relics().read(stack) != null) {
         this.thrown.put(event.getItemDrop().getUniqueId(), new Watched(event.getPlayer().getUniqueId(), this.now() + 1200));
      }
   }

   @EventHandler(ignoreCancelled = true)
   public void onMerge(ItemMergeEvent event) {
      if (this.isReward(event.getEntity()) || this.isReward(event.getTarget())) {
         event.setCancelled(true);
         return;
      }

      Watched watched = this.thrown.get(event.getEntity().getUniqueId());
      if (watched != null) {
         this.thrown.put(event.getTarget().getUniqueId(), watched);
      }
   }

   /** Hoppers can't steal a summoned stardust. */
   @EventHandler(ignoreCancelled = true)
   public void onHopper(InventoryPickupItemEvent event) {
      if (this.isReward(event.getItem())) {
         event.setCancelled(true);
      }
   }

   private boolean isReward(Item item) {
      return item.getPersistentDataContainer().has(this.reward, PersistentDataType.BYTE);
   }

   public void tick() {
      if (this.now() % 5 == 0) {
         this.checkThrown();
      }

      for (Session s : new ArrayList<>(this.sessions.values())) {
         s.age++;
         s.left--;
         if (s.age % 20 == 0 && !validBase(s.beacon)) {
            this.end(s, "The stardust summoning ritual has collapsed");
            continue;
         }

         this.beam(s);
         if (s.summon != null) {
            this.animate(s, s.summon);
         }

         if (s.left == 1200) {
            Bukkit.broadcast(Text.info("The stardust summoning ritual ends in 1 minute"));
         }

         // A summoning in progress is allowed to finish
         if (s.left <= 0 && s.summon == null) {
            this.end(s, "The stardust summoning ritual has ended");
         }
      }
   }

   private void checkThrown() {
      Map<Block, List<Item>> onBeacons = new HashMap<>();
      var it = this.thrown.entrySet().iterator();

      while (it.hasNext()) {
         var entry = it.next();
         Entity entity = Bukkit.getEntity(entry.getKey());
         if (this.now() > entry.getValue().expires) {
            it.remove();
         } else if (entity instanceof Item item && item.isValid()) {
            Block block = item.getLocation().getBlock();
            if (block.getType() != Material.BEACON) {
               block = item.getLocation().subtract(0.0, 0.3, 0.0).getBlock();
            }

            if (block.getType() == Material.BEACON && validBase(block)) {
               onBeacons.computeIfAbsent(block, k -> new ArrayList<>()).add(item);
            }
         }
      }

      onBeacons.forEach((beacon, items) -> {
         Session s = this.sessions.get(beacon);
         if (s == null) {
            this.tryStart(beacon, items);
         } else if (s.summon == null && s.left > 0) {
            this.trySummon(s, items);
         }
      });
   }

   private static boolean validBase(Block beacon) {
      if (beacon.getType() != Material.BEACON) {
         return false;
      }

      Set<Material> found = EnumSet.noneOf(Material.class);
      Block below = beacon.getRelative(BlockFace.DOWN);

      for (int x = -1; x <= 1; x++) {
         for (int z = -1; z <= 1; z++) {
            Material m = below.getRelative(x, 0, z).getType();
            found.add(COPPER.contains(m) ? Material.COPPER_BLOCK : m);
         }
      }

      return found.equals(EnumSet.of(Material.GOLD_BLOCK, Material.IRON_BLOCK, Material.DIAMOND_BLOCK,
            Material.REDSTONE_BLOCK, Material.LAPIS_BLOCK, Material.COAL_BLOCK, Material.COPPER_BLOCK,
            Material.EMERALD_BLOCK, Material.NETHERITE_BLOCK));
   }

   private void take(Item item, int amount) {
      ItemStack stack = item.getItemStack();
      if (stack.getAmount() <= amount) {
         item.remove();
         this.thrown.remove(item.getUniqueId());
      } else {
         stack.setAmount(stack.getAmount() - amount);
         item.setItemStack(stack);
      }
   }

   private void tryStart(Block beacon, List<Item> items) {
      List<Item> heads = items.stream().filter(i -> i.getItemStack().getType() == Material.PLAYER_HEAD).toList();
      if (heads.stream().mapToInt(i -> i.getItemStack().getAmount()).sum() < 3) {
         return;
      }

      int needed = 3;
      for (Item head : heads) {
         int used = Math.min(needed, head.getItemStack().getAmount());
         if (used > 0) {
            this.take(head, used);
            needed -= used;
         }
      }

      Session s = new Session();
      s.beacon = beacon;
      int minutes = Math.max(1, this.plugin.getConfig().getInt("ritual-minutes", 10));
      s.left = minutes * 1200;
      World world = beacon.getWorld();
      world.addPluginChunkTicket(beacon.getX() >> 4, beacon.getZ() >> 4, this.plugin);
      this.buildBeam(s);
      this.sessions.put(beacon, s);
      Location top = beacon.getLocation().add(0.5, 1.2, 0.5);
      world.strikeLightningEffect(top);
      world.playSound(top, Sound.BLOCK_BEACON_ACTIVATE, 3.0F, 0.8F);
      world.playSound(top, Sound.BLOCK_END_PORTAL_SPAWN, 0.8F, 1.4F);
      Bukkit.broadcast(Text.info("A stardust summoning ritual has begun. It lasts " + minutes + " minutes"));
   }

   private void trySummon(Session s, List<Item> items) {
      for (Item first : items) {
         if (this.plugin.relics().read(first.getItemStack()) != Relics.Relic.SUMMONER) {
            continue;
         }

         UUID owner = this.thrown.get(first.getUniqueId()).thrower;

         for (Item second : items) {
            Watched watched = this.thrown.get(second.getUniqueId());
            if (this.plugin.relics().read(second.getItemStack()) == Relics.Relic.REROLL && watched.thrower.equals(owner)) {
               this.take(first, 1);
               this.take(second, 1);
               this.startSummon(s, owner);
               return;
            }
         }
      }
   }

   private ItemDisplay display(Location at, ItemStack stack, float scale) {
      at.setYaw(0.0F);
      at.setPitch(0.0F);
      return at.getWorld().spawn(at, ItemDisplay.class, d -> {
         d.setItemStack(stack);
         d.setBillboard(Display.Billboard.CENTER);
         d.setPersistent(false);
         d.setTeleportDuration(2);
         d.setInterpolationDuration(2);
         d.setViewRange(3.0F);
         d.setBrightness(new Display.Brightness(15, 15));
         d.setTransformation(size(scale));
      });
   }

   private static Transformation size(float scale) {
      return new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f(scale), new AxisAngle4f());
   }

   private void startSummon(Session s, UUID owner) {
      Summon m = new Summon();
      m.owner = owner;
      Location top = s.beacon.getLocation().add(0.5, 1.3, 0.5);
      m.summoner = this.display(top.clone(), this.plugin.relics().create(Relics.Relic.SUMMONER), 0.7F);
      m.reroll = this.display(top.clone(), this.plugin.relics().create(Relics.Relic.REROLL), 0.7F);
      s.summon = m;
      top.getWorld().playSound(top, Sound.BLOCK_AMETHYST_BLOCK_RESONATE, 3.0F, 0.6F);
      top.getWorld().playSound(top, Sound.BLOCK_RESPAWN_ANCHOR_CHARGE, 2.0F, 0.7F);
   }

   private Location beamSpot(Session s, int i) {
      double a = s.age * 0.04 + i * Math.PI * 2.0 / GLASS.length;
      return s.beacon.getLocation().add(0.5 + Math.cos(a) * 0.3, 1.0, 0.5 + Math.sin(a) * 0.3);
   }

   private void buildBeam(Session s) {
      for (int i = 0; i < GLASS.length; i++) {
         Material glass = GLASS[i];
         s.beam.add(s.beacon.getWorld().spawn(this.beamSpot(s, i), BlockDisplay.class, d -> {
            d.setBlock(glass.createBlockData());
            d.setPersistent(false);
            d.setTeleportDuration(4);
            d.setViewRange(ENDLESS);
            d.setBrightness(new Display.Brightness(15, 15));
            d.setTransformation(new Transformation(new Vector3f(-0.08F, 0.0F, -0.08F), new AxisAngle4f(),
                  new Vector3f(0.16F, SKY, 0.16F), new AxisAngle4f()));
         }));
      }

      this.buildSpiral(s);
   }

   /**
    * Nine coloured strands winding up around the beam. Every piece is one full turn, so they join up
    * whatever their height: the few above the clouds are stretched to reach as far as the beam.
    */
   private void buildSpiral(Session s) {
      if (!this.plugin.settings().resourcePack()) {
         return; // the shape is a model in the pack; without it there are only the sparks
      }

      ItemStack strands = new ItemStack(Material.PURPLE_STAINED_GLASS);
      ItemMeta meta = strands.getItemMeta();
      Models.apply(this.plugin, meta, "ritual_spiral");
      strands.setItemMeta(meta);
      float far = (SKY - TURN * TURNS) / FAR_TURNS;
      float bottom = 0.0F;

      for (int i = 0; i < TURNS + FAR_TURNS; i++) {
         float height = i < TURNS ? TURN : far;
         float middle = bottom + height / 2.0F;
         bottom += height;
         s.spiral.add(s.beacon.getWorld().spawn(this.spiralSpot(s), ItemDisplay.class, d -> {
            d.setItemStack(strands);
            d.setPersistent(false);
            d.setTeleportDuration(4);
            d.setViewRange(ENDLESS);
            d.setBrightness(new Display.Brightness(15, 15));
            // the model is 3 blocks tall
            d.setTransformation(new Transformation(new Vector3f(0.0F, middle, 0.0F), new AxisAngle4f(),
                  new Vector3f(1.0F, height / 3.0F, 1.0F), new AxisAngle4f()));
         }));
      }
   }

   /** Every piece stands on the beacon and turns together, which makes the strands climb. */
   private Location spiralSpot(Session s) {
      Location at = s.beacon.getLocation().add(0.5, 1.0, 0.5);
      at.setYaw(-(s.age * 5.0F % 360.0F));
      return at;
   }

   private void beam(Session s) {
      if (s.age % 4 == 0) {
         for (int i = 0; i < s.beam.size(); i++) {
            s.beam.get(i).teleport(this.beamSpot(s, i));
         }

         Location turned = this.spiralSpot(s);
         s.spiral.forEach(d -> d.teleport(turned));
      }

      if (s.age % 2 == 0) {
         World world = s.beacon.getWorld();

         for (int i = 0; i < BEAM.length; i++) {
            double rise = (s.age * 0.15 + i * 12.0 / BEAM.length) % 12.0;
            double a = s.age * 0.12 + i * Math.PI * 2.0 / BEAM.length;
            Location at = s.beacon.getLocation().add(0.5 + Math.cos(a) * 0.85, 1.0 + rise, 0.5 + Math.sin(a) * 0.85);
            world.spawnParticle(Particle.DUST, at, 1, new DustOptions(Color.fromRGB(BEAM[i]), 1.2F));
         }
      }

      if (s.age % 80 == 0) {
         s.beacon.getWorld().playSound(s.beacon.getLocation(), Sound.BLOCK_BEACON_AMBIENT, 2.0F, 1.0F);
      }
   }

   private static void dust(World world, Location at, int rgb, float size) {
      world.spawnParticle(Particle.DUST, at, 1, new DustOptions(Color.fromRGB(rgb), size));
   }

   /** 15 seconds: offering, gathering, stars closing in, a held breath, then the burst. */
   private void animate(Session s, Summon m) {
      int t = m.age++;
      World world = s.beacon.getWorld();
      Location base = s.beacon.getLocation().add(0.5, 1.0, 0.5);
      Location heart = base.clone().add(0.0, 3.0, 0.0);
      StarType[] types = StarType.values();

      // A turning circle of light on the altar, in every star's colour
      if (t < 270 && t % 3 == 0) {
         for (int i = 0; i < 48; i++) {
            double a = i * Math.PI / 24.0 + t * 0.03;
            dust(world, base.clone().add(Math.cos(a) * 3.2, 0.1, Math.sin(a) * 3.2), types[(i / 6) % types.length].main, 1.2F);
            if (i % 2 == 0) {
               double b = i * Math.PI / 24.0 - t * 0.05;
               dust(world, base.clone().add(Math.cos(b) * 2.0, 0.1, Math.sin(b) * 2.0), 0xD9A8FF, 0.8F);
            }
         }
      }

      // The two offerings rise, circle each other and melt together
      if (t < 60) {
         double p = t / 60.0;
         double r = 1.3 * (1.0 - p * p);
         double a = t * 0.25;
         m.summoner.teleport(base.clone().add(Math.cos(a) * r, 0.3 + 2.7 * p, Math.sin(a) * r));
         m.reroll.teleport(base.clone().add(-Math.cos(a) * r, 0.3 + 2.7 * p, -Math.sin(a) * r));
         dust(world, m.summoner.getLocation(), 0xD9A8FF, 1.0F);
         dust(world, m.reroll.getLocation(), 0xFFFFFF, 1.0F);
      } else if (t == 60) {
         m.summoner.remove();
         m.reroll.remove();
         m.wisp = this.display(heart.clone(), this.plugin.stardust().create(1), 0.1F);
         world.spawnParticle(Particle.END_ROD, heart, 40, 0.1, 0.1, 0.1, 0.15);
         world.playSound(heart, Sound.ENTITY_ALLAY_AMBIENT_WITH_ITEM, 2.0F, 0.7F);

         for (int i = 0; i < types.length; i++) {
            m.stars.add(this.display(heart.clone(), this.plugin.starItem().create(types[i]), 0.9F));
         }
      }

      // Motes of light streaming in from all around
      if (t > 20 && t < 250) {
         for (int i = 0; i < 6; i++) {
            double a = Math.random() * Math.PI * 2.0;
            double r = 3.0 + Math.random() * 4.0;
            // ENCHANT flies from (position + offset) to the position
            world.spawnParticle(Particle.ENCHANT, heart, 0, Math.cos(a) * r, Math.random() * 3.0 - 2.0, Math.sin(a) * r, 1.0);
         }
      }

      // Every star type circles the wisp, closing in and speeding up
      if (t >= 60 && t < 250) {
         double p = (t - 60) / 190.0;
         double r = t < 215 ? 4.0 - 2.2 * p : (4.0 - 2.2 * 0.816) * (250 - t) / 35.0;
         double angle = (t - 60) * 0.05 + p * p * 14.0;

         for (int i = 0; i < m.stars.size(); i++) {
            double a = angle + i * Math.PI * 2.0 / m.stars.size();
            Location at = heart.clone().add(Math.cos(a) * r, Math.sin(t * 0.09 + i * Math.PI) * 0.7, Math.sin(a) * r);
            m.stars.get(i).teleport(at);
            this.starTrail(world, types[i], at, t);
            // Threads of light from each star into the wisp
            if (t > 110 && t % 3 == 0) {
               for (double k = (t % 9) / 30.0; k < 1.0; k += 0.3) {
                  dust(world, at.clone().add(heart.toVector().subtract(at.toVector()).multiply(k)), types[i].light, 0.7F);
               }
            }
         }
      }

      // The wisp grows, breathes, and trails a double helix
      if (t > 60 && t < 270) {
         float grow = (float) Math.min(1.0, (t - 60) / 180.0);
         float breath = (float) (Math.sin(t * (t < 215 ? 0.2 : 0.7)) * 0.1);
         float scale = t < 258 ? 0.2F + grow * 1.2F + breath : Math.max(0.15F, 1.4F - (t - 258) * 0.11F);
         m.wisp.setInterpolationDelay(0);
         m.wisp.setTransformation(size(scale));
         Location bob = heart.clone().add(0.0, Math.sin(t * 0.08) * 0.2, 0.0);
         m.wisp.teleport(bob);

         for (int side = 0; side < 2; side++) {
            for (int k = 0; k < 5; k++) {
               double a = t * 0.3 + side * Math.PI - k * 0.45;
               double r = 0.4 + grow * 0.5;
               world.spawnParticle(Particle.DUST, bob.clone().add(Math.cos(a) * r, -0.3 - k * 0.45, Math.sin(a) * r), 1,
                     side == 0 ? WISP : GLINT);
            }
         }

         if (t % 4 == 0) {
            world.spawnParticle(Particle.END_ROD, bob, 3, 0.2, 0.2, 0.2, 0.03);
         }
      }

      // Sound builds up
      if (t > 60 && t < 215 && t % 8 == 0) {
         world.playSound(heart, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 2.5F, 0.5F + (t - 60) / 110.0F);
      }

      if (t >= 215 && t < 258 && t % (t < 240 ? 10 : 5) == 0) {
         world.playSound(heart, Sound.ENTITY_WARDEN_HEARTBEAT, 3.0F, 1.0F + (t - 215) / 60.0F);
      }

      if (t == 250) {
         m.stars.forEach(Entity::remove);
         m.stars.clear();
         world.spawnParticle(Particle.END_ROD, heart, 60, 0.2, 0.2, 0.2, 0.1);
         world.playSound(heart, Sound.BLOCK_BEACON_DEACTIVATE, 3.0F, 1.8F);
      }

      // The burst: a shell and a shockwave ring for each star colour
      if (t == 270) {
         world.spawnParticle(Particle.EXPLOSION_EMITTER, heart, 1);
         world.spawnParticle(Particle.FIREWORK, heart, 200, 0.2, 0.2, 0.2, 0.5);
         world.playSound(heart, Sound.ENTITY_FIREWORK_ROCKET_LARGE_BLAST, 4.0F, 0.8F);
         world.playSound(heart, Sound.ENTITY_LIGHTNING_BOLT_THUNDER, 2.0F, 1.6F);
         world.playSound(heart, Sound.ENTITY_PLAYER_LEVELUP, 2.0F, 0.6F);
      }

      if (t >= 270 && t < 286) {
         double out = (t - 269) * 0.42;

         for (int c = 0; c < types.length; c++) {
            for (int i = c; i < 120; i += types.length) {
               double y = 1.0 - 2.0 * (i + 0.5) / 120.0;
               double ring = Math.sqrt(1.0 - y * y);
               double a = i * 2.39996 + t * 0.1;
               dust(world, heart.clone().add(Math.cos(a) * ring * out, y * out, Math.sin(a) * ring * out), types[c].main, 1.8F);
            }

            double wave = Math.max(0.0, out - c * 0.9);
            for (int i = 0; i < 40; i++) {
               double a = i * Math.PI / 20.0;
               dust(world, base.clone().add(Math.cos(a) * wave, 0.2 + c * 0.15, Math.sin(a) * wave), types[c].light, 1.4F);
            }
         }
      }

      // What is left drifts down as stardust
      if (t >= 274 && t < SUMMON_TICKS) {
         double p = (t - 274) / (double) (SUMMON_TICKS - 274);
         Location at = heart.clone().add(Math.sin(t * 0.4) * 0.3 * (1.0 - p), -2.6 * p, Math.cos(t * 0.4) * 0.3 * (1.0 - p));
         m.wisp.setInterpolationDelay(0);
         m.wisp.setTransformation(size(0.6F));
         m.wisp.teleport(at);
         world.spawnParticle(Particle.DUST, at, 4, 0.12, 0.2, 0.12, WISP);
         world.spawnParticle(Particle.END_ROD, at, 1, 0.1, 0.1, 0.1, 0.01);
      }

      if (t >= SUMMON_TICKS) {
         this.finish(s, m);
      }
   }

   private void starTrail(World world, StarType type, Location at, int t) {
      world.spawnParticle(Particle.DUST, at, 3, 0.1, 0.1, 0.1, new DustOptions(type.color, 1.2F));
      if (type == StarType.OCEAN) {
         world.spawnParticle(Particle.SPLASH, at, 5, 0.15, 0.1, 0.15);
         world.spawnParticle(Particle.FALLING_WATER, at, 2, 0.15, 0.1, 0.15);
      } else if (type == StarType.VOID) {
         world.spawnParticle(Particle.REVERSE_PORTAL, at, 6, 0.1, 0.1, 0.1, 0.02);
         world.spawnParticle(Particle.SQUID_INK, at, 1, 0.1, 0.1, 0.1, 0.01);
      } else if (t % 2 == 0) {
         world.spawnParticle(Particle.ELECTRIC_SPARK, at, 5, 0.15, 0.15, 0.15, 0.1);
      }
   }

   private void finish(Session s, Summon m) {
      World world = s.beacon.getWorld();
      Location top = s.beacon.getLocation().add(0.5, 1.15, 0.5);
      m.wisp.remove();
      Item item = world.dropItem(top, this.plugin.stardust().create(1), drop -> {
         drop.setVelocity(new org.bukkit.util.Vector(0, 0, 0));
         drop.setOwner(m.owner);
         drop.setInvulnerable(true);
         drop.setUnlimitedLifetime(true);
         drop.setGlowing(true);
         drop.getPersistentDataContainer().set(this.reward, PersistentDataType.BYTE, (byte) 1);
      });
      world.playSound(item.getLocation(), Sound.BLOCK_AMETHYST_CLUSTER_BREAK, 2.0F, 1.2F);
      s.summon = null;
      Player owner = Bukkit.getPlayer(m.owner);
      if (owner != null) {
         owner.sendMessage(Text.info("Your stardust has formed. Only you can pick it up"));
      }
   }

   private void cancelSummon(Session s) {
      Summon m = s.summon;
      if (m == null) {
         return;
      }

      s.summon = null;
      m.stars.forEach(Entity::remove);
      for (ItemDisplay d : new ItemDisplay[]{m.summoner, m.reroll, m.wisp}) {
         if (d != null) {
            d.remove();
         }
      }

      // Give the offerings back
      Location top = s.beacon.getLocation().add(0.5, 1.2, 0.5);
      for (Relics.Relic relic : Relics.Relic.values()) {
         Item item = s.beacon.getWorld().dropItem(top, this.plugin.relics().create(relic));
         item.setOwner(m.owner);
         item.setUnlimitedLifetime(true);
      }
   }

   private void end(Session s, String message) {
      this.cancelSummon(s);
      s.beam.forEach(Entity::remove);
      s.spiral.forEach(Entity::remove);
      this.sessions.remove(s.beacon);
      World world = s.beacon.getWorld();
      int x = s.beacon.getX() >> 4;
      int z = s.beacon.getZ() >> 4;
      if (this.sessions.keySet().stream().noneMatch(b -> b.getWorld().equals(world) && b.getX() >> 4 == x && b.getZ() >> 4 == z)) {
         world.removePluginChunkTicket(x, z, this.plugin);
      }

      world.playSound(s.beacon.getLocation(), Sound.BLOCK_BEACON_DEACTIVATE, 3.0F, 0.8F);
      Bukkit.broadcast(Text.info(message));
   }

   public void shutdown() {
      for (Session s : new ArrayList<>(this.sessions.values())) {
         this.end(s, "The stardust summoning ritual has ended");
      }
   }
}
