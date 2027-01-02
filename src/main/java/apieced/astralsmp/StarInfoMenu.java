package apieced.astralsmp;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/** /astral starinfo: a front page with every star and what they have in common, and a page for each star. */
public class StarInfoMenu {
    private static final int HEADER = 4, BACK = 45, TABS = 47;
    private final AstralPlugin plugin;

    public StarInfoMenu(AstralPlugin plugin) {
        this.plugin = plugin;
    }

    public void open(Player p) {
        Menu menu = new Menu(plugin, "Star info", Menu.Backdrop.PLAIN).forEveryone();
        menu.clear();
        StarType own = plugin.data().type(p.getUniqueId());
        StarType[] stars = StarType.values();
        for (int i = 0; i < stars.length; i++) {
            StarType star = stars[i];
            List<Component> lore = new ArrayList<>(Text.lore(StarInfo.of(star, plugin.settings()).tagline(), star.light));
            lore.add(Component.empty());
            for (Ability ability : Ability.values()) {
                if (star.has(ability)) lore.addAll(Text.lore("• `" + star.abilityName(ability) + "`", star.light));
            }
            lore.add(Component.empty());
            if (star == own) lore.add(Menu.plain("★ Your star", Menu.GREEN));
            lore.add(Menu.plain("Click to read more", Menu.GOLD));
            menu.button(Menu.ROW + 2 * i, star(menu, star, star == own, lore), () -> open(p, star));
        }
        int row = 3 * Menu.ROW;
        menu.show(row, stardust(menu, p));
        menu.show(row + 2, icon(Material.BLAZE_ROD, "Using abilities", List.of(
                Text.grey("• Primary: ").append(how(Ability.PRIMARY)),
                Text.grey("• Secondary: ").append(how(Ability.SECONDARY)),
                Text.grey("• Tertiary: ").append(how(Ability.TERTIARY)),
                Component.empty()), text(
                "Not every star has a tertiary one. The icons above your bar show when each is ready.")));
        menu.show(row + 4, icon(Material.EXPERIENCE_BOTTLE, "Bar and flow state", text(
                "Every star has a bar of its own above your hotbar.",
                "• Fill it by fighting to enter your `flow state`",
                "• Only hits with your attack cooldown `recovered` count",
                "• Wind charges never count as hits")));
        menu.show(row + 6, icon(Material.PLAYER_HEAD, "Trust", text(
                "Only these abilities treat players you trust differently:",
                "• `Hot Bath` heals them",
                "• `Fishies` leave them alone",
                "• `Heart Accumulation` gives them hearts",
                ""), List.of(Text.typed("/astral trust add <player>"))));
        menu.show(row + 8, icon(Material.NETHER_STAR, "Changing your star",
                text("Equip a star or take it out:"), List.of(Text.typed("/astral star"), Component.empty()),
                text("See how to craft a `Star Reroll`, which changes it:"), List.of(Text.typed("/astral recipe"))));
        menu.open(p);
    }

    public void open(Player p, StarType star) {
        Menu menu = new Menu(plugin, star.display + " star", Menu.Backdrop.PLAIN).forEveryone();
        menu.clear();
        StarInfo info = StarInfo.of(star, plugin.settings());
        StarType own = plugin.data().type(p.getUniqueId());
        List<Component> about = new ArrayList<>(Text.lore(info.tagline(), star.light));
        if (star == own) {
            about.add(Component.empty());
            about.add(Menu.plain("★ Your star", Menu.GREEN));
        }
        menu.show(HEADER, star(menu, star, false, about));
        // a player with another star, or none, still sees the cooldowns their own stardust would give them
        StarState state = plugin.data().state(p.getUniqueId());
        place(menu, star, state, Menu.centred(1, info.basics().size()), info.basics());
        List<Integer> abilities = Menu.centred(3, info.abilities().size());
        place(menu, star, state, abilities, info.abilities());
        // right below the secondary ability, which they belong to
        int middle = abilities.get(Ability.SECONDARY.ordinal()) + Menu.ROW, count = info.stages().size();
        List<Integer> below = new ArrayList<>();
        for (int i = 0; i < count; i++) below.add(middle - count / 2 + i);
        place(menu, star, state, below, info.stages());

        menu.button(BACK, CombatMenu.back(menu), () -> open(p));
        StarType[] stars = StarType.values();
        for (int i = 0; i < stars.length; i++) {
            StarType other = stars[i];
            if (other == star) {
                menu.show(TABS + i, star(menu, other, true, List.of(Text.grey("You are here"))));
            } else {
                menu.button(TABS + i, star(menu, other, false, List.of(Menu.plain("Click to open", Menu.GOLD))), () -> open(p, other));
            }
        }
        menu.open(p);
    }

    private static void place(Menu menu, StarType star, StarState state, List<Integer> slots, List<StarInfo.Topic> topics) {
        for (int i = 0; i < topics.size(); i++) {
            StarInfo.Topic topic = topics.get(i);
            List<Component> lore = new ArrayList<>();
            if (topic.ability() != null) {
                lore.add(how(topic.ability()));
                lore.add(Component.empty());
            }
            for (String line : topic.text()) lore.addAll(Text.lore(line, star.light));
            if (topic.cooldown() != null) {
                lore.add(Component.empty());
                lore.add(cooldown(topic.cooldown(), state));
            }
            Component name = Text.fade(topic.name(), star.light, star.main);
            Component[] lines = lore.toArray(Component[]::new);
            menu.show(slots.get(i), topic.model() == null ? Menu.icon(topic.icon(), name, lines)
                    : menu.icon(topic.icon(), topic.model(), name, lines));
        }
    }

    /** How an ability is used, with whichever key the player has set for it. */
    private static Component how(Ability ability) {
        Component key = Component.keybind("key.swapOffhand", NamedTextColor.WHITE).decoration(TextDecoration.ITALIC, false);
        return switch (ability) {
            case PRIMARY -> Text.grey("Press ").append(key);
            case SECONDARY -> Text.grey("Sneak and press ").append(key);
            case TERTIARY -> Text.typed("/astral ability tertiary");
        };
    }

    /** The cooldown in each state, with the one the player has now in gold. */
    private static Component cooldown(int[] seconds, StarState now) {
        Component line = Text.grey("Cooldown: ");
        if (Arrays.stream(seconds).distinct().count() == 1) return line.append(Menu.plain(seconds[0] + "s", Menu.GOLD));
        for (StarState state : new StarState[]{StarState.SHINING, StarState.LIGHTED, StarState.DYING}) {
            String text = state.display + " " + seconds[state.ordinal() - 1] + "s";
            line = line.append(state == now ? Menu.plain(text, Menu.GOLD) : Text.grey(text));
            if (state != StarState.DYING) line = line.append(Text.grey(" · "));
        }
        return line;
    }

    private ItemStack stardust(Menu menu, Player p) {
        int dust = plugin.data().dust(p.getUniqueId());
        StarState now = plugin.data().state(p.getUniqueId());
        List<Component> lore = new ArrayList<>(text(
                "Your star runs on stardust, `" + StarState.MAX_DUST + "` at most. It is yours, whichever star you have.",
                "• Dying costs `1`, which drops as an item",
                "• Right-click stardust to feed it to your star",
                ""));
        String[] states = {"4-5 · Shining: shortest cooldowns", "2-3 · Lighted: longer cooldowns",
                "1 · Dying: longest cooldowns", "0 · Dead: your star stops working"};
        for (int i = 0; i < states.length; i++) {
            boolean here = now.ordinal() == states.length - 1 - i;
            lore.add(here ? Menu.plain(states[i], Menu.GOLD) : Text.grey(states[i]));
        }
        lore.add(Component.empty());
        lore.add(Menu.plain("You have " + dust, Menu.GREEN));
        return Menu.count(menu.icon(Material.ECHO_SHARD, "stardust", Menu.title("Stardust"),
                lore.toArray(Component[]::new)), dust);
    }

    /** A star to look at. It isn't a real one, so it could never be equipped. */
    private static ItemStack star(Menu menu, StarType star, boolean glint, List<Component> lore) {
        ItemStack item = menu.icon(Material.NETHER_STAR, star.name().toLowerCase(Locale.ROOT) + "_star",
                Text.fade("✦ " + star.display + " Star", star.light, star.main), lore.toArray(Component[]::new));
        ItemMeta meta = item.getItemMeta();
        meta.setEnchantmentGlintOverride(glint);
        item.setItemMeta(meta);
        return item;
    }

    @SafeVarargs
    private static ItemStack icon(Material type, String name, List<Component>... lore) {
        return Menu.icon(type, Menu.title(name), Arrays.stream(lore).flatMap(List::stream).toArray(Component[]::new));
    }

    /** Lines about all stars, in the colours of the menus. */
    private static List<Component> text(String... text) {
        return Arrays.stream(text).flatMap(line -> Text.lore(line, Menu.LIGHT).stream()).toList();
    }
}
