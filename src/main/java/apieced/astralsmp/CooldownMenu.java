package apieced.astralsmp;

import apieced.astralsmp.CombatRules.Found;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * /astral itemcd: a list of items with a cooldown, and a table for each with a column per star and a row for in and
 * out of combat. Cells are selected first and then changed with the buttons below, so many can change at once.
 */
public class CooldownMenu {
    private static final int BACK = 45, PREVIOUS = 47, ADD = 49, NEXT = 51, REMOVE = 53, PER_PAGE = 28;
    private static final List<Material> POPULAR = List.of(
            Material.ENDER_PEARL, Material.WIND_CHARGE, Material.GOLDEN_APPLE, Material.ENCHANTED_GOLDEN_APPLE,
            Material.CHORUS_FRUIT, Material.TOTEM_OF_UNDYING, Material.SHIELD,
            Material.MACE, Material.NETHERITE_SWORD, Material.NETHERITE_AXE, Material.NETHERITE_SPEAR,
            Material.TRIDENT, Material.BOW, Material.CROSSBOW,
            Material.POTION, Material.SPLASH_POTION, Material.LINGERING_POTION, Material.FIREWORK_ROCKET,
            Material.FISHING_ROD, Material.SNOWBALL, Material.COBWEB,
            Material.END_CRYSTAL, Material.RESPAWN_ANCHOR, Material.OBSIDIAN, Material.TNT,
            Material.LAVA_BUCKET, Material.WATER_BUCKET, Material.FLINT_AND_STEEL);

    /** One cell of the table. The star is null for everyone. */
    private record Cell(StarType star, boolean fighting) {}

    private final AstralPlugin plugin;

    public CooldownMenu(AstralPlugin plugin) {
        this.plugin = plugin;
    }

    private CombatRules rules() {
        return plugin.combatRules();
    }

    // The list

    public void open(Player p) {
        Menu menu = new Menu(plugin, "Item cooldowns", Menu.Backdrop.GRID);
        drawList(menu, p, 0);
        menu.onPick(item -> pick(p, item));
        menu.open(p);
    }

    private void drawList(Menu menu, Player p, int page) {
        menu.clear();
        List<Material> items = rules().items();
        int from = page * PER_PAGE;
        for (int i = from; i < Math.min(items.size(), from + PER_PAGE); i++) {
            Material item = items.get(i);
            menu.button(slot(i - from), named(item, summary(item)), () -> edit(p, item));
        }
        if (items.isEmpty()) {
            menu.button(22, menu.icon(Material.LIME_DYE, "menu_plus", Menu.title("No items yet"),
                    Text.grey("Click here to add the first one")), () -> add(p));
        }
        menu.button(BACK, menu.icon(Material.IRON_SWORD, "menu_combat", Menu.title("Combat settings")), () -> plugin.combatMenu().open(p));
        menu.button(ADD, menu.icon(Material.LIME_DYE, "menu_plus", Menu.plain("Add an item", Menu.GREEN),
                Text.grey("Or click any item in your inventory")), () -> add(p));
        if (page > 0) menu.button(PREVIOUS, menu.icon(Material.ARROW, "menu_back", Menu.title("Previous page")), () -> drawList(menu, p, page - 1));
        if (items.size() > from + PER_PAGE) {
            menu.button(NEXT, menu.icon(Material.ARROW, "menu_next", Menu.title("Next page")), () -> drawList(menu, p, page + 1));
        }
    }

    private Component[] summary(Material item) {
        List<Component> lore = new ArrayList<>();
        lore.add(Text.grey("Out of combat: ").append(time(rules().find(item, null, false))));
        lore.add(Text.grey("In combat: ").append(time(rules().find(item, null, true))));
        List<String> own = Arrays.stream(StarType.values())
                .filter(star -> rules().own(item, star, false) != null || rules().own(item, star, true) != null)
                .map(star -> star.display).toList();
        if (!own.isEmpty()) lore.add(Text.grey("Different for: ").append(Menu.plain(String.join(", ", own), Menu.LIGHT)));
        lore.add(Component.empty());
        lore.add(Menu.plain("Click to change", Menu.GOLD));
        return lore.toArray(Component[]::new);
    }

    private static Component time(Found found) {
        return found == null ? Menu.plain("as in Minecraft", 0x9A93AD) : Menu.plain(seconds(found.seconds()), Menu.GOLD);
    }

    private static String seconds(int seconds) {
        return seconds == 0 ? "no cooldown" : seconds + "s";
    }

    // Adding an item

    private void add(Player p) {
        Menu menu = new Menu(plugin, "Add an item", Menu.Backdrop.GRID);
        menu.clear();
        for (int i = 0; i < POPULAR.size(); i++) {
            Material item = POPULAR.get(i);
            menu.button(slot(i), named(item, Menu.plain(rules().has(item) ? "Already added · Click to change" : "Click to add", Menu.GOLD)),
                    () -> choose(p, item));
        }
        menu.show(4, Menu.icon(Material.CHEST, Menu.title("Want something else?"), Text.grey("Click any item in your inventory")));
        menu.button(BACK, CombatMenu.back(menu), () -> open(p));
        menu.onPick(item -> pick(p, item));
        menu.open(p);
    }

    private void pick(Player p, ItemStack item) {
        if (plugin.isStarItem(item) || ItemCooldowns.trigger(item.getType()) == null) {
            p.sendMessage(Text.error("That item can't have a cooldown"));
        } else {
            choose(p, item.getType());
        }
    }

    private void choose(Player p, Material item) {
        if (!rules().has(item)) {
            rules().add(item);
            rules().save();
        }
        edit(p, item);
    }

    // The table

    private void edit(Player p, Material item) {
        Menu menu = new Menu(plugin, "Edit cooldown", Menu.Backdrop.TABLE);
        drawTable(menu, p, item, new LinkedHashSet<>(List.of(new Cell(null, false))), false);
        menu.open(p);
    }

    /**
     * @param selected what the buttons at the bottom change
     * @param sure whether the remove button was clicked once already
     */
    private void drawTable(Menu menu, Player p, Material item, Set<Cell> selected, boolean sure) {
        menu.clear();
        String trigger = ItemCooldowns.trigger(item); // null only if it was typed into combat.yml
        menu.show(4, named(item, Text.grey(trigger == null ? "Nothing starts this cooldown" : "Starts when " + trigger)));
        List<StarType> stars = new ArrayList<>(Arrays.asList(StarType.values()));
        stars.addFirst(null); // everyone
        for (boolean fighting : new boolean[]{false, true}) {
            int row = fighting ? 3 : 2;
            List<Cell> cells = stars.stream().map(star -> new Cell(star, fighting)).toList();
            menu.button(row * Menu.ROW + 1, fighting
                    ? menu.icon(Material.IRON_SWORD, "menu_combat", Menu.plain("In combat", Menu.RED), Text.grey("Click to select the whole row"))
                    : menu.icon(Material.OAK_SAPLING, "menu_calm", Menu.plain("Out of combat", Menu.GREEN), Text.grey("Click to select the whole row")),
                    click -> drawTable(menu, p, item, select(selected, cells, click), false));
            for (int i = 0; i < cells.size(); i++) {
                Cell cell = cells.get(i);
                menu.button(row * Menu.ROW + 2 + i, cellIcon(menu, item, cell, selected.contains(cell)),
                        click -> drawTable(menu, p, item, select(selected, List.of(cell), click), false));
            }
        }
        for (int i = 0; i < stars.size(); i++) {
            StarType star = stars.get(i);
            Component[] lore = star == null
                    ? new Component[]{Text.grey("Counts for every star that has nothing of its own"), Text.grey("Click to select the column")}
                    : new Component[]{Text.grey("Click to select the column")};
            ItemStack head = star == null ? Menu.icon(Material.PLAYER_HEAD, Menu.title("Everyone"), lore)
                    : menu.icon(Material.NETHER_STAR, star.name().toLowerCase(Locale.ROOT) + "_star",
                    Text.fade(star.display + " star", star.light, star.main), lore);
            menu.button(Menu.ROW + 2 + i, head,
                    click -> drawTable(menu, p, item, select(selected, List.of(new Cell(star, false), new Cell(star, true)), click), false));
        }

        int slot = BACK + 1;
        for (int step : new int[]{-60, -10, -1, 0, 1, 10, 60}) {
            if (step == 0) {
                menu.button(slot++, menu.icon(Material.WHITE_DYE, "menu_reset", Menu.title("Clear"),
                        Text.grey("The selected times follow the others again")), () -> {
                    selected.forEach(cell -> rules().set(item, cell.star(), cell.fighting(), null));
                    rules().save();
                    drawTable(menu, p, item, selected, false);
                });
            } else {
                menu.button(slot++, CombatMenu.step(menu, step, Math.abs(step) + "s"), () -> {
                    change(item, selected, step);
                    rules().save();
                    drawTable(menu, p, item, selected, false);
                });
            }
        }
        menu.button(BACK, CombatMenu.back(menu), () -> open(p));
        menu.button(REMOVE, menu.icon(Material.BARRIER, "menu_delete", Menu.plain(sure ? "Click again to remove" : "Remove this item", Menu.RED),
                Text.grey("It goes back to how it is in Minecraft")), () -> {
            if (!sure) {
                drawTable(menu, p, item, selected, true);
                return;
            }
            rules().remove(item);
            rules().save();
            open(p);
        });
    }

    /** A plain click selects only these. With shift they are added, or taken away if all of them were selected. */
    private static Set<Cell> select(Set<Cell> before, List<Cell> cells, ClickType click) {
        if (!click.isShiftClick()) return new LinkedHashSet<>(cells);
        Set<Cell> after = new LinkedHashSet<>(before);
        if (!after.addAll(cells) && after.size() > cells.size()) cells.forEach(after::remove);
        return after;
    }

    /** A time that isn't set yet starts from the one it follows. */
    private void change(Material item, Set<Cell> selected, int step) {
        Map<Cell, Integer> times = new LinkedHashMap<>(); // all worked out first, because some follow others
        for (Cell cell : selected) {
            Found now = rules().find(item, cell.star(), cell.fighting());
            times.put(cell, (now == null ? 0 : now.seconds()) + step);
        }
        times.forEach((cell, seconds) -> rules().set(item, cell.star(), cell.fighting(), seconds));
    }

    private ItemStack cellIcon(Menu menu, Material item, Cell cell, boolean selected) {
        Integer own = rules().own(item, cell.star(), cell.fighting());
        Found found = rules().find(item, cell.star(), cell.fighting());
        String model = own == null ? "menu_unset" : own == 0 ? "menu_zero" : cell.fighting() ? "menu_time_combat" : "menu_time";
        Material plain = own == null ? Material.GRAY_DYE : own == 0 ? Material.FEATHER : Material.CLOCK;
        Component name = found == null ? Menu.plain("As in Minecraft", 0x9A93AD)
                : Menu.plain(seconds(found.seconds()), own == null ? 0xB9B2CC : Menu.GOLD);
        List<Component> lore = new ArrayList<>();
        lore.add(Text.grey((cell.star() == null ? "Everyone" : cell.star().display + " star") + ", "
                + (cell.fighting() ? "in combat" : "out of combat")));
        if (own == null && found != null) {
            lore.add(Text.grey("Follows " + (found.star() == null ? "everyone" : "the " + found.star().display + " star")
                    + ", " + (found.fighting() ? "in combat" : "out of combat")));
        }
        lore.add(Component.empty());
        lore.add(selected ? Menu.plain("✔ Selected · Change it below", Menu.GREEN) : Menu.plain("Click to select", Menu.GOLD));
        lore.add(Text.grey("Shift-click to select more than one"));
        ItemStack icon = Menu.count(menu.icon(plain, model + (selected ? "_selected" : ""), name, lore.toArray(Component[]::new)),
                own == null ? 0 : own);
        if (selected && !plugin.settings().resourcePack()) {
            icon.editMeta(meta -> meta.setEnchantmentGlintOverride(true)); // the pack has a frame for this
        }
        return icon;
    }

    // Helpers

    /** The four rows of seven in the middle. */
    private static int slot(int i) {
        return (1 + i / 7) * Menu.ROW + 1 + i % 7;
    }

    /** The item itself as an icon, with its name in the player's own language. */
    private static ItemStack named(Material item, Component... lore) {
        Component name = switch (item) {
            case POTION -> Component.text("Potions"); // without an effect these have odd names
            case SPLASH_POTION -> Component.text("Splash Potions");
            case LINGERING_POTION -> Component.text("Lingering Potions");
            default -> Component.translatable(item.translationKey());
        };
        return Menu.icon(item, name.color(NamedTextColor.WHITE)
                .decoration(TextDecoration.ITALIC, false), lore);
    }
}
