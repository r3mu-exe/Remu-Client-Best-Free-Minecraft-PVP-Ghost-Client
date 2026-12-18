package dev.renderbridge.gui.kit;

import java.awt.Color;

/** ARGB colour maths for the kit — adin's {@code util/Colors} plus the AWT bridge. */
public final class Colors {
    private Colors() {
    }

    public static int alpha(int argb) {
        return argb >>> 24;
    }

    public static int red(int argb) {
        return argb >> 16 & 0xFF;
    }

    public static int green(int argb) {
        return argb >> 8 & 0xFF;
    }

    public static int blue(int argb) {
        return argb & 0xFF;
    }

    public static int rgb(int argb) {
        return argb & 0xFFFFFF;
    }

    public static boolean transparent(int argb) {
        return alpha(argb) == 0;
    }

    public static int opaque(int rgb) {
        return 0xFF000000 | rgb(rgb);
    }

    public static int rgba(int red, int green, int blue, int alpha) {
        return clamp(alpha) << 24 | clamp(red) << 16 | clamp(green) << 8 | clamp(blue);
    }

    /** Linear blend of every channel, alpha included. */
    public static int lerp(int from, int to, float t) {
        t = clamp01(t);
        int a = channel(alpha(from), alpha(to), t);
        int r = channel(red(from), red(to), t);
        int g = channel(green(from), green(to), t);
        int b = channel(blue(from), blue(to), t);
        return a << 24 | r << 16 | g << 8 | b;
    }

    /** Replaces the alpha channel; {@code alpha} is 0-1. */
    public static int withAlpha(int argb, float alpha) {
        return withAlphaInt(argb, Math.round(clamp(alpha(argb)) * clamp01(alpha)));
    }

    /** Replaces the alpha channel with a 0-255 value. */
    public static int withAlphaInt(int argb, int alpha) {
        return clamp(alpha) << 24 | argb & 0xFFFFFF;
    }

    /** Multiplies the existing alpha by {@code scale} (0-1). */
    public static int scaleAlpha(int argb, float scale) {
        return withAlphaInt(argb, Math.round(alpha(argb) * clamp01(scale)));
    }

    /**
     * Composites {@code src} over an opaque {@code dst} at {@code src}'s own alpha.
     *
     * <p>It is the one thing albedo maths cannot do: "what colour will this translucent
     * wash actually be on screen" has to be answered before a foreground can be chosen for
     * it, and that answer is the composite, not either of the two colours.
     */
    public static int over(int src, int dst) {
        return lerp(opaque(dst), opaque(src), alpha(src) / 255.0F);
    }

    public static int darken(int rgb, float amount) {
        int r = Math.round(red(rgb) * (1.0F - clamp01(amount)));
        int g = Math.round(green(rgb) * (1.0F - clamp01(amount)));
        int b = Math.round(blue(rgb) * (1.0F - clamp01(amount)));
        return r << 16 | g << 8 | b;
    }

    public static int lighten(int rgb, float amount) {
        amount = clamp01(amount);
        int r = (int) (red(rgb) + (255 - red(rgb)) * amount);
        int g = (int) (green(rgb) + (255 - green(rgb)) * amount);
        int b = (int) (blue(rgb) + (255 - blue(rgb)) * amount);
        return r << 16 | g << 8 | b;
    }

    public static String hex(int rgb) {
        return String.format("#%06X", rgb(rgb));
    }

    /**
     * A colour's hue, saturation and value, each 0-1, as {@code {hue, saturation, value}}.
     *
     * <p>The picker's own maths, and the reason it lives in the kit: the two conversions are
     * what a colour field has to get right (a hue that survives a trip through grey, a value of
     * exactly 1 on a pure hue), and headless tests can pin them without a renderer. A grey has no
     * hue at all - {@code 0} is reported, and the caller keeps whatever hue it had.
     */
    public static float[] toHsv(int argb) {
        float r = red(argb) / 255.0F;
        float g = green(argb) / 255.0F;
        float b = blue(argb) / 255.0F;
        float max = Math.max(r, Math.max(g, b));
        float min = Math.min(r, Math.min(g, b));
        float delta = max - min;
        float saturation = max <= 0.0F ? 0.0F : delta / max;
        float hue = 0.0F;
        if (delta > 0.0F) {
            if (max == r) hue = ((g - b) / delta) / 6.0F;
            else if (max == g) hue = (2.0F + (b - r) / delta) / 6.0F;
            else hue = (4.0F + (r - g) / delta) / 6.0F;
            hue = (hue % 1.0F + 1.0F) % 1.0F;
        }
        return new float[]{hue, saturation, max};
    }

    /** The colour at one point of the hue/saturation/value cube, as 0xRRGGBB. */
    public static int hsv(float hue, float saturation, float value) {
        float s = clamp01(saturation);
        float v = clamp01(value);
        float chroma = v * s;
        float hh = (hue % 1.0F + 1.0F) % 1.0F * 6.0F;
        float x = chroma * (1.0F - Math.abs(hh % 2.0F - 1.0F));
        float r;
        float g;
        float b;
        switch ((int) hh) {
            case 0 -> { r = chroma; g = x; b = 0.0F; }
            case 1 -> { r = x; g = chroma; b = 0.0F; }
            case 2 -> { r = 0.0F; g = chroma; b = x; }
            case 3 -> { r = 0.0F; g = x; b = chroma; }
            case 4 -> { r = x; g = 0.0F; b = chroma; }
            default -> { r = chroma; g = 0.0F; b = x; }
        }
        float m = v - chroma;
        return Math.round((r + m) * 255.0F) << 16
            | Math.round((g + m) * 255.0F) << 8
            | Math.round((b + m) * 255.0F);
    }

    /** The bridge to the renderer, whose colour arguments are AWT colours. */
    public static Color awt(int argb) {
        return new Color(red(argb), green(argb), blue(argb), alpha(argb));
    }

    private static int channel(int from, int to, float t) {
        return Math.round(from + (to - from) * t);
    }

    private static int clamp(int value) {
        return value < 0 ? 0 : (value > 255 ? 255 : value);
    }

    private static float clamp01(float value) {
        return value < 0.0F ? 0.0F : (value > 1.0F ? 1.0F : value);
    }
}
