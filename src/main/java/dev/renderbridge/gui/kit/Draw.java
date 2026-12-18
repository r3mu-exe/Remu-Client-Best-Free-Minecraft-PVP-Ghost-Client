package dev.renderbridge.gui.kit;

import dev.renderbridge.render.nanovg.Renderer;

/** Drawing helpers of the kit — the shapes adin's {@code render/Draw} provides. */
public final class Draw {
    // ---- Corner masks, ported from the source's Draw ----
    public static final int TOP_LEFT = 1;
    public static final int TOP_RIGHT = 2;
    public static final int BOTTOM_RIGHT = 4;
    public static final int BOTTOM_LEFT = 8;
    public static final int ALL_CORNERS = 15;
    /** Radius may exceed half the shorter side; the corners become a fillet. */
    public static final int FILLET = 16;
    /** Kept for parity with the source; this renderer has no tiled fill. */
    public static final int TILED = 32;

    private Draw() {
    }

    /** A filled rounded rectangle. */
    public static void rect(float x, float y, float width, float height, float radius, int argb) {
        rect(x, y, width, height, radius, ALL_CORNERS, argb);
    }

    /**
     * A filled rounded rectangle with a subset of its corners rounded.
     *
     * <p>The source passes a mask everywhere a shape has to sit flush against another: the
     * content area of the window keeps only its outer corners, and the scroll fade at the
     * bottom of a list only rounds the corner it shares with the window.
     */
    public static void rect(float x, float y, float width, float height, float radius, int corners, int argb) {
        argb = Opacity.apply(argb);
        if (width <= 0.0F || height <= 0.0F || Colors.transparent(argb)) return;
        float r = maskedRadius(radius, corners, width, height);
        if (r <= 0.0F || (corners & ALL_CORNERS) == ALL_CORNERS) {
            Renderer.drawRoundedRect(x, y, width, height, r, Colors.awt(argb));
            return;
        }
        Renderer.drawRoundedRectVarying(x, y, width, height,
            (corners & TOP_LEFT) != 0 ? r : 0.0F,
            (corners & TOP_RIGHT) != 0 ? r : 0.0F,
            (corners & BOTTOM_RIGHT) != 0 ? r : 0.0F,
            (corners & BOTTOM_LEFT) != 0 ? r : 0.0F,
            Colors.awt(argb));
    }

    /** The radius a mask actually gets: the source clamps to half the side unless FILLET. */
    static float maskedRadius(float radius, int corners, float width, float height) {
        float limit = (corners & FILLET) != 0
            ? Math.max(width, height)
            : Math.min(width, height) * 0.5F;
        return Math.max(0.0F, Math.min(radius, limit));
    }

    /** A filled rectangle whose four corners take their own radius (tab-like shapes). */
    public static void rectV(float x, float y, float width, float height,
                             float topLeft, float topRight, float bottomRight, float bottomLeft, int argb) {
        argb = Opacity.apply(argb);
        if (width <= 0.0F || height <= 0.0F || Colors.transparent(argb)) return;
        Renderer.drawRoundedRectVarying(x, y, width, height, topLeft, topRight, bottomRight, bottomLeft, Colors.awt(argb));
    }

    /** A rounded rectangle shaded from {@code top} to {@code bottom}. */
    public static void gradient(float x, float y, float width, float height, float radius, int top, int bottom) {
        top = Opacity.apply(top);
        bottom = Opacity.apply(bottom);
        if (width <= 0.0F || height <= 0.0F
            || (Colors.transparent(top) && Colors.transparent(bottom))) return;
        Renderer.drawRoundedRectGradient(x, y, width, height, Math.max(0.0F, radius), top, bottom);
    }

    /** A rounded rectangle shaded from {@code left} to {@code right}. */
    public static void gradientH(float x, float y, float width, float height, float radius, int left, int right) {
        left = Opacity.apply(left);
        right = Opacity.apply(right);
        if (width <= 0.0F || height <= 0.0F
            || (Colors.transparent(left) && Colors.transparent(right))) return;
        Renderer.drawRoundedRectGradientH(x, y, width, height, Math.max(0.0F, radius), left, right);
    }

    /** A rounded rectangle shaded through three stops (the site's hero gradient). */
    public static void gradient3H(float x, float y, float width, float height, float radius,
                                  int left, int middle, int right) {
        left = Opacity.apply(left);
        middle = Opacity.apply(middle);
        right = Opacity.apply(right);
        if (width <= 0.0F || height <= 0.0F) return;
        Renderer.drawRoundedRectGradient3H(x, y, width, height, Math.max(0.0F, radius), left, middle, right);
    }

    /** The Remu hero gradient (orange → rose → purple) at one opacity. */
    public static void accentH(float x, float y, float width, float height, float radius, float alpha) {
        gradient3H(x, y, width, height, radius,
            Theme.gradientStart(alpha), Theme.gradientMid(alpha), Theme.gradientEnd(alpha));
    }

    /**
     * The wash behind an enabled module row: the brand ramp's crimson → plum band.
     *
     * <p>The whole hero gradient used to be painted here, which is what turned an enabled row's
     * right end violet; {@link Theme#WASH_T0} documents the band and the sampled pixels it was
     * measured from. Every row on either layout goes through this method, so the two screens
     * cannot disagree, and {@link #controlWash} samples the same band for the small controls.
     */
    public static void rowWash(float x, float y, float width, float height, float radius, float alpha) {
        gradient3H(x, y, width, height, radius,
            saturatedAccent(Theme.washStart(alpha)), saturatedAccent(Theme.washMid(alpha)),
            saturatedAccent(Theme.washEnd(alpha)));
    }

    /** Adds chroma without lifting the peak channel or changing opacity. */
    public static int saturatedAccent(int color) {
        int red = Colors.red(color);
        int green = Colors.green(color);
        int blue = Colors.blue(color);
        int peak = Math.max(red, Math.max(green, blue));
        float boost = 1.18F;
        return Colors.rgba(Math.round(peak + (red - peak) * boost),
            Math.round(peak + (green - peak) * boost),
            Math.round(peak + (blue - peak) * boost), Colors.alpha(color));
    }

    /**
     * The gradient fill of a control - a slider's travelled part, an on toggle's track.
     *
     * <p>Same band as {@link #rowWash}, at {@link Theme#CONTROL_WASH}'s heft. Everything the
     * interface gradient-fills goes through this one method, which is what makes a slider, a
     * toggle and an enabled module row read as the same gradient instead of three near-misses.
     */
    public static void controlWash(float x, float y, float width, float height, float radius, float progress) {
        float eased = progress < 0.0F ? 0.0F : (progress > 1.0F ? 1.0F : progress);
        float alpha = Theme.CONTROL_WASH * eased;
        if (alpha <= 0.01F) return;
        rowWash(x, y, width, height, radius, alpha);
    }

    /**
     * An on toggle's track: the shared control gradient, faded in by the switch's own travel.
     */
    public static void toggleOn(float x, float y, float width, float height, float radius, float progress) {
        controlWash(x, y, width, height, radius, progress);
    }

    /** A slider's travelled fill: the shared control gradient, at one opacity. */
    public static void sliderFill(float x, float y, float width, float height, float radius, float strength) {
        controlWash(x, y, width, height, radius, strength);
    }

    /** The same gradient, bright at the top edge and fading away downwards. */
    public static void accentV(float x, float y, float width, float height, float radius, float alpha) {
        gradient(x, y, width, height, radius, Theme.accent(alpha), Theme.gradientEnd(alpha * 0.25F));
    }

    /** The gradient's first stop fading out to the right - nav and card washes. */
    public static void accentWash(float x, float y, float width, float height, float radius, float alpha) {
        gradientH(x, y, width, height, radius, Theme.accent(alpha), Theme.gradientEnd(alpha * 0.15F));
    }

    /** A border drawn outside {@code fill}'s edge, so the fill keeps its own radius. */
    public static void bordered(float x, float y, float width, float height, float radius, int fill, int border) {
        border = Opacity.apply(border);
        if (!Colors.transparent(border)) {
            rect(x - 1.0F, y - 1.0F, width + 2.0F, height + 2.0F, radius + 1.0F, border);
        }
        rect(x, y, width, height, radius, fill);
    }

    /** A stroked rounded rectangle outline. */
    public static void outline(float x, float y, float width, float height, float radius, float stroke, int argb) {
        argb = Opacity.apply(argb);
        if (width <= 0.0F || height <= 0.0F || Colors.transparent(argb)) return;
        Renderer.drawRoundedRectOutline(x, y, width, height, Math.max(0.0F, radius), Math.max(0.5F, stroke), Colors.awt(argb));
    }

    public static void circle(float centerX, float centerY, float radius, int argb) {
        argb = Opacity.apply(argb);
        if (radius <= 0.0F || Colors.transparent(argb)) return;
        Renderer.drawCircle(centerX, centerY, radius, Colors.awt(argb));
    }

    public static void line(float x1, float y1, float x2, float y2, float stroke, int argb) {
        argb = Opacity.apply(argb);
        if (Colors.transparent(argb)) return;
        Renderer.drawLine(x1, y1, x2, y2, Math.max(0.5F, stroke), Colors.awt(argb));
    }

    /** An image, optionally tinted (a fully white tint keeps the source colours). */
    public static void image(int imageId, float x, float y, float width, float height, int tint) {
        if (imageId <= 0 || width <= 0.0F || height <= 0.0F) return;
        Renderer.drawImageTinted(imageId, x, y, width, height, Colors.awt(Opacity.apply(tint)));
    }

    /** An image clipped to a rounded rectangle. */
    public static void imageRounded(int imageId, float x, float y, float width, float height,
                                    float radius, int tint) {
        if (imageId <= 0 || width <= 0.0F || height <= 0.0F) return;
        Renderer.drawImageRounded(imageId, x, y, width, height, radius, Colors.awt(Opacity.apply(tint)));
    }

    /** A glyph of the bundled icon set, tinted and centred in the box {@code (x, y, size)}. */
    public static void icon(Icons icon, float x, float y, float size, int tint) {
        if (icon == null) return;
        iconPath(icon.path(), x, y, size, tint);
    }

    /** A glyph from a raw resource path (the category icons live in the feature enum). */
    public static void iconPath(String path, float x, float y, float size, int tint) {
        if (path == null || size <= 0.0F) return;
        tint = Opacity.apply(tint);
        if (Colors.transparent(tint)) return;
        int image = Renderer.loadImage(path);
        if (image <= 0) return;
        Renderer.drawImageTinted(image, x, y, size, size, Colors.awt(tint));
    }

    /** Drop shadow behind a panel. One box-gradient pass, no stacked rectangles. */
    public static void shadow(float x, float y, float width, float height, float radius, int argb, float blur) {
        argb = Opacity.apply(argb);
        if (Colors.transparent(argb)) return;
        Renderer.drawGlowShadow(x, y, width, height, radius, argb, blur);
    }
}
