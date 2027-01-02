package apieced.astralsmp;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Difficulty;
import org.bukkit.Material;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import org.bukkit.util.Vector;
import java.util.*;
import java.util.stream.IntStream;
import static org.junit.jupiter.api.Assertions.*;

class RulesTest {
    private static final UUID MOB = new UUID(0, 1), PLAYER = new UUID(0, 2);

    @Test
    void stardustStates() {
        var states = IntStream.rangeClosed(0, 5).mapToObj(StarState::of).toList();
        assertEquals(List.of(StarState.DEAD, StarState.DYING, StarState.LIGHTED, StarState.LIGHTED,
                StarState.SHINING, StarState.SHINING), states);
    }

    @Test
    void velocityCooldowns() {
        int[][] expected = {{35, 140}, {20, 95}, {15, 70}};
        StarState[] states = {StarState.DYING, StarState.LIGHTED, StarState.SHINING};
        for (int i = 0; i < 3; i++) {
            assertEquals(expected[i][0], StarType.VELOCITY.cooldown(Ability.PRIMARY, states[i]));
            assertEquals(expected[i][1], StarType.VELOCITY.cooldown(Ability.SECONDARY, states[i]));
        }
    }

    @Test
    void removedStarsAreGone() {
        for (String name : List.of("earth", "air", "")) assertNull(StarType.parse(name));
        assertEquals(StarType.FIRE, StarType.parse("fire"));
        assertEquals(StarType.OCEAN, StarType.parse("water"));
    }

    @Test
    void playersFillTheOceanBarFaster() { // counted in half stages: a mob is 2, a player 3
        Combo mobs = new Combo(), players = new Combo();
        for (int i = 1; i <= 4; i++) assertFalse(mobs.hit(MOB, 2, i * 20, 300));
        assertTrue(mobs.hit(MOB, 2, 100, 300));
        for (int i = 1; i <= 3; i++) assertFalse(players.hit(PLAYER, 3, i * 20, 300));
        assertEquals(9, players.stage());
        assertTrue(players.hit(PLAYER, 3, 80, 300));
    }

    @Test
    void comboResets() {
        Combo combo = new Combo();
        combo.hit(PLAYER, 3, 20, 300);
        combo.hit(PLAYER, 3, 40, 300);
        assertFalse(combo.struckBy(MOB));
        combo.hit(MOB, 2, 60, 300);
        assertEquals(2, combo.stage());
        assertTrue(combo.struckBy(MOB));
        assertEquals(0, combo.stage());
    }

    @Test
    void oceanAlwaysShowsAnImageThatExists() {
        Random random = new Random(1);
        for (int round = 0; round < 200; round++) {
            Combo combo = new Combo();
            for (int now = 0; now < 500; now++) {
                if (random.nextInt(8) == 0) {
                    combo.hit(random.nextInt(9) == 0 ? MOB : PLAYER, 2 + random.nextInt(2), now, 300);
                    combo.flash(now);
                }
                if (random.nextInt(60) == 0) combo.struckBy(PLAYER);
                int glyph = combo.glyph(now);
                assertTrue(glyph >= 0 && glyph < 342, "glyph " + glyph);
                if (!combo.inFlow()) assertTrue(glyph < 72, "flow image outside flow: " + glyph);
            }
        }
    }

    @Test
    void aPlayerHitPlaysThreeHalfStages() {
        Combo combo = new Combo();
        combo.hit(PLAYER, 3, 100, 300);
        assertEquals(22, combo.glyph(100));
        assertEquals(22 + 7, combo.glyph(105));
        assertEquals(22 + 13, combo.glyph(109));
        assertEquals(3, combo.glyph(110));
    }

    @Test
    void sweepCrossesTheLineTwicePerLoop() {
        assertEquals(6, IntStream.range(0, 24).filter(Sweep::touching).count());
        assertFalse(Sweep.touching(0));
        assertFalse(Sweep.touching(12));
        assertTrue(Sweep.touching(6));
        for (int t = 0; t < 240; t++) {
            int moved = Math.abs(Sweep.step(t) - Sweep.step(t + 1));
            assertTrue(moved == 1 || moved == 2);
        }
    }

    @Test
    void timingAllowsForPing() {
        assertTrue(Sweep.onTime(6, 0));
        assertFalse(Sweep.onTime(12, 0));
        assertTrue(Sweep.onTime(12, 250)); // they saw tick 7
        assertFalse(Sweep.onTime(6, 300)); // they saw tick 0
    }

    @Test
    void speedMeter() {
        SpeedMeter meter = new SpeedMeter();
        for (int tier : new int[]{0, 1, 1, 2}) { // 1/5, 2/5, 3/5, 4/5
            assertFalse(meter.boost());
            assertEquals(tier, meter.tier());
        }
        assertTrue(meter.boost());
        assertEquals(3, meter.tier());
        assertFalse(meter.boost());

        int ticks = 1;
        while (!meter.drain(400, 900)) {
            assertEquals(3, meter.tier()); // flow keeps every perk until it is empty
            ticks++;
        }
        assertEquals(900, ticks, 1);
        assertEquals(0, meter.value());
        assertEquals(0, meter.tier());
        assertFalse(meter.drain(400, 900));
    }

    @Test
    void meterWaitsThenDrains() {
        SpeedMeter meter = new SpeedMeter();
        meter.boost();
        meter.boost();
        for (int i = 0; i < SpeedMeter.HOLD_TICKS; i++) meter.drain(400, 900);
        assertEquals(0.4, meter.value(), 1e-9);
        meter.drain(400, 900);
        assertTrue(meter.value() < 0.4);
    }

    @Test
    void cooldowns() {
        Cooldowns cooldowns = new Cooldowns();
        cooldowns.start(PLAYER, StarType.VELOCITY, Ability.PRIMARY, 15);
        cooldowns.start(PLAYER, StarType.VELOCITY, Ability.SECONDARY, 70);
        cooldowns.start(PLAYER, StarType.OCEAN, Ability.PRIMARY, 75);
        cooldowns.reduce(PLAYER, StarType.VELOCITY, 3);
        assertEquals(12, cooldowns.secondsLeft(PLAYER, StarType.VELOCITY, Ability.PRIMARY));
        assertEquals(67, cooldowns.secondsLeft(PLAYER, StarType.VELOCITY, Ability.SECONDARY));
        assertEquals(75, cooldowns.secondsLeft(PLAYER, StarType.OCEAN, Ability.PRIMARY));
        cooldowns.finish(PLAYER, StarType.VELOCITY, Ability.PRIMARY);
        assertEquals(0, cooldowns.secondsLeft(PLAYER, StarType.VELOCITY, Ability.PRIMARY));
        assertEquals(List.of(new Cooldowns.Ready(PLAYER, StarType.VELOCITY, Ability.PRIMARY)),
                cooldowns.tick(id -> false));
        assertEquals(List.of(), cooldowns.tick(id -> false));
    }

    @Test
    void dashDealsTwoAndAHalfHeartsToFullProtectionDiamond() {
        double raw = config().dashDamage();
        // Minecraft's formula: 20 armour, 8 toughness, then 4 pieces of Protection IV (64%)
        double armour = Math.clamp(20 - raw / (2 + 8 / 4.0), 20 / 5.0, 20);
        assertEquals(5, raw * (1 - armour / 25) * (1 - 16 / 25.0), 0.02);
    }

    @Test
    void fireballDealsSixHeartsToFullProtectionDiamond() {
        double raw = config().fireballDamage();
        double armour = Math.clamp(20 - raw / (2 + 8 / 4.0), 20 / 5.0, 20);
        assertEquals(12, raw * (1 - armour / 25) * (1 - 16 / 25.0), 0.02);
    }

    @Test
    void fireballBlastIsMeasuredTheSameOnEveryDifficulty() {
        // the most a charged creeper's explosion can deal, and what the game makes of it for players
        assertEquals(1, FireStar.blastPart(85, Difficulty.NORMAL), 1e-9);
        assertEquals(1, FireStar.blastPart(127.5, Difficulty.HARD), 1e-9);
        assertEquals(1, FireStar.blastPart(43.5, Difficulty.EASY), 1e-2);
        assertEquals(0.5, FireStar.blastPart(63.75, Difficulty.HARD), 1e-9);
    }

    @Test
    void fireBarRunsThroughItsColours() {
        for (Heat heat : Heat.values()) {
            int flash = heat.ordinal() * Heat.STAGE;
            assertEquals(heat, Heat.last(flash));
            assertEquals(0, Heat.slide(flash + Heat.HOLD));
            assertEquals(19, Heat.slide(flash + Heat.STAGE - 1)); // the last image the pack has
            assertEquals(0, Heat.flash(flash));
            // an ability used a little early or late still gets the colour that flashed
            for (int off = -9; off <= 15; off++) assertEquals(heat, Heat.at(flash + off));
            assertEquals(heat, Heat.seen(flash + 4, 200));
        }
        assertEquals(-1, Heat.flash(3 * Heat.FLASH));
        assertEquals(Heat.WHITE, Heat.at(3 * Heat.STAGE));
    }

    @Test
    void emberWaveSpreadsWithTheHeat() {
        assertTrue(FireStar.inWave(4, 20, 0, Heat.WHITE));
        assertFalse(FireStar.inWave(4.1, 0, 0, Heat.WHITE));
        assertFalse(FireStar.inWave(3, 21, 0, Heat.WHITE));
        assertTrue(FireStar.inWave(6, 30, 0, Heat.ORANGE));
        assertTrue(FireStar.inWave(8, 40, 0, Heat.RED));
        assertFalse(FireStar.inWave(8, 41, 0, Heat.RED));
        assertTrue(FireStar.inWave(8.2, 0, 0.3, Heat.RED)); // the edge of a player counts
    }

    @Test
    void someStarsHaveAThirdAbility() {
        for (StarType type : StarType.values()) {
            assertEquals(type == StarType.OCEAN || type == StarType.FIRE || type == StarType.BLOOD, type.has(Ability.TERTIARY));
        }
        for (StarState state : List.of(StarState.DYING, StarState.LIGHTED, StarState.SHINING)) {
            assertEquals(600, StarType.OCEAN.cooldown(Ability.TERTIARY, state));
        }
        assertEquals(300, StarType.FIRE.cooldown(Ability.TERTIARY, StarState.SHINING));
        assertEquals(110, StarType.FIRE.cooldown(Ability.SECONDARY, StarState.LIGHTED));
        assertEquals(160, StarType.FIRE.cooldown(Ability.PRIMARY, StarState.DYING));
        assertEquals(70, StarType.BLOOD.cooldown(Ability.PRIMARY, StarState.SHINING));
        assertEquals(150, StarType.BLOOD.cooldown(Ability.SECONDARY, StarState.LIGHTED));
        assertEquals(210, StarType.BLOOD.cooldown(Ability.TERTIARY, StarState.DYING));
    }

    @Test
    void fireBarIsAlwaysTheSameWidth() {
        for (int now = 0; now < 90; now++) {
            for (int level = 0; level <= 50; level += 25) {
                String bar = PlainTextComponentSerializer.plainText().serialize(Glyphs.fireBar(level, level == 50, now));
                assertEquals(Glyphs.BAR_WIDTH, bar.chars().map(c -> c >= 0xF830 ? -(1 << c - 0xF830)
                        : c >= 0xF820 ? 1 << c - 0xF820 : c >= 0xE5A0 && c <= 0xE5D6 ? 105 : 92).sum());
            }
        }
    }

    @Test
    void cooldownLabelsMatchPackAndPlainText() {
        assertEquals("---", Stars.plain(-1));
        assertEquals("Active", Stars.plain(Glyphs.ACTIVE));
        assertEquals("Ready", Stars.plain(0));
        assertEquals("9s", Stars.plain(9));
        assertEquals("150s", Stars.plain(150));
        for (int seconds = Glyphs.ACTIVE; seconds <= Glyphs.TIMER_LIMIT; seconds++) {
            String overlay = PlainTextComponentSerializer.plainText().serialize(
                    Glyphs.cooldowns(StarType.VELOCITY, seconds, 0));
            int[] images = overlay.chars().filter(c -> c < 0xF820).toArray();
            assertArrayEquals(new int[]{0xE902, seconds == Glyphs.ACTIVE ? 0xEC5A : seconds < 0 ? 0xEC59 : 0xEA00 + seconds, 0xE903, 0xEA00}, images);
        }
    }

    @Test
    void oceanHasThreeIconsOfItsOwn() {
        String overlay = PlainTextComponentSerializer.plainText().serialize(Glyphs.cooldowns(StarType.OCEAN, 0, 0, 0));
        assertArrayEquals(new int[]{0xE900, 0xEA00, 0xE901, 0xEA00, 0xE942, 0xEA00}, overlay.chars().filter(c -> c < 0xF820).toArray());
    }

    /** Everything laid over a bar has to end exactly where the bar does, or it all shifts sideways. */
    @Test
    void cooldownLabelsAddNoWidth() {
        for (var overlay : List.of(Glyphs.cooldowns(StarType.VELOCITY, 0, 600),
                Glyphs.cooldowns(StarType.VOID, Glyphs.ACTIVE, 300), Glyphs.cooldowns(StarType.FIRE, 0, 150, 420),
                Glyphs.cooldowns(StarType.BLOOD, 0, 150, Glyphs.ACTIVE), Glyphs.cooldowns(StarType.OCEAN, 0, 75, 600))) {
            int width = PlainTextComponentSerializer.plainText().serialize(overlay).chars()
                    .map(c -> c >= 0xF830 ? -(1 << c - 0xF830) : c >= 0xF820 ? 1 << c - 0xF820 : c >= 0xEA00 || c >= 0xE640 && c <= 0xE89A ? 32 : 9).sum();
            assertEquals(0, width);
        }
    }

    /** An arrow, as the game moves it: 1% slower every tick, then pulled down. */
    private static void fly(Vector at, Vector speed) {
        at.add(speed);
        speed.multiply(0.99).setY(speed.getY() - 0.05);
    }

    @Test
    void slowTimeKeepsTheCurveOfAnArrow() {
        Vector start = new Vector(2, 0.6, 0);
        Vector at = new Vector(), speed = start.clone();
        for (int tick = 0; tick < 40; tick++) fly(at, speed);

        SlowFlight flight = new SlowFlight(start, 5);
        Vector slowAt = new Vector(), slow = flight.slowed();
        for (int tick = 0; tick < 200; tick++) {
            fly(slowAt, slow);
            flight.step(slow, 0.05);
            slow = flight.slowed();
        }
        assertEquals(0, at.distance(slowAt), 2); // after flying 65 blocks
        assertEquals(0, speed.distance(flight.real()), 0.05);
    }

    @Test
    void wispsSwoopAroundTheFront() {
        Vector from = new Vector(0, 0, -1.7); // behind someone who faces +z, which is yaw 0
        assertEquals(0, Shadows.swoop(from, 0, 1, 0).distance(from), 1e-9);
        assertTrue(Shadows.swoop(from, 0, 1, 0.7).getZ() > 0.5); // in front of them
        assertTrue(Shadows.swoop(from, 0, 1, 1).length() < 0.4); // and into the chest
        assertEquals(Shadows.swoop(from, 0, 1, 0.5).getX(), -Shadows.swoop(from, 0, -1, 0.5).getX(), 1e-9);
    }

    @Test
    void atomRingsGoRoundTheBody() {
        for (int ring = 0; ring < 3; ring++) {
            var now = Atom.spot(ring, 10, 0);
            assertEquals(Atom.RADIUS, now.length(), 1e-4);
            // its tail is where it has just been
            var before = Atom.spot(ring, 9, 0);
            assertTrue(Atom.spot(ring, 10, 0.45f).distance(before) < 0.1);
            assertTrue(now.distance(before) > 0.2);
        }
    }

    @Test
    void runesReadFromLeftToRight() {
        for (int tick : new int[]{0, 77, 12345}) {
            for (int i = 0; i + 1 < VoidRunes.WORD.length(); i++) {
                Vector out = direction(VoidRunes.yaw(i, tick)), next = direction(VoidRunes.yaw(i + 1, tick));
                Vector right = new Vector(out.getZ(), 0, -out.getX()); // for someone who looks at the letter from outside
                assertTrue(next.dot(right) > 0.2);
            }
        }
    }

    private static Vector direction(float yaw) {
        return new Vector(-Math.sin(Math.toRadians(yaw)), 0, Math.cos(Math.toRadians(yaw)));
    }

    @Test
    void slowTimeLetsThingsBounceAndStop() {
        SlowFlight flight = new SlowFlight(new Vector(2, 0, 0), 5);
        flight.step(new Vector(-0.04, 0, 0), 0.05);
        assertEquals(-0.2, flight.real().getX(), 1e-9);
        flight.step(new Vector(), 0);
        assertTrue(flight.real().length() < 1e-9);
        SlowFlight fireball = new SlowFlight(new Vector(0.1, 0, 0), 5);
        for (int tick = 0; tick < 2000; tick++) fireball.drive(fireball.slowed(), 0.1);
        assertEquals(1.9, fireball.real().getX(), 0.01); // as fast as one ever gets
    }

    @Test
    void strideSwingsOnlyWhileWalking() {
        Stride stride = new Stride();
        for (int tick = 0; tick < 20; tick++) stride.move(0);
        assertEquals(0, stride.rightLeg(), 1e-6);
        float most = 0;
        for (int tick = 0; tick < 60; tick++) {
            stride.move(0.28);
            most = Math.max(most, Math.abs(stride.rightLeg()));
            assertEquals(0, stride.rightLeg() / 1.4f + stride.rightArm(), 1e-6);
        }
        assertTrue(most > 1.2 && most <= 1.4);
    }

    @Test
    void ritualWaitsForTheNextBeam() {
        assertEquals(0, RitualLight.untilBeam(0));
        assertEquals(79, RitualLight.untilBeam(1));
        assertEquals(1, RitualLight.untilBeam(24079));
        for (int time = 0; time < 200; time++) assertEquals(0, (time + RitualLight.untilBeam(time)) % 80);
    }

    @Test
    void ritualOres() {
        assertEquals(9, Ore.values().length);
        for (Ore ore : Ore.values()) assertEquals(ore, Ore.of(ore.block));
        assertEquals(Ore.COPPER, Ore.of(Material.WAXED_OXIDIZED_COPPER));
        assertNull(Ore.of(Material.DIRT));
    }

    @Test
    void voidBarIsAsWideAsEveryOtherBar() {
        for (double filled : new double[]{0, 0.35, 1}) {
            for (boolean draining : new boolean[]{false, true}) {
                String bar = PlainTextComponentSerializer.plainText().serialize(Glyphs.voidBar(filled, draining, Glyphs.VOID_FRAMES - 1));
                assertEquals(Glyphs.BAR_WIDTH, bar.chars().map(c -> c >= 0xF830 ? -(1 << c - 0xF830)
                        : c >= 0xF820 ? 1 << c - 0xF820 : c >= 0xE480 ? 92 : c >= 0xE410 ? 29 : 35).sum());
                assertTrue(bar.indexOf(0xE410 + (int) Math.round(filled * 100)) >= 0);
                assertTrue(bar.chars().allMatch(c -> c >= 0xE402 && c <= 0xE56F || c >= 0xF820));
            }
        }
    }

    /** How far everything moves what comes after it. */
    private static int width(Component text) {
        return PlainTextComponentSerializer.plainText().serialize(text).chars()
                .map(c -> c >= 0xF830 ? -(1 << c - 0xF830) : c >= 0xF820 ? 1 << c - 0xF820
                        : c >= 0xE410 && c <= 0xE474 || c >= 0xED04 && c <= 0xED13 ? 29
                        : c >= 0xED40 && c <= 0xED54 ? 82
                        : c >= 0xED60 && c <= 0xED74 ? 23
                        : c >= 0xED80 && c <= 0xED89 ? 7
                        : c >= 0xED90 && c <= 0xED92 ? 177 : 92).sum();
    }

    @Test
    void bloodBarIsAsWideAsEveryOtherBar() {
        for (int now = 0; now < 48; now++) {
            for (int level : new int[]{0, 47, 100}) {
                for (double glow = 0; glow <= 1; glow += 0.25) {
                    var bar = Glyphs.bloodBar(level, now, now % 2 == 0, glow, net.kyori.adventure.text.format.NamedTextColor.RED);
                    assertEquals(Glyphs.BAR_WIDTH, width(bar));
                    assertTrue(PlainTextComponentSerializer.plainText().serialize(bar).chars()
                            .allMatch(c -> c == 0xE410 + level || c >= 0xED00 && c <= 0xED3F || c >= 0xEE00 && c <= 0xF777 || c >= 0xF820));
                }
            }
        }
        // what is laid over it moves nothing
        for (int halves = 0; halves <= 20; halves++) assertEquals(0, width(Glyphs.bioHearts(halves)));
    }

    @Test
    void bloodIsCaughtAtTheBrightestMoment() {
        assertEquals(0, BloodRules.glow(0));
        assertEquals(1, BloodRules.glow(BloodRules.RISE));
        for (int age = 1; age <= BloodRules.RISE; age++) assertTrue(BloodRules.glow(age) > BloodRules.glow(age - 1));
        assertEquals(BloodRules.Try.NOTHING, BloodRules.judge(5)); // long before
        assertEquals(BloodRules.Try.MISSED, BloodRules.judge(BloodRules.RISE - 4));
        assertEquals(BloodRules.Try.CAUGHT, BloodRules.judge(BloodRules.RISE));
        assertEquals(BloodRules.Try.CAUGHT, BloodRules.judge(BloodRules.RISE + 7));
        assertEquals(BloodRules.Try.MISSED, BloodRules.judge(BloodRules.RISE + 8));
        assertEquals(5, 20 / BloodRules.DRAIN_TICKS); // percent a second
    }

    @Test
    void stolenHeartsLeaveOneBehind() {
        assertEquals(4, BloodRules.stolen(2, 20));
        assertEquals(6, BloodRules.stolen(3, 20));
        assertEquals(2, BloodRules.stolen(3, 4));
        assertEquals(0, BloodRules.stolen(2, 1));
    }

    @Test
    void curseEasesInAndOut() {
        assertTrue(VoidFx.veilStrength(0, 60) < 0.05);
        assertEquals(1, VoidFx.veilStrength(30, 30));
        assertEquals(0, VoidFx.veilStrength(60, 0));
    }

    @Test
    void heartbeatIsTwoBeatsAndAPause() {
        assertEquals(1, Heartbeat.strength(0));
        assertEquals(0, Heartbeat.strength(5));
        assertEquals(0.65, Heartbeat.strength(Heartbeat.SECOND));
        for (int t = 11; t < 20; t++) assertEquals(0, Heartbeat.strength(t));
        assertEquals(1, Heartbeat.strength(Heartbeat.PERIOD));
        assertEquals(0.2f, Heartbeat.walkSpeed(0.2f, 0)); // normal speed between beats
        assertEquals(0.25f, Heartbeat.walkSpeed(0.2f, 1));
        assertEquals(1, Heartbeat.walkSpeed(1, 1)); // the most Minecraft allows
    }

    @Test
    void chatStyle() {
        assertEquals("ʟᴏʀᴇᴍ ɪᴘꜱᴜᴍ", Text.smallCaps("Lorem Ipsum"));
        var plain = PlainTextComponentSerializer.plainText();
        assertEquals("✦ ɢᴀᴠᴇ Billy_123 5 ꜱᴛᴀʀᴅᴜꜱᴛ", plain.serialize(Text.info("Gave `Billy_123` 5 stardust")));
    }

    @Test
    void packLayoutKeepsTheBarCentred() {
        for (int n = -300; n <= 300; n++) {
            int moved = PlainTextComponentSerializer.plainText().serialize(Glyphs.shift(n)).chars()
                    .map(c -> c >= 0xF830 ? -(1 << c - 0xF830) : 1 << c - 0xF820).sum();
            assertEquals(n, moved);
        }
    }

    @Test
    void flowStateCommand() {
        Combo combo = new Combo();
        combo.hit(PLAYER, 3, 100, 300);
        combo.startFlow(110, 300);
        assertTrue(combo.inFlow());
        assertFalse(combo.struckBy(PLAYER)); // being hit doesn't end flow
        int rising = 2 * (Combo.FULL + 1);
        for (int now = 110; now < 120; now++) { // the bar fills from where it was
            int glyph = combo.glyph(now);
            assertTrue(glyph >= rising + 3 * Combo.HALF_FRAMES && glyph < rising + Combo.FULL * Combo.HALF_FRAMES);
        }
        assertFalse(combo.flowOver(419));
        combo.startFlow(400, 300); // again during flow starts the time over
        assertFalse(combo.flowOver(699));
        assertTrue(combo.flowOver(700));

        SpeedMeter meter = new SpeedMeter();
        meter.fill();
        assertEquals(3, meter.tier());
        for (int i = 0; i < 899; i++) assertFalse(meter.drain(400, 900));
        assertTrue(meter.drain(400, 900));
        assertFalse(meter.inFlow());
    }

    @Test
    void voidMeterTiers() {
        VoidMeter meter = new VoidMeter();
        for (int i = 0; i < 14; i++) meter.add(0.02);
        assertEquals(0, meter.tier());
        meter.add(0.02);
        assertEquals(1, meter.tier()); // 30%
        for (int i = 0; i < 4; i++) meter.add(0.10);
        assertEquals(2, meter.tier());
        for (int i = 0; i < 9; i++) meter.add(0.10);
        assertEquals(3, meter.tier());
        assertEquals(1, meter.value(), 1e-9);
    }

    @Test
    void voidMeterDrainsOnScreen() {
        VoidMeter meter = new VoidMeter();
        meter.add(1);
        for (int i = 0; i < 100; i++) meter.tick();
        meter.spend(0.65);
        assertTrue(meter.draining());
        for (int i = 0; i < 100; i++) meter.tick();
        assertFalse(meter.draining());
        assertEquals(0.35, meter.shown(), 1e-9);
    }

    private static Settings config() {
        var in = RulesTest.class.getResourceAsStream("/config.yml");
        return Settings.read(YamlConfiguration.loadConfiguration(new InputStreamReader(in, StandardCharsets.UTF_8)));
    }

    @Test
    void combatMarkAddsNoWidth() {
        for (boolean left : new boolean[]{false, true}) {
            for (int ticks : new int[]{1, 20, 199, 300, 2400}) assertEquals(0, width(Glyphs.combatMark(ticks, 300, left)));
        }
        String almostOver = PlainTextComponentSerializer.plainText().serialize(Glyphs.combatMark(1, 300, false));
        assertTrue(almostOver.indexOf(0xED61) >= 0 && almostOver.indexOf(0xED81) >= 0); // still a little red, and a 1
        String full = PlainTextComponentSerializer.plainText().serialize(Glyphs.combatMark(300, 300, false));
        assertTrue(full.indexOf(Glyphs.MARK + Glyphs.MARK_LEVELS) >= 0);
    }

    @Test
    void menuTitlesStayWhereMinecraftPutsThem() {
        for (var backdrop : Menu.Backdrop.values()) {
            assertEquals(0, width(Glyphs.menu(backdrop.ordinal(), Component.empty())));
        }
    }

    @Test
    void itemCooldownsFollowWhatIsSet() {
        Material pearl = Material.ENDER_PEARL;
        CombatRules rules = new CombatRules();
        assertNull(rules.find(pearl, StarType.VOID, true)); // as in Minecraft
        rules.set(pearl, null, false, 10);
        assertEquals(new CombatRules.Found(10, null, false), rules.find(pearl, StarType.VOID, true));
        rules.set(pearl, StarType.VOID, false, 5);
        assertEquals(5, rules.find(pearl, StarType.VOID, true).seconds());
        rules.set(pearl, null, true, 20);
        assertEquals(20, rules.find(pearl, StarType.VOID, true).seconds()); // combat's own time comes first
        rules.set(pearl, StarType.VOID, true, 0);
        assertEquals(0, rules.find(pearl, StarType.VOID, true).seconds()); // no cooldown is a time too
        assertEquals(5, rules.find(pearl, StarType.VOID, false).seconds());
        assertEquals(20, rules.find(pearl, StarType.FIRE, true).seconds());
        assertEquals(10, rules.find(pearl, null, false).seconds());
        rules.set(pearl, StarType.VOID, false, null);
        assertEquals(10, rules.find(pearl, StarType.VOID, false).seconds());
        rules.set(pearl, null, false, -5);
        assertEquals(0, rules.find(pearl, null, false).seconds());
        rules.remove(pearl);
        assertNull(rules.find(pearl, StarType.VOID, true));
    }

    @Test
    void starInfoCoversEveryAbility() {
        var plain = PlainTextComponentSerializer.plainText();
        for (StarType star : StarType.values()) {
            StarInfo info = StarInfo.of(star, config());
            for (Ability ability : Ability.values()) {
                long found = info.abilities().stream().filter(topic -> topic.ability() == ability).count();
                assertEquals(star.has(ability) ? 1 : 0, found, star + " " + ability);
            }
            var topics = new ArrayList<>(info.basics());
            topics.addAll(info.abilities());
            topics.addAll(info.stages());
            for (StarInfo.Topic topic : topics) {
                if (topic.cooldown() != null) assertEquals(3, topic.cooldown().length, topic.name());
                for (String text : topic.text()) {
                    assertEquals(0, text.chars().filter(c -> c == '`').count() % 2, text);
                    for (Component line : Text.lore(text, star.light)) {
                        assertTrue(plain.serialize(line).length() <= Text.LORE_WIDTH, text);
                    }
                }
            }
        }
        var vortex = StarInfo.of(StarType.OCEAN, config()).abilities().getFirst();
        assertArrayEquals(new int[]{150, 105, 75}, vortex.cooldown());
        assertTrue(vortex.text().contains("• Deals `1½ hearts` a second through armor"), vortex.text().toString());
    }

    @Test
    void loreWraps() {
        var plain = PlainTextComponentSerializer.plainText();
        var lines = Text.lore("• aaaaaaaaaaaaaaaaaaaa `bbbbbbbbbbbbbbbbbbbb 12 hearts` d", 0xFFFFFF).stream().map(plain::serialize).toList();
        assertEquals(List.of("• ᴀᴀᴀᴀᴀᴀᴀᴀᴀᴀᴀᴀᴀᴀᴀᴀᴀᴀᴀᴀ ʙʙʙʙʙʙʙʙʙʙʙʙʙʙʙʙʙʙʙʙ", "  12 ʜᴇᴀʀᴛꜱ ᴅ"), lines);
        assertEquals("1 heart", StarInfo.hearts(2));
        assertEquals("14.3 hearts", StarInfo.hearts(28.6));
        assertEquals("½ heart", StarInfo.hearts(1));
    }

    @Test
    void menuRowsAreTheSameOnBothSides() {
        for (int count = 1; count <= 9; count++) {
            var slots = Menu.centred(1, count);
            assertEquals(count, Set.copyOf(slots).size());
            for (int slot : slots) assertTrue(slots.contains(26 - slot), count + ": " + slots);
        }
    }

    @Test
    void combatRulesAreSaved() throws Exception {
        CombatRules rules = new CombatRules();
        for (CombatRules.Rule rule : CombatRules.Rule.values()) rules.toggle(rule);
        rules.setEnabled(false);
        rules.setSeconds(42);
        rules.setDust(2);
        rules.stepBan(true);
        rules.stepBan(true);
        rules.set(Material.MACE, StarType.BLOOD, true, 90);
        rules.add(Material.SHIELD); // nothing set yet
        YamlConfiguration file = new YamlConfiguration();
        file.loadFromString(rules.write().saveToString());
        CombatRules read = CombatRules.read(file);
        for (CombatRules.Rule rule : CombatRules.Rule.values()) assertEquals(!rule.normally, read.on(rule), rule.name());
        assertFalse(read.enabled());
        assertEquals(42, read.seconds());
        assertEquals(2, read.dust());
        assertEquals(10, read.banMinutes());
        assertEquals(Set.of(Material.MACE, Material.SHIELD), Set.copyOf(read.items()));
        assertEquals(90, read.own(Material.MACE, StarType.BLOOD, true));
        assertNull(read.own(Material.MACE, null, true));
    }

    @Test
    void banSteps() {
        CombatRules rules = new CombatRules();
        rules.stepBan(false);
        assertEquals(0, rules.banMinutes());
        for (int i = 0; i < 20; i++) rules.stepBan(true);
        assertEquals(10080, rules.banMinutes());
        rules.stepBan(false);
        assertEquals(1440, rules.banMinutes());
    }

    @Test
    void someCommandsWorkInCombat() {
        CombatRules rules = new CombatRules();
        for (String command : List.of("msg Steve hi", "minecraft:MSG Steve hi", "astral ability primary", "astral ability quaternary")) assertTrue(rules.allows(command), command);
        for (String command : List.of("home", "tpa msg", "spawn", "")) assertFalse(rules.allows(command), command);
    }

    @Test
    void deathsNameTheKillerAndTheirAbility() {
        var plain = PlainTextComponentSerializer.plainText();
        assertEquals("Steve was boiled in Alex's Hot Bath", plain.serialize(Blow.HOT_BATH.death("Steve", "Alex")));
        assertEquals("Alex's Fireball", plain.serialize(Blow.FIREBALL.credit("Alex")));
    }

    @Test
    void defaultConfigIsComplete() {
        Settings s = config();
        assertEquals(5, s.defaultStardust());
        assertEquals(100, s.instinctTicks());
        assertEquals(4, s.flashbangDamage());
        assertEquals(900, s.velocityFlowTicks());
        assertEquals(30, s.flashbangTicks());
    }
}
