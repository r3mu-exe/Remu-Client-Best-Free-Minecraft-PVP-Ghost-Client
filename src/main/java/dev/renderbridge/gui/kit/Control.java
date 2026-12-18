package dev.renderbridge.gui.kit;

import dev.renderbridge.gui.GuiSounds;

/**
 * Base class of every control in the sidebar interface — adin's {@code component/Control}.
 *
 * <p>A control owns a rectangle in design units, the scale of the layout it lives in, and a
 * visible/active pair the owning page drives each frame (a row outside the scrolled viewport
 * is visible but not clickable, exactly like the source). Input is delivered by the screen
 * through {@link #click}, {@link #drag}, {@link #release}, {@link #key} and {@link #typed},
 * so the port keeps the source's per-control behaviour without needing its widget tree.
 */
public abstract class Control {
    protected float x;
    protected float y;
    protected float width;
    protected float height;
    protected final float scale;

    /** Whether the control accepts input right now. */
    public boolean active = true;
    /** Whether the control is drawn. */
    public boolean visible = true;

    /** Whether the pointer was on this control on the frame before. */
    private boolean hoveredBefore;

    /**
     * Tracks the pointer for the interface's hover cue, once per frame.
     *
     * <p>Called by {@link dev.renderbridge.gui.sidebar.Controls#draw} for every control,
     * visible or not - a control that disappears while the pointer is on it has to let go of the
     * state, or it would come back later believing the pointer had never left and never cue again.
     * The cue plays only on the edge: arrival, not every frame the pointer rests there.
     */
    public void updateHover(float mouseX, float mouseY) {
        boolean now = visible && active && inside(mouseX, mouseY);
        if (now && !hoveredBefore) GuiSounds.hover();
        hoveredBefore = now;
    }

    /**
     * The cue this control gives when it handles a click.
     *
     * <p>Dispatched by {@link dev.renderbridge.gui.sidebar.Controls#click} so that
     * every control cues exactly once and the dispatcher stays the only place that remembers to do
     * it. A control whose cue depends on what it just did overrides this - a toggle answers with
     * the on/off voice, not the click one.
     */
    public void cueClick() {
        GuiSounds.click();
    }

    protected Control(float x, float y, float width, float height, float scale) {
        this.x = x;
        this.y = y;
        this.width = width;
        this.height = height;
        this.scale = scale;
    }

    public float x() {
        return x;
    }

    public float y() {
        return y;
    }

    public float width() {
        return width;
    }

    public float height() {
        return height;
    }

    public float right() {
        return x + width;
    }

    public float bottom() {
        return y + height;
    }

    public float centerY() {
        return y + height * 0.5F;
    }

    public void setX(float value) {
        this.x = value;
    }

    public void setY(float value) {
        this.y = value;
    }

    public void setWidth(float value) {
        this.width = value;
    }

    public void setHeight(float value) {
        this.height = value;
    }

    /** Design units to layout units. */
    protected float px(float units) {
        return units * scale;
    }

    public boolean inside(double pointX, double pointY) {
        return pointX >= x && pointX < right() && pointY >= y && pointY < bottom();
    }

    /** True while the control swallows keyboard input (text fields, a keybind capture). */
    public boolean capturesInput() {
        return false;
    }

    /** Drops any transient state (focus, capture, an open popup). */
    public void dismiss() {
    }

    /** Draws the control. */
    public void draw(float mouseX, float mouseY) {
    }

    /** Draws anything that must sit above the rest of the page (popup lists, tooltips). */
    public void drawLayer(float mouseX, float mouseY) {
    }

    /** A click inside the control. Returns true when the control handled it. */
    public boolean click(float mouseX, float mouseY, int button) {
        return false;
    }

    /** A drag while the left button is held. Returns true while the control is dragging. */
    public boolean drag(float mouseX, float mouseY) {
        return false;
    }

    /** The left button was released. */
    public boolean release() {
        return false;
    }

    /** A key press, delivered to the focused control. */
    public boolean key(int keyCode, int modifiers) {
        return false;
    }

    /** A typed character, delivered to the focused control. */
    public boolean typed(char character) {
        return false;
    }

    /** A wheel notch over the control (an open dropdown scrolls its own list). */
    public boolean mouseScrolled(double mouseX, double mouseY, double amount) {
        return false;
    }
}
