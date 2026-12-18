package com.lambyvals.lambdaclick;

/**
 * Defaults recovered from Velaris' ConeHelper module.
 *
 * <p>The public constants below are the numbers Auto Mace itself acts on; other
 * modules that reuse Auto Mace's code paths (Mace Swap's swap/slam) read them
 * from here so the two can never drift apart.
 */
public final class ConeDefaults {
    static final double SWING_RANGE = 3.0;
    /** Auto Mace refuses a swing past this distance; reused by the shield hit. */
    public static final double EFFECTIVE_ATTACK_RANGE = 2.95;
    public static final double AIM_RANGE = 6.0;
    static final double QUELL_FOV = 360.0;
    static final double AIM_IN_AIR = 0.0;
    static final boolean AUTO_SLOT = true;
    static final boolean SWAP_BACK = true;
    static final boolean SWAP_BACK_TO_SLOT = false;
    static final boolean NO_DENSITY_SWAP_BACK = false;
    static final boolean NO_BREACH_SWAP_BACK = false;
    static final boolean STUN_SLAM_CLICK_DELAY = false;
    static final double STUN_SLAM_CLICK_DELAY_MS = 50.0;
    static final double AIM_SPEED = 22.5;
    static final double AIM_SMOOTHING = 0.6;
    /** Auto Mace only acts once the fall reaches this much. */
    public static final double MIN_FALL_DISTANCE = 1.5;
    static final double COOLDOWN_MS = 125.0;
    /** Auto Mace waits this long after the axe stun before the quell slam. */
    public static final double QUELL_SWAP_DELAY_MS = 2.0;
    /**
     * How long a stun slam keeps retrying after the axe stun. The hit only counts
     * while the crosshair is on the target, and at dive speed one rejected tick
     * (aim a frame late, target a hair out of reach) used to drop the whole combo:
     * the shield was broken but no slam followed it. The window is what lets the
     * second half of the combo catch up instead of being abandoned.
     */
    public static final long STUN_SLAM_WINDOW_MS = 500L;
    /** The slam only gives up past this distance — aim range plus a little slack. */
    public static final double STUN_SLAM_ABORT_RANGE = AIM_RANGE + 2.0;
    /**
     * Largest rotation the slam's last-moment aim correction may apply in one tick.
     * It only has to make up for what the render-frame aim missed by (about a frame
     * of dive speed), so it stays a small flick rather than a silent snap across the
     * screen — any larger gap is left to the normal aim assist.
     */
    public static final double SLAM_AIM_MAX_DEGREES = 20.0;

    /** True once the slam window has run out or the target is out of reach for good. */
    public static boolean slamGivenUp(long axeHitAt, long now, double distance) {
        return now - axeHitAt > STUN_SLAM_WINDOW_MS || distance > STUN_SLAM_ABORT_RANGE;
    }
    /**
     * Ticks to wait for the server to confirm an AutoElytraSwap equip before giving
     * up. 12 ticks (~240 ms) keeps a high-ping confirm from being read as a failed
     * swap, which used to make the elytra swap look random.
     */
    static final int ELYTRA_SWAP_CONFIRM_TICKS = 12;
    /**
     * Back-off after a swap that could not be started or confirmed. Short on
     * purpose: the armor has to be in place before the slam, so a refused click
     * must be retried while the dive is still on.
     */
    static final double ELYTRA_SWAP_RETRY_MS = 80.0;
    /** AutoElytraSwap starts as soon as the crosshair is this close to the target. */
    static final double ELYTRA_SWAP_AIM_DEGREES = 25.0;
    /**
     * Ticks before the target the armor swap is prepared, per block/tick of dive
     * speed: a firework dive needs the swap started long before the slam range,
     * or the armor change is still in flight when the target is already behind.
     */
    static final double ELYTRA_SWAP_PREROLL_TICKS = 10.0;
    /** Upper bound for that speed-scaled swap distance, in blocks. */
    static final double ELYTRA_SWAP_MAX_RANGE = 16.0;
    /**
     * Ticks after a confirmed elytra swap in which the slam is gated on real fall
     * distance. The glide descent is never counted by the server, so measuring the
     * dive here would fire the smash before it can do any damage (tiny hit).
     */
    static final int ELYTRA_SLAM_WINDOW_TICKS = 60;
    static final double DENSITY_HEIGHT = 7.0;
    static final boolean STUN_SLAM = true;
    static final String STUN_SLAM_MODE = "Normal";
    static final double STUN_SLAM_ACCURACY = 100.0;
    static final boolean AXE_ONLY_STUN_SLAM = false;
    static final boolean CUSTOM_STUN_SLAM = false;
    static final boolean PROPER_STUN_SLAM = false;
    static final boolean ONLY_ON_NON_GLIDE = false;
    static final boolean STILL_AIM = false;
    static final boolean WEAPON_ONLY = false;
    static final boolean DTAP_HELPER = false;
    static final boolean CLICK_SIM = false;
    static final String AIM_MODE = "Strict";
    static final double HITBOX_ACCURACY = 0.15;
    static final boolean IGNORE_FRIENDS = true;
    static final boolean RENDER_PREDICTION = false;
    static final boolean OPTIMAL_QUELL = false;
    static final boolean SMART_AUTO_SWAP = false;
    static final boolean ONLY_STUN_SLAM = false;
    static final boolean TARGET_MODE = false;

    private ConeDefaults() {
    }
}
