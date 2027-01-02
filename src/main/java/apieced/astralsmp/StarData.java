package apieced.astralsmp;

import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;
import java.util.logging.Level;

/**
 * Who has which star, saved in players.yml. Everything is kept in memory. Changes are
 * written once a second, away from the main thread.
 */
public class StarData {
    private static class Profile {
        StarType type;
        boolean equipped = true;
        int dust; // belongs to the player, whatever star they have
        final Set<UUID> trusted = new HashSet<>();
    }

    private final AstralPlugin plugin;
    private final Path file;
    private final Map<UUID, Profile> profiles = new HashMap<>();
    private final Object writing = new Object();
    private long version, written; // so an older save can't replace a newer one
    private boolean started, changed;

    public StarData(AstralPlugin plugin) {
        this.plugin = plugin;
        file = plugin.getDataFolder().toPath().resolve("players.yml");
        load();
    }

    private void load() {
        if (!Files.exists(file)) return;
        YamlConfiguration yaml = new YamlConfiguration();
        try {
            yaml.load(file.toFile());
        } catch (IOException | InvalidConfigurationException e) {
            // Carrying on would replace everyone's stars with an empty file
            throw new IllegalStateException("players.yml can't be read. Fix or remove it, then restart.", e);
        }
        started = yaml.getBoolean("started");
        var players = yaml.getConfigurationSection("players");
        if (players == null) return;
        for (String key : players.getKeys(false)) {
            var section = players.getConfigurationSection(key);
            if (section == null) continue;
            Profile profile = new Profile();
            profile.type = StarType.parse(section.getString("type", ""));
            profile.equipped = section.getBoolean("equipped", true);
            // Before version 2, players got their stardust with their first star
            profile.dust = yaml.getInt("version") < 2 && profile.type == null ? plugin.settings().defaultStardust()
                    : Math.clamp(section.getInt("dust"), 0, StarState.MAX_DUST);
            section.getStringList("trusted").forEach(id -> profile.trusted.add(UUID.fromString(id)));
            profiles.put(UUID.fromString(key), profile);
        }
    }

    private Profile edit(UUID id) {
        changed = true;
        return profiles.computeIfAbsent(id, k -> {
            Profile profile = new Profile();
            profile.dust = plugin.settings().defaultStardust();
            return profile;
        });
    }

    /** The player's star, equipped or not. Null if they never had one, or it was removed from the game. */
    public StarType owned(UUID id) {
        Profile profile = profiles.get(id);
        return profile == null ? null : profile.type;
    }

    /** The equipped star, or null. */
    public StarType type(UUID id) {
        Profile profile = profiles.get(id);
        return profile == null || !profile.equipped ? null : profile.type;
    }

    public int dust(UUID id) {
        Profile profile = profiles.get(id);
        return profile == null ? plugin.settings().defaultStardust() : profile.dust;
    }

    public StarState state(UUID id) {
        return StarState.of(dust(id));
    }

    /** The equipped star if it has any stardust, or null. Passives and abilities need this. */
    public StarType powered(UUID id) {
        return dust(id) > 0 ? type(id) : null;
    }

    public void setDust(UUID id, int amount) {
        edit(id).dust = Math.clamp(amount, 0, StarState.MAX_DUST);
    }

    /** Sets and equips a star. This never changes the player's stardust. */
    public void setType(UUID id, StarType type) {
        Profile profile = edit(id);
        profile.type = type;
        profile.equipped = true;
    }

    public void unequip(UUID id) {
        edit(id).equipped = false;
    }

    public Set<UUID> trusted(UUID owner) {
        Profile profile = profiles.get(owner);
        return profile == null ? Set.of() : Collections.unmodifiableSet(profile.trusted);
    }

    public void setTrusted(UUID owner, UUID other, boolean trusted) {
        if (trusted) edit(owner).trusted.add(other);
        else edit(owner).trusted.remove(other);
    }

    public boolean started() {
        return started;
    }

    public void setStarted() {
        started = true;
        changed = true;
    }

    /** A random type among those held by the fewest players. */
    public StarType leastUsed() {
        Map<StarType, Integer> counts = new EnumMap<>(StarType.class);
        for (StarType type : StarType.values()) counts.put(type, 0);
        for (Profile profile : profiles.values()) {
            if (profile.type != null) counts.merge(profile.type, 1, Integer::sum);
        }
        int low = Collections.min(counts.values());
        List<StarType> options = counts.keySet().stream().filter(type -> counts.get(type) == low).toList();
        return options.get(ThreadLocalRandom.current().nextInt(options.size()));
    }

    /** Saves in the background if anything changed. */
    public void saveIfChanged() {
        if (!changed) return;
        String text = snapshot();
        long number = version;
        plugin.getServer().getScheduler().runTaskAsynchronously(plugin, () -> write(text, number));
    }

    /** Saves straight away, for when the server stops. */
    public void saveNow() {
        String text = snapshot();
        write(text, version);
    }

    private String snapshot() {
        changed = false;
        version++;
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("version", 2);
        yaml.set("started", started);
        profiles.forEach((id, profile) -> {
            String path = "players." + id + ".";
            if (profile.type != null) yaml.set(path + "type", profile.type.name());
            yaml.set(path + "equipped", profile.equipped);
            yaml.set(path + "dust", profile.dust);
            if (!profile.trusted.isEmpty()) {
                yaml.set(path + "trusted", profile.trusted.stream().map(UUID::toString).toList());
            }
        });
        return yaml.saveToString();
    }

    /** Writes a new file and swaps it in, so a crash halfway can't damage the old one. */
    private void write(String text, long number) {
        synchronized (writing) {
            if (number <= written) return;
            try {
                Files.createDirectories(file.getParent());
                Path fresh = file.resolveSibling("players.yml.new");
                Files.writeString(fresh, text);
                Files.move(fresh, file, StandardCopyOption.REPLACE_EXISTING);
                written = number;
            } catch (IOException e) {
                plugin.getLogger().log(Level.SEVERE, "Could not save players.yml", e);
            }
        }
    }
}
