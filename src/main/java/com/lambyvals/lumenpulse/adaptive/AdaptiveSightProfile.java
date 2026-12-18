package com.lambyvals.lumenpulse.adaptive;

/** Dynamic Smart-mode acquisition and turn limits for normal falls and fast flight. */
final class AdaptiveSightProfile {
    private static final double BASE_DEGREES_PER_SECOND = 450.0;
    private static final double MAX_DEGREES_PER_SECOND = 2_000.0;
    private static final double MAX_ELYTRA_ACQUISITION_RANGE = 12.0;

    private AdaptiveSightProfile() {
    }

    static double maximumDegreesPerSecond(double totalVelocity, double fallenBlocks) {
        double speed = Double.isFinite(totalVelocity) ? Math.abs(totalVelocity) : 0.0;
        double height = Double.isFinite(fallenBlocks) ? Math.max(0.0, fallenBlocks) : 0.0;
        double boosted = BASE_DEGREES_PER_SECOND
            + Math.min(1_500.0, speed * 700.0)
            + Math.min(350.0, Math.max(0.0, height - 10.0) * 17.5);
        return Math.min(MAX_DEGREES_PER_SECOND, boosted);
    }

    static double acquisitionRange(double baseRange, double totalVelocity, boolean gliding) {
        double safeBase = Double.isFinite(baseRange) ? Math.max(0.0, baseRange) : 0.0;
        if (!gliding) {
            return safeBase;
        }
        double speed = Double.isFinite(totalVelocity) ? Math.max(0.0, totalVelocity) : 0.0;
        return Math.min(MAX_ELYTRA_ACQUISITION_RANGE, safeBase + speed * 2.0);
    }
}

