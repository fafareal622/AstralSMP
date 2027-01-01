package apieced.astralsmp;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

/** The Star Reroll and Stardust Summoner items and their recipes. */
public class Relics implements Listener {
   public enum Relic {
      REROLL("Star Reroll", "blank_star", 0xFFFFFF, 0xB9BED0, "Right-click to trade your star for another"),
      SUMMONER("Stardust Summoner", "stardust_summoner", 0xE3B5FF, 0x8F8BFF, "Throw onto a ritual beacon with a Star Reroll");

      final String display;
      final String model;
      final int from;
      final int to;
      final String hint;

      Relic(String display, String model, int from, int to, String hint) {
         this.display = display;
         this.model = model;
         this.from = from;
         this.to = to;
         this.hint = hint;
      }
   }

   private final AstralPlugin plugin;
   private final NamespacedKey key;
   private final Map<UUID, Integer> lastUse = new HashMap<>();
   private final Random random = new Random();

   public Relics(AstralPlugin plugin) {
      this.plugin = plugin;
      this.key = new NamespacedKey(plugin, "relic");
   }

   public ItemStack create(Relic relic) {
      ItemStack item = new ItemStack(Material.NETHER_STAR);
      ItemMeta meta = item.getItemMeta();
      meta.displayName(Text.fade("✦ " + relic.display, relic.from, relic.to));
      meta.lore(List.of(Text.grey(relic.hint)));
      meta.setMaxStackSize(1);
      Models.apply(this.plugin, meta, relic.model);
      meta.getPersistentDataContainer().set(this.key, PersistentDataType.STRING, relic.name());
      item.setItemMeta(meta);
      return item;
   }

   public Relic read(ItemStack item) {
      if (item == null || !item.hasItemMeta()) {
         return null;
      }

      String name = item.getItemMeta().getPersistentDataContainer().get(this.key, PersistentDataType.STRING);
      return name == null ? null : Relic.valueOf(name);
   }

   public void registerRecipes() {
      NamespacedKey rerollKey = new NamespacedKey(this.plugin, "star_reroll");
      Bukkit.removeRecipe(rerollKey);
      ShapedRecipe reroll = new ShapedRecipe(rerollKey, this.create(Relic.REROLL));
      reroll.shape("EDE", "DND", "EDE");
      reroll.setIngredient('E', Material.ECHO_SHARD);
      reroll.setIngredient('D', Material.DIAMOND_BLOCK);
      reroll.setIngredient('N', Material.NETHER_STAR);
      Bukkit.addRecipe(reroll);

      NamespacedKey summonerKey = new NamespacedKey(this.plugin, "stardust_summoner");
      Bukkit.removeRecipe(summonerKey);
      ShapedRecipe summoner = new ShapedRecipe(summonerKey, this.create(Relic.SUMMONER));
      summoner.shape("BIB", "INB", "BIB");
      summoner.setIngredient('B', Material.DRAGON_BREATH);
      summoner.setIngredient('I', Material.NETHERITE_INGOT);
      summoner.setIngredient('N', Material.NETHER_STAR);
      Bukkit.addRecipe(summoner);
   }

   @EventHandler
   public void onUse(PlayerInteractEvent event) {
      Action action = event.getAction();
      if (action != Action.RIGHT_CLICK_AIR && action != Action.RIGHT_CLICK_BLOCK) {
         return;
      }

      ItemStack item = event.getItem();
      if (this.read(item) != Relic.REROLL) {
         return;
      }

      Player p = event.getPlayer();
      if (event.getClickedBlock() != null && event.getClickedBlock().getType().isInteractable() && !p.isSneaking()) {
         return;
      }

      event.setCancelled(true);
      UUID id = p.getUniqueId();
      int tick = this.plugin.getServer().getCurrentTick();
      if (tick - this.lastUse.getOrDefault(id, -20) < 20) {
         return;
      }

      this.lastUse.put(id, tick);
      if (this.plugin.combatTag().stops(p, CombatRules.Rule.STAR_CHANGES)) {
         return;
      }

      StarType current = this.plugin.data().type(id);
      if (current == null || this.plugin.animation().isRunning(id)) {
         p.sendMessage(Text.error("Equip a star first"));
         return;
      }

      List<StarType> others = new ArrayList<>(Arrays.asList(StarType.values()));
      others.remove(current);
      item.setAmount(item.getAmount() - 1);
      this.plugin.stars().reset(p);
      this.plugin.animation().give(p, others.get(this.random.nextInt(others.size())));
      p.playSound(p.getLocation(), Sound.ITEM_TOTEM_USE, 0.6F, 1.4F);
      p.sendMessage(Text.info("Your star is being rerolled"));
   }

   /** Teaches the recipes, and gives older stars and stardust their new textures. */
   @EventHandler
   public void onJoin(PlayerJoinEvent event) {
      Player p = event.getPlayer();
      p.discoverRecipe(new NamespacedKey(this.plugin, "star_reroll"));
      p.discoverRecipe(new NamespacedKey(this.plugin, "stardust_summoner"));
      ItemStack[] contents = p.getInventory().getContents();

      for (int slot = 0; slot < contents.length; slot++) {
         ItemStack item = contents[slot];
         if (this.plugin.stardust().is(item)) {
            p.getInventory().setItem(slot, this.plugin.stardust().create(item.getAmount()));
         } else if (this.plugin.starItem().read(item) != null) {
            p.getInventory().setItem(slot, this.plugin.starItem().create(this.plugin.starItem().read(item)));
         }
      }
   }
}
