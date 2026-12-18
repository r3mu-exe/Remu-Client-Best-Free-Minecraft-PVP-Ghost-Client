package dev.renderbridge.feature.misc;

final class DescentRules {
    static final double MINIMUM_HEIGHT_ABOVE_GROUND = 4.0;
    static final double MAXIMUM_TARGET_DISTANCE = 10.0;

    private DescentRules() {
    }

    static boolean isEligible(
        boolean falling,
        boolean airborne,
        double heightAboveGround,
        double squaredDistance
    ) {
        return falling
            && airborne
            && heightAboveGround >= MINIMUM_HEIGHT_ABOVE_GROUND
            && squaredDistance <= MAXIMUM_TARGET_DISTANCE * MAXIMUM_TARGET_DISTANCE;
    }
}
