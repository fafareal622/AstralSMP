package apieced.astralsmp;

import org.bukkit.util.Vector;

/** Something flying through slowed time: it follows the same curve as it would have, only several times slower. */
final class SlowFlight {
    private final int slower;
    private Vector real; // how fast it would be without all this

    SlowFlight(Vector speed, int slower) {
        this.real = speed.clone();
        this.slower = slower;
    }

    Vector real() {
        return real.clone();
    }

    /** What to set its speed to. */
    Vector slowed() {
        return real.clone().multiply(1.0 / slower);
    }

    /** Call once a tick, with what the game has made of the slowed speed since the last. */
    void step(Vector now, double gravity) {
        Vector before = slowed(), expected = now.clone().setY(now.getY() + gravity);
        if (before.lengthSquared() > 1e-8 && expected.dot(before) <= 0) { // it hit something, or someone sent it back
            double speed = Math.min(real.length(), now.length() * slower);
            real = speed < 0.0001 ? new Vector() : now.clone().normalize().multiply(speed);
            return;
        }
        // The game slows it in proportion to its speed, which is already right, but pulls it down with all of gravity
        real.add(now.clone().subtract(before)).setY(real.getY() + gravity * (1 - 1.0 / slower));
    }

    /** One step for something that drives itself forwards, such as a fireball. */
    void drive(Vector now, double power) {
        if (now.dot(real) < 0) step(now, 0);
        double speed = real.length();
        if (power > 0 && speed > 0) real.multiply(1 + ((speed + power) * 0.95 - speed) / slower / speed);
    }
}
