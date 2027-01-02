package apieced.astralsmp;

import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

import java.util.List;

/** /ability quaternary: uses the ability of a special item, such as the God armour. Stars have /astral ability. */
public class AbilityCommand implements TabExecutor {
    private static final String QUATERNARY = "quaternary";
    private final AstralPlugin plugin;

    public AbilityCommand(AstralPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player p)) sender.sendMessage(Text.error("Only players can do that"));
        else if (args.length != 1 || !args[0].equalsIgnoreCase(QUATERNARY)) p.sendMessage(Text.info("Usage: `/ability " + QUATERNARY + "`"));
        else plugin.sandevistan().use(p);
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        return args.length == 1 && QUATERNARY.startsWith(args[0].toLowerCase(java.util.Locale.ROOT)) ? List.of(QUATERNARY) : List.of();
    }
}
