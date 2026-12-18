package dev.renderbridge.gui.kit;

import dev.renderbridge.render.nanovg.Renderer;

/**
 * Clipping for the kit — adin's {@code render/Scissor}.
 *
 * <p>NanoVG's scissor already intersects with the active one, so nesting works naturally;
 * what matters is that every clip pushes and pops exactly once. The stacked-rectangle
 * window shadow and the stray scissor calls of the old sidebar screen are what painted the
 * opaque squares that showed up in the corner of the window, so every clip in this package
 * goes through here.
 */
public final class Clip {
    private Clip() {
    }

    /** Runs {@code draw} with everything clipped to the given rectangle. */
    public static void with(float x, float y, float width, float height, Runnable draw) {
        if (width <= 0.0F || height <= 0.0F) return;
        Renderer.save();
        try {
            Renderer.intersectScissor(x, y, width, height);
            draw.run();
        } finally {
            Renderer.restore();
        }
    }
}
