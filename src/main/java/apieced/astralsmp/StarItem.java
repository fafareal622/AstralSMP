package apieced.astralsmp;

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
    private final Plugin plugin;

    public StarItem(Plugin plugin) {
        this.plugin = plugin;
        key = new NamespacedKey(plugin, "star");
    }

    public ItemStack create(StarType type) {
        ItemStack item = new ItemStack(Material.NETHER_STAR);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(Text.fade("✦ " + type.display + " Star", type.light, type.main));
        meta.lore(List.of(
                Text.grey("Primary: " + type.abilityName(Ability.PRIMARY)),
                Text.grey("Secondary: " + type.abilityName(Ability.SECONDARY)),
                Text.grey(type.has(Ability.TERTIARY) ? "Tertiary: " + type.abilityName(Ability.TERTIARY) : " "),
                Text.grey("Equip it in your star slot")));
        meta.setMaxStackSize(1);
        Models.apply(plugin, meta, type.name().toLowerCase(java.util.Locale.ROOT) + "_star");
        meta.getPersistentDataContainer().set(key, PersistentDataType.STRING, type.name());
        item.setItemMeta(meta);
        return item;
    }

    /** True for any star, including types that no longer exist. Those shouldn't become crafting material. */
    public boolean is(ItemStack item) {
        return name(item) != null;
    }

    /** The star's type, or null if this isn't a star that can be used. */
    public StarType read(ItemStack item) {
        String name = name(item);
        return name == null ? null : StarType.parse(name);
    }

    private String name(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return null;
        return item.getItemMeta().getPersistentDataContainer().get(key, PersistentDataType.STRING);
    }
}
