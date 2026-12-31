package apieced.astralsmp;

import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import java.util.List;

public class StardustItem {
    private final NamespacedKey key;
    private final Plugin plugin;

    public StardustItem(Plugin plugin) {
        this.plugin = plugin;
        key = new NamespacedKey(plugin, "stardust");
    }

    public ItemStack create(int amount) {
        ItemStack item = new ItemStack(Material.ECHO_SHARD, amount);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(Text.fade("✦ Stardust", 0xE3B5FF, 0x8F8BFF));
        meta.lore(List.of(Text.grey("Right-click to feed your star")));
        Models.apply(plugin, meta, "stardust");
        meta.getPersistentDataContainer().set(key, PersistentDataType.BYTE, (byte) 1);
        item.setItemMeta(meta);
        return item;
    }

    public boolean is(ItemStack item) {
        return item != null && item.hasItemMeta()
                && item.getItemMeta().getPersistentDataContainer().has(key, PersistentDataType.BYTE);
    }
}
