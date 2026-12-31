package apieced.astralsmp;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.NamespacedKey;
import org.bukkit.OfflinePlayer;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerBucketEvent;
import org.bukkit.event.player.PlayerBucketFillEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Items that belong to a player. The owner is saved in the item and written on its last line. */
public class Ownership implements Listener {
    private static final String LABEL = "Owned by ";
    private final NamespacedKey key;

    public Ownership(Plugin plugin) {
        key = new NamespacedKey(plugin, "owner");
    }

    /** Null if nobody owns it. */
    public UUID owner(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return null;
        String id = item.getItemMeta().getPersistentDataContainer().get(key, PersistentDataType.STRING);
        return id == null ? null : UUID.fromString(id);
    }

    public boolean owns(OfflinePlayer p, ItemStack item) {
        return p.getUniqueId().equals(owner(item));
    }

    /** Gives the item an owner, in place of any it had. */
    public void set(ItemStack item, OfflinePlayer owner) {
        ItemMeta meta = item.getItemMeta();
        List<Component> lore = withoutLabel(meta.lore());
        lore.add(Text.grey(LABEL).append(Component.text(String.valueOf(owner.getName()), NamedTextColor.WHITE)));
        meta.lore(lore);
        meta.getPersistentDataContainer().set(key, PersistentDataType.STRING, owner.getUniqueId().toString());
        item.setItemMeta(meta);
    }

    public void clear(ItemStack item) {
        if (owner(item) == null) return;
        ItemMeta meta = item.getItemMeta();
        List<Component> lore = withoutLabel(meta.lore());
        meta.lore(lore.isEmpty() ? null : lore);
        meta.getPersistentDataContainer().remove(key);
        item.setItemMeta(meta);
    }

    static List<Component> withoutLabel(List<Component> lore) {
        List<Component> kept = new ArrayList<>(lore == null ? List.of() : lore);
        kept.removeIf(line -> PlainTextComponentSerializer.plainText().serialize(line).startsWith(Text.smallCaps(LABEL)));
        return kept;
    }

    // A bucket becomes a new item when it is filled or emptied, so it has to be given its owner again

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onFill(PlayerBucketFillEvent event) {
        keep(event);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onEmpty(PlayerBucketEmptyEvent event) {
        keep(event);
    }

    private void keep(PlayerBucketEvent event) {
        ItemStack before = event.getPlayer().getInventory().getItem(event.getHand()), after = event.getItemStack();
        UUID owner = owner(before);
        if (owner == null || after == null || after.isEmpty()) return;
        ItemStack kept = after.clone();
        ItemMeta meta = kept.getItemMeta();
        List<Component> lore = withoutLabel(meta.lore());
        List<Component> old = before.getItemMeta().lore();
        // the label is copied as it is, because the owner may not be the one using the bucket
        if (old != null) old.stream().filter(line -> withoutLabel(List.of(line)).isEmpty()).forEach(lore::add);
        meta.lore(lore);
        meta.getPersistentDataContainer().set(key, PersistentDataType.STRING, owner.toString());
        kept.setItemMeta(meta);
        event.setItemStack(kept);
    }
}
