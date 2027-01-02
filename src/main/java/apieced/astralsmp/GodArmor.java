package apieced.astralsmp;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

import java.util.ArrayList;
import java.util.List;

/** The God armour: netherite that gives whoever wears all four pieces the {@link Special}. */
public class GodArmor {
    public enum Piece {
        HELMET("God Helmet", Material.NETHERITE_HELMET, EquipmentSlot.HEAD),
        CHESTPLATE("God Chestplate", Material.NETHERITE_CHESTPLATE, EquipmentSlot.CHEST),
        LEGGINGS("God Leggings", Material.NETHERITE_LEGGINGS, EquipmentSlot.LEGS),
        BOOTS("God Boots", Material.NETHERITE_BOOTS, EquipmentSlot.FEET);

        final String display;
        final Material material;
        final EquipmentSlot slot;

        Piece(String display, Material material, EquipmentSlot slot) {
            this.display = display;
            this.material = material;
            this.slot = slot;
        }
    }

    private static final int LIGHT = 0x3DF5FF;
    private final NamespacedKey key;

    public GodArmor(Plugin plugin) {
        key = new NamespacedKey(plugin, "god_armor");
    }

    public ItemStack create(Piece piece) {
        ItemStack item = new ItemStack(piece.material);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(Text.fade(piece.display, LIGHT, 0xFF4FD8).decorate(TextDecoration.BOLD));
        List<Component> lore = new ArrayList<>(Text.lore("Wear the `full set` to slow time for everyone around you, but not for yourself.", LIGHT));
        lore.add(Component.empty());
        lore.add(Text.typed("/astral ability quaternary"));
        meta.lore(lore);
        meta.getPersistentDataContainer().set(key, PersistentDataType.STRING, piece.name());
        item.setItemMeta(meta);
        return item;
    }

    /** Whether the player is wearing all four pieces. */
    public boolean wornBy(Player p) {
        for (Piece piece : Piece.values()) {
            ItemStack item = p.getInventory().getItem(piece.slot);
            if (item == null || item.isEmpty()
                    || !piece.name().equals(item.getPersistentDataContainer().get(key, PersistentDataType.STRING))) return false;
        }
        return true;
    }
}
