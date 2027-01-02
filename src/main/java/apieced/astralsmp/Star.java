package apieced.astralsmp;

import net.kyori.adventure.text.Component;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import java.util.UUID;

/**
 * What a star does. {@link Stars} only calls these for players whose star is equipped and
 * has stardust, apart from {@link #reset}, {@link #tick}, {@link #bar} and {@link #plainBar}.
 */
public interface Star {
    void use(Player p, Ability ability);

    /** Another use of an ability that is still going or on cooldown. Returns true if it did something. */
    default boolean useAgain(Player p, Ability ability, int now) { return false; }

    /** Why the ability can't be used right now, or null if it can. */
    default String blocked(Player p, Ability ability) { return null; }

    default int cooldownSeconds(Player p, Ability ability, int normal) { return normal; }

    /** Whether something the player did with this ability is still going. */
    default boolean active(UUID id, Ability ability, int now) { return false; }

    /** The player landed a hit. This runs before the damage is applied. */
    void hit(Player p, LivingEntity victim, int now);

    /** Something damaged the player. The attacker is null if it wasn't a living thing. */
    void damaged(Player p, UUID attacker, int now);

    /** Runs every tick for each player with this star. */
    void tickPlayer(Player p, int now);

    /** Runs every tick, for things that carry on without their player. */
    default void tick(int now) {}

    /** Forgets everything about the player's current fight, and takes away passives that would otherwise stay. */
    void reset(Player p);

    /** Whether the player is in flow state. */
    boolean inFlow(UUID id);

    /** Puts the player in flow state at once. */
    void enterFlow(Player p, int now);

    /** Whether the bar has to be sent again this tick. */
    boolean barChanged(UUID id, int now);

    /** The bar drawn with the resource pack. It has to be {@link Glyphs#BAR_WIDTH} wide in total. */
    Component bar(UUID id, int now);

    /** Anything drawn over the finished bar and its cooldowns. It must not add any width. */
    default Component overlay(UUID id, int now) { return Component.empty(); }

    /** The bar as normal text, for playing without the pack. */
    String plainBar(UUID id, int now);

    default void shutdown() {}
}
