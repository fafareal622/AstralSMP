package apieced.astralsmp;

import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/** What one summoning ritual looks like: nine small ore blocks circling the beacon, and when which {@link RitualSparks} fly. */
final class RitualLight {
    private static final int OPENING = 1, STEADY = 2, CLOSING = 3, SUMMONING = 4, BURST = 5;
    private static final int OPEN = 60, PULSE = 100, CLOSE = 30, FLASH = 30;
    /** Players' games only switch a beacon's beam on when the time is a multiple of this. */
    private static final int BEAM = 80;

    /** The blocks move every STEP ticks, and take a tick longer to get there so that they never wait for the next move. */
    private static final int STEP = 2;
    private static final double SLOT = Math.PI * 2 / 9;
    private static final float SIZE = 0.42f;
    /** Where the nine blocks lie, going round the beacon. The one in the middle is last. */
    private static final int[][] BASE = {{1, 0}, {1, 1}, {0, 1}, {-1, 1}, {-1, 0}, {-1, -1}, {0, -1}, {1, -1}, {0, 0}};

    private final Block beacon;
    private final List<BlockDisplay> ores = new ArrayList<>();
    private int phase, age;         // the age is below 0 while the opening waits for its moment
    private int summoned = -1;       // ticks since the offering, or -1 without one
    private int risen, flown = FLASH; // ticks since the blocks left the ground, and since they were blown away
    private double angle, spin, bob; // how far the blocks have gone round, turned and bobbed
    private double pull;             // 0 to 1: how much a summoning has drawn them in

    RitualLight(Block beacon) {
        this.beacon = beacon;
        for (int i = 0; i < BASE.length; i++) ores.add(ore(i));
        enter(OPENING, -untilBeam(beacon.getWorld().getGameTime() + RitualSparks.FIRE));
    }

    /** How many ticks after this time beams can be switched on next. */
    static int untilBeam(long time) {
        return (int) Math.floorMod(-time, (long) BEAM);
    }

    /** Whether the next beam to be switched on is the one that the opening builds up to. */
    boolean beamDue() {
        return phase != OPENING || age >= 0;
    }

    private BlockDisplay ore(int i) {
        return beacon.getWorld().spawn(spot(i), BlockDisplay.class, d -> {
            d.setBlock(beacon.getRelative(BASE[i][0], -1, BASE[i][1]).getBlockData());
            d.setPersistent(false);
            d.setBrightness(new Display.Brightness(15, 15));
            d.setViewRange(4);
            d.setTeleportDuration(STEP + 1);
            d.setInterpolationDuration(STEP + 1);
            d.setTransformation(shape(i));
            d.setGlowing(true); // outlined in its own colour
            d.setGlowColorOverride(oreAt(i).color);
            d.addScoreboardTag(Combat.GHOST);
        });
    }

    private Ore oreAt(int i) {
        return RitualSparks.ore(beacon, (BASE[i][1] + 1) * 3 + BASE[i][0] + 1);
    }

    private void enter(int phase, int age) {
        this.phase = phase;
        this.age = age;
    }

    /** Two offerings have been made. If the light is still opening, it finishes that first. */
    void summon() {
        summoned = 0;
        if (phase != OPENING) enter(SUMMONING, 0);
    }

    void cancelSummon() {
        summoned = -1;
        if (phase == SUMMONING) enter(STEADY, 0);
    }

    void burst() {
        summoned = -1;
        flown = 0;
        enter(BURST, 0);
        RitualSparks.burst(beacon);
    }

    /** Keep calling {@link #tick} after this, until it returns false. */
    void close() {
        enter(CLOSING, 0);
        RitualSparks.closing(beacon);
    }

    boolean isAt(Block block) {
        return beacon.equals(block);
    }

    /** Call every tick. Returns false once it has closed and nothing is left of it. */
    boolean tick() {
        if (phase == OPENING && age >= OPEN) enter(summoned < 0 ? STEADY : SUMMONING, Math.max(0, summoned));
        if (phase == STEADY && age >= PULSE || phase == BURST && age >= FLASH) enter(STEADY, 0);
        if (phase == CLOSING && age >= CLOSE) {
            remove();
            return false;
        }

        switch (phase) {
            case OPENING -> RitualSparks.opening(beacon, age);
            case STEADY -> RitualSparks.steady(beacon, age);
            case SUMMONING -> RitualSparks.summoning(beacon, age);
            default -> { }
        }

        pull = Math.clamp(pull + (phase == SUMMONING ? 1 / 240.0 : -1 / 30.0), 0, 1);
        double drawn = smooth(pull);
        angle += 0.03 + 0.13 * drawn;
        spin += 0.05 + 0.1 * drawn;
        bob += 0.07;
        if (phase != CLOSING) risen++;
        if (flown < FLASH) flown++;
        if (age % STEP == 0) moveOres();
        age++;
        if (summoned >= 0) summoned++;
        return true;
    }

    private void moveOres() {
        for (int i = 0; i < ores.size(); i++) {
            BlockDisplay d = ores.get(i);
            if (!d.isValid()) continue;
            Location spot = spot(i);
            d.teleport(spot);
            if (phase != CLOSING && (risen / STEP + i) % 3 == 0) RitualSparks.own(oreAt(i), spot, 1, 0.12);
            d.setInterpolationDelay(0);
            d.setTransformation(shape(i));
        }
    }

    /** Where the middle of a block is now. Everything here changes without jumps, whatever the phase changes to. */
    private Location spot(int i) {
        double drawn = smooth(pull), out = flight(), a = angle + i * SLOT;
        double r = 2.4 - 1.2 * drawn + 5 * out;
        double y = 2.5 + (0.5 - 0.3 * drawn) * Math.sin(bob + i * SLOT * 2) + 0.4 * drawn + 1.2 * out;

        // out of its own block one after the other, upwards first and then outwards
        double up = Math.clamp((risen - i * 3) / 34.0, 0, 1);
        double wide = smooth(up), high = 1 - (1 - up) * (1 - up);
        double x = lerp(BASE[i][0], Math.cos(a) * r, wide), z = lerp(BASE[i][1], Math.sin(a) * r, wide);
        y = lerp(-0.5, y, high);

        double fall = fall();
        return beacon.getLocation().add(0.5 + x * (1 - fall), lerp(y, 0.5, fall), 0.5 + z * (1 - fall));
    }

    /** Its size, and how it is turned about its own middle. Each leans its own way. */
    private Transformation shape(int i) {
        float size = (float) Math.max(0.02, SIZE * (1 - 0.85 * flight()) * (1 - fall()));
        Quaternionf turned = new Quaternionf().rotationY(i * 2.4f).rotateX(0.45f).rotateY((float) (spin % (Math.PI * 2)));
        Vector3f corner = turned.transform(new Vector3f(-size / 2));
        return new Transformation(corner, turned, new Vector3f(size), new Quaternionf());
    }

    /** 0 in the circle and 1 at its furthest, quickly out and slowly back. */
    private double flight() {
        return Math.max(0, Math.sin(Math.PI * Math.pow(flown / (double) FLASH, 0.6)));
    }

    /** 0 in the circle and 1 in the beacon. */
    private double fall() {
        double t = phase == CLOSING ? Math.min(1, age / (CLOSE - 4.0)) : 0;
        return t * t;
    }

    private static double lerp(double from, double to, double t) {
        return from + (to - from) * t;
    }

    private static double smooth(double t) {
        return t * t * (3 - 2 * t);
    }

    /** Takes everything away at once. */
    void remove() {
        ores.forEach(BlockDisplay::remove);
    }
}
