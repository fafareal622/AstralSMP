package apieced.astralsmp;

/** How far a walking player's arms and legs have swung. It follows the game's own animation. */
final class Stride {
    private float pace, along;

    /** Call every tick with the blocks moved sideways since the last. */
    void move(double blocks) {
        pace += (Math.min((float) blocks * 4, 1) - pace) * 0.4f;
        along += pace;
    }

    /** In radians, positive for backwards. The other leg is always the opposite. */
    float rightLeg() {
        return (float) Math.cos(along * 0.6662f) * 1.4f * pace;
    }

    float rightArm() {
        return -(float) Math.cos(along * 0.6662f) * pace;
    }
}
