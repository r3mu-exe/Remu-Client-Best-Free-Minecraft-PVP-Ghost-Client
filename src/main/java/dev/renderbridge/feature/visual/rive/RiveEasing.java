package dev.renderbridge.feature.visual.rive;

/**
 * Releon's own easing set, ported 1:1 from the source's {@code FragEffectEasing}.
 *
 * <p>The kill effect's every curve comes out of here: the wave's radius walks out on
 * {@link #quintOut}, its quick second shell on {@link #expoInOut}, the vignette's own scale on
 * {@link #quintOut} again, and a particle's brightness is {@link #expoInOut} of a random draw, which
 * is what makes most of a burst dim and a few of them bright instead of every spark the same.
 *
 * <p>Kept whole rather than trimmed to the two the port happens to call: the source's own set, so a
 * later row that wants one of the others cannot end up with a second, differently-rounded copy of
 * it.
 */
public final class RiveEasing {

    private RiveEasing() {}

    public static float quintOut(float value) {
        float t = 1.0F - clamp(value);
        return 1.0F - t * t * t * t * t;
    }

    public static float quartInOut(float value) {
        float t = clamp(value);
        return t < 0.5F
                ? 8.0F * t * t * t * t
                : 1.0F - (float) Math.pow(-2.0F * t + 2.0F, 4.0F) / 2.0F;
    }

    public static float sineOut(float value) {
        return (float) Math.sin(clamp(value) * Math.PI / 2.0D);
    }

    public static float sineInOut(float value) {
        return -(float) (Math.cos(Math.PI * clamp(value)) - 1.0D) / 2.0F;
    }

    public static float expoIn(float value) {
        float t = clamp(value);
        return t <= 0.0F ? 0.0F : (float) Math.pow(2.0D, 10.0F * t - 10.0F);
    }

    public static float expoInOut(float value) {
        float t = clamp(value);
        if (t <= 0.0F) {
            return 0.0F;
        }
        if (t >= 1.0F) {
            return 1.0F;
        }
        return t < 0.5F
                ? (float) Math.pow(2.0D, 20.0F * t - 10.0F) / 2.0F
                : (2.0F - (float) Math.pow(2.0D, -20.0F * t + 10.0F)) / 2.0F;
    }

    public static float backInOut(float value) {
        float c1 = 1.70158F;
        float c2 = c1 * 1.525F;
        float t = clamp(value);
        if (t < 0.5F) {
            float x = 2.0F * t;
            return x * x * ((c2 + 1.0F) * x - c2) / 2.0F;
        }
        float x = 2.0F * t - 2.0F;
        return (x * x * ((c2 + 1.0F) * x + c2) + 2.0F) / 2.0F;
    }

    static float clamp(float value) {
        return value < 0.0F ? 0.0F : Math.min(value, 1.0F);
    }
}
