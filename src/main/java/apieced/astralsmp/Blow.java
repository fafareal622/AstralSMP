package apieced.astralsmp;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;

/** Everything a star can kill with, and how the death message tells it. */
public enum Blow {
    WATER_VORTEX(StarType.OCEAN, "Water Vortex", "was torn apart by"),
    HOT_BATH(StarType.OCEAN, "Hot Bath", "was boiled in"),
    DROWNING(StarType.OCEAN, "Flow State", "was drowned by"),
    FISHIES(StarType.OCEAN, "Fishies", "was swarmed by"),
    SONIC_DASH(StarType.VELOCITY, "Sonic Dash", "was run through by"),
    PARRY(StarType.VELOCITY, "Supersonic Instinct", "was countered by"),
    LIGHTNING(StarType.VELOCITY, "Lightning", "was struck down by"),
    FLASHBANG(StarType.VELOCITY, "Flashbang", "was blinded to death by"),
    SHADOW_SWARM(StarType.VOID, "Shadow Swarm", "was haunted to death by"),
    COSMIC_FORCE(StarType.VOID, "Gravitational Burst", "was crushed by"),
    BLACK_HOLE(StarType.VOID, "Black Hole", "was swallowed by"),
    CURSE(StarType.VOID, "Void Curse", "withered away under"),
    EMBER_WAVE(StarType.FIRE, "Ember Wave", "was burned to ashes by"),
    IGNITION_BURST(StarType.FIRE, "Ignition Burst", "was burned to ashes by"),
    FIREBALL(StarType.FIRE, "Fireball", "was blown up by"),
    OWNED_FIRE(StarType.FIRE, "Fire", "was burned to a crisp by"),
    HEART_ACCUMULATION(StarType.BLOOD, "Heart Accumulation", "was bled dry by");

    private final StarType star;
    private final String display, verb;

    Blow(StarType star, String display, String verb) {
        this.star = star;
        this.display = display;
        this.verb = verb;
    }

    /** "Alex's Hot Bath", with the ability in its star's colour. */
    Component credit(String killer) {
        return Component.text(killer + "'s ").append(Component.text(display, TextColor.color(star.light)));
    }

    /** "Steve was boiled in Alex's Hot Bath". */
    Component death(String victim, String killer) {
        return Component.text(victim + " " + verb + " ").append(credit(killer));
    }
}
