package apieced.astralsmp;

import org.bukkit.plugin.java.JavaPlugin;

public class AstralPlugin extends JavaPlugin {
    private StarData data;
    private StardustItem stardust;
    private StarAnimation animation;
    private StarBar bar;
    private StarItem starItem;
    private Cooldowns cooldowns;
    private OceanStar ocean;
    private StarMenu menu;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        data = new StarData(this);
        stardust = new StardustItem(this);
        animation = new StarAnimation(this);
        bar = new StarBar(this);
        starItem = new StarItem(this);
        cooldowns = new Cooldowns();
        ocean = new OceanStar(this);
        menu = new StarMenu(this);
        getServer().getPluginManager().registerEvents(ocean, this);
        getServer().getPluginManager().registerEvents(menu, this);
        getServer().getPluginManager().registerEvents(new StarListener(this), this);
        AstralCommand command = new AstralCommand(this);
        getCommand("astral").setExecutor(command);
        getCommand("astral").setTabCompleter(command);
        getServer().getScheduler().runTaskTimer(this, () -> {
            cooldowns.tick(bar::inFlow);
            ocean.tick();
            bar.tick();
        }, 0, 1);
    }

    @Override
    public void onDisable() {
        if (animation != null) animation.cancelAll();
        if (ocean != null) ocean.shutdown();
    }

    public StarBar bar() { return bar; }
    public StarItem starItem() { return starItem; }
    public Cooldowns cooldowns() { return cooldowns; }
    public OceanStar ocean() { return ocean; }
    public StarMenu menu() { return menu; }
    public StarData data() { return data; }
    public StardustItem stardust() { return stardust; }
    public StarAnimation animation() { return animation; }
}
