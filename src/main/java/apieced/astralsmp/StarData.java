package apieced.astralsmp;

import org.bukkit.configuration.file.YamlConfiguration;
import java.io.File;
import java.io.IOException;
import java.util.*;

public class StarData {
    public static final int MAX = 3;
    private static final String[] STATES = {"Dying", "Damaged", "Lighted", "Shining"};
    private final File file;
    private final YamlConfiguration yaml;
    private final AstralPlugin plugin;

    public StarData(AstralPlugin plugin) {
        this.plugin = plugin;
        plugin.getDataFolder().mkdirs();
        file = new File(plugin.getDataFolder(), "players.yml");
        yaml = YamlConfiguration.loadConfiguration(file);
    }

    public static String state(int dust) {
        return STATES[Math.max(0, Math.min(MAX, dust))];
    }

    private static String path(UUID id) {
        return "players." + id + ".";
    }

    /** The player's star, equipped or not. Null if they never had one. */
    public StarType owned(UUID id) {
        String name = yaml.getString(path(id) + "type");
        return name == null ? null : StarType.parse(name);
    }

    /** The equipped star, or null. */
    public StarType type(UUID id) {
        return yaml.getBoolean(path(id) + "equipped", true) ? owned(id) : null;
    }

    public int dust(UUID id) {
        return Math.max(0, Math.min(MAX, yaml.getInt(path(id) + "dust", 0)));
    }

    /** True when passives and abilities should work. */
    public boolean isPowered(UUID id) {
        return type(id) != null && dust(id) > 0;
    }

    public void setDust(UUID id, int amount) {
        yaml.set(path(id) + "dust", Math.max(0, Math.min(MAX, amount)));
        save();
    }

    /** Sets and equips a star. Existing stardust is kept. */
    public void setType(UUID id, StarType type) {
        if (owned(id) == null) {
            yaml.set(path(id) + "dust",
                    Math.max(0, Math.min(MAX, plugin.getConfig().getInt("starting-stardust", MAX))));
        }
        yaml.set(path(id) + "type", type.name());
        yaml.set(path(id) + "equipped", true);
        save();
    }

    public void unequip(UUID id) {
        yaml.set(path(id) + "equipped", false);
        save();
    }

    public Set<UUID> trusted(UUID owner) {
        Set<UUID> set = new HashSet<>();
        for (String s : yaml.getStringList(path(owner) + "trusted")) set.add(UUID.fromString(s));
        return set;
    }

    public void setTrusted(UUID owner, UUID other, boolean trusted) {
        Set<UUID> set = trusted(owner);
        if (trusted) set.add(other); else set.remove(other);
        yaml.set(path(owner) + "trusted", set.stream().map(UUID::toString).toList());
        save();
    }

    public boolean started() {
        return yaml.getBoolean("started");
    }

    public void setStarted() {
        yaml.set("started", true);
        save();
    }

    /** A random type among those held by the fewest players. */
    public StarType leastUsed() {
        Map<StarType, Integer> counts = new EnumMap<>(StarType.class);
        for (StarType t : StarType.values()) counts.put(t, 0);
        var section = yaml.getConfigurationSection("players");
        if (section != null) {
            for (String key : section.getKeys(false)) {
                StarType t = owned(UUID.fromString(key));
                if (t != null) counts.merge(t, 1, Integer::sum);
            }
        }
        int low = Collections.min(counts.values());
        List<StarType> options = new ArrayList<>(counts.keySet());
        options.removeIf(t -> counts.get(t) != low);
        return options.get(new Random().nextInt(options.size()));
    }

    private void save() {
        try {
            yaml.save(file);
        } catch (IOException e) {
            plugin.getLogger().severe("Could not save players.yml: " + e.getMessage());
        }
    }
}
