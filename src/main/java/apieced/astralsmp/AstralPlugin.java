package apieced.astralsmp;

import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;

public class AstralPlugin extends JavaPlugin {
    private Settings settings;
    private StarData data;
    private StardustItem stardust;
    private StarItem starItem;
    private StarAnimation animation;
    private Combat combat;
    private Ownership ownership;
    private Stars stars;
    private StarMenu menu;
    private Halo halo;
    private Relics relics;
    private Ritual ritual;
    private RecipeMenu recipes;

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
        ownership = new Ownership(this);
        getServer().getPluginManager().registerEvents(ownership, this);
        stars = new Stars(this);
        menu = new StarMenu(this);
        halo = new Halo(this);
        relics = new Relics(this);
        ritual = new Ritual(this);
        recipes = new RecipeMenu(this);
        getServer().getPluginManager().registerEvents(recipes, this);
        relics.registerRecipes();
        getServer().getPluginManager().registerEvents(relics, this);
        getServer().getPluginManager().registerEvents(ritual, this);
        getServer().getScheduler().runTaskTimer(this, () -> {
            halo.tick();
            ritual.tick();
        }, 1, 1);
        getServer().getPluginManager().registerEvents(menu, this);
        getServer().getPluginManager().registerEvents(new StarListener(this), this);
        AstralCommand command = new AstralCommand(this);
        getCommand("astral").setExecutor(command);
        getCommand("astral").setTabCompleter(command);
        getServer().getScheduler().runTaskTimer(this, stars::tick, 0, 1);
        getServer().getScheduler().runTaskTimer(this, data::saveIfChanged, 20, 20);
    }

    @Override
    public void onDisable() {
        if (halo != null) halo.shutdown();
        if (ritual != null) ritual.shutdown();
        if (animation != null) animation.cancelAll();
        if (stars != null) stars.shutdown();
        if (data != null) data.saveNow();
    }

    public Settings settings() { return settings; }
    public StarData data() { return data; }
    public StardustItem stardust() { return stardust; }
    public StarItem starItem() { return starItem; }
    public StarAnimation animation() { return animation; }
    public Combat combat() { return combat; }
    public Ownership ownership() { return ownership; }
    public Stars stars() { return stars; }

    /** Stars, stardust and relics, which can't be crafted with or owned. */
    public boolean isStarItem(ItemStack item) {
        return stardust.is(item) || starItem.is(item) || relics.read(item) != null;
    }

    public RecipeMenu recipes() { return recipes; }
    public Relics relics() { return relics; }
    public StarMenu menu() { return menu; }
}
