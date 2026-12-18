package dev.renderbridge.gui.kit;

/**
 * The global fade stack of the sidebar interface, ported from adin's {@code render/Opacity}.
 *
 * <p>Fading a group means multiplying the alpha of every colour drawn inside it. Instead of
 * threading an alpha argument through a hundred call sites, the port keeps one current
 * factor: {@link #with(float, Runnable)} pushes it, every colour passes through
 * {@link #apply(int)} on the way out, and the surrounding layers compose (0.6 inside 0.5
 * yields 0.3), which is what makes a settings overlay fading in while the module list is
 * dimmed behind it look right.
 */
public final class Opacity {
    private static float current = 1.0F;

    private Opacity() {
    }

    public static void with(float alpha, Runnable draw) {
        float previous = current;
        current = previous * clamp01(alpha);
        try {
            draw.run();
        } finally {
            current = previous;
        }
    }

    /** Applies the current factor to an ARGB colour. */
    public static int apply(int argb) {
        if (current >= 1.0F) return argb;
        int alpha = Math.round((argb >>> 24 & 0xFF) * current);
        return alpha << 24 | argb & 0xFFFFFF;
    }

    public static float current() {
        return current;
    }

    private static float clamp01(float value) {
        return value < 0.0F ? 0.0F : (value > 1.0F ? 1.0F : value);
    }
}
