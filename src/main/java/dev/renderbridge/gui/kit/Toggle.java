package dev.renderbridge.gui.kit;

import dev.renderbridge.gui.GuiSounds;

import java.util.function.BooleanSupplier;
import java.util.function.Consumer;


/**
 * The pill toggle of the interface — adin's {@code component/Bool}, renamed for readability.
 *
 * <p>The knob's trick is the source's: while it travels, the knob stretches along its
 * direction of motion and thins across it, so a 6-unit switch still reads as a switch at
 * small sizes. The on state is filled with the brand's orange → rose wash band - the one
 * control in the interface that carries the gradient.
 */
public final class Toggle extends Control {
    private static final float STRETCH = 0.28F;

    private final BooleanSupplier get;
    private final Consumer<Boolean> set;
    private final Transition thumb;

    public Toggle(float x, float y, float width, float height, float scale,
                  BooleanSupplier get, Consumer<Boolean> set) {
        super(x, y, width, height, scale);
        this.get = get;
        this.set = set;
        this.thumb = new Transition(get.getAsBoolean() ? 1.0F : 0.0F, 170, 170,
            Transition.Easing.EASE_OUT_SETTLE, Transition.Easing.EASE_OUT_CUBIC);
    }

    public boolean isOn() {
        return get.getAsBoolean();
    }

    @Override
    public void draw(float mouseX, float mouseY) {
        thumb.set(get.getAsBoolean() ? 1.0F : 0.0F);
        float on = clamp01(thumb.value());
        float radius = height * 0.5F;

        Draw.rect(x, y, width, height, radius, Colors.lerp(Theme.TOGGLE_OFF_BORDER, 0xFF000000 | Theme.ACCENT, on));
        Draw.rect(x + 1.0F, y + 1.0F, width - 2.0F, height - 2.0F, Math.max(0.0F, radius - 1.0F),
            Colors.lerp(Theme.TOGGLE_OFF, 0xFF000000 | Theme.ACCENT, on));
        // The on track is the only control that carries the brand ramp: everything else stays
        // one flat accent, which is what keeps the interface from reading as over-themed.
        if (on > 0.01F) {
            Draw.toggleOn(x + 1.0F, y + 1.0F, width - 2.0F, height - 2.0F, Math.max(0.0F, radius - 1.0F), on);
        }

        float inset = Math.max(1.0F, Math.round(height / 6.0F));
        float size = Math.max(1.0F, height - 2.0F * inset);
        float stretch = 1.0F + STRETCH * thumb.flight();
        float wide = Math.max(1.0F, size * stretch);
        float tall = Math.max(1.0F, size / stretch);
        float travel = width - 2.0F * inset - size;
        float knobX = x + inset + travel * on - (wide - size) * 0.5F;
        float limit = right() - inset - wide;
        // The on-knob is the accent's own contrast-derived foreground, never a literal near-white:
        // a fixed light knob is what left the light palette with a white dot on a white track.
        Draw.rect(Math.max(x + inset, Math.min(knobX, limit)), y + inset + (size - tall) * 0.5F,
            wide, tall, tall * 0.5F, Colors.lerp(Theme.THUMB_OFF, 0xFF000000 | Theme.ON_ACCENT, on));
    }

    @Override
    public boolean click(float mouseX, float mouseY, int button) {
        if (button != 0 || !inside(mouseX, mouseY)) return false;
        set.accept(!get.getAsBoolean());
        return true;
    }

    /**
     * A toggle cues with the value it just took, not with the generic click - which is what the
     * backup's {@code playToggle(enabled)} did, and the two voices are why turning one on and off
     * sounds different.
     */
    @Override
    public void cueClick() {
        GuiSounds.toggle(get.getAsBoolean());
    }

    private static float clamp01(float value) {
        return value < 0.0F ? 0.0F : (value > 1.0F ? 1.0F : value);
    }
}
