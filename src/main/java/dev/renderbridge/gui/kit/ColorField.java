package dev.renderbridge.gui.kit;

import java.util.function.IntConsumer;
import java.util.function.IntSupplier;

import org.lwjgl.glfw.GLFW;

import dev.renderbridge.gui.GuiSounds;

/**
 * A colour row: the swatch and hex of the colour it holds, and the picker behind it - adin's
 * {@code component/popup/ColorPicker} over the reference {@code HsvWindow}.
 *
 * <p>The row shows what the colour is ({@code #RRGGBB} beside a filled swatch) and a click opens
 * the picker: a saturation/value square over a hue bar, each carrying its own marker. The square
 * is the hue at full strength with a white wash across it and a black wash down it, drawn as three
 * rounded passes rather than a shader; the hue bar is six gradient segments between its two
 * rounded caps. Both markers are the reference's own - a dark disc with a white one inside it, and
 * a rounded swatch of the hue with a white ring.
 *
 * <p>Like every popup in this interface it is drawn and hit-tested in the kit's layer pass, outside
 * the window body's clip ({@link Control#drawLayer}), so a picker opened by a row near the bottom
 * of the list is not cut off by the card that holds it, and it opens above the row when there is no
 * room below ({@link #setBottomLimit}).
 *
 * <p>The interaction is the source's: the wheel does nothing, arrows step the hue and the value
 * (with shift, ten times as far), Escape closes, and a drag keeps writing through
 * {@code set} while it lasts - the picker is the editor, and the three channels behind it are the
 * storage.
 */
public final class ColorField extends Control {
    /** The picker's width in design units. */
    private static final float POPUP_WIDTH = 108.0F;
    /** Padding inside the picker's card. */
    private static final float MARGIN = 6.0F;
    private static final float SQUARE_HEIGHT = 62.0F;
    private static final float HUE_GAP = 7.0F;
    private static final float HUE_HEIGHT = 7.0F;
    /** The card's height: margins, the square and the bar - no buttons, no hex line. */
    private static final float POPUP_HEIGHT = MARGIN + SQUARE_HEIGHT + HUE_GAP + HUE_HEIGHT + MARGIN;
    /** The gap between the row and the picker. */
    private static final float WINDOW_GAP = 4.0F;
    /** The square marker: a dark disc with a white one inside it, as in the reference. */
    private static final float MARKER_OUTER = 6.5F;
    private static final float MARKER_INNER = 4.0F;
    /** The hue marker: a rounded swatch of the hue, ringed white. */
    private static final float HUE_MARKER_WIDTH = 5.0F;
    private static final float HUE_MARKER_HEIGHT = HUE_HEIGHT + 2.0F;
    /** How many gradient segments the hue bar is built from (seven stops, six spans). */
    private static final int HUE_SPANS = 6;
    /** The swatch and the hex of the row itself. */
    private static final float SWATCH = 9.0F;
    private static final float HEX_SIZE = 7.0F;

    private enum Drag { NONE, SQUARE, HUE }

    private final IntSupplier get;
    private final IntConsumer set;
    private final Transition reveal = new Transition(0.0F, 175, 110,
        Transition.Easing.EASE_OUT_SETTLE, Transition.Easing.EASE_IN_CUBIC);
    private float bottomLimit = Float.MAX_VALUE;
    private boolean open;
    /** The picker's own state while it is open: the colour a drag writes from. */
    private float hue;
    private float saturation;
    private float value;
    private Drag drag = Drag.NONE;

    public ColorField(float x, float y, float width, float height, float scale,
                      IntSupplier get, IntConsumer set) {
        super(x, y, width, height, scale);
        this.get = get;
        this.set = set;
        readColor();
    }

    public boolean isOpen() {
        return open;
    }

    /** Keeps the picker inside the panel it belongs to - the module window's own bottom edge. */
    public void setBottomLimit(float limit) {
        this.bottomLimit = limit;
    }

    @Override
    public boolean capturesInput() {
        return open && active && visible;
    }

    @Override
    public void dismiss() {
        open = false;
        drag = Drag.NONE;
        reveal.set(0.0F);
    }

    // ---- the value --------------------------------------------------------------------

    /**
     * Reads the colour the control shows into the picker's own hue/saturation/value.
     *
     * <p>A grey (or black) colour reports no hue, and the picker keeps the hue it had - that is what
     * lets a drag to the dark corner and back come out the colour it started as instead of red.
     */
    private void readColor() {
        float[] hsv = Colors.toHsv(get.getAsInt());
        if (hsv[1] > 0.0F) {
            hue = hsv[0];
        }
        saturation = hsv[1];
        value = hsv[2];
    }

    private void writeColor() {
        set.accept(Colors.hsv(hue, saturation, value));
    }

    private static float clamp01(float number) {
        return number < 0.0F ? 0.0F : (number > 1.0F ? 1.0F : number);
    }

    // ---- geometry (pure, so a test can pin the popup without a renderer) --------------

    public float popupWidth() {
        return px(POPUP_WIDTH);
    }

    public float popupHeight() {
        return px(POPUP_HEIGHT);
    }

    /** Right-aligned with the row's own control, so the picker never leaves the card's column. */
    public float popupX() {
        return right() - popupWidth();
    }

    public boolean opensBelow() {
        return bottom() + px(WINDOW_GAP) + popupHeight() <= bottomLimit;
    }

    public float popupY() {
        return opensBelow() ? bottom() + px(WINDOW_GAP) : y() - px(WINDOW_GAP) - popupHeight();
    }

    public boolean insidePopup(double mouseX, double mouseY) {
        return mouseX >= popupX() && mouseX < popupX() + popupWidth()
            && mouseY >= popupY() && mouseY < popupY() + popupHeight();
    }

    /** The colour the picker's markers are sitting on right now, as 0xRRGGBB. */
    public int pickerColor() {
        return Colors.hsv(hue, saturation, value);
    }

    public float pickerHue() {
        return hue;
    }

    public float pickerSaturation() {
        return saturation;
    }

    public float pickerValue() {
        return value;
    }

    /** Opens the picker on the colour the row currently shows. Exposed for tests and the row click. */
    public void openPicker() {
        readColor();
        open = true;
        drag = Drag.NONE;
        reveal.set(1.0F);
    }

    private float squareX() {
        return popupX() + px(MARGIN);
    }

    private float squareY() {
        return popupY() + px(MARGIN);
    }

    private float squareWidth() {
        return popupWidth() - 2.0F * px(MARGIN);
    }

    private float squareHeight() {
        return px(SQUARE_HEIGHT);
    }

    private float barY() {
        return squareY() + squareHeight() + px(HUE_GAP);
    }

    private float barHeight() {
        return px(HUE_HEIGHT);
    }

    // ---- drawing ----------------------------------------------------------------------

    @Override
    public void draw(float mouseX, float mouseY) {
        boolean hovered = active && visible && inside(mouseX, mouseY);
        int colour = Colors.opaque(get.getAsInt());
        float size = px(SWATCH);
        float text = px(HEX_SIZE);
        String hex = Colors.hex(colour);
        float textWidth = UiText.width(hex, text);
        float swatchX = right() - textWidth - px(5.0F) - size;
        Draw.rect(swatchX, centerY() - size * 0.5F, size, size, px(2.0F), colour);
        // A dark colour on the window's own dark surface needs its own edge to be a shape; an open
        // (or hovered) picker rings it in the accent, the same signal a dropdown chip gives.
        Draw.outline(swatchX, centerY() - size * 0.5F, size, size, px(2.0F), 1.0F,
            open || hovered ? Theme.accent(0.7F) : Theme.HAIRLINE);
        UiText.drawRight(hex, right() - px(4.0F), centerY(), text,
            hovered ? Theme.TEXT : Theme.DIM, false);
    }

    @Override
    public void drawLayer(float mouseX, float mouseY) {
        float shown = reveal.value();
        if (!open && shown <= 0.01F) return;
        Opacity.with(shown, this::drawPicker);
    }

    private void drawPicker() {
        float x = popupX();
        float y = popupY();
        float width = popupWidth();
        float height = popupHeight();
        Draw.bordered(x, y, width, height, px(5.0F), Theme.POPUP, Theme.POPUP_BORDER);
        drawSquare();
        drawHueBar();
    }

    /**
     * The saturation/value square: the hue at full strength, white across it to the right, black
     * down it. Three rounded passes over the same rectangle, so no pass can disagree with the
     * square's own shape.
     */
    private void drawSquare() {
        float x = squareX();
        float y = squareY();
        float width = squareWidth();
        float height = squareHeight();
        float radius = px(3.0F);
        Draw.rect(x, y, width, height, radius, 0xFF000000 | Colors.hsv(hue, 1.0F, 1.0F));
        Draw.gradientH(x, y, width, height, radius,
            0xFFFFFFFF, 0x00FFFFFF);
        Draw.gradient(x, y, width, height, radius,
            0x00000000, 0xFF000000);
        marker(x + saturation * width, y + (1.0F - value) * height);
    }

    /**
     * The hue bar: six gradient spans between two rounded caps.
     *
     * <p>The reference draws it with a shader; here it is spans of the hue ramp, and the bar's round
     * ends are the two caps - a capsule is exactly two half-capsules and the rectangle between them,
     * so the three pieces meet with nothing left over at the corners.
     */
    private void drawHueBar() {
        float x = squareX();
        float y = barY();
        float width = squareWidth();
        float height = barHeight();
        float cap = height * 0.5F;
        float inner = Math.max(1.0F, width - height);
        float span = inner / HUE_SPANS;
        for (int i = 0; i < HUE_SPANS; i++) {
            float left = i * span;
            Draw.gradientH(x + cap + left, y, span, height, 0.0F,
                0xFF000000 | Colors.hsv(i / (float) HUE_SPANS, 1.0F, 1.0F),
                0xFF000000 | Colors.hsv((i + 1) / (float) HUE_SPANS, 1.0F, 1.0F));
        }
        Draw.rectV(x, y, cap, height, cap, 0.0F, 0.0F, cap,
            0xFF000000 | Colors.hsv(0.0F, 1.0F, 1.0F));
        Draw.rectV(x + cap + inner, y, cap, height, 0.0F, cap, cap, 0.0F,
            0xFF000000 | Colors.hsv(1.0F, 1.0F, 1.0F));

        float markerWidth = px(HUE_MARKER_WIDTH);
        float markerHeight = px(HUE_MARKER_HEIGHT);
        float centerX = x + clamp01(hue) * width;
        centerX = Math.max(x + markerWidth * 0.5F, Math.min(x + width - markerWidth * 0.5F, centerX));
        float markerY = y + height * 0.5F - markerHeight * 0.5F;
        Draw.rect(centerX - markerWidth * 0.5F, markerY, markerWidth, markerHeight, px(2.0F), 0xFFFFFFFF);
        Draw.rect(centerX - markerWidth * 0.5F + 1.0F, markerY + 1.0F, markerWidth - 2.0F,
            markerHeight - 2.0F, px(1.5F), 0xFF000000 | Colors.hsv(hue, 1.0F, 1.0F));
    }

    /** The reference's marker: a dark disc with a white one inside it. */
    private void marker(float centerX, float centerY) {
        float outer = px(MARKER_OUTER);
        float inner = px(MARKER_INNER);
        Draw.circle(centerX, centerY, outer * 0.5F, 0xFF101010);
        Draw.circle(centerX, centerY, inner * 0.5F, 0xFFFFFFFF);
    }

    // ---- input ------------------------------------------------------------------------

    /** Moves the picker to the point under the pointer, for the region a drag started in. */
    private void apply(double mouseX, double mouseY) {
        if (drag == Drag.SQUARE) {
            saturation = clamp01((float) ((mouseX - squareX()) / squareWidth()));
            value = 1.0F - clamp01((float) ((mouseY - squareY()) / squareHeight()));
        } else if (drag == Drag.HUE) {
            hue = clamp01((float) ((mouseX - squareX()) / squareWidth()));
        } else {
            return;
        }
        writeColor();
    }

    private void startDrag(double mouseX, double mouseY) {
        float squareY = squareY();
        float barY = barY();
        if (mouseY >= squareY && mouseY < squareY + squareHeight()) {
            drag = Drag.SQUARE;
        } else if (mouseY >= barY - px(3.0F) && mouseY < barY + barHeight() + px(3.0F)) {
            drag = Drag.HUE;
        } else {
            drag = Drag.NONE;
        }
        apply(mouseX, mouseY);
    }

    @Override
    public boolean click(float mouseX, float mouseY, int button) {
        if (!active || !visible) return false;
        if (open) {
            if (insidePopup(mouseX, mouseY)) {
                startDrag(mouseX, mouseY);
                return true;
            }
            // A click anywhere else closes the picker; the row answers for a click on itself, so the
            // same gesture does not reopen it.
            dismiss();
            return inside(mouseX, mouseY);
        }
        if (button == 0 && inside(mouseX, mouseY)) {
            openPicker();
            return true;
        }
        return false;
    }

    @Override
    public boolean drag(float mouseX, float mouseY) {
        if (!open || drag == Drag.NONE) return false;
        apply(mouseX, mouseY);
        // The same throttled tick a slider gives: one cue per stretch of drag, not one per pixel.
        GuiSounds.sliderTick();
        return true;
    }

    @Override
    public boolean release() {
        if (drag == Drag.NONE) return false;
        drag = Drag.NONE;
        return true;
    }

    /**
     * An open picker owns the keyboard: Escape closes it and the arrows step hue and value, ten
     * times as far with shift. Any other key is swallowed, so nothing under the popup can act
     * while it is up - the rule the dropdown's own open list follows.
     */
    @Override
    public boolean key(int keyCode, int modifiers) {
        if (!open) return false;
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            dismiss();
            return true;
        }
        float step = (modifiers & GLFW.GLFW_MOD_SHIFT) != 0 ? 0.1F : 0.02F;
        if (keyCode == GLFW.GLFW_KEY_LEFT) {
            hue = (hue - step + 1.0F) % 1.0F;
        } else if (keyCode == GLFW.GLFW_KEY_RIGHT) {
            hue = (hue + step) % 1.0F;
        } else if (keyCode == GLFW.GLFW_KEY_UP) {
            value = clamp01(value + step);
        } else if (keyCode == GLFW.GLFW_KEY_DOWN) {
            value = clamp01(value - step);
        } else {
            return true;
        }
        writeColor();
        GuiSounds.sliderTick();
        return true;
    }
}
