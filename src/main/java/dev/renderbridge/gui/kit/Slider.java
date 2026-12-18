package dev.renderbridge.gui.kit;

import dev.renderbridge.gui.GuiSounds;
import dev.renderbridge.render.nanovg.Renderer;

import java.util.function.DoubleConsumer;
import java.util.function.DoubleSupplier;


/**
 * The slider of the interface — adin's {@code component/Slider}.
 *
 * <p>Two behaviours are worth keeping from the source. Values animate: a knob eases to its new
 * position in 120 ms unless it is the knob being dragged, which is what stops a keyboard or
 * config change from snapping. Each slider reserves room for its own readout so a wide signed
 * range doesn't shorten the other controls.
 */
public class Slider extends Control {
    private static final String RANGE_SEPARATOR = " – ";
    private static final float VALUE_GAP = 8.0F;
    private static final float VALUE_INSET = 4.0F;
    private final DoubleSupplier min;
    private final DoubleSupplier max;
    private final DoubleSupplier[] gets;
    private final DoubleConsumer[] sets;
    /** The setting's own step, so the value is shown at the precision it really has. */
    private final DoubleSupplier increment;
    private final Transition[] positions;
    private double measuredMin = Double.NaN;
    private double measuredMax = Double.NaN;
    private int measuredDecimals = -1;
    private boolean usedFontMetrics;
    private float measuredValueWidth;
    private float knobWidth;
    private int knob;
    private boolean dragging;
    private final NumberEditor editor = new NumberEditor();
    private int editedEndpoint;

    public Slider(float x, float y, float width, float height, float scale, DoubleSupplier min, DoubleSupplier max,
                  DoubleSupplier[] gets, DoubleConsumer[] sets, DoubleSupplier increment) {
        super(x, y, width, height, scale);
        this.min = min;
        this.max = max;
        this.gets = gets;
        this.sets = sets;
        this.increment = increment;
        this.positions = new Transition[gets.length];
        for (int i = 0; i < gets.length; i++) {
            this.positions[i] = new Transition((float) gets[i].getAsDouble(), 120);
        }
    }

    public static Slider single(float x, float y, float width, float height, float scale,
                                DoubleSupplier min, DoubleSupplier max, DoubleSupplier get, DoubleConsumer set,
                                DoubleSupplier increment) {
        return new Slider(x, y, width, height, scale, min, max,
            new DoubleSupplier[]{get}, new DoubleConsumer[]{set}, increment);
    }

    public static Slider range(float x, float y, float width, float height, float scale,
                               DoubleSupplier min, DoubleSupplier max,
                               DoubleSupplier lowGet, DoubleConsumer lowSet,
                               DoubleSupplier highGet, DoubleConsumer highSet,
                               DoubleSupplier increment) {
        return new Slider(x, y, width, height, scale, min, max,
            new DoubleSupplier[]{lowGet, highGet}, new DoubleConsumer[]{lowSet, highSet}, increment);
    }

    /** The step this slider's setting moves in, or 0 when it declares none. */
    private double increment() {
        if (increment == null) return 0.0;
        double value = increment.getAsDouble();
        return value > 0.0 ? value : 0.0;
    }

    private double min() {
        return min.getAsDouble();
    }

    private double max() {
        return max.getAsDouble();
    }

    private boolean ranged() {
        return gets.length == 2;
    }

    private double value(int index) {
        return gets[index].getAsDouble();
    }

    private float knobWidth() {
        if (knobWidth <= 0.0F) knobWidth = px(10.0F);
        return knobWidth;
    }

    /** The width the value text of this slider needs. */
    public float naturalValueWidth() {
        double minimum = min();
        double maximum = max();
        int decimals = decimalsFor(increment());
        boolean canMeasure = Renderer.isInFrame();
        if (minimum == measuredMin && maximum == measuredMax && decimals == measuredDecimals
            && (usedFontMetrics || !canMeasure)) return measuredValueWidth;

        measuredMin = minimum;
        measuredMax = maximum;
        measuredDecimals = decimals;
        usedFontMetrics = canMeasure;
        float size = px(7.0F);
        // Bounds can look narrower than intermediate values: "-1" and "0" omit the
        // hundredths that a value such as "-0.14" needs. Reserve full precision here.
        String pattern = "%." + decimals + "f";
        String low = String.format(java.util.Locale.ROOT, pattern, minimum);
        String high = String.format(java.util.Locale.ROOT, pattern, maximum);
        float endpoint = Math.max(readoutWidth(low, size), readoutWidth(high, size));
        float textWidth = ranged() ? endpoint * 2 + readoutWidth(RANGE_SEPARATOR, size) : endpoint;
        measuredValueWidth = Math.max(px(18.0F), textWidth + px(VALUE_GAP + VALUE_INSET));
        return measuredValueWidth;
    }

    private static float readoutWidth(String value, float size) {
        // Leave room for alternate digits in proportional fonts and for the unrendered
        // layout a screen needs before its first NanoVG frame.
        return Math.max(UiText.width(value, size), value.length() * size * 0.62F);
    }
    float trackWidth() {
        return Math.max(0.0F, width - naturalValueWidth());
    }

    private float travel() {
        return Math.max(0.0F, trackWidth() - knobWidth());
    }

    private float knobX(double value) {
        double span = max() - min();
        float fraction = span <= 0.0 ? 0.0F : (float) ((value - min()) / span);
        return x + travel() * clamp01(fraction);
    }

    private String text() {
        double step = increment();
        return ranged() ? format(value(0), step) + RANGE_SEPARATOR + format(value(1), step) : format(value(0), step);
    }

    @Override
    public void draw(float mouseX, float mouseY) {
        for (int i = 0; i < positions.length; i++) {
            if (dragging && knob == i) {
                positions[i].snap((float) value(i));
            } else {
                positions[i].set((float) value(i));
            }
        }

        float trackHeight = px(3.0F);
        float trackY = centerY() - trackHeight * 0.5F;
        float knobHeight = px(6.0F);
        float trackWidth = trackWidth();
        float from = ranged() ? knobX(positions[0].value()) + knobWidth() * 0.5F : x;
        float to = knobX(positions[positions.length - 1].value()) + knobWidth() * 0.5F;

        Draw.rect(x, trackY, trackWidth, trackHeight, trackHeight * 0.5F, Theme.CONTROL);
        if (to > from) {
            // The shared control gradient (see Draw.controlWash): the same band an enabled module
            // row and an on toggle carry, so a slider cannot look like a different product. The
            // earlier flat fill started on the ramp's orange stop, the "yellow" on every slider.
            Draw.sliderFill(from, trackY, to - from, trackHeight, trackHeight * 0.5F, 1.0F);
        }
        for (Transition position : positions) {
            if (trackWidth < knobWidth()) break;
            Draw.rect(knobX(position.value()), centerY() - knobHeight * 0.5F, knobWidth(), knobHeight,
                px(2.0F), 0xFF000000 | Theme.ACCENT);
            // The inner face is the accent's contrast-derived foreground, never a literal light
            // dot: a fixed near-white knob is invisible on the light palette's track.
            Draw.rect(knobX(position.value()) + 1.0F, centerY() - knobHeight * 0.5F + 1.0F,
                knobWidth() - 2.0F, knobHeight - 2.0F, px(1.5F), 0xFF000000 | Theme.ON_ACCENT);
        }

        float readoutX = x + trackWidth + px(VALUE_GAP);
        Clip.with(readoutX, y, right() - readoutX, height, this::drawReadout);
    }

    private void drawReadout() {
        float font = px(7f);
        float right = right() - px(VALUE_INSET);
        if (!editor.active()) {
            UiText.drawRight(text(), right, centerY(), font, Theme.TEXT, false);
            return;
        }
        String prefix = ranged() && editedEndpoint == 1 ? format(value(0), increment()) + RANGE_SEPARATOR : "";
        String suffix = ranged() && editedEndpoint == 0 ? RANGE_SEPARATOR + format(value(1), increment()) : "";
        String readout = prefix + editor.text() + suffix;
        float editX = right - UiText.width(readout, font) + UiText.width(prefix, font);
        float editWidth = UiText.width(editor.text(), font);
        int fill = editor.invalid() ? Colors.withAlpha(0xFFFF5555, 0.55f) : editor.selected() ? Theme.ACCENT : Theme.CONTROL;
        Draw.rect(editX - 1, centerY() - px(5f), Math.max(px(4f), editWidth + 2), px(10f), px(2f), fill);
        UiText.drawRight(readout, right, centerY(), font, Theme.TEXT, false);
        if (editor.showCaret()) {
            float caret = editX + UiText.width(editor.beforeCursor(), font);
            Draw.rect(caret, centerY() - px(4f), 1f, px(8f), 0, Theme.TEXT);
        }
    }

    private double valueAt(double mouseX) {
        float distance = travel();
        if (distance <= 0.0F) return min();
        float fraction = (float) ((mouseX - x - knobWidth() * 0.5F) / distance);
        return min() + clamp01(fraction) * (max() - min());
    }

    private void move(double value) {
        double low = min();
        double high = max();
        value = Math.max(low, Math.min(value, high));
        if (!ranged()) {
            sets[0].accept(value);
            return;
        }
        int first = knob == 0 ? 0 : 1;
        int second = 1 - first;
        if ((first == 0 && value > value(1)) || (first == 1 && value < value(0))) {
            sets[second].accept(value);
            sets[first].accept(value(second));
            knob = second;
        } else {
            sets[first].accept(value);
        }
    }

    @Override
    public boolean click(float mouseX, float mouseY, int button) {
        return click(mouseX, mouseY, button, false);
    }

    public boolean click(float mouseX, float mouseY, int button, boolean doubled) {
        if (button != 0 || !inside(mouseX, mouseY)) {
            editor.blur();
            return false;
        }
        if (mouseX >= x + trackWidth()) {
            if (doubled) {
                editor.blur();
                String upper = ranged() ? format(value(1), increment()) : "";
                float upperStart = right() - px(VALUE_INSET) - UiText.width(upper, px(7f));
                editedEndpoint = ranged() && mouseX >= upperStart - px(2f) ? 1 : 0;
                int index = editedEndpoint;
                editor.start(this, format(value(index), increment()), sets[index]);
            }
            return editor.active();
        }
        editor.blur();
        if (travel() <= 0.0F) return false;
        double value = valueAt(mouseX);
        if (ranged()) {
            knob = Math.abs(value - value(1)) < Math.abs(value - value(0)) ? 1 : 0;
        }
        dragging = true;
        move(value);
        return true;
    }

    @Override
    public boolean drag(float mouseX, float mouseY) {
        if (!dragging) return false;
        move(valueAt(mouseX));
        // One cue per 90 ms of drag, not one per pixel: the throttled tick is what a moving
        // slider has always sounded like here.
        GuiSounds.sliderTick();
        return true;
    }

    @Override
    public boolean release() {
        if (!dragging) return false;
        dragging = false;
        return true;
    }

    @Override
    public boolean key(int keyCode, int modifiers) {
        if (!active) return false;
        if (editor.key(keyCode, modifiers)) return true;
        if (ranged() && (keyCode == org.lwjgl.glfw.GLFW.GLFW_KEY_UP || keyCode == org.lwjgl.glfw.GLFW.GLFW_KEY_DOWN)) {
            knob = 1 - knob;
            return true;
        }
        if (keyCode == org.lwjgl.glfw.GLFW.GLFW_KEY_LEFT || keyCode == org.lwjgl.glfw.GLFW.GLFW_KEY_RIGHT) {
            boolean shift = (modifiers & org.lwjgl.glfw.GLFW.GLFW_MOD_SHIFT) != 0;
            double step = (max() - min()) / 100.0;
            if (step <= 0.0) step = 1.0;
            double amount = (keyCode == org.lwjgl.glfw.GLFW.GLFW_KEY_RIGHT ? 1.0 : -1.0) * step * (shift ? 10.0 : 1.0);
            move(value(knob) + amount);
            GuiSounds.sliderTick();
            return true;
        }
        return false;
    }

    @Override public boolean capturesInput() { return editor.active(); }
    @Override public boolean typed(char value) { return editor.type(Character.toString(value)); }
    @Override public void dismiss() { editor.cancel(); dragging = false; }

    /** The value as it is shown in the slider's own column, at one decimal (the old display). */
    public static String format(double value) {
        return format(value, 0.0);
    }

    /**
     * The value as it is shown in the slider's own column, at the precision the setting's own
     * <b>step</b> needs.
     *
     * <p>Reported as "sliders 0.85 nahi rakh para, direct 9 se shuro hora 1 pe khatam hora": the
     * Attack category's delay slider runs 0.85..1.00 in steps of 0.01, and this printed every
     * value with one decimal - so 0.85 was shown as "0.9" and the value looked impossible to set.
     * The step now decides the decimals (1 -> none, 0.1 -> one, 0.05 -> two, 0.01 -> two), which
     * is what makes every slider in the module window readable at the precision it stores.
     */
    public static String format(double value, double step) {
        int decimals = decimalsFor(step);
        if (decimals <= 0 || Math.abs(value - Math.rint(value)) < 1.0e-6 * Math.max(1.0, Math.abs(value))) {
            return String.valueOf((long) Math.rint(value));
        }
        return String.format(java.util.Locale.ROOT, "%." + decimals + "f", value);
    }

    /**
     * How many decimals a step needs: 1 -> 0, 0.5 and 0.1 -> 1, 0.05 and 0.01 -> 2, 0.001 -> 3.
     *
     * <p>An unknown step (0) keeps the one-decimal display the interface has always used.
     */
    static int decimalsFor(double step) {
        if (!(step > 0.0)) return 1;
        if (step >= 1.0) return 0;
        int decimals = 0;
        double remaining = step;
        while (remaining < 0.999 && decimals < 3) {
            remaining *= 10.0;
            decimals++;
        }
        return decimals;
    }

    private static float clamp01(float value) {
        return value < 0.0F ? 0.0F : (value > 1.0F ? 1.0F : value);
    }
}
