package apieced.astralsmp;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import java.util.List;

/** The physical star, seen when it is in the star slot or unequipped. */
public class StarItem {
    private final NamespacedKey key;

    public StarItem(Plugin plugin) {
        key = new NamespacedKey(plugin, "star");
    }

    public ItemStack create(StarType type) {
        ItemStack item = new ItemStack(Material.NETHER_STAR);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(Component.text("✦ " + type.display + " Star", TextColor.color(type.color.asRGB()))
                .decoration(TextDecoration.ITALIC, false));
        meta.lore(List.of(Component.text("Equip it with /astral star", NamedTextColor.GRAY)));
        meta.setMaxStackSize(1);
        meta.getPersistentDataContainer().set(key, PersistentDataType.STRING, type.name());
        item.setItemMeta(meta);
        return item;
    }

    public StarType read(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return null;
        String name = item.getItemMeta().getPersistentDataContainer().get(key, PersistentDataType.STRING);
        return name == null ? null : StarType.parse(name);
    }
}
