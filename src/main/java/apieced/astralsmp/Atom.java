package apieced.astralsmp;

import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Three tilted rings around a player's body, like the orbits of an atom, drawn by sparks that race round them. */
final class Atom {
    private static final int RINGS = 3, STEPS = 6;
    static final float RADIUS = 1.35f;
    private static final float TILT = (float) Math.toRadians(65), SPEED = 0.45f, DRIFT = 0.03f;
    private static final Particle.DustTransition TAIL = new Particle.DustTransition(VoidFx.LILAC, VoidFx.VIOLET, 0.7f);

    private int age;

    /** Call every tick. */
    void tick(Player p) {
        Location middle = p.getLocation().add(0, p.getHeight() * 0.58, 0);
        World world = p.getWorld();
        for (int ring = 0; ring < RINGS; ring++) {
            // the dust stays behind for a moment, which is what makes a ring of it
            for (int step = 0; step < STEPS; step++) {
                Vector3f at = spot(ring, age, step * SPEED / STEPS);
                world.spawnParticle(Particle.DUST_COLOR_TRANSITION, middle.clone().add(at.x, at.y, at.z), 1, 0, 0, 0, 0, TAIL);
            }
            Vector3f head = spot(ring, age, 0);
            world.spawnParticle(Particle.ELECTRIC_SPARK, middle.clone().add(head.x, head.y, head.z), 1, 0, 0, 0, 0);
        }
        age++;
    }

    /** Where the spark of a ring is, or the place this far behind it in radians. All rings also turn slowly about the player. */
    static Vector3f spot(int ring, int age, float behind) {
        return new Quaternionf().rotateY((float) (ring * 2 * Math.PI / RINGS) + age * DRIFT).rotateX(TILT)
                .rotateY(age * SPEED - behind).transform(new Vector3f(0, 0, RADIUS));
    }
}
