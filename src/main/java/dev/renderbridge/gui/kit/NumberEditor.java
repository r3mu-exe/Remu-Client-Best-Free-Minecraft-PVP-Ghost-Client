package dev.renderbridge.gui.kit;

import net.minecraft.client.MinecraftClient;
import org.lwjgl.glfw.GLFW;

import java.util.function.DoubleConsumer;

/** The editing state shared by the three slider renderers. */
public final class NumberEditor {
    private static final int MAX_LENGTH = 24;
    private Object owner;
    private DoubleConsumer setter;
    private String value = "";
    private int cursor;
    private boolean selected;
    private boolean invalid;
    private long lastEdit;

    public void start(Object owner, String value, DoubleConsumer setter) {
        this.owner = owner;
        this.setter = setter;
        this.value = value;
        cursor = value.length();
        selected = true;
        changed();
    }

    public boolean active() { return setter != null; }
    public boolean owns(Object owner) { return active() && this.owner == owner; }
    public String text() { return value; }
    public String beforeCursor() { return value.substring(0, cursor); }
    public boolean selected() { return selected; }
    public boolean invalid() { return invalid; }
    public boolean showCaret() {
        return active() && !selected && ((System.nanoTime() - lastEdit) / 500_000_000L) % 2 == 0;
    }

    public boolean commit() {
        if (!active()) return false;
        double number;
        try {
            number = Double.parseDouble(value);
        } catch (NumberFormatException ignored) {
            invalid = true;
            return false;
        }
        if (!Double.isFinite(number)) {
            invalid = true;
            return false;
        }
        setter.accept(number);
        cancel();
        return true;
    }

    public void cancel() {
        owner = null;
        setter = null;
        invalid = false;
    }

    /** A click away applies a valid value and discards an unfinished value. */
    public void blur() {
        if (active() && !commit()) cancel();
    }

    public boolean key(int key, int modifiers) {
        if (!active()) return false;
        if (key == GLFW.GLFW_KEY_A && (modifiers & GLFW.GLFW_MOD_CONTROL) != 0) {
            selected = true;
            changed();
            return true;
        }
        if (key == GLFW.GLFW_KEY_V && (modifiers & GLFW.GLFW_MOD_CONTROL) != 0) {
            var client = MinecraftClient.getInstance();
            if (client != null) type(client.keyboard.getClipboard().strip());
            return true;
        }
        switch (key) {
            case GLFW.GLFW_KEY_ESCAPE -> cancel();
            case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER -> commit();
            case GLFW.GLFW_KEY_BACKSPACE, GLFW.GLFW_KEY_DELETE -> {
                if (selected) replace(0, value.length(), "");
                else if (key == GLFW.GLFW_KEY_BACKSPACE && cursor > 0) replace(cursor - 1, cursor, "");
                else if (key == GLFW.GLFW_KEY_DELETE && cursor < value.length()) replace(cursor, cursor + 1, "");
            }
            case GLFW.GLFW_KEY_LEFT -> move(selected ? 0 : Math.max(0, cursor - 1));
            case GLFW.GLFW_KEY_RIGHT -> move(selected ? value.length() : Math.min(value.length(), cursor + 1));
            case GLFW.GLFW_KEY_HOME -> move(0);
            case GLFW.GLFW_KEY_END -> move(value.length());
        }
        return true;
    }

    public boolean type(String text) {
        if (!active()) return false;
        int start = selected ? 0 : cursor;
        int end = selected ? value.length() : cursor;
        String next = value.substring(0, start) + text + value.substring(end);
        if (next.length() <= MAX_LENGTH && next.matches("-?[0-9]*\\.?[0-9]*")) replace(start, end, text);
        return true;
    }

    private void replace(int start, int end, String replacement) {
        value = value.substring(0, start) + replacement + value.substring(end);
        move(start + replacement.length());
    }

    private void move(int position) {
        cursor = position;
        selected = false;
        changed();
    }

    private void changed() {
        invalid = false;
        lastEdit = System.nanoTime();
    }
}
