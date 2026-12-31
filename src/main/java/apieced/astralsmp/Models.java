package apieced.astralsmp;

import org.bukkit.NamespacedKey;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.Plugin;

/** Points an item at its texture in the resource pack. */
public final class Models {
   private Models() {
   }

   public static void apply(Plugin plugin, ItemMeta meta, String name) {
      if (plugin.getConfig().getBoolean("use-resource-pack", true)) {
         meta.setItemModel(new NamespacedKey("astral", name));
      }
   }
}
