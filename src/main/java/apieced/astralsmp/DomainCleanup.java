package apieced.astralsmp;

import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.Plugin;

import java.io.File;

/**
 * The Void star used to have a domain ability that replaced blocks for a while. If the server stopped
 * without closing one, this puts back the blocks it saved. Afterwards the file is gone and this does nothing.
 */
final class DomainCleanup {
    private DomainCleanup() {}

    static void run(Plugin plugin) {
        File file = new File(plugin.getDataFolder(), "domains.yml");
        if (!file.exists()) return;
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
        for (String key : yaml.getKeys(false)) {
            World world = Bukkit.getWorld(yaml.getString(key + ".world", ""));
            if (world == null) {
                plugin.getLogger().severe("A domain's world isn't loaded; domains.yml has been kept");
                return;
            }
            for (String line : yaml.getStringList(key + ".blocks")) {
                String[] part = line.split(";", 4);
                world.getBlockAt(Integer.parseInt(part[0]), Integer.parseInt(part[1]), Integer.parseInt(part[2]))
                        .setBlockData(Bukkit.createBlockData(part[3]), false);
            }
        }
        if (!file.delete()) plugin.getLogger().warning("Couldn't delete domains.yml");
    }
}
