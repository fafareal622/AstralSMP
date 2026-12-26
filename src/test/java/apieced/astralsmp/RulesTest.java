package apieced.astralsmp;

import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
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
        for (String name : List.of("earth", "fire", "air", "")) assertNull(StarType.parse(name));
        assertEquals(StarType.OCEAN, StarType.parse("water"));
    }

    @Test
    void playersFillTheOceanBarTwiceAsFast() {
        Combo mobs = new Combo(), players = new Combo();
        for (int i = 1; i <= 4; i++) assertFalse(mobs.hit(MOB, 1, i * 20, 300));
        assertTrue(mobs.hit(MOB, 1, 100, 300));
        assertFalse(players.hit(PLAYER, 2, 20, 300));
        assertEquals(2, players.stage());
        assertFalse(players.hit(PLAYER, 2, 40, 300));
        assertTrue(players.hit(PLAYER, 2, 60, 300));
    }

    @Test
    void comboResets() {
        Combo combo = new Combo();
        combo.hit(PLAYER, 2, 20, 300);
        combo.hit(PLAYER, 2, 40, 300);
        assertFalse(combo.struckBy(MOB));
        combo.hit(MOB, 1, 60, 300);
        assertEquals(1, combo.stage());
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
                    combo.hit(random.nextInt(9) == 0 ? MOB : PLAYER, 1 + random.nextInt(2), now, 300);
                    combo.flash(now);
                }
                if (random.nextInt(60) == 0) combo.struckBy(PLAYER);
                int glyph = combo.glyph(now);
                assertTrue(glyph >= 0 && glyph < 332, "glyph " + glyph);
                if (!combo.inFlow()) assertTrue(glyph < 62, "flow image outside flow: " + glyph);
            }
        }
    }

    @Test
    void twoStageHitPlaysBothAnimations() {
        Combo combo = new Combo();
        combo.hit(PLAYER, 2, 100, 300);
        assertEquals(12, combo.glyph(100));
        assertEquals(12 + 10, combo.glyph(105)); // first image of stage 2
        assertEquals(12 + 18, combo.glyph(109));
        assertEquals(2, combo.glyph(110));
    }

    @Test
    void sweepCrossesTheLineTwicePerLoop() {
        long touching = IntStream.range(0, 30).filter(Sweep::touching).count();
        assertEquals(8, touching);
        assertFalse(Sweep.touching(0));
        assertFalse(Sweep.touching(15));
        assertTrue(Sweep.touching(7));
        for (int t = 0; t < 300; t++) assertTrue(Math.abs(Sweep.step(t) - Sweep.step(t + 1)) == 1);
    }

    @Test
    void timingAllowsForPing() {
        assertTrue(Sweep.onTime(7, 0));
        assertFalse(Sweep.onTime(13, 0));
        assertTrue(Sweep.onTime(13, 250)); // they saw tick 8
        assertFalse(Sweep.onTime(7, 300)); // they saw tick 1
    }

    @Test
    void speedMeter() {
        SpeedMeter meter = new SpeedMeter();
        assertEquals(0, meter.tier());
        assertFalse(meter.boost());
        assertEquals(1, meter.tier());
        assertFalse(meter.boost());
        assertEquals(2, meter.tier());
        assertTrue(meter.boost());
        assertEquals(3, meter.tier());
        assertEquals(1.6, 1.2 * (1 + meter.speedBonus()), 1e-9); // Speed III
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
        for (int i = 0; i < SpeedMeter.HOLD_TICKS; i++) meter.drain(400, 900);
        assertEquals(1, meter.tier());
        meter.drain(400, 900);
        assertEquals(0, meter.tier());
        assertTrue(meter.value() > 0.3);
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
    void cooldownLabelsMatchPackAndPlainText() {
        assertEquals("---", Stars.plain(-1));
        assertEquals(Text.smallCaps("ready"), Stars.plain(0));
        assertEquals("0:09", Stars.plain(9));
        assertEquals("1:00", Stars.plain(60));
        assertEquals("2:30", Stars.plain(150));
        for (int seconds = -1; seconds < Glyphs.TIMER_LIMIT; seconds++) {
            String overlay = PlainTextComponentSerializer.plainText().serialize(
                    Glyphs.cooldowns(StarType.VELOCITY, seconds, 0));
            int[] images = overlay.chars().filter(c -> c < 0xF820).toArray();
            assertArrayEquals(new int[]{0xE902, seconds < 0 ? 0xEC58 : 0xEA00 + seconds, 0xE903, 0xEA00}, images);
        }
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

    private static Settings config() {
        var in = RulesTest.class.getResourceAsStream("/config.yml");
        return Settings.read(YamlConfiguration.loadConfiguration(new InputStreamReader(in, StandardCharsets.UTF_8)));
    }

    @Test
    void defaultConfigIsComplete() {
        Settings s = config();
        assertEquals(5, s.startingStardust());
        assertEquals(100, s.instinctTicks());
        assertEquals(4, s.flashbangDamage());
        assertEquals(900, s.velocityFlowTicks());
        assertEquals(30, s.flashbangTicks());
    }
}
