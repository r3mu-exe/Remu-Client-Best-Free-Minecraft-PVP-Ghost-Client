package dev.renderbridge.gui.kit;

import java.util.function.IntConsumer;
import java.util.function.IntSupplier;


/**
 * A row of mutually exclusive options — adin's {@code component/Segmented}.
 *
 * <p>The highlight does not jump between slots: it travels, and while it travels it widens,
 * the same trick the toggle's knob uses. Each segment can carry an icon, a label, or both.
 */
public final class Segmented extends Control {
    private static final float STRETCH = 0.18F;

    /** One option: an optional icon and an optional label. */
    public record Segment(Icons icon, CharSequence label) {
        public static Segment of(CharSequence label) {
            return new Segment(null, label);
        }

        public static Segment of(Icons icon) {
            return new Segment(icon, null);
        }

        public static Segment of(Icons icon, CharSequence label) {
            return new Segment(icon, label);
        }
    }

    private final Segment[] segments;
    private final IntSupplier get;
    private final IntConsumer set;
    private final Transition highlight;

    public Segmented(float x, float y, float width, float height, float scale,
                     Segment[] segments, IntSupplier get, IntConsumer set) {
        super(x, y, width, height, scale);
        this.segments = segments;
        this.get = get;
        this.set = set;
        this.highlight = new Transition(get.getAsInt(), 190, Transition.Easing.EASE_OUT_EXPO);
    }

    private float segmentWidth() {
        return width / segments.length;
    }

    @Override
    public void draw(float mouseX, float mouseY) {
        int selected = Math.max(0, Math.min(get.getAsInt(), segments.length - 1));
        highlight.set(selected);
        float segment = segmentWidth();

        Draw.rect(x, y, width, height, px(4.0F), Theme.CONTROL);
        float index = Math.max(0.0F, Math.min(highlight.value(), segments.length - 1.0F));
        float wide = segment * (1.0F + STRETCH * highlight.flight());
        float slot = Math.max(x, Math.min(x + segment * index - (wide - segment) * 0.5F, right() - wide));
        Draw.rect(slot, y, wide, height, px(4.0F), Theme.CONTROL_ACTIVE);

        for (int i = 0; i < segments.length; i++) {
            Segment item = segments[i];
            float size = px(7.0F);
            float iconSize = px(8.0F);
            float iconSpan = item.icon() != null ? px(11.0F) : 0.0F;
            CharSequence label = item.label() == null
                ? null
                : UiText.fit(item.label(), segment - px(6.0F) - iconSpan, size);
            float contentWidth = iconSpan + (label == null ? 0.0F : UiText.width(label, size));
            float itemX = x + segment * i + (segment - contentWidth) * 0.5F;
            if (item.icon() != null) {
                boolean overSlot = x + segment * (i + 0.5F) >= slot && x + segment * (i + 0.5F) <= slot + wide;
                Draw.icon(item.icon(), itemX, centerY() - iconSize * 0.5F, iconSize,
                    selected == i ? 0xFF000000 | Theme.ACCENT : (overSlot ? Theme.TEXT : Theme.DIM));
                itemX += iconSpan;
            }
            if (label != null) {
                UiText.drawCenteredY(label, itemX, centerY(), size, selected == i ? Theme.TEXT : Theme.DIM, false);
            }
        }
    }

    @Override
    public boolean click(float mouseX, float mouseY, int button) {
        if (button != 0 || !inside(mouseX, mouseY)) return false;
        set.accept(Math.max(0, Math.min((int) ((mouseX - x) / segmentWidth()), segments.length - 1)));
        return true;
    }

    @Override
    public boolean key(int keyCode, int modifiers) {
        if (!active) return false;
        int selected = get.getAsInt();
        if (keyCode == org.lwjgl.glfw.GLFW.GLFW_KEY_LEFT) {
            set.accept(Math.max(0, selected - 1));
        } else if (keyCode == org.lwjgl.glfw.GLFW.GLFW_KEY_RIGHT) {
            set.accept(Math.min(segments.length - 1, selected + 1));
        } else {
            return false;
        }
        return true;
    }
}
