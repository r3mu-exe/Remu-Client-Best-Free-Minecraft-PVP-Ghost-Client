package dev.renderbridge.gui.kit;

import dev.renderbridge.gui.GuiSounds;

import java.util.function.Consumer;
import java.util.function.Supplier;

import org.lwjgl.glfw.GLFW;

/**
 * The text field of the interface — adin's {@code component/TextInput}.
 *
 * <p>Click to focus, click away to blur, a blinking caret at the cursor index, Home/End and
 * the arrow keys to move it, Backspace/Delete to edit, and a value it writes straight back
 * through the consumer so the caller never has to poll it. Used for config names, share
 * codes and string settings.
 */
public final class TextInput extends Control {
    private final CharSequence placeholder;
    private final Supplier<String> get;
    private final Consumer<String> set;
    private final int maxLength;
    private int cursor = -1;
    private int blinkStart;

    public TextInput(float x, float y, float width, float height, float scale,
                     CharSequence placeholder, int maxLength, Supplier<String> get, Consumer<String> set) {
        super(x, y, width, height, scale);
        this.placeholder = placeholder;
        this.maxLength = maxLength;
        this.get = get;
        this.set = set;
    }

    public boolean focused() {
        return cursor >= 0 && active && visible;
    }

    @Override
    public boolean capturesInput() {
        return focused();
    }

    public void focus() {
        cursor = value().length();
        blinkStart = (int) (System.currentTimeMillis() / 500L);
    }

    public void blur() {
        cursor = -1;
    }

    @Override
    public void dismiss() {
        blur();
    }

    private String value() {
        String current = get.get();
        return current == null ? "" : current;
    }

    private void commit(String next) {
        if (next.length() > maxLength) next = next.substring(0, maxLength);
        set.accept(next);
        cursor = Math.max(0, Math.min(cursor < 0 ? next.length() : cursor, next.length()));
        blinkStart = (int) (System.currentTimeMillis() / 500L);
    }

    @Override
    public void draw(float mouseX, float mouseY) {
        boolean hovered = active && visible && inside(mouseX, mouseY);
        Draw.rect(x, y, width, height, px(4.0F), Colors.lerp(Theme.FIELD, Theme.CONTROL_ACTIVE, hovered ? 0.35F : 0.0F));
        Draw.outline(x, y, width, height, px(4.0F), 1.0F, focused() ? Theme.accent(0.9F) : Theme.HAIRLINE);

        String current = value();
        float size = px(7.0F);
        float inset = px(6.0F);
        boolean empty = current.isEmpty();
        CharSequence shown = empty ? placeholder : current;
        int color = empty ? Theme.MUTED : Theme.TEXT;
        float textX = x + inset;
        float available = width - inset * 2.0F;

        // Keep the caret in view instead of letting long values run off the chip.
        CharSequence fitted = empty ? UiText.fit(shown, available, size) : shown;
        if (focused() && UiText.width(fitted, size) > available) {
            float caretOffset = UiText.width(current.substring(0, Math.min(cursor, current.length())), size);
            textX -= Math.max(0.0F, caretOffset - available + size);
        }
        final float textStart = textX;
        final CharSequence line = fitted;
        Clip.with(x, y, width, height, () -> UiText.drawCenteredY(line, textStart, centerY(), size, color, false));

        if (focused() && (System.currentTimeMillis() / 500L) % 2L == 0L) {
            float caret = textX + UiText.width(current.substring(0, Math.min(cursor, current.length())), size);
            Draw.rect(Math.min(caret, right() - inset), y + px(4.0F), 1.0F, height - px(8.0F), 0.0F,
                0xFF000000 | Theme.ACCENT);
        }
    }

    @Override
    public boolean click(float mouseX, float mouseY, int button) {
        if (button != 0 || !active || !inside(mouseX, mouseY)) return false;
        focus();
        return true;
    }

    @Override
    public boolean typed(char character) {
        if (!focused() || Character.isISOControl(character)) return false;
        String current = value();
        int at = Math.max(0, Math.min(cursor, current.length()));
        commit(current.substring(0, at) + character + current.substring(at));
        cursor = at + 1;
        GuiSounds.keypress();
        return true;
    }

    @Override
    public boolean key(int keyCode, int modifiers) {
        if (!focused()) return false;
        String current = value();
        switch (keyCode) {
            case GLFW.GLFW_KEY_ESCAPE -> {
                blur();
                return true;
            }
            case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER -> {
                blur();
                return true;
            }
            case GLFW.GLFW_KEY_BACKSPACE -> {
                if (cursor > 0) commit(current.substring(0, cursor - 1) + current.substring(cursor));
                if (cursor > 0) cursor--;
                return true;
            }
            case GLFW.GLFW_KEY_DELETE -> {
                if (cursor < current.length()) commit(current.substring(0, cursor) + current.substring(cursor + 1));
                return true;
            }
            case GLFW.GLFW_KEY_LEFT -> {
                cursor = Math.max(0, cursor - 1);
                return true;
            }
            case GLFW.GLFW_KEY_RIGHT -> {
                cursor = Math.min(current.length(), cursor + 1);
                return true;
            }
            case GLFW.GLFW_KEY_HOME -> {
                cursor = 0;
                return true;
            }
            case GLFW.GLFW_KEY_END -> {
                cursor = current.length();
                return true;
            }
            case GLFW.GLFW_KEY_V -> {
                if ((modifiers & GLFW.GLFW_MOD_CONTROL) != 0) {
                    var mc = dev.renderbridge.engine.DynamicLightingEngine.mc;
                    if (mc != null) {
                        String clipboard = mc.keyboard.getClipboard();
                        if (clipboard != null && !clipboard.isEmpty()) {
                            String clean = clipboard.replaceAll("[\\p{Cntrl}]", "");
                            commit(current.substring(0, cursor) + clean + current.substring(cursor));
                            cursor = Math.min(cursor + clean.length(), maxLength);
                        }
                    }
                    return true;
                }
                return false;
            }
            default -> {
                return false;
            }
        }
    }
}
