package apieced.astralsmp;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.Arrays;

/** /astral recipe: a look-only view of how the special items are crafted. */
public class RecipeMenu implements Listener {
    private final AstralPlugin plugin;

    private static class Holder implements InventoryHolder {
        Inventory inventory;

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }

    public RecipeMenu(AstralPlugin plugin) {
        this.plugin = plugin;
    }

    public void open(Player p) {
        Holder holder = new Holder();
        Inventory inv = Bukkit.createInventory(holder, 54, Text.fade("✦ Recipes", 0x7B4DFF, 0x1F8FCF));
        holder.inventory = inv;
        ItemStack blank = named(Material.BLACK_STAINED_GLASS_PANE, " ");
        for (int i = 0; i < inv.getSize(); i++) inv.setItem(i, blank);

        Material e = Material.ECHO_SHARD, d = Material.DIAMOND_BLOCK, n = Material.NETHER_STAR,
                b = Material.DRAGON_BREATH, i = Material.NETHERITE_INGOT;
        // The same shapes Relics registers
        grid(inv, 0, new Material[]{e, d, e, d, n, d, e, d, e});
        grid(inv, 3, new Material[]{b, i, b, i, n, b, b, i, b});
        inv.setItem(14, named(Material.ARROW, "Makes"));
        inv.setItem(41, named(Material.ARROW, "Makes"));
        inv.setItem(15, plugin.relics().create(Relics.Relic.REROLL));
        inv.setItem(42, plugin.relics().create(Relics.Relic.SUMMONER));
        inv.setItem(26, named(Material.BEACON, "Summoning ritual",
                "Put a beacon on a 3x3 of gold, iron, diamond, redstone,",
                "lapis, coal, copper, emerald and netherite blocks.",
                "Drop 3 player heads on the beacon, then a",
                "Stardust Summoner and a Star Reroll."));
        p.openInventory(inv);
    }

    private void grid(Inventory inv, int row, Material[] shape) {
        for (int k = 0; k < 9; k++) inv.setItem((row + k / 3) * 9 + 1 + k % 3, new ItemStack(shape[k]));
    }

    private static ItemStack named(Material material, String name, String... lore) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(Text.grey(name));
        meta.lore(Arrays.stream(lore).map(Text::grey).toList());
        item.setItemMeta(meta);
        return item;
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (event.getView().getTopInventory().getHolder() instanceof Holder) event.setCancelled(true);
    }

    @EventHandler
    public void onDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder() instanceof Holder) event.setCancelled(true);
    }
}
