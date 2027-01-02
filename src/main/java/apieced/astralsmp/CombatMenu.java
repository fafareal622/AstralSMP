package apieced.astralsmp;

import apieced.astralsmp.CombatRules.Group;
import apieced.astralsmp.CombatRules.Rule;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntConsumer;

/** /astral combat: a front page with the main settings, and a page of switches for each kind of rule. */
public class CombatMenu {
    private static final int BACK = 45;
    private final AstralPlugin plugin;

    public CombatMenu(AstralPlugin plugin) {
        this.plugin = plugin;
    }

    private CombatRules rules() {
        return plugin.combatRules();
    }

    public void open(Player p) {
        Menu menu = new Menu(plugin, "Combat", Menu.Backdrop.PLAIN);
        drawFront(menu, p);
        menu.open(p);
    }

    private void drawFront(Menu menu, Player p) {
        menu.clear();
        Runnable onOff = () -> {
            rules().setEnabled(!rules().enabled());
            changed(() -> drawFront(menu, p));
        };
        menu.button(10, menu.icon(Material.IRON_SWORD, "menu_combat", Menu.title("Combat tagging"),
                Text.grey("Marks players as in combat, limits what"), Text.grey("they can do and punishes leaving")), onOff);
        menu.button(19, lever(menu, rules().enabled()), onOff);

        number(menu, 12, 14, new int[]{-5, -1, 1, 5}, Menu.count(menu.icon(Material.CLOCK, "menu_time_combat",
                Menu.plain(rules().seconds() + " seconds", Menu.GOLD), Text.grey("How long a player stays in combat"),
                Text.grey("after the last hit")), rules().seconds()), step -> {
            rules().setSeconds(rules().seconds() + step);
            changed(() -> drawFront(menu, p));
        });

        page(menu, p, 28, Material.TARGET, "When you get tagged", Group.TRIGGER, Group.TAGGED);
        page(menu, p, 30, Material.IRON_BARS, "Blocked in combat", Group.LIMIT);
        page(menu, p, 32, Material.SKELETON_SKULL, "Leaving in combat", Group.LEAVING);
        menu.button(34, menu.icon(Material.CLOCK, "menu_time", Menu.title("Item cooldowns"),
                Text.grey("For every star, in and out of combat"), Component.empty(), Menu.plain("Click to open", Menu.GOLD)),
                () -> plugin.cooldownMenu().open(p));
    }

    /** A button to one of the pages, which already tells what is on there. */
    private void page(Menu menu, Player p, int slot, Material icon, String title, Group... groups) {
        List<Component> lore = new ArrayList<>();
        for (Group group : groups) {
            for (Rule rule : Rule.of(group)) {
                if (rules().on(rule)) lore.add(Menu.plain("✔ " + rule.display, Menu.GREEN));
            }
        }
        if (groups[0] == Group.LEAVING) {
            if (rules().dust() > 0) lore.add(Menu.plain("✔ " + rules().dust() + " extra stardust", Menu.GREEN));
            if (rules().banMinutes() > 0) lore.add(Menu.plain("✔ Banned for " + length(rules().banMinutes()), Menu.GREEN));
        }
        if (lore.isEmpty()) lore.add(Text.grey("Nothing"));
        lore.add(Component.empty());
        lore.add(Menu.plain("Click to change", Menu.GOLD));
        menu.button(slot, Menu.icon(icon, Menu.title(title), lore.toArray(Component[]::new)), () -> {
            Menu next = new Menu(plugin, title, Menu.Backdrop.PLAIN);
            drawPage(next, p, groups);
            next.open(p);
        });
    }

    private void drawPage(Menu menu, Player p, Group... groups) {
        menu.clear();
        List<Rule> shown = new ArrayList<>();
        for (Group group : groups) shown.addAll(Rule.of(group));
        // who gets tagged has a row of its own, and the long list is split in two
        int first = groups.length > 1 ? Rule.of(groups[0]).size() : Math.min(7, shown.size());
        switches(menu, p, 1, shown.subList(0, first), groups);
        switches(menu, p, 3, shown.subList(first, shown.size()), groups);
        if (groups[0] == Group.LEAVING) {
            number(menu, 28, 29, new int[]{-1, 1}, Menu.count(Menu.icon(Material.ECHO_SHARD,
                    Menu.plain(rules().dust() + " extra stardust", Menu.GOLD), Text.grey("Dropped where they left, on top of"),
                    Text.grey("the one that dying always costs")), rules().dust()), step -> {
                rules().setDust(rules().dust() + step);
                changed(() -> drawPage(menu, p, groups));
            });
            int ban = rules().banMinutes();
            number(menu, 32, 33, new int[]{-1, 1}, Menu.icon(Material.BARRIER,
                    Menu.plain(ban == 0 ? "No ban" : "Ban for " + length(ban), Menu.GOLD),
                    Text.grey("How long they can't come back")), step -> {
                rules().stepBan(step > 0);
                changed(() -> drawPage(menu, p, groups));
            });
        }
        menu.button(BACK, back(menu), () -> open(p));
    }

    /** Each rule's icon, with its switch right below. Both can be clicked. */
    private void switches(Menu menu, Player p, int row, List<Rule> shown, Group... groups) {
        List<Integer> slots = Menu.centred(row, shown.size());
        for (int i = 0; i < shown.size(); i++) {
            Rule rule = shown.get(i);
            Runnable flip = () -> {
                rules().toggle(rule);
                changed(() -> drawPage(menu, p, groups));
            };
            menu.button(slots.get(i), Menu.icon(rule.icon, Menu.title(rule.display), Text.grey(rule.hint),
                    Component.empty(), state(rules().on(rule))), flip);
            menu.button(slots.get(i) + Menu.ROW, lever(menu, rules().on(rule)), flip);
        }
    }

    /** A value between buttons that lower and raise it. */
    private static void number(Menu menu, int first, int middle, int[] steps, ItemStack value, IntConsumer change) {
        menu.show(middle, value);
        int slot = first;
        for (int step : steps) {
            if (slot == middle) slot++;
            menu.button(slot++, step(menu, step, String.valueOf(Math.abs(step))), () -> change.accept(step));
        }
    }

    /** A plus or minus button, with how much it changes as its number. */
    static ItemStack step(Menu menu, int step, String amount) {
        boolean more = step > 0;
        return Menu.count(menu.icon(more ? Material.LIME_DYE : Material.RED_DYE, more ? "menu_plus" : "menu_minus",
                Menu.plain((more ? "+" : "-") + amount, more ? Menu.GREEN : Menu.RED)), Math.abs(step));
    }

    static ItemStack back(Menu menu) {
        return menu.icon(Material.ARROW, "menu_back", Menu.title("Back"));
    }

    private static ItemStack lever(Menu menu, boolean on) {
        return menu.icon(on ? Material.LIME_DYE : Material.GRAY_DYE, on ? "menu_on" : "menu_off", state(on));
    }

    private static Component state(boolean on) {
        return on ? Menu.plain("✔ On · Click to turn off", Menu.GREEN) : Menu.plain("✖ Off · Click to turn on", Menu.RED);
    }

    private static String length(int minutes) {
        if (minutes % 1440 == 0) return minutes / 1440 + (minutes == 1440 ? " day" : " days");
        if (minutes % 60 == 0) return minutes / 60 + (minutes == 60 ? " hour" : " hours");
        return minutes + " minutes";
    }

    private void changed(Runnable redraw) {
        rules().save();
        redraw.run();
    }
}
