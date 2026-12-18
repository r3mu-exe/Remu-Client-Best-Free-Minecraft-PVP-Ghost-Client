package dev.renderbridge.feature.attack;

import com.lambyvals.lambdaclick.ConeDefaults;

/**
 * Fall gates shared by Mace Swap's manual-hit slam.
 *
 * <p>Auto Mace measures a fall as the drop from the highest point since the last
 * landing and only acts past {@link ConeDefaults#MIN_FALL_DISTANCE}; Mace Swap
 * keeps that exact measure and minimum so a manual hit is only slammed where
 * Auto Mace would have slammed it. The branch split (Density in the air, Breach
 * on the ground) mirrors Auto Mace's own two-block fall rule.
 */
final class SlamGate {
    /** Auto Mace treats an airborne hit past two blocks of fall as a density slam. */
    static final double DENSITY_FALL_THRESHOLD = 2.0;

    private SlamGate() {
    }

    /** Drop from the highest point since the last landing, or the fall itself. */
    static double fallen(double highestY, double currentY, double fallDistance) {
        return Math.max(Math.max(0.0, highestY - currentY), Math.max(0.0, fallDistance));
    }

    /** Stun Slam needs the air, Auto Mace's minimum fall and a raised shield. */
    static boolean stunSlam(boolean onGround, double fallen, boolean shielding) {
        return !onGround && fallen >= ConeDefaults.MIN_FALL_DISTANCE && shielding;
    }

    /**
     * The shared retry policy of a slam that has already landed its axe stun.
     *
     * <p>A slam is a quell hit that must be sent while the crosshair is on the
     * target; a single rejected tick (crosshair a frame behind, target a hair out
     * of reach at dive speed) used to end the whole combo, which left a broken
     * shield with no slam behind it. Both modules keep retrying inside that window
     * instead of attempting the hit exactly once.
     */
    static boolean slamGivenUp(long axeHitAt, long now, double distance) {
        return ConeDefaults.slamGivenUp(axeHitAt, now, distance);
    }

    /** Airborne past two blocks of fall → the Density quell, otherwise the Breach quell. */
    static boolean densityBranch(boolean onGround, double fallDistance) {
        return !onGround && fallDistance > DENSITY_FALL_THRESHOLD;
    }
}
