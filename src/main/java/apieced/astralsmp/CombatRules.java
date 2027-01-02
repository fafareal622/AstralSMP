package apieced.astralsmp;

import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;

/** What /astral combat and /astral itemcd change: the combat tag's rules and the item cooldowns. Saved in combat.yml. */
public class CombatRules {
    public static final int MOST_SECONDS = 300, MOST_COOLDOWN = 3600;
    /** The choices for a ban after leaving, in minutes. */
    static final int[] BANS = {0, 5, 10, 30, 60, 180, 720, 1440, 10080};
    private static final String EVERYONE = "everyone", NORMAL = "normal", FIGHTING = "in-combat";

    public enum Group { TRIGGER, TAGGED, LIMIT, LEAVING }

    /** Something that is either on or off. */
    public enum Rule {
        HITS(Group.TRIGGER, true, Material.IRON_SWORD, "Hits", "Hitting another player"),
        PROJECTILES(Group.TRIGGER, true, Material.ARROW, "Projectiles", "Arrows, tridents, harmful potions and the like"),
        ABILITIES(Group.TRIGGER, true, Material.NETHER_STAR, "Star abilities", "Anything a star does to another player"),
        EXPLOSIONS(Group.TRIGGER, true, Material.END_CRYSTAL, "Explosions", "Crystals, TNT and anchors set off by a player"),
        MOBS(Group.TRIGGER, false, Material.ZOMBIE_HEAD, "Mobs", "Fighting monsters as well as players"),

        ATTACKER(Group.TAGGED, true, Material.DIAMOND_SWORD, "The attacker", "Whoever did the damage"),
        VICTIM(Group.TAGGED, true, Material.DIAMOND_CHESTPLATE, "The victim", "Whoever was hurt"),

        PEARLS(Group.LIMIT, false, Material.ENDER_PEARL, "Ender pearls", "Throwing ender pearls"),
        CHORUS(Group.LIMIT, false, Material.CHORUS_FRUIT, "Chorus fruit", "Eating chorus fruit"),
        ELYTRA(Group.LIMIT, true, Material.ELYTRA, "Elytra", "Gliding. Anyone gliding when tagged falls"),
        RIPTIDE(Group.LIMIT, false, Material.TRIDENT, "Riptide", "Flying with a Riptide trident"),
        FLIGHT(Group.LIMIT, true, Material.FEATHER, "Flying", "Flying with a command like /fly"),
        TELEPORTS(Group.LIMIT, true, Material.ENDER_EYE, "Teleports", "Being teleported by a command like /home or /tpa"),
        PORTALS(Group.LIMIT, false, Material.OBSIDIAN, "Portals", "Going through Nether and End portals"),
        COMMANDS(Group.LIMIT, true, Material.COMMAND_BLOCK, "Commands", "Any command combat.yml doesn't allow. Admins can"),
        ENDER_CHESTS(Group.LIMIT, false, Material.ENDER_CHEST, "Ender chests", "Opening an ender chest"),
        TOTEMS(Group.LIMIT, false, Material.TOTEM_OF_UNDYING, "Totems", "Being saved by a totem of undying"),
        BUILDING(Group.LIMIT, false, Material.BRICKS, "Building", "Placing and breaking blocks"),
        STAR_CHANGES(Group.LIMIT, true, Material.AMETHYST_CLUSTER, "Changing star", "Opening the star slot or using a Star Reroll"),

        DIE(Group.LEAVING, true, Material.SKELETON_SKULL, "Die", "They die where they stood and drop everything"),
        ANNOUNCE(Group.LEAVING, true, Material.BELL, "Tell everyone", "The chat says who left and who they were fighting"),
        CRASHES(Group.LEAVING, true, Material.REDSTONE_TORCH, "Lost connections", "Also punish players whose connection dropped"),
        KICKS(Group.LEAVING, false, Material.LEATHER_BOOTS, "Kicks", "Also punish players who were kicked");

        final Group group;
        final boolean normally;
        final Material icon;
        final String display, hint;

        Rule(Group group, boolean normally, Material icon, String display, String hint) {
            this.group = group;
            this.normally = normally;
            this.icon = icon;
            this.display = display;
            this.hint = hint;
        }

        String key() {
            return name().toLowerCase(Locale.ROOT).replace('_', '-');
        }

        static List<Rule> of(Group group) {
            return Arrays.stream(values()).filter(rule -> rule.group == group).toList();
        }
    }

    /** A cooldown, and whose it is: a star's or everyone's (null), in combat or not. */
    public record Found(int seconds, StarType star, boolean fighting) {}

    private final Map<Rule, Boolean> rules = new EnumMap<>(Rule.class);
    private final Map<Material, Map<String, Integer>> items = new LinkedHashMap<>();
    private boolean enabled = true;
    private int seconds = 15, dust, banMinutes;
    private List<String> allowedCommands = List.of("astral", "msg", "tell", "w", "r", "reply", "me", "help", "list", "rules", "ability");
    private Path file; // null in tests
    private Logger logger;

    public CombatRules() {
        for (Rule rule : Rule.values()) rules.put(rule, rule.normally);
    }

    // The combat tag

    public boolean enabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public boolean on(Rule rule) {
        return rules.get(rule);
    }

    public void toggle(Rule rule) {
        rules.put(rule, !on(rule));
    }

    /** How long a tag lasts after the last hit. */
    public int seconds() {
        return seconds;
    }

    public void setSeconds(int seconds) {
        this.seconds = Math.clamp(seconds, 1, MOST_SECONDS);
    }

    /** Stardust dropped for leaving, besides the one that dying costs. */
    public int dust() {
        return dust;
    }

    public void setDust(int dust) {
        this.dust = Math.clamp(dust, 0, StarState.MAX_DUST);
    }

    public int banMinutes() {
        return banMinutes;
    }

    /** Moves to the next longer ban, or the next shorter one. */
    public void stepBan(boolean longer) {
        if (longer) banMinutes = Arrays.stream(BANS).filter(ban -> ban > banMinutes).min().orElse(banMinutes);
        else banMinutes = Arrays.stream(BANS).filter(ban -> ban < banMinutes).max().orElse(0);
    }

    /** Whether a command, as typed without the slash, may be used in combat. */
    public boolean allows(String command) {
        String label = command.strip().split(" ", 2)[0].toLowerCase(Locale.ROOT);
        label = label.substring(label.indexOf(':') + 1);
        // Made for fighting. Lists saved before this command existed don't have it
        return label.equals("ability") || allowedCommands.contains(label);
    }

    // Item cooldowns

    private static String key(StarType star, boolean fighting) {
        return (star == null ? EVERYONE : star.name().toLowerCase(Locale.ROOT)) + "." + (fighting ? FIGHTING : NORMAL);
    }

    public List<Material> items() {
        return List.copyOf(items.keySet());
    }

    public boolean has(Material item) {
        return items.containsKey(item);
    }

    public void add(Material item) {
        items.computeIfAbsent(item, k -> new HashMap<>());
    }

    public void remove(Material item) {
        items.remove(item);
    }

    /** What was set for exactly this, or null. */
    public Integer own(Material item, StarType star, boolean fighting) {
        Map<String, Integer> times = items.get(item);
        return times == null ? null : times.get(key(star, fighting));
    }

    /** Null goes back to following what the rest use. */
    public void set(Material item, StarType star, boolean fighting, Integer seconds) {
        add(item);
        if (seconds == null) items.get(item).remove(key(star, fighting));
        else items.get(item).put(key(star, fighting), Math.clamp(seconds, 0, MOST_COOLDOWN));
    }

    /**
     * The cooldown that counts, or null to leave the item as Minecraft has it. A star's own comes before everyone's,
     * and whatever isn't set for combat is the same as out of it.
     */
    public Found find(Material item, StarType star, boolean fighting) {
        if (!items.containsKey(item)) return null;
        for (boolean when : fighting ? new boolean[]{true, false} : new boolean[]{false}) {
            for (StarType who : star == null ? new StarType[]{null} : new StarType[]{star, null}) {
                Integer seconds = own(item, who, when);
                if (seconds != null) return new Found(seconds, who, when);
            }
        }
        return null;
    }

    // Saving

    static CombatRules read(ConfigurationSection yaml) {
        CombatRules rules = new CombatRules();
        rules.enabled = yaml.getBoolean("enabled", rules.enabled);
        rules.setSeconds(yaml.getInt("seconds", rules.seconds));
        for (Rule rule : Rule.values()) rules.rules.put(rule, yaml.getBoolean(path(rule), rule.normally));
        rules.setDust(yaml.getInt("leaving.extra-stardust"));
        rules.banMinutes = Math.max(0, yaml.getInt("leaving.ban-minutes"));
        if (yaml.isList("allowed-commands")) {
            rules.allowedCommands = yaml.getStringList("allowed-commands").stream()
                    .map(command -> command.toLowerCase(Locale.ROOT).replaceFirst("^/", "")).toList();
        }
        ConfigurationSection items = yaml.getConfigurationSection("item-cooldowns");
        if (items == null) return rules;
        for (String name : items.getKeys(false)) {
            Material item = Material.matchMaterial(name);
            if (item == null) continue;
            rules.add(item);
            for (boolean fighting : new boolean[]{false, true}) {
                rules.readTime(items, name, item, null, fighting);
                for (StarType star : StarType.values()) rules.readTime(items, name, item, star, fighting);
            }
        }
        return rules;
    }

    private void readTime(ConfigurationSection items, String name, Material item, StarType star, boolean fighting) {
        String path = name + "." + key(star, fighting);
        if (items.isInt(path)) set(item, star, fighting, items.getInt(path));
    }

    YamlConfiguration write() {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.options().setHeader(List.of("Changed in game with /astral combat and /astral itemcd.",
                "To edit it here, stop the server first.",
                "allowed-commands: what players can still use in combat while commands are blocked"));
        yaml.set("enabled", enabled);
        yaml.set("seconds", seconds);
        for (Rule rule : Rule.values()) yaml.set(path(rule), on(rule));
        yaml.set("leaving.extra-stardust", dust);
        yaml.set("leaving.ban-minutes", banMinutes);
        yaml.set("allowed-commands", allowedCommands);
        items.forEach((item, times) -> {
            String path = "item-cooldowns." + item.name();
            if (times.isEmpty()) yaml.createSection(path); // added, but nothing set yet
            times.forEach((key, seconds) -> yaml.set(path + "." + key, seconds));
        });
        return yaml;
    }

    private static String path(Rule rule) {
        return switch (rule.group) {
            case TRIGGER -> "tagged-by.";
            case TAGGED -> "who-is-tagged.";
            case LIMIT -> "blocked-in-combat.";
            case LEAVING -> "leaving.";
        } + rule.key();
    }

    public static CombatRules load(Path file, Logger logger) {
        YamlConfiguration yaml = new YamlConfiguration();
        try {
            if (Files.exists(file)) yaml.load(file.toFile());
        } catch (IOException | InvalidConfigurationException e) {
            logger.log(Level.SEVERE, "combat.yml can't be read, so the normal combat rules are used. It is kept as combat.yml.broken", e);
            yaml = new YamlConfiguration();
            try {
                Files.move(file, file.resolveSibling("combat.yml.broken"), StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException kept) {
                logger.log(Level.SEVERE, "Could not keep the broken combat.yml", kept);
            }
        }
        CombatRules rules = read(yaml);
        rules.file = file;
        rules.logger = logger;
        if (!Files.exists(file)) rules.save();
        return rules;
    }

    /** Writes a new file and swaps it in, so a crash halfway can't damage the old one. */
    public void save() {
        if (file == null) return;
        try {
            Files.createDirectories(file.getParent());
            Path fresh = file.resolveSibling("combat.yml.new");
            Files.writeString(fresh, write().saveToString());
            Files.move(fresh, file, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            logger.log(Level.SEVERE, "Could not save combat.yml", e);
        }
    }
}
