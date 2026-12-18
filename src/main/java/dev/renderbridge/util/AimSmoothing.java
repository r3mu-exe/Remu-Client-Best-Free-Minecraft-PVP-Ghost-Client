package dev.renderbridge.util;

/**
 * Eases an aim step so a high smoothing value glides instead of snapping.
 *
 * <p>Aim Assist's sliders decide <b>where</b> the crosshair wants to be and how fast it is allowed
 * to travel; this decides how much of that travel happens in the frame being drawn. It is the
 * "smoothing" a user means when the aim reads as twitchy: at 0 it is exactly the step the module
 * computed before, and the higher the value the smaller the share of it that lands per frame, so
 * the same destination is reached over more frames.
 *
 * <p>Two properties are deliberate:
 *
 * <ul>
 *   <li><b>It never stops the aim.</b> 100% still keeps a tenth of the step, so the crosshair
 *       always converges on the target instead of freezing at the edge of the box.</li>
 *   <li><b>It is frame-time normalised.</b> The share is a per-frame quantity, and a frame that
 *       took twice as long compounds it twice -
 *       {@code 1 - (1 - share)^frames} - so the smoothing does not depend on how fast the game is
 *       drawing. That is the same reason the module multiplies its own steps by
 *       {@code RenderUtils.aimFrameFactor()}.</li>
 * </ul>
 */
public final class AimSmoothing {
    /** The strongest the slider goes: the step that survives one frame at 100%. */
    public static final float MIN_FACTOR = 0.10F;

    /** Vanilla's nominal tick length: {@code getDynamicDeltaTicks()} speaks in ticks. */
    public static final float MILLIS_PER_TICK = 50.0F;
    /** The rate the aim sliders were tuned at: one second of travel is this many frames. */
    public static final float REFERENCE_FPS = 144.0F;
    /** A frame longer than this is a stall (alt-tab, chunk load), not a slow frame. */
    public static final float MAX_FRAME_MILLIS = 250.0F;

    private AimSmoothing() {
    }

    /**
     * The frame's own time in 144-FPS frames.
     *
     * <p>This is the one quantity every frame-rate-normalised aim path multiplies by. It is read
     * from the frame the game just measured (not the one-second FPS average, which lagged every
     * dip and was clamped at 3x), so a slow frame takes the step the same setting would have
     * taken over the frames it replaced. A stall is capped at a quarter second: an alt-tab must
     * not teleport the crosshair.
     *
     * @param deltaTicks the frame's duration as reported by the render tick counter
     */
    public static float frameFactor(float deltaTicks) {
        float millis = Math.max(0.0F, deltaTicks) * MILLIS_PER_TICK;
        millis = Math.min(millis, MAX_FRAME_MILLIS);
        return millis / 1000.0F * REFERENCE_FPS;
    }

    /**
     * The share of one frame's raw step that survives at this percentage.
     *
     * <p>Eased (smoothstep) rather than linear, so the bottom of the slider stays close to "off"
     * and the top gives the long glide it promises.
     */
    public static float factor(float percent) {
        float amount = clamp01(percent / 100.0F);
        float eased = amount * amount * (3.0F - 2.0F * amount);
        return 1.0F - (1.0F - MIN_FACTOR) * eased;
    }

    /**
     * The share that survives a frame worth {@code frameFactor} frames of time.
     *
     * <p>Compounding the per-frame share is what makes a 30 fps and a 300 fps client aim the same
     * way at the same setting.
     */
    public static float factor(float percent, float frameFactor) {
        float share = factor(percent);
        if (share >= 1.0F) return 1.0F;
        if (share <= 0.0F) return 0.0F;
        float frames = Math.max(0.0F, frameFactor);
        return (float) (1.0D - Math.pow(1.0D - share, frames));
    }

    /**
     * One smoothed step toward {@code delta}.
     *
     * @return the part of {@code delta} to apply this frame - never larger than {@code delta}, and
     *     never negative when the delta is not
     */
    public static float step(float delta, float percent, float frameFactor) {
        return delta * factor(percent, frameFactor);
    }

    /** Where a delta ends up after it is pulled at this setting, for tests and tooltips. */
    public static float remaining(float delta, float percent, int frames) {
        float share = factor(percent);
        return (float) (delta * Math.pow(1.0D - share, Math.max(0, frames)));
    }

    private static float clamp01(float value) {
        return Math.max(0.0F, Math.min(1.0F, value));
    }
}
