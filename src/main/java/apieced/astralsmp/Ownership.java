package apieced.astralsmp;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCreativeEvent;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.event.inventory.PrepareSmithingEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerBucketEvent;
import org.bukkit.event.player.PlayerBucketFillEvent;
import org.bukkit.inventory.BrewerInventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Tools, weapons, armour and potions belong to whoever crafted them, brewed them or took them from the creative menu.
 * The owner is saved in the item and written on its last line.
 */
public class Ownership implements Listener {
    private static final String LABEL = "Owned by ";
    private final AstralPlugin plugin;
    private final NamespacedKey key;

    public Ownership(AstralPlugin plugin) {
        this.plugin = plugin;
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

    /** Whether this is a kind of item that gets an owner. Everything else would stop stacking for no reason. */
    private boolean canBeOwned(ItemStack item) {
        if (item == null || item.isEmpty() || plugin.isStarItem(item)) return false;
        Material type = item.getType();
        if (item.getItemMeta() instanceof PotionMeta potion) {
            // not water bottles, and not arrows
            return type != Material.TIPPED_ARROW && (potion.hasCustomEffects()
                    || potion.getBasePotionType() != null && !potion.getBasePotionType().getPotionEffects().isEmpty());
        }
        return type.getMaxDurability() > 0 || type.name().endsWith("BUCKET")
                || type.name().endsWith("_HORSE_ARMOR") || type.name().endsWith("_NAUTILUS_ARMOR");
    }

    /** The item with this player as its owner, or null if it stays as it is. Nobody loses an item they already own. */
    private ItemStack claimed(ItemStack item, HumanEntity p) {
        if (!(p instanceof Player owner) || !canBeOwned(item) || owner(item) != null) return null;
        ItemStack mine = item.clone();
        set(mine, owner);
        return mine;
    }

    /** Already on the result, so that it is right however many are made at once. */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onCraft(PrepareItemCraftEvent event) {
        ItemStack mine = claimed(event.getInventory().getResult(), event.getView().getPlayer());
        if (mine != null) event.getInventory().setResult(mine);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onSmith(PrepareSmithingEvent event) {
        ItemStack mine = claimed(event.getResult(), event.getView().getPlayer());
        if (mine != null) event.setResult(mine);
    }

    /** A potion belongs to whoever takes it out of the brewing stand. */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBrewed(InventoryClickEvent event) {
        if (!(event.getClickedInventory() instanceof BrewerInventory) || event.getSlot() > 2) return;
        ItemStack mine = claimed(event.getCurrentItem(), event.getWhoClicked());
        if (mine != null) event.setCurrentItem(mine);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onCreative(InventoryCreativeEvent event) {
        ItemStack mine = claimed(event.getCursor(), event.getWhoClicked());
        if (mine != null) event.setCursor(mine);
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
