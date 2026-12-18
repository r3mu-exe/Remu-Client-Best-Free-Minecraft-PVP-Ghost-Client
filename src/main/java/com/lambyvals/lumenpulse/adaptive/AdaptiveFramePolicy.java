package com.lambyvals.lumenpulse.adaptive;

/** Pure eligibility rule for render-rate Smart target acquisition. */
final class AdaptiveFramePolicy {
    private AdaptiveFramePolicy() {
    }

    static boolean canAcquireTarget(
        boolean quellAvailable,
        boolean playerUsingItem,
        double fallenDistance,
        double minimumFallDistance
    ) {
        return quellAvailable
            && !playerUsingItem
            && fallenDistance >= minimumFallDistance;
    }
}

