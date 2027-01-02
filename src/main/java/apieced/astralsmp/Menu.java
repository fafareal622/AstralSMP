package apieced.astralsmp;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.stream.IntStream;

/** A six row menu made of buttons, for admins unless it says otherwise. Nothing can be put into it or taken out of it. */
public final class Menu implements InventoryHolder {
    /** The backgrounds in the pack, in the order art.py draws them: open sky, a grid of slots, and the cooldown table. */
    enum Backdrop { PLAIN, GRID, TABLE }

    static final int ROW = 9, LIGHT = 0xE3B5FF, MAIN = 0x8F8BFF, GREEN = 0x7DFF9B, RED = 0xFF6B6B, GOLD = 0xFFD75E;

    private final AstralPlugin plugin;
    private final Inventory inventory;
    private final Map<Integer, Consumer<ClickType>> buttons = new HashMap<>();
    private Consumer<ItemStack> picked;
    private boolean forEveryone;

    Menu(AstralPlugin plugin, String title, Backdrop backdrop) {
        this.plugin = plugin;
        boolean pack = plugin.settings().resourcePack();
        Component name = Text.fade(title, pack ? 0xF4E6FF : 0x8F4BD8, pack ? 0xB9A6FF : 0x4B4FD8);
        inventory = Bukkit.createInventory(this, 6 * ROW, pack ? Glyphs.menu(backdrop.ordinal(), name) : name);
    }

    /** Lets players who aren't admins use it too. */
    Menu forEveryone() {
        forEveryone = true;
        return this;
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }

    /** Opens it at the next tick, because Minecraft doesn't allow it in the middle of a click. */
    void open(Player p) {
        plugin.getServer().getScheduler().runTask(plugin, () -> {
            if (p.isOnline()) p.openInventory(inventory);
        });
    }

    /** Empties it, to be drawn again. Without the pack, dark glass stands in for the background. */
    void clear() {
        buttons.clear();
        inventory.clear();
        if (plugin.settings().resourcePack()) return;
        ItemStack blank = new ItemStack(Material.BLACK_STAINED_GLASS_PANE);
        ItemMeta meta = blank.getItemMeta();
        meta.setHideTooltip(true);
        blank.setItemMeta(meta);
        for (int slot = 0; slot < inventory.getSize(); slot++) inventory.setItem(slot, blank);
    }

    void show(int slot, ItemStack icon) {
        inventory.setItem(slot, icon);
    }

    void button(int slot, ItemStack icon, Runnable action) {
        button(slot, icon, click -> action.run());
    }

    void button(int slot, ItemStack icon, Consumer<ClickType> action) {
        show(slot, icon);
        buttons.put(slot, action);
    }

    /** What happens when an item in the player's own inventory is clicked. */
    void onPick(Consumer<ItemStack> picked) {
        this.picked = picked;
    }

    // Icons

    /** An icon from the pack, or this item without it. */
    ItemStack icon(Material plain, String model, Component name, Component... lore) {
        ItemStack item = icon(plain, name, lore);
        ItemMeta meta = item.getItemMeta();
        Models.apply(plugin, meta, model);
        item.setItemMeta(meta);
        return item;
    }

    /** Null keeps the item's own name. */
    static ItemStack icon(Material type, Component name, Component... lore) {
        ItemStack item = new ItemStack(type);
        ItemMeta meta = item.getItemMeta();
        if (name != null) meta.displayName(name);
        meta.lore(Arrays.asList(lore));
        meta.addItemFlags(ItemFlag.values()); // no attack damage, potion effects and so on
        item.setItemMeta(meta);
        return item;
    }

    /** Shows a number on the icon, as if it were that many items. */
    static ItemStack count(ItemStack item, int number) {
        if (number < 2 || number > 99) return item; // Minecraft can't show these
        ItemMeta meta = item.getItemMeta();
        meta.setMaxStackSize(99);
        item.setItemMeta(meta);
        item.setAmount(number);
        return item;
    }

    static Component title(String text) {
        return Text.fade(text, LIGHT, MAIN);
    }

    static Component plain(String text, int color) {
        return Text.fade(text, color, color);
    }

    /** The slots that centre this many icons in a row, with gaps between them or one in the middle if there is room. */
    static List<Integer> centred(int row, int count) {
        if (count > 4 && count % 2 == 0) { // the same on both sides of an empty middle
            return IntStream.range(0, count).mapToObj(i -> row * ROW + (ROW - count) / 2 + i + (i < count / 2 ? 0 : 1)).toList();
        }
        int step = count <= 4 ? 2 : 1, first = (ROW - (count - 1) * step) / 2;
        return IntStream.range(0, count).mapToObj(i -> row * ROW + first + i * step).toList();
    }

    /** Runs the buttons of every menu. */
    static final class Clicks implements Listener {
        @EventHandler
        public void onClick(InventoryClickEvent event) {
            if (!(event.getView().getTopInventory().getHolder(false) instanceof Menu menu)) return;
            event.setCancelled(true);
            if (!(event.getWhoClicked() instanceof Player p) || event.getClick() == ClickType.DOUBLE_CLICK) return; // both clicks already counted
            if (!menu.forEveryone && !p.hasPermission("astral.admin")) {
                menu.plugin.getServer().getScheduler().runTask(menu.plugin, () -> p.closeInventory());
                return;
            }
            Consumer<ClickType> action = menu.buttons.get(event.getRawSlot());
            ItemStack own = event.getRawSlot() >= menu.inventory.getSize() ? event.getCurrentItem() : null;
            if (action != null) action.accept(event.getClick());
            else if (menu.picked != null && own != null && !own.isEmpty()) menu.picked.accept(own);
            else return;
            p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 0.35f, 1.5f);
        }

        @EventHandler
        public void onDrag(InventoryDragEvent event) {
            if (event.getView().getTopInventory().getHolder(false) instanceof Menu) event.setCancelled(true);
        }
    }
}
