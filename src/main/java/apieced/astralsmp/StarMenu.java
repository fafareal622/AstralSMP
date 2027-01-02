package apieced.astralsmp;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import java.util.UUID;

/** The star equip slot. Opened with /astral star or by right-clicking the empty offhand slot. */
public class StarMenu implements Listener {
    private static final int SLOT = 4, INFO = 8, OFFHAND_RAW = 45;
    private final AstralPlugin plugin;

    private static class Holder implements InventoryHolder {
        Inventory inventory;
        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }

    public StarMenu(AstralPlugin plugin) {
        this.plugin = plugin;
    }

    public void open(Player p) {
        if (plugin.combatTag().stops(p, CombatRules.Rule.STAR_CHANGES)) return;
        Holder holder = new Holder();
        holder.inventory = Bukkit.createInventory(holder, 9, Text.fade("Star Slot", 0x8F4BD8, 0x4B4FD8));
        for (int i = 0; i < 9; i++) holder.inventory.setItem(i, named(Material.BLACK_STAINED_GLASS_PANE, " "));
        render(holder.inventory, p);
        p.openInventory(holder.inventory);
    }

    private void render(Inventory inv, Player p) {
        UUID id = p.getUniqueId();
        StarType type = plugin.data().type(id);
        inv.setItem(SLOT, type == null
                ? named(Material.LIGHT_BLUE_STAINED_GLASS_PANE, "Empty star slot: click a star in your inventory")
                : plugin.starItem().create(type));
        inv.setItem(INFO, named(Material.PAPER, "Stardust " + plugin.data().dust(id) + "/" + StarState.MAX_DUST
                + ": " + plugin.data().state(id).display));
    }

    private ItemStack named(Material material, String name) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(Text.grey(name));
        item.setItemMeta(meta);
        return item;
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player p)) return;
        Inventory top = event.getView().getTopInventory();

        // Right-click on the empty offhand slot of the normal inventory
        if (top.getType() == InventoryType.CRAFTING && event.getRawSlot() == OFFHAND_RAW
                && event.getClick() == ClickType.RIGHT && p.getGameMode() != GameMode.CREATIVE
                && event.getCursor().getType().isAir()
                && (event.getCurrentItem() == null || event.getCurrentItem().getType().isAir())) {
            event.setCancelled(true);
            plugin.getServer().getScheduler().runTask(plugin, () -> open(p));
            return;
        }
        if (!(top.getHolder() instanceof Holder)) return;
        event.setCancelled(true);
        UUID id = p.getUniqueId();
        if (plugin.animation().isRunning(id) || plugin.combatTag().stops(p, CombatRules.Rule.STAR_CHANGES)) return;
        StarType equipped = plugin.data().type(id);

        if (event.getRawSlot() == SLOT && equipped != null) {
            if (p.getInventory().firstEmpty() == -1) {
                p.sendMessage(Text.error("Your inventory is full"));
                return;
            }
            plugin.data().unequip(id);
            p.getInventory().addItem(plugin.starItem().create(equipped));
        } else if (event.getRawSlot() >= top.getSize()) {
            StarType clicked = plugin.starItem().read(event.getCurrentItem());
            if (clicked == null) return;
            // Swap in place so nothing can be lost or copied
            event.setCurrentItem(equipped == null ? null : plugin.starItem().create(equipped));
            plugin.data().setType(id, clicked);
        } else {
            return;
        }
        plugin.stars().reset(p);
        p.playSound(p.getLocation(), Sound.ITEM_ARMOR_EQUIP_NETHERITE, 1f, 1.3f);
        render(top, p);
    }

    @EventHandler
    public void onDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder() instanceof Holder) event.setCancelled(true);
    }
}
