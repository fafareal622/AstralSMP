package apieced.astralsmp;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.Sound;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import java.util.*;

public class AstralCommand implements TabExecutor {
    private static final List<String> PLAYER_COMMANDS = List.of("star", "starinfo", "info", "trust", "withdraw", "ability", "recipe");
    private static final List<String> ADMIN_COMMANDS = List.of("start", "set", "give", "giveitem", "rcd", "flowstate", "combat", "itemcd");
    private static final String FULL_SET = "god_set";
    /** The ability of a special item, such as the God armour. The others are the star's. */
    private static final String QUATERNARY = "quaternary";
    private final AstralPlugin plugin;

    public AstralCommand(AstralPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String sub = args.length == 0 ? "" : args[0].toLowerCase(Locale.ROOT);
        Component reply;
        if (ADMIN_COMMANDS.contains(sub)) {
            boolean selfByDefault = sub.equals("rcd") || sub.equals("flowstate");
            if (selfByDefault && args.length < 2 && sender instanceof Player self) args = new String[]{sub, self.getName()};
            if (sub.equals("giveitem") && args.length == 2 && sender instanceof Player self) args = new String[]{sub, args[1], self.getName()};
            reply = sender.hasPermission("astral.admin") ? admin(sender, sub, args) : Text.error("You don't have permission");
        } else if (PLAYER_COMMANDS.contains(sub)) {
            reply = sender instanceof Player p ? player(p, sub, args) : Text.error("Only players can do that");
        } else {
            reply = help(sender);
        }
        if (reply != null) sender.sendMessage(reply);
        return true;
    }

    private Component admin(CommandSender sender, String sub, String[] args) {
        return switch (sub) {
            case "combat", "itemcd" -> settings(sender, sub);
            case "start" -> start();
            case "set" -> set(args);
            case "rcd" -> resetCooldowns(args);
            case "flowstate" -> flowState(args);
            case "giveitem" -> giveItem(args);
            default -> give(args);
        };
    }

    /** Null means there is nothing left to say. */
    private Component player(Player p, String sub, String[] args) {
        switch (sub) {
            case "star" -> plugin.menu().open(p);
            case "recipe" -> plugin.recipes().open(p);
            case "starinfo" -> {
                if (args.length < 2) {
                    plugin.starInfo().open(p);
                    return null;
                }
                StarType star = StarType.parse(args[1]);
                if (star == null) return noStar(args[1]);
                plugin.starInfo().open(p, star);
            }
            case "ability" -> {
                if (args.length > 1 && args[1].equalsIgnoreCase(QUATERNARY)) {
                    plugin.special().use(p);
                    return null;
                }
                Ability ability = args.length > 1 ? Ability.parse(args[1]) : null;
                if (ability == null) return usage("ability", "primary", "secondary", "tertiary", QUATERNARY);
                plugin.stars().use(p, ability);
            }
            case "info" -> {
                return info(p);
            }
            case "withdraw" -> {
                return withdraw(p, args);
            }
            default -> {
                return trust(p, args);
            }
        }
        return null;
    }

    /** Null means a menu has opened, so there is nothing to say. */
    private Component settings(CommandSender sender, String sub) {
        if (!(sender instanceof Player p)) return Text.error("Only players can do that");
        if (sub.equals("combat")) plugin.combatMenu().open(p);
        else plugin.cooldownMenu().open(p);
        return null;
    }

    private Component resetCooldowns(String[] args) {
        if (args.length != 2) return usage("rcd <player>");
        Player p = Bukkit.getPlayerExact(args[1]);
        if (p == null) return Text.error("That player isn't online");
        plugin.stars().clearCooldowns(p);
        plugin.special().clearCooldown(p);
        return Text.info("Reset `" + p.getName() + "`'s ability cooldowns");
    }

    private Component flowState(String[] args) {
        if (args.length != 2) return usage("flowstate <player>");
        Player p = Bukkit.getPlayerExact(args[1]);
        if (p == null) return Text.error("That player isn't online");
        String problem = plugin.stars().enterFlow(p);
        if (problem != null) return Text.error(problem);
        return Text.info("Put `" + p.getName() + "` in flow state");
    }

    private Component start() {
        List<Player> players = new ArrayList<>(Bukkit.getOnlinePlayers());
        Collections.shuffle(players);
        plugin.data().setStarted();
        int count = 0;
        for (Player p : players) {
            if (plugin.data().owned(p.getUniqueId()) != null) continue;
            plugin.animation().give(p, plugin.data().leastUsed());
            count++;
        }
        return Text.info("Gave stars to " + count + (count == 1 ? " player" : " players"));
    }

    private Component set(String[] args) {
        if (args.length != 3) return usage("set <player> <star>");
        Player p = Bukkit.getPlayerExact(args[1]);
        StarType type = StarType.parse(args[2]);
        if (p == null) return Text.error("That player isn't online");
        if (type == null) return noStar(args[2]);
        // Remove unequipped star items so setting a star can't duplicate one
        for (var item : p.getInventory().getContents()) {
            if (plugin.starItem().is(item)) item.setAmount(0);
        }
        plugin.stars().reset(p);
        plugin.animation().give(p, type);
        return Text.info("Set `" + p.getName() + "` to the " + type.display + " star");
    }

    private Component give(String[] args) {
        if (args.length < 2) return usage("give <player>", "[amount]", "reroll", "summoner");
        Player p = Bukkit.getPlayerExact(args[1]);
        for (Relics.Relic relic : Relics.Relic.values()) {
            if (p != null && args.length > 2 && args[2].equalsIgnoreCase(relic.name())) {
                hand(p, plugin.relics().create(relic));
                return Text.info("Gave `" + p.getName() + "` a " + relic.display);
            }
        }
        int amount = args.length > 2 ? number(args[2]) : 1;
        if (p == null) return Text.error("That player isn't online");
        if (amount < 1 || amount > 64) return Text.error("The amount has to be 1 to 64");
        hand(p, plugin.stardust().create(amount));
        return Text.info("Gave `" + p.getName() + "` " + amount + " stardust");
    }

    private Component giveItem(String[] args) {
        if (args.length != 3) return usage("giveitem <item> [player]");
        Player p = Bukkit.getPlayerExact(args[2]);
        if (p == null) return Text.error("That player isn't online");
        if (args[1].equalsIgnoreCase(FULL_SET)) {
            for (GodArmor.Piece piece : GodArmor.Piece.values()) hand(p, plugin.godArmor().create(piece));
            return Text.info("Gave `" + p.getName() + "` the full God armor set");
        }
        for (GodArmor.Piece piece : GodArmor.Piece.values()) {
            if (!args[1].equalsIgnoreCase(itemName(piece))) continue;
            hand(p, plugin.godArmor().create(piece));
            return Text.info("Gave `" + p.getName() + "` " + piece.display);
        }
        return Text.error("There is no item called `" + args[1] + "`");
    }

    private static String itemName(GodArmor.Piece piece) {
        return piece.display.toLowerCase(Locale.ROOT).replace(' ', '_');
    }

    private static List<String> itemNames() {
        List<String> names = new ArrayList<>(List.of(FULL_SET));
        for (GodArmor.Piece piece : GodArmor.Piece.values()) names.add(itemName(piece));
        return names;
    }

    private Component info(Player p) {
        UUID id = p.getUniqueId();
        StarType type = plugin.data().type(id);
        String dust = plugin.data().dust(id) + "/" + StarState.MAX_DUST + " stardust · "
                + plugin.data().state(id).display;
        return type == null ? Text.info("No star equipped · " + dust)
                : Text.star(type, "✦", type.display + " star · " + dust);
    }

    private Component withdraw(Player p, String[] args) {
        UUID id = p.getUniqueId();
        int amount = args.length > 1 ? number(args[1]) : 1;
        if (amount < 1) return usage("withdraw [amount]");
        if (p.isDead() || amount > plugin.data().dust(id)) return Text.error("You don't have that much stardust");
        plugin.data().setDust(id, plugin.data().dust(id) - amount);
        if (plugin.data().dust(id) == 0) plugin.stars().reset(p);
        hand(p, plugin.stardust().create(amount));
        return Text.info("Withdrew " + amount + " stardust. Your star is now " + plugin.data().state(id).display);
    }

    private Component trust(Player p, String[] args) {
        String action = args.length > 1 ? args[1].toLowerCase(Locale.ROOT) : "";
        if (action.equals("list")) {
            List<String> names = plugin.data().trusted(p.getUniqueId()).stream()
                    .map(id -> String.valueOf(Bukkit.getOfflinePlayer(id).getName())).sorted().toList();
            return Text.info(names.isEmpty() ? "You don't trust anyone yet"
                    : "You trust `" + String.join(", ", names) + "`");
        }
        boolean add = action.equals("add");
        if (args.length != 3 || !(add || action.equals("remove"))) return usage("trust", "add <player>", "remove <player>", "list");
        OfflinePlayer other = Bukkit.getOfflinePlayerIfCached(args[2]);
        if (other == null || other.getUniqueId().equals(p.getUniqueId())) {
            return Text.error("Pick another player who has joined this server");
        }
        boolean before = plugin.data().trusted(p.getUniqueId()).contains(other.getUniqueId());
        plugin.data().setTrusted(p.getUniqueId(), other.getUniqueId(), add);
        // Losing someone's trust is never announced
        if (add && !before && other.getPlayer() instanceof Player friend) {
            friend.sendMessage(Text.info("`" + p.getName() + "` now trusts you"));
            friend.playSound(friend.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1f, 1.4f);
        }
        return Text.info((add ? "You now trust `" : "You no longer trust `") + args[2] + "`");
    }

    private static Component noStar(String name) {
        return Text.error("There is no star called `" + name + "`");
    }

    /** The last part can be one of several things, which are kept well apart. */
    private static Component usage(String text, String... choices) {
        return Text.info("Usage: `/astral " + text + (choices.length == 0 ? "" : " " + String.join("  /  ", choices)) + "`");
    }

    /** Every command the sender can use, in short lines. */
    private static Component help(CommandSender sender) {
        Component lines = Text.info("Usage: `/astral <command>`");
        lines = lines.append(Component.newline()).append(Text.info("Commands: `" + String.join(",  ", PLAYER_COMMANDS) + "`"));
        if (!sender.hasPermission("astral.admin")) return lines;
        return lines.append(Component.newline()).append(Text.info("Admin: `" + String.join(",  ", ADMIN_COMMANDS) + "`"));
    }

    /** Into their inventory, or onto the ground if it is full. */
    private static void hand(Player p, ItemStack item) {
        p.getInventory().addItem(item).values()
                .forEach(left -> p.getWorld().dropItem(p.getLocation(), left));
    }

    private static int number(String s) {
        try {
            return Integer.parseInt(s);
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        String typed = args[args.length - 1].toLowerCase(Locale.ROOT);
        return options(sender, args).stream()
                .filter(option -> option.toLowerCase(Locale.ROOT).startsWith(typed)).toList();
    }

    private List<String> options(CommandSender sender, String[] args) {
        boolean admin = sender.hasPermission("astral.admin");
        String sub = args[0].toLowerCase(Locale.ROOT);
        if (args.length == 1) {
            List<String> all = new ArrayList<>(PLAYER_COMMANDS);
            if (admin) all.addAll(ADMIN_COMMANDS);
            return all;
        }
        if (args.length == 2) {
            return switch (sub) {
                case "set", "give", "rcd", "flowstate" -> admin ? onlineNames() : List.of();
                case "giveitem" -> admin ? itemNames() : List.of();
                case "starinfo" -> names(StarType.values());
                case "trust" -> List.of("add", "remove", "list");
                case "ability" -> {
                    List<String> abilities = new ArrayList<>(names(Ability.values()));
                    abilities.add(QUATERNARY);
                    yield abilities;
                }
                default -> List.of();
            };
        }
        if (args.length == 3 && sub.equals("trust")) return onlineNames();
        if (args.length == 3 && sub.equals("give") && admin) return List.of("1", "reroll", "summoner");
        if (args.length == 3 && sub.equals("giveitem") && admin) return onlineNames();
        if (args.length == 3 && sub.equals("set") && admin) return names(StarType.values());
        return List.of();
    }

    private static List<String> onlineNames() {
        return Bukkit.getOnlinePlayers().stream().map(Player::getName).toList();
    }

    private static List<String> names(Enum<?>[] values) {
        return Arrays.stream(values).map(value -> value.name().toLowerCase(Locale.ROOT)).toList();
    }
}
