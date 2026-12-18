package dev.renderbridge.gui.kit;

/**
 * The geometry of the sidebar window, ported 1:1 from adin's {@code ui/clickgui/PanelLayout}.
 *
 * <p>Every measurement is a design unit (one vanilla GUI pixel) and every rectangle in the
 * interface derives from this record: the sidebar column, the content area below the title
 * bar, the row grid, and the margins a panel keeps from the screen edge. Units are scaled by
 * one factor, so the whole interface grows as a whole instead of drifting apart when the user
 * changes the size.
 *
 * <p>{@link #of} keeps the window inside the screen: the requested UI scale is a wish, and
 * the screen must still hold the panel plus {@link #SCREEN_MARGIN} on each side.
 *
 * <p>The design box is deliberately <b>wide</b> (500x350, a 1.43 aspect): the reference layout
 * the sidebar is modelled on is a wide two-column window, and the 375-unit box it used to be
 * made the two columns of module rows so narrow that the row titles were fitted to ellipses on
 * every category. Widening the box costs nothing - {@link #of} scales it to whatever the screen
 * allows - so the window reads as one landscape panel instead of a tall square.
 *
 * <p>The height has tracked the nav pitch the whole way - 323 -> 360 -> 380 -> 358 -> 350 -
 * because the box is only ever tall enough for the column inside it: the row stack must never grow
 * into the profile card, and the box must never leave a hole under the last row either. The pitch
 * was 20 ("bohot chipke we hai apas me"), then 24 and 25 for the gaps, and the user's own
 * screenshot of 25 showed it had overshot - "catagories me kafi zyada gap hai" - so it came down
 * to 22 (the reference's own proportion) and then to 21 ("gap thoda bilkul thoda sa or kaam
 * karo"). Every unit the pitch gives back comes <i>out of the box</i>, which is why the height
 * tracks it in both directions. At 350 the column keeps the >= 23 units of clearance above the
 * card it had at 380, which is what {@code SidebarNavLayoutTest} enforces at every UI scale.
 */
public record PanelLayout(float scale, int x, int y, int width, int height, int sidebarWidth, int topBarHeight) {
    public static final int WIDTH = 500;
    public static final int HEIGHT = 350;
    public static final int RADIUS = 6;
    public static final int SIDEBAR_WIDTH = 132;
    public static final int TOP_BAR_HEIGHT = 24;
    public static final int PADDING = 10;
    public static final int SIDEBAR_INSET = 8;
    /** Inset of a nav row from the sidebar's own edges. */
    public static final int NAV_INSET = 6;
    public static final int GAP = 6;
    public static final int SCREEN_MARGIN = 32;

    public static PanelLayout of(int screenWidth, int screenHeight, int offsetX, int offsetY, float uiScale) {
        double scale = Math.min(uiScale, Math.min(
            Math.max(1, screenWidth - SCREEN_MARGIN) / (double) WIDTH,
            Math.max(1, screenHeight - SCREEN_MARGIN) / (double) HEIGHT));
        int width = Math.max(1, (int) Math.round(WIDTH * scale));
        int height = Math.max(1, (int) Math.round(HEIGHT * scale));
        int x = clamp((screenWidth - width) / 2 + offsetX, 0, Math.max(0, screenWidth - width));
        int y = clamp((screenHeight - height) / 2 + offsetY, 0, Math.max(0, screenHeight - height));
        int sidebarWidth = Math.max(1, (int) Math.round(SIDEBAR_WIDTH * scale));
        int topBarHeight = Math.max(1, (int) Math.round(TOP_BAR_HEIGHT * scale));
        return new PanelLayout((float) scale, x, y, width, height, sidebarWidth, topBarHeight);
    }

    public int scaled(float units) {
        return Math.round(units * scale);
    }

    public int atLeastOne(float units) {
        return Math.max(1, scaled(units));
    }

    public int right() {
        return x + width;
    }

    public int bottom() {
        return y + height;
    }

    public int contentX() {
        return x + sidebarWidth;
    }

    public int contentY() {
        return y + topBarHeight;
    }

    public int contentWidth() {
        return width - sidebarWidth;
    }

    public int contentHeight() {
        return height - topBarHeight;
    }

    public int padding() {
        return atLeastOne(PADDING);
    }

    public int sidebarInset() {
        return scaled(SIDEBAR_INSET);
    }

    /** The widest row inside the content area. */
    public int rowX() {
        return contentX() + padding();
    }

    public int rowWidth() {
        return contentWidth() - 2 * padding();
    }

    public boolean inContent(double pointX, double pointY) {
        return pointX >= contentX() && pointX < right() && pointY >= contentY() && pointY < bottom();
    }

    public boolean inTopBar(double pointX, double pointY) {
        return pointX >= x && pointX < right() && pointY >= y && pointY < y + topBarHeight;
    }

    public boolean inside(double pointX, double pointY) {
        return pointX >= x && pointX < right() && pointY >= y && pointY < bottom();
    }

    private static int clamp(int value, int min, int max) {
        return value < min ? min : (value > max ? max : value);
    }
}
