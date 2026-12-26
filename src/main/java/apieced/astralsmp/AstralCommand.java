package apieced.astralsmp;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import java.util.*;

public class AstralCommand implements TabExecutor {
    private final AstralPlugin plugin;

    public AstralCommand(AstralPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String sub = args.length == 0 ? "" : args[0].toLowerCase();
        if (Set.of("start", "set", "give").contains(sub) && !sender.hasPermission("astral.admin")) {
            return say(sender, "You don't have permission.");
        }
        switch (sub) {
            case "start" -> {
                List<Player> players = new ArrayList<>(Bukkit.getOnlinePlayers());
                Collections.shuffle(players);
                plugin.data().setStarted();
                int count = 0;
                for (Player p : players) {
                    if (plugin.data().owned(p.getUniqueId()) != null) continue;
                    plugin.animation().give(p, plugin.data().leastUsed());
                    count++;
                }
                return say(sender, "Gave stars to " + count + " player(s).");
            }
            case "set" -> {
                if (args.length != 3) return say(sender, "/astral set <player> <type>");
                Player p = Bukkit.getPlayerExact(args[1]);
                StarType type = StarType.parse(args[2]);
                if (p == null || type == null) return say(sender, "Unknown player (must be online) or star type.");
                // Remove unequipped star items so setting a star can't duplicate one
                for (var item : p.getInventory().getContents()) {
                    if (plugin.starItem().read(item) != null) item.setAmount(0);
                }
                plugin.bar().reset(p.getUniqueId());
                plugin.animation().give(p, type);
                return say(sender, "Set " + p.getName() + " to " + type.display + ".");
            }
            case "give" -> {
                if (args.length < 2) return say(sender, "/astral give <player> [amount]");
                Player p = Bukkit.getPlayerExact(args[1]);
                int amount = args.length > 2 ? number(args[2]) : 1;
                if (p == null || amount < 1 || amount > 64) return say(sender, "Check the player and amount (1-64).");
                hand(p, amount);
                return say(sender, "Gave " + amount + " stardust.");
            }
            case "withdraw" -> {
                if (!(sender instanceof Player p)) return say(sender, "Players only.");
                UUID id = p.getUniqueId();
                int amount = args.length > 1 ? number(args[1]) : 1;
                if (p.isDead() || amount < 1 || amount > plugin.data().dust(id)) {
                    return say(sender, "You don't have that much stardust.");
                }
                plugin.data().setDust(id, plugin.data().dust(id) - amount);
                hand(p, amount);
                return say(sender, "Withdrew " + amount + " stardust.");
            }
            case "info" -> {
                if (!(sender instanceof Player p)) return say(sender, "Players only.");
                StarType type = plugin.data().type(p.getUniqueId());
                int dust = plugin.data().dust(p.getUniqueId());
                return say(sender, (type == null ? "No star equipped" : type.display + " Star")
                        + ", stardust " + dust + "/" + StarData.MAX + " (" + StarData.state(dust) + ")");
            }
            case "star" -> {
                if (!(sender instanceof Player p)) return say(sender, "Players only.");
                plugin.menu().open(p);
                return true;
            }
            case "ability" -> {
                if (!(sender instanceof Player p)) return say(sender, "Players only.");
                String which = args.length > 1 ? args[1].toLowerCase() : "";
                if (!which.equals(OceanStar.VORTEX) && !which.equals(OceanStar.BATH)) {
                    return say(sender, "/astral ability <vortex|bath>");
                }
                plugin.ocean().use(p, which);
                return true;
            }
            case "trust" -> {
                if (!(sender instanceof Player p)) return say(sender, "Players only.");
                String action = args.length > 1 ? args[1].toLowerCase() : "";
                if (action.equals("list")) {
                    List<String> names = plugin.data().trusted(p.getUniqueId()).stream()
                            .map(u -> String.valueOf(Bukkit.getOfflinePlayer(u).getName())).sorted().toList();
                    return say(sender, names.isEmpty() ? "You don't trust anyone yet."
                            : "Trusted: " + String.join(", ", names));
                }
                if (args.length != 3 || !(action.equals("add") || action.equals("remove"))) {
                    return say(sender, "/astral trust <add|remove|list> [player]");
                }
                OfflinePlayer other = Bukkit.getOfflinePlayerIfCached(args[2]);
                if (other == null || other.getUniqueId().equals(p.getUniqueId())) {
                    return say(sender, "Pick another player who has joined this server.");
                }
                plugin.data().setTrusted(p.getUniqueId(), other.getUniqueId(), action.equals("add"));
                return say(sender, (action.equals("add") ? "Now trusting " : "No longer trusting ") + args[2] + ".");
            }
            default -> {
                return say(sender, "/astral <star|info|trust|withdraw|ability|start|set|give>");
            }
        }
    }

    private void hand(Player p, int amount) {
        p.getInventory().addItem(plugin.stardust().create(amount)).values()
                .forEach(left -> p.getWorld().dropItem(p.getLocation(), left));
    }

    private int number(String s) {
        try {
            return Integer.parseInt(s);
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private boolean say(CommandSender sender, String text) {
        sender.sendMessage(Component.text(text, NamedTextColor.LIGHT_PURPLE));
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> options = new ArrayList<>();
        String sub = args[0].toLowerCase();
        if (args.length == 1) {
            options.addAll(List.of("star", "info", "trust", "withdraw", "ability"));
            if (sender.hasPermission("astral.admin")) options.addAll(List.of("start", "set", "give"));
        } else if (args.length == 2 && (sub.equals("set") || sub.equals("give"))) {
            Bukkit.getOnlinePlayers().forEach(p -> options.add(p.getName()));
        } else if (args.length == 2 && sub.equals("trust")) {
            options.addAll(List.of("add", "remove", "list"));
        } else if (args.length == 2 && sub.equals("ability")) {
            options.addAll(List.of(OceanStar.VORTEX, OceanStar.BATH));
        } else if (args.length == 3 && sub.equals("trust")) {
            Bukkit.getOnlinePlayers().forEach(p -> options.add(p.getName()));
        } else if (args.length == 3 && sub.equals("set")) {
            for (StarType t : StarType.values()) options.add(t.name().toLowerCase());
        }
        String typed = args[args.length - 1].toLowerCase();
        options.removeIf(o -> !o.toLowerCase().startsWith(typed));
        return options;
    }
}
