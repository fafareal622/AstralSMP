package apieced.astralsmp;

import org.bukkit.Color;
import org.bukkit.Material;

/** The nine blocks under a ritual beacon and the colour of their light. item.fsh has the same colours in the same order. */
public enum Ore {
    GOLD(Material.GOLD_BLOCK, 0xFFD83D),
    IRON(Material.IRON_BLOCK, 0xF2F2F2),
    DIAMOND(Material.DIAMOND_BLOCK, 0x5CF4F0),
    REDSTONE(Material.REDSTONE_BLOCK, 0xFF2A1F),
    LAPIS(Material.LAPIS_BLOCK, 0x2F5BFF),
    COAL(Material.COAL_BLOCK, 0x2B2B30),
    COPPER(Material.COPPER_BLOCK, 0xF07A3C),
    EMERALD(Material.EMERALD_BLOCK, 0x2CE86B),
    NETHERITE(Material.NETHERITE_BLOCK, 0x6E5A66);

    public final Material block;
    public final int rgb;
    public final Color color;

    Ore(Material block, int rgb) {
        this.block = block;
        this.rgb = rgb;
        this.color = Color.fromRGB(rgb);
    }

    /** Null for anything that isn't one of them. Copper counts however old or waxed it is. */
    public static Ore of(Material type) {
        for (Ore ore : values()) if (ore.block == type) return ore;
        return switch (type) {
            case EXPOSED_COPPER, WEATHERED_COPPER, OXIDIZED_COPPER, WAXED_COPPER_BLOCK, WAXED_EXPOSED_COPPER,
                 WAXED_WEATHERED_COPPER, WAXED_OXIDIZED_COPPER -> COPPER;
            default -> null;
        };
    }
}
