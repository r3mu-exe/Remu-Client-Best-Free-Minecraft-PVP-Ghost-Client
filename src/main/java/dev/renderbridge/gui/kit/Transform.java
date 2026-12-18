package dev.renderbridge.gui.kit;

import dev.renderbridge.render.nanovg.Renderer;

/**
 * The transform helpers of the kit: adin's {@code render/Transform} over Remu's NanoVG stack.
 *
 * <p>{@link #popIn} is the source's entrance animation — scale about a point plus a fade —
 * and it is what every panel, overlay, popup and settings row opens with. Because it wraps
 * the renderer's save/restore, a nested pop-in composes with whatever transform is already
 * active instead of replacing it.
 */
public final class Transform {
    private Transform() {
    }

    public static void translated(float dx, float dy, Runnable draw) {
        Renderer.save();
        try {
            Renderer.translate(dx, dy);
            draw.run();
        } finally {
            Renderer.restore();
        }
    }

    public static void scaledAbout(float centerX, float centerY, float zoom, Runnable draw) {
        Renderer.save();
        try {
            Renderer.translate(centerX, centerY);
            Renderer.scale(zoom, zoom);
            Renderer.translate(-centerX, -centerY);
            draw.run();
        } finally {
            Renderer.restore();
        }
    }

    /** Scale + fade: {@code shown} is 0 (invisible, {@code minZoom}) to 1 (full size). */
    public static void popIn(float centerX, float centerY, float shown, float minZoom, Runnable draw) {
        popIn(centerX, centerY, shown, minZoom, 0.0F, 0.0F, draw);
    }

    /** {@link #popIn} with a slide: the panel travels in from an offset as it fades in. */
    public static void popIn(float centerX, float centerY, float shown, float minZoom,
                             float slideX, float slideY, Runnable draw) {
        float fade = clamp01(shown);
        float away = 1.0F - fade;
        float zoom = minZoom + (1.0F - minZoom) * fade;
        translated(slideX * away, slideY * away,
            () -> scaledAbout(centerX, centerY, zoom, () -> Opacity.with(fade, draw)));
    }

    private static float clamp01(float value) {
        return value < 0.0F ? 0.0F : (value > 1.0F ? 1.0F : value);
    }
}
