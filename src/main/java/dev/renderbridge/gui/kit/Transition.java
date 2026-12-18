package dev.renderbridge.gui.kit;

/**
 * The animation engine of the sidebar interface, ported 1:1 from adin's {@code ui/Transition}.
 *
 * <p>Every animated value in the port (the sidebar pill gliding, a toggle's thumb, a popup
 * opening, a settings row staggering in) is one of these: it keeps a start value, a target,
 * its own enter/exit durations and its own easing curve, and reports where it is right now.
 * Rising transitions use the enter duration/curve, falling ones the exit pair, which is how
 * the source gets its "snappy in, soft out" feel on overlays and popups.
 *
 * <p>Time comes from {@link System#nanoTime()} so animations keep running at the real frame
 * rate instead of the 20 Hz tick rate.
 */
public final class Transition {
    /** The easing curves the source uses, ported verbatim. */
    @FunctionalInterface
    public interface Easing {
        Easing EASE_OUT_CUBIC = t -> 1.0F - (1.0F - t) * (1.0F - t) * (1.0F - t);
        Easing SMOOTHSTEP = t -> t * t * (3.0F - 2.0F * t);
        Easing EASE_OUT_BACK = t -> back(t, 1.70158F);
        Easing EASE_OUT_SETTLE = t -> back(t, 1.3F);
        Easing EASE_OUT_EXPO = t -> t >= 1.0F ? 1.0F : 1.0F - (float) Math.pow(2.0F, -10.0F * t);
        Easing EASE_IN_CUBIC = t -> t * t * t;

        float apply(float t);

        default float at(float t) {
            return apply(clamp01(t));
        }

        private static float back(float t, float amount) {
            float u = t - 1.0F;
            return 1.0F + (amount + 1.0F) * u * u * u + amount * u * u;
        }

        private static float clamp01(float value) {
            return value < 0.0F ? 0.0F : (value > 1.0F ? 1.0F : value);
        }
    }

    private final long enterNanos;
    private final long exitNanos;
    private final Easing enterEasing;
    private final Easing exitEasing;
    private long durationNanos;
    private long delayNanos;
    private Easing easing;
    private float from;
    private float target;
    private long startedAt;

    public Transition(float initial, int durationMillis) {
        this(initial, durationMillis, durationMillis, Easing.EASE_OUT_CUBIC, Easing.EASE_OUT_CUBIC);
    }

    public Transition(float initial, int durationMillis, Easing easing) {
        this(initial, durationMillis, durationMillis, easing, easing);
    }

    public Transition(float initial, int enterMillis, int exitMillis, Easing enterEasing, Easing exitEasing) {
        this.enterNanos = enterMillis * 1_000_000L;
        this.exitNanos = exitMillis * 1_000_000L;
        this.enterEasing = enterEasing;
        this.exitEasing = exitEasing;
        this.durationNanos = this.enterNanos;
        this.easing = enterEasing;
        snap(initial);
    }

    /** Jumps to {@code value} with no animation. */
    public void snap(float value) {
        from = value;
        target = value;
        delayNanos = 0L;
        startedAt = System.nanoTime();
    }

    public void set(float newTarget) {
        set(newTarget, 0);
    }

    /** Starts moving towards {@code newTarget}, optionally after {@code delayMillis}. */
    public void set(float newTarget, int delayMillis) {
        if (newTarget == target) return;
        from = value();
        target = newTarget;
        boolean rising = newTarget > from;
        durationNanos = rising ? enterNanos : exitNanos;
        easing = rising ? enterEasing : exitEasing;
        delayNanos = delayMillis * 1_000_000L;
        startedAt = System.nanoTime();
    }

    public boolean done() {
        return System.nanoTime() - startedAt >= delayNanos + durationNanos;
    }

    /** How far along the current flight is, 0 (just left) to 1 (to the target). */
    public float flight() {
        float span = Math.abs(target - from);
        return span <= 0.0F ? 0.0F : clamp01(Math.abs(target - value()) / span);
    }

    public float target() {
        return target;
    }

    /** The current animated value. */
    public float value() {
        long elapsed = System.nanoTime() - startedAt - delayNanos;
        if (elapsed <= 0L) return from;
        float progress = clamp01(elapsed / (float) durationNanos);
        return progress >= 1.0F ? target : from + (target - from) * easing.apply(progress);
    }

    /** True while a value is moving (or waiting to start moving). */
    public boolean running() {
        return !done();
    }

    private static float clamp01(float value) {
        return value < 0.0F ? 0.0F : (value > 1.0F ? 1.0F : value);
    }
}
