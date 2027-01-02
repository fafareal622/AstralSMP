package apieced.astralsmp;

import org.bukkit.configuration.Configuration;

/** config.yml, read once at startup. Missing settings use the defaults inside the jar. */
public record Settings(
        int defaultStardust, int animationTicks, boolean resourcePack,
        int oceanFlowTicks, double drownDamage, double vortexDamage, double bathDamage, int bathTicks,
        int meterDrainTicks, int velocityFlowTicks, double dashDamage, int instinctTicks,
        double lightningDamage, double flashbangDamage, int flashbangTicks, double fireballDamage,
        int sandevistanTicks, int sandevistanCooldownTicks) {

    public static Settings read(Configuration c) {
        return new Settings(
                Math.clamp(c.getInt("default-stardust"), 0, StarState.MAX_DUST),
                ticks(c, "animation-seconds", 2),
                c.getBoolean("use-resource-pack"),
                ticks(c, "flow-seconds", 1),
                c.getDouble("drown-damage"),
                c.getDouble("vortex-forced-damage"),
                c.getDouble("hot-bath-damage"),
                ticks(c, "hot-bath-seconds", 1),
                ticks(c, "meter-drain-seconds", 1),
                ticks(c, "velocity-flow-seconds", 1),
                c.getDouble("dash-damage"),
                ticks(c, "instinct-seconds", 1),
                c.getDouble("lightning-damage"),
                c.getDouble("flashbang-damage"),
                ticks(c, "flashbang-seconds", 0),
                c.getDouble("fireball-damage"),
                ticks(c, "sandevistan-seconds", 1),
                ticks(c, "sandevistan-cooldown-seconds", 0));
    }

    private static int ticks(Configuration c, String path, double minimum) {
        return (int) Math.round(Math.max(minimum, c.getDouble(path)) * 20);
    }
}
