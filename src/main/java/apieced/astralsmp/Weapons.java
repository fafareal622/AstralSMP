package apieced.astralsmp;

import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Tag;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

/** Which items are weapons, and the Fire Aspect that the Fire star lends to them. */
public class Weapons {
    private static final int LEVEL = 2;
    /** Marks a borrowed enchantment. Its value is the level the weapon had before. */
    private final NamespacedKey lent;

    public Weapons(Plugin plugin) {
        lent = new NamespacedKey(plugin, "lent_fire_aspect");
    }

    public static boolean isWeapon(ItemStack item) {
        if (item == null) return false;
        Material type = item.getType();
        return switch (type) {
            case MACE, TRIDENT, BOW, CROSSBOW -> true;
            default -> Tag.ITEMS_SWORDS.isTagged(type) || Tag.ITEMS_AXES.isTagged(type) || Tag.ITEMS_SPEARS.isTagged(type);
        };
    }

    /** Tridents, and any weapon with an enchantment of the water. */
    public static boolean isWater(ItemStack item) {
        return item != null && (item.getType() == Material.TRIDENT
                || isWeapon(item) && (item.containsEnchantment(Enchantment.IMPALING)
                || item.containsEnchantment(Enchantment.RIPTIDE)));
    }

    public void lendFire(ItemStack item) {
        if (!isWeapon(item)) return;
        int level = item.getEnchantmentLevel(Enchantment.FIRE_ASPECT);
        if (level >= LEVEL) return;
        ItemMeta meta = item.getItemMeta();
        meta.addEnchant(Enchantment.FIRE_ASPECT, LEVEL, true); // even on weapons that can't normally have it
        meta.getPersistentDataContainer().set(lent, PersistentDataType.INTEGER, level);
        item.setItemMeta(meta);
    }

    /** Puts the weapon back as it was before a Fire star held it. */
    public void takeFire(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return;
        ItemMeta meta = item.getItemMeta();
        Integer before = meta.getPersistentDataContainer().get(lent, PersistentDataType.INTEGER);
        if (before == null) return;
        meta.getPersistentDataContainer().remove(lent);
        meta.removeEnchant(Enchantment.FIRE_ASPECT);
        if (before > 0) meta.addEnchant(Enchantment.FIRE_ASPECT, before, true);
        item.setItemMeta(meta);
    }
}
