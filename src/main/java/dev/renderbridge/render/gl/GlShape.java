package dev.renderbridge.render.gl;

/**
 * One rounded box, in <b>design units</b>, on its way to the shape pass.
 *
 * <p>Design units are the canvas' own: the arraylist lays every row out in the units the NanoVG frame
 * is scaled in, so a shape built here is built with the numbers the canvas path would have drawn -
 * which is the whole point. {@link GlSurface} is the only thing that turns them into device pixels,
 * in one place ({@link #scaled}), because a shape that is scaled twice or half-scaled is a shape
 * drawn somewhere else, and that reads as geometry rather than as an error.
 *
 * <p>{@code argb} is a straight-alpha colour - the game's own packing, the same value
 * {@code Draw.rectV} takes - so the two renderers get the same number and a row cannot change colour
 * by changing renderer. {@code stroke} is the shape's own outline: 0 is a filled box, and a positive
 * value is a band that many units wide <b>centred on the box's edge</b>, which is exactly what
 * NanoVG's {@code nvgStroke} does. That convention is why a row's ring can move between the two
 * renderers without changing shape.
 */
public record GlShape(float x, float y, float width, float height,
                      float topLeft, float topRight, float bottomRight, float bottomLeft,
                      int argb, float stroke) {

    /**
     * The corners in screen order - top-left, top-right, bottom-right, bottom-left - which is the
     * order a box's radii are always spoken in here: a corner is a corner, and a shape with four of
     * them takes all four by name.
     */
    public static GlShape rounded(float x, float y, float width, float height,
                                  float topLeft, float topRight, float bottomRight, float bottomLeft,
                                  int argb) {
        return new GlShape(x, y, width, height, topLeft, topRight, bottomRight, bottomLeft, argb, 0.0F);
    }

    /** The same shape with one radius on every corner, which is what a plate's pill uses. */
    public static GlShape flat(float x, float y, float width, float height, float radius, int argb) {
        return rounded(x, y, width, height, radius, radius, radius, radius, argb);
    }

    /** A stroked box: see the class note for what {@code stroke} means. Half a unit is the floor. */
    public static GlShape outline(float x, float y, float width, float height, float radius,
                                  float stroke, int argb) {
        return new GlShape(x, y, width, height, radius, radius, radius, radius, argb,
                Math.max(0.5F, stroke));
    }

    /**
     * The same shape in device pixels, which is the last thing that happens to it before it is
     * packed into the vertex buffer.
     *
     * <p>Every length is scaled together - the box, its radii and its stroke - so a shape cannot end
     * up with a radius in one unit and a position in another. That mismatch is the kind of bug that
     * shows up as a corner in the wrong place rather than as an exception, so it is kept in one
     * expression.
     */
    public GlShape scaled(float scale) {
        return new GlShape(x * scale, y * scale, width * scale, height * scale,
                topLeft * scale, topRight * scale, bottomRight * scale, bottomLeft * scale,
                argb, stroke * scale);
    }

    public float centerX() {
        return x + width * 0.5F;
    }

    public float centerY() {
        return y + height * 0.5F;
    }

    public float halfWidth() {
        return width * 0.5F;
    }

    public float halfHeight() {
        return height * 0.5F;
    }
}
