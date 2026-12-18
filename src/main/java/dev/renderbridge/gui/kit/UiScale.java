package dev.renderbridge.gui.kit;

/**
 * The size presets of the sidebar interface, ported from adin's {@code ui/UiScale}.
 *
 * <p>Four fixed steps, and {@link #PERCENT_100} is the default - exactly as the source has it.
 * The window is a 500x360 design-unit panel, which at 100 % is a small, tidy box in the middle
 * of the screen; the percentages are there for a user who wants it larger.
 *
 * <p>There used to be a fifth mode, {@code FIT}, which asked for "as large as the screen
 * allows". It multiplied the panel up to whatever the display could hold, and
 * {@link PanelLayout#of} then clamped the result - so on a 1440p display the window grew to
 * roughly 860x740 design units, filled the screen, and its rows (fixed 40-unit heights) stopped
 * reading as a list. {@link #sanitise} maps a stored {@code FIT} value onto a real preset, which
 * is how a config saved by that build comes back at 100 % instead of off-screen.
 */
public enum UiScale {
    PERCENT_100(1.00F),
    PERCENT_125(1.25F),
    PERCENT_150(1.50F),
    PERCENT_200(2.00F);

    public static final UiScale[] ALL = values();
    /** The size a fresh install gets, and the one an out-of-range value falls back to. */
    public static final UiScale DEFAULT = PERCENT_100;
    public static final float MIN = PERCENT_100.factor;
    public static final float MAX = PERCENT_200.factor;

    public final float factor;

    UiScale(float factor) {
        this.factor = factor;
    }

    /** The preset's label, e.g. {@code 125%}. */
    public String displayName() {
        return Math.round(factor * 100.0F) + "%";
    }

    /**
     * The preset a stored scale value belongs to.
     *
     * <p>A value outside {@link #MIN}..{@link #MAX} - which is what the removed {@code FIT}
     * mode persisted - resolves to {@link #DEFAULT}, not to the largest preset, so an old
     * config opens at the intended size rather than jumping to 200 %.
     */
    public static UiScale nearest(float stored) {
        if (!Float.isFinite(stored) || stored < MIN - 0.001F || stored > MAX + 0.001F) return DEFAULT;
        UiScale best = DEFAULT;
        float bestDistance = Float.MAX_VALUE;
        for (UiScale scale : ALL) {
            float distance = Math.abs(scale.factor - stored);
            if (distance < bestDistance) {
                bestDistance = distance;
                best = scale;
            }
        }
        return best;
    }

    /** True when {@code stored} is this preset. */
    public static boolean is(UiScale scale, float stored) {
        return Math.abs(scale.factor - stored) < 0.001F;
    }

    /** The preset index a stored value belongs to, for the settings menu's dropdown. */
    public static int indexOf(float stored) {
        return nearest(stored).ordinal();
    }

    /** A stored value as one of the four legal factors. */
    public static float sanitise(float stored) {
        return nearest(stored).factor;
    }

    /** Steps a stored scale by one preset, clamped to the four. */
    public static float step(float stored, double wheelAmount) {
        if (wheelAmount == 0.0) return sanitise(stored);
        int index = nearest(stored).ordinal();
        int direction = wheelAmount > 0.0 ? 1 : -1;
        int next = Math.max(0, Math.min(ALL.length - 1, index + direction));
        return ALL[next].factor;
    }

    public static float clamp(float value) {
        return Math.max(MIN, Math.min(MAX, value));
    }
}
