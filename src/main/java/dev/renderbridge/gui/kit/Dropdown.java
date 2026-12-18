package dev.renderbridge.gui.kit;

import java.util.function.IntConsumer;
import java.util.function.IntSupplier;

import org.lwjgl.glfw.GLFW;

/**
 * A value chip that opens a list of choices — adin's {@code component/popup/Dropdown}.
 *
 * <p>The list opens below the chip, or above it when there is no room, and every option
 * fades in on its own short transition so a long mode list unfolds instead of appearing. The
 * chevron rotates with the open state, arrows and Enter drive it from the keyboard, and a
 * list taller than the overlay scrolls.
 */
public final class Dropdown extends Control {
    private static final float OPTION_HEIGHT = 15.0F;
    private static final float OPTION_MIN_ZOOM = 0.9F;

    private final CharSequence[] options;
    private final IntSupplier get;
    private final IntConsumer set;
    private final Transition[] checks;
    private final Transition[] reveals;
    private final Transition reveal = new Transition(0.0F, 175, 110,
        Transition.Easing.EASE_OUT_SETTLE, Transition.Easing.EASE_IN_CUBIC);
    private final Transition chevron = new Transition(0.0F, 150);
    private boolean open;
    private boolean synced;
    private float bottomLimit = Float.MAX_VALUE;
    private float scroll;
    private int highlighted;

    public Dropdown(float x, float y, float width, float height, float scale,
                    CharSequence[] options, IntSupplier get, IntConsumer set) {
        super(x, y, width, height, scale);
        this.options = options;
        this.get = get;
        this.set = set;
        this.checks = new Transition[options.length];
        this.reveals = new Transition[options.length];
        for (int i = 0; i < options.length; i++) {
            checks[i] = new Transition(0.0F, 120);
            reveals[i] = new Transition(1.0F, 150);
        }
    }

    public boolean isOpen() {
        return open;
    }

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
        reveal.set(0.0F);
    }

    private int selected() {
        int value = get.getAsInt();
        return value < 0 || value >= options.length ? 0 : value;
    }

    private CharSequence valueText() {
        return options.length == 0 ? "" : options[selected()];
    }

    // ---- the chip ---------------------------------------------------------------------

    @Override
    public void draw(float mouseX, float mouseY) {
        boolean hovered = active && visible && inside(mouseX, mouseY);
        chevron.set(open ? 1.0F : 0.0F);
        Draw.rect(x, y, width, height, px(4.0F), hovered ? Theme.CONTROL_ACTIVE : Theme.FIELD);
        Draw.outline(x, y, width, height, px(4.0F), 1.0F,
            open ? Theme.accent(0.7F) : Theme.HAIRLINE);

        float iconSize = px(8.0F);
        Draw.icon(Icons.CHEVRON, right() - px(8.0F) - iconSize, centerY() - iconSize * 0.5F, iconSize,
            Theme.DIM);

        CharSequence value = UiText.fit(valueText(), width - px(22.0F), px(7.0F));
        UiText.drawCenteredY(value, x + px(7.0F), centerY(), px(7.0F), Theme.TEXT, false);
    }

    // ---- the list ---------------------------------------------------------------------

    private float optionHeight() {
        return px(OPTION_HEIGHT);
    }

    private float listHeight() {
        float natural = px(4.0F) + optionHeight() * options.length;
        float available = bottomLimit - y - height - px(4.0F);
        return Math.max(optionHeight(), Math.min(natural, available > 0.0F ? available : natural));
    }

    private boolean opensBelow() {
        return y + height + listHeight() <= bottomLimit;
    }

    private float listY() {
        return opensBelow() ? bottom() : y - listHeight();
    }

    private float maxScroll() {
        return Math.max(0.0F, px(4.0F) + optionHeight() * options.length - listHeight());
    }

    private int optionAt(double mouseY) {
        float offset = (float) ((mouseY - listY() - px(2.0F) + scroll) / optionHeight());
        if (offset < 0.0F) return -1;
        int index = (int) offset;
        return index >= 0 && index < options.length ? index : -1;
    }

    private boolean insideList(double mouseX, double mouseY) {
        return mouseX >= x && mouseX < right() && mouseY >= listY() && mouseY < listY() + listHeight();
    }

    @Override
    public void drawLayer(float mouseX, float mouseY) {
        float shown = reveal.value();
        if (!open && shown <= 0.01F) return;

        if (!synced) {
            for (int i = 0; i < options.length; i++) checks[i].snap(i == selected() ? 1.0F : 0.0F);
            synced = true;
        } else if (open) {
            for (int i = 0; i < options.length; i++) checks[i].set(i == selected() ? 1.0F : 0.0F);
        }

        float listTop = listY();
        float height = listHeight();
        Opacity.with(shown, () -> {
            Draw.bordered(x, listTop, width, height, px(5.0F), Theme.POPUP, Theme.POPUP_BORDER);
            Clip.with(x, listTop, width, height, () -> {
                for (int i = 0; i < options.length; i++) {
                    float center = listTop + px(2.0F) + optionHeight() * (i + 0.5F) - scroll;
                    if (center < listTop - optionHeight() || center > listTop + height + optionHeight()) continue;
                    boolean hovered = insideList(mouseX, mouseY) && i == optionAt(mouseY);
                    float checked = checks[i].value();
                    if (hovered) {
                        Draw.rect(x + px(2.0F), center - optionHeight() * 0.5F + px(1.0F),
                            width - px(4.0F), optionHeight() - px(2.0F), px(3.0F), Theme.HOVER);
                    }
                    if (checked > 0.01F) {
                        float size = px(8.0F) * (0.6F + 0.4F * checked);
                        Draw.icon(Icons.CHECK, x + px(7.0F) + (px(8.0F) - size) * 0.5F,
                            center - size * 0.5F, size, Theme.accent(checked));
                    }
                    CharSequence label = UiText.fit(options[i], width - px(28.0F), px(7.0F));
                    UiText.drawCenteredY(label, x + px(20.0F), center, px(7.0F),
                        Colors.lerp(Theme.DIM, Theme.TEXT, Math.max(checked, hovered ? 0.5F : 0.0F)), false);
                }
            });
        });
    }

    // ---- input ------------------------------------------------------------------------

    private void choose(int index) {
        if (index < 0 || index >= options.length) return;
        set.accept(index);
        highlighted = index;
        dismiss();
    }

    @Override
    public boolean click(float mouseX, float mouseY, int button) {
        if (!active || !visible) return false;
        if (open) {
            if (insideList(mouseX, mouseY)) {
                choose(optionAt(mouseY));
                return true;
            }
            dismiss();
            return inside(mouseX, mouseY);
        }
        if (button == 0 && inside(mouseX, mouseY)) {
            open = true;
            highlighted = selected();
            synced = false;
            reveal.set(1.0F);
            scroll = 0.0F;
                return true;
        }
        return false;
    }

    @Override
    public boolean drag(float mouseX, float mouseY) {
        return open && insideList(mouseX, mouseY);
    }

    @Override
    public boolean key(int keyCode, int modifiers) {
        if (!open) return false;
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            dismiss();
            return true;
        }
        int count = options.length;
        if (count == 0) return true;
        if (keyCode == GLFW.GLFW_KEY_DOWN) {
            highlighted = (highlighted + 1) % count;
        } else if (keyCode == GLFW.GLFW_KEY_UP) {
            highlighted = (highlighted + count - 1) % count;
        } else if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
            choose(highlighted);
            return true;
        } else {
            return true;
        }
        float visible = Math.max(1.0F, listHeight() / optionHeight());
        if (highlighted < scroll / optionHeight()) {
            scroll = highlighted * optionHeight();
        } else if (highlighted >= scroll / optionHeight() + visible) {
            scroll = (highlighted - visible + 1.0F) * optionHeight();
        }
        scroll = Math.max(0.0F, Math.min(scroll, maxScroll()));
        return true;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double amount) {
        if (!open || !insideList(mouseX, mouseY)) return false;
        scroll = Math.max(0.0F, Math.min(scroll - (float) amount * optionHeight(), maxScroll()));
        return true;
    }
}
