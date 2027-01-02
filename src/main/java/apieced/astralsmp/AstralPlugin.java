package apieced.astralsmp;

import org.bukkit.event.Listener;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.List;

public class AstralPlugin extends JavaPlugin {
    private Settings settings;
    private StarData data;
    private StardustItem stardust;
    private StarItem starItem;
    private StarAnimation animation;
    private Combat combat;
    private CombatRules combatRules;
    private CombatTag combatTag;
    private KillCredit killCredit;
    private Ownership ownership;
    private Stars stars;
    private StarMenu menu;
    private LegRing legRing;
    private Relics relics;
    private Ritual ritual;
    private RecipeMenu recipes;
    private CombatMenu combatMenu;
    private CooldownMenu cooldownMenu;
    private GodArmor godArmor;
    private Sandevistan sandevistan;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        settings = Settings.read(getConfig());
        DomainCleanup.run(this);
        data = new StarData(this);
        stardust = new StardustItem(this);
        starItem = new StarItem(this);
        animation = new StarAnimation(this);
        combat = new Combat();
        combatRules = CombatRules.load(getDataFolder().toPath().resolve("combat.yml"), getLogger());
        combatTag = new CombatTag(this);
        killCredit = new KillCredit(this);
        combatMenu = new CombatMenu(this);
        cooldownMenu = new CooldownMenu(this);
        for (Listener listener : List.of(combatTag, killCredit, new ItemCooldowns(this), new Menu.Clicks())) {
            getServer().getPluginManager().registerEvents(listener, this);
        }
        ownership = new Ownership(this);
        getServer().getPluginManager().registerEvents(ownership, this);
        stars = new Stars(this);
        menu = new StarMenu(this);
        legRing = new LegRing(this);
        godArmor = new GodArmor(this);
        sandevistan = new Sandevistan(this, godArmor);
        relics = new Relics(this);
        ritual = new Ritual(this);
        recipes = new RecipeMenu(this);
        getServer().getPluginManager().registerEvents(recipes, this);
        relics.registerRecipes();
        getServer().getPluginManager().registerEvents(relics, this);
        getServer().getPluginManager().registerEvents(ritual, this);
        getServer().getScheduler().runTaskTimer(this, () -> {
            legRing.tick();
            ritual.tick();
        }, 1, 1);
        getServer().getPluginManager().registerEvents(menu, this);
        getServer().getPluginManager().registerEvents(new StarListener(this), this);
        AstralCommand command = new AstralCommand(this);
        getCommand("astral").setExecutor(command);
        getCommand("astral").setTabCompleter(command);
        AbilityCommand ability = new AbilityCommand(this);
        getCommand("ability").setExecutor(ability);
        getCommand("ability").setTabCompleter(ability);
        getServer().getScheduler().runTaskTimer(this, () -> {
            combatTag.tick(getServer().getCurrentTick());
            stars.tick();
            sandevistan.tick();
        }, 0, 1);
        getServer().getScheduler().runTaskTimer(this, data::saveIfChanged, 20, 20);
    }

    @Override
    public void onDisable() {
        if (ritual != null) ritual.shutdown();
        if (animation != null) animation.cancelAll();
        if (sandevistan != null) sandevistan.shutdown();
        if (stars != null) stars.shutdown();
        if (data != null) data.saveNow();
    }

    public Settings settings() { return settings; }
    public StarData data() { return data; }
    public StardustItem stardust() { return stardust; }
    public StarItem starItem() { return starItem; }
    public StarAnimation animation() { return animation; }
    public Combat combat() { return combat; }
    public CombatRules combatRules() { return combatRules; }
    public CombatTag combatTag() { return combatTag; }
    public KillCredit killCredit() { return killCredit; }
    public CombatMenu combatMenu() { return combatMenu; }
    public CooldownMenu cooldownMenu() { return cooldownMenu; }
    public Ownership ownership() { return ownership; }
    public Stars stars() { return stars; }
    public GodArmor godArmor() { return godArmor; }
    public Sandevistan sandevistan() { return sandevistan; }

    /** Stars, stardust and relics, which can't be crafted with or owned. */
    public boolean isStarItem(ItemStack item) {
        return stardust.is(item) || starItem.is(item) || relics.read(item) != null;
    }

    public RecipeMenu recipes() { return recipes; }
    public Relics relics() { return relics; }
    public StarMenu menu() { return menu; }
}
