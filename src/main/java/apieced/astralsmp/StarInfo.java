package apieced.astralsmp;

import org.bukkit.Material;

import java.util.Arrays;
import java.util.List;

/**
 * Everything /astral starinfo has to say about one star. Words between `backticks` are shown in the star's colour,
 * and a line that starts with a bullet stays indented when it wraps.
 */
public record StarInfo(String tagline, List<Topic> basics, List<Topic> abilities, List<Topic> stages) {

    /**
     * One icon and its text. Model is a texture from the pack to use over the icon, or null. Ability is null for anything that isn't used with a key, and cooldown is null without one.
     * Cooldowns are dying, lighted, shining, as in {@link StarType}.
     */
    public record Topic(Material icon, String model, String name, Ability ability, int[] cooldown, List<String> text) {
        private Topic drawnAs(String model) {
            return new Topic(icon, model, name, ability, cooldown, text);
        }
    }

    /** The stages are the three forms of the secondary ability, or what follows from it. */
    public static StarInfo of(StarType star, Settings s) {
        return switch (star) {
            case OCEAN -> new StarInfo("Stay on one target to fill your bar, then drown it.",
                    List.of(
                            about(Material.NAUTILUS_SHELL, "Passives",
                                    "• Endless `Water Breathing`",
                                    "• You mine `faster` under water",
                                    "• `Double damage` with tridents, in hand or thrown, and with any weapon that has Impaling or Riptide"),
                            about(Material.PRISMARINE_CRYSTALS, "Bar",
                                    "Keep hitting the `same target` to fill all `5 stages`.",
                                    "• A player is worth `1½ stages`, a mob `1`",
                                    "• Hitting someone else starts it over",
                                    "• Being hit by your target `empties` it"),
                            about(Material.CONDUIT, "Flow state",
                                    "A full bar puts you in it for `" + seconds(s.oceanFlowTicks()) + "`.",
                                    "• `Speed I`, `Dolphin's Grace`, `Weaving` and `Conduit Power`",
                                    "• Your hits `drown` the target for 3 seconds, for `" + hearts(s.drownDamage()) + "` a second",
                                    "• Your cooldowns run `25% faster`")),
                    List.of(
                            ability(star, Ability.PRIMARY, Material.HEART_OF_THE_SEA,
                                    "A water tornado `7 blocks` tall rises in front of you for `3 seconds`.",
                                    "• Pulls in everything around it",
                                    "• Deals `" + hearts(s.vortexDamage()) + "` a second through armor",
                                    "• Leaves `Slowness` and `Mining Fatigue`"),
                            ability(star, Ability.SECONDARY, Material.WATER_BUCKET,
                                    "A hot pool follows you for `" + seconds(s.bathTicks()) + "`.",
                                    "• You and players you trust `heal` and can't burn",
                                    "• Others take `" + hearts(s.bathDamage()) + "` a second through armor",
                                    "• Puts out fire and turns lava into obsidian"),
                            ability(star, Ability.TERTIARY, Material.TROPICAL_FISH,
                                    "`15` random sea creatures appear around you, from cod to guardians.",
                                    "• They never harm you or players you trust",
                                    "• They stay until they die or despawn")),
                    List.of());
            case VELOCITY -> new StarInfo("Hit in time with your bar to go ever faster.",
                    List.of(
                            about(Material.SUGAR, "Passives",
                                    "• `Speed I` and `Haste I` at all times",
                                    "• Both get stronger with your speed meter"),
                            about(Material.CLOCK, "Bar",
                                    "A segment sweeps back and forth over it.",
                                    "• Hit something while it touches the `line in the middle` to gain `a fifth` of the speed meter",
                                    "• The meter waits `2 seconds`, then drains"),
                            about(Material.FEATHER, "Speed meter",
                                    "From `1/3`:",
                                    "• `Speed II`, `Haste II`, `Weaving` and a trail",
                                    "From `2/3`, also:",
                                    "• Every hit takes `3 seconds` off your cooldowns",
                                    "• Hit a target `3 times` without being hurt to `flashbang` it, for " + hearts(s.flashbangDamage())
                                            + " and a white screen"),
                            about(Material.LIGHTNING_ROD, "Flow state",
                                    "A full speed meter is `maximum velocity`. You keep everything from before, and get:",
                                    "• `Speed III` and afterimages",
                                    "• `Lightning` on every hit, which also resets `Sonic Dash`",
                                    "• A meter that drains over `" + seconds(s.velocityFlowTicks()) + "`, but can't go up until it is empty")),
                    List.of(
                            ability(star, Ability.PRIMARY, Material.WIND_CHARGE,
                                    "Dash `5 blocks` ahead.",
                                    "• Explodes in sparks on anything you pass through, for `" + hearts(s.dashDamage())
                                            + "` before armor"),
                            ability(star, Ability.SECONDARY, Material.GOLDEN_BOOTS,
                                    "You dodge `every hit` for `" + seconds(s.instinctTicks()) + "`, blinking out of sight each time.",
                                    "• `Speed III` while it lasts",
                                    "• Falling, drowning and the void still hurt")),
                    List.of(
                            about(Material.SHIELD, "Parry",
                                    "Use Supersonic Instinct `again` within `1 second` of a dodge to strike back.",
                                    "• The attacker takes the damage you dodged, from `2` to `10 hearts` before armor",
                                    "• It is knocked back too")));
            case VOID -> new StarInfo("Curse others with clean hits. The fuller your bar, the worse your burst.",
                    List.of(
                            about(Material.FERMENTED_SPIDER_EYE, "Passive",
                                    "Every `3rd hit` curses the target.",
                                    "• It withers for `2 seconds`, and the edges of its screen go dark",
                                    "• Being hurt in between starts the count over"),
                            about(Material.AMETHYST_SHARD, "Bar",
                                    "Curses fill it. The number under it shows how full it is.",
                                    "• `10%` for a player, `2%` for a mob",
                                    "• `10%` when one of your wisps is destroyed",
                                    "• Gravitational Burst spends it"),
                            about(Material.DRAGON_BREATH, "Flow state",
                                    "Your bar at `100%`.",
                                    "• Gravitational Burst becomes the `Black Hole`",
                                    "• It lasts until you use that")),
                    List.of(
                            ability(star, Ability.PRIMARY, Material.SCULK_SHRIEKER,
                                    "Three wisps haunt the player within `10 blocks` nearest your crosshair for `15 seconds`.",
                                    "• One of them bites every second, for `1 heart` through armor",
                                    "• The target glows, and its whole view throbs",
                                    "• Whoever destroys a wisp takes `1½ hearts`").drawnAs("wisp"),
                            new Topic(Material.ENDER_EYE, null, star.abilityName(Ability.SECONDARY), Ability.SECONDARY, null, List.of(
                                    "Three abilities in one, shown below. Your bar decides which you get.",
                                    "• Needs at least `30%`",
                                    "• The stronger ones take longer to recharge"))),
                    List.of(
                            stage(Material.SHULKER_SHELL, "30-64% · Force Field", VoidStar.FIELD,
                                    "A `3x3` field around you pushes everything away for `4 seconds`.",
                                    "• Each push deals `1½ hearts` through armor",
                                    "• `Atomic rings` circle you, and you leave shadow afterimages",
                                    "• Uses `30%` of your bar"),
                            stage(Material.ENDER_PEARL, "65-99% · Cosmic Force", VoidStar.COSMIC,
                                    "Hits everything within `6 blocks`, for `2½ hearts` through armor.",
                                    "• Then `freezes` it, all black, for `5 seconds`",
                                    "• Uses `65%` of your bar"),
                            stage(Material.CRYING_OBSIDIAN, "100% · Black Hole", VoidStar.BLACK_HOLE,
                                    "Opens above you for `6 seconds` and drags in players within `8 blocks`.",
                                    "• Deals `2½ hearts` a second through armor, and curses them",
                                    "• Uses your `whole` bar")));
            case FIRE -> new StarInfo("Your bar keeps changing color, and its color decides what your abilities do.",
                    List.of(
                            about(Material.BLAZE_POWDER, "Passives",
                                    "• Endless `Fire Resistance`",
                                    "• `Fire Aspect II` on any weapon in your hand",
                                    "• Fire and lava from a flint and steel or bucket `you own` deal `double` fire damage to others"),
                            about(Material.MAGMA_CREAM, "Bar",
                                    "`White`, then `orange`, then `red`, and round again.",
                                    "• Each color slides in from the left and flashes as it arrives",
                                    "• Use an ability on the color you want"),
                            about(Material.LANTERN, "Flow state",
                                    "A full `small bar`, the one under your bar.",
                                    "• Ignition Burst on `red` fills `half` of it",
                                    "• Unlocks `Fireball`, which uses all of it")),
                    List.of(
                            ability(star, Ability.PRIMARY, Material.BLAZE_ROD,
                                    "A wave of fire. Nothing reduces its damage, and its fire ignores Fire Resistance.",
                                    "• White: `4 blocks`, `1 heart`, burns 4 seconds",
                                    "• Orange: `6 blocks`, `2½ hearts`, burns 6 seconds",
                                    "• Red: `8 blocks`, `4 hearts`, burns 8 seconds"),
                            ability(star, Ability.SECONDARY, Material.CAMPFIRE,
                                    "Three abilities in one, shown below. The color of your bar decides which you get."),
                            ability(star, Ability.TERTIARY, Material.FIRE_CHARGE,
                                    "A fireball waits in front of you for up to `15 seconds`. `Punch` it to launch it.",
                                    "• Needs a full small bar",
                                    "• Explodes like a charged creeper and sets the crater on fire",
                                    "• A direct hit deals `" + hearts(s.fireballDamage()) + "` before armor")),
                    List.of(
                            about(Material.WHITE_DYE, "White · Burst",
                                    "A vortex builds up for `2½ seconds`, then bursts.",
                                    "• Hits `7x7 blocks` and knocks back",
                                    "• Its fire burns `3 times` as hard, for 4 seconds"),
                            about(Material.ORANGE_DYE, "Orange · Beam",
                                    "A beam `12 blocks` long for `4 seconds`. You can't move or be hurt meanwhile.",
                                    "• Deals `1 heart` a second, which nothing reduces",
                                    "• `Stuns` for 1½ seconds and burns for 3",
                                    "• Stunned players can eat, but can still be hurt"),
                            about(Material.RED_DYE, "Red · Charge",
                                    "Fills `half` of the small bar under your bar.",
                                    "• Two of them unlock `Fireball`")));
            case BLOOD -> new StarInfo("Draw blood with your hits, catch it in time and spend it on power.",
                    List.of(
                            about(Material.REDSTONE, "Passive",
                                    "Every `3rd hit` draws blood, and your bar starts to glow.",
                                    "• `Sneak` when the glow turns `gold` to catch it",
                                    "• A player's blood is worth `10%`, a mob's `5%`",
                                    "• Too early or too late, and it is lost"),
                            about(Material.BEETROOT_SOUP, "Blood Meter",
                                    "Your abilities run on blood.",
                                    "• An ability drains `5%` a second, and lasts until the meter is empty",
                                    "• Only `one` can be going at a time",
                                    "• Catch more blood to make it last longer"),
                            about(Material.REDSTONE_BLOCK, "Flow state",
                                    "A `full` Blood Meter.",
                                    "• Unlocks `Bloodlust`",
                                    "• Gives any ability its full `20 seconds`")),
                    List.of(
                            ability(star, Ability.PRIMARY, Material.APPLE,
                                    "Takes hearts from the player within `8 blocks` nearest your crosshair and adds them to yours.",
                                    "• `2 hearts`, or `3` from half a meter",
                                    "• A player you trust is `given` them instead, at no cost to you",
                                    "• It is undone when your blood runs out",
                                    "• Always leaves at least 1 heart"),
                            ability(star, Ability.SECONDARY, Material.GOLDEN_APPLE,
                                    "Your 10 hearts turn dark red and are worth `20`.",
                                    "• `Regeneration II`, `Resistance I` and `Weaving`"),
                            ability(star, Ability.TERTIARY, Material.NETHERITE_SWORD,
                                    "Needs a `full` Blood Meter.",
                                    "• `Strength II`, `Speed II` and `Weaving`",
                                    "• Your hits `heal` you by the damage they deal",
                                    "• You only have `three quarters` of your hearts")),
                    List.of());
        };
    }

    private static Topic about(Material icon, String name, String... text) {
        return new Topic(icon, null, name, null, null, List.of(text));
    }

    private static Topic stage(Material icon, String name, int[] cooldown, String... text) {
        return new Topic(icon, null, name, null, cooldown, List.of(text));
    }

    private static Topic ability(StarType star, Ability ability, Material icon, String... text) {
        int[] cooldown = Arrays.stream(StarState.values()).filter(state -> state != StarState.DEAD)
                .mapToInt(state -> star.cooldown(ability, state)).toArray();
        return new Topic(icon, null, star.abilityName(ability), ability, cooldown, List.of(text));
    }

    /** Health points as hearts, without a needless ".0". */
    static String hearts(double points) {
        return number(points / 2) + (points <= 2 ? " heart" : " hearts");
    }

    static String seconds(int ticks) {
        String amount = number(ticks / 20.0);
        return amount + (amount.equals("1") ? " second" : " seconds");
    }

    /** With one decimal at most, and halves as ½ like the rest of the text. */
    private static String number(double value) {
        long tenths = Math.round(value * 10);
        if (tenths % 10 == 0) return String.valueOf(tenths / 10);
        if (tenths % 10 == 5) return (tenths < 10 ? "" : tenths / 10) + "½";
        return tenths / 10 + "." + tenths % 10;
    }
}
