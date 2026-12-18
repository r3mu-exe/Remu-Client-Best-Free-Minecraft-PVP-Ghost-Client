package dev.renderbridge.gui.kit;

/**
 * The geometry a module row is drawn with, in one place.
 *
 * <p>A row's wash, its outline and its hover fill have to agree on the corner radius. They used
 * to compute it separately - the wash capped at 6, the outline used
 * {@code min(corner, height / 2)} - so at a roundness of 10 the outline was rounder than the
 * shape it sat on, and the wash poked out at every corner as four small coloured squares. That
 * is the "rounded corners glitched" report, and {@code RowMetricsTest} pins the fix.
 */
public final class RowMetrics {
    /** The largest radius a 40-unit row may use, whatever the roundness setting says. */
    public static final int MAX_ROW_RADIUS = 6;

    private RowMetrics() {
    }

    /**
     * The corner radius for a row of {@code rectHeight} units, given the user's {@code corner}
     * setting.
     *
     * <p>Never larger than half the row, so NanoVG cannot be asked for a radius it would have to
     * clamp (which draws the corners of the fill and the outline differently again).
     */
    public static int rowRadius(int corner, int rectHeight) {
        return Math.max(0, Math.min(Math.min(corner, MAX_ROW_RADIUS), Math.max(1, rectHeight) / 2));
    }
}
