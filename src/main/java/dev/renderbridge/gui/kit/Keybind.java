package dev.renderbridge.gui.kit;

import java.util.function.IntConsumer;
import java.util.function.IntSupplier;

import dev.renderbridge.gui.GuiText;
import dev.renderbridge.util.KeyUtils;
import org.lwjgl.glfw.GLFW;

/**
 * The key-bind chip — adin's {@code component/Keybind}.
 *
 * <p>Clicking starts a capture: the chip turns into a blinking "…", the next key (or mouse
 * button, offered by the screen through {@link #captureMouse}) becomes the bind, and Escape,
 * Backspace or Delete clears it. The old sidebar screen had the same behaviour with an
 * ad-hoc field, so nothing here changes what a bind means - only how it is drawn.
 *
 * <p>Clearing is <b>not</b> optional. adin's chip had a {@code clearable} switch and the sidebar
 * used it on two of its chips - the module window's keybind and the settings menu's open-key chip
 * - so pressing Escape on a listening chip did nothing at all, which is the user's "new gui me
 * keybind hat nahi ri hai, jo rakhra hu esc press karra toh nahi hatri". Nothing in the client
 * needs to be unable to clear a bind, and the last chip that was would be the one the user is
 * looking at: clearing the interface's own open key falls back to Right Shift in
 * {@code FeatureRegistry}, so not even that one can lock a user out.
 */
public final class Keybind extends Control {
    private final IntSupplier get;
    private final IntConsumer set;
    private final Transition listening = new Transition(0.0F, 120);
    private boolean capturing;

    public Keybind(float x, float y, float width, float height, float scale,
                   IntSupplier get, IntConsumer set) {
        super(x, y, width, height, scale);
        this.get = get;
        this.set = set;
    }

    public boolean capturing() {
        return capturing && active && visible;
    }

    @Override
    public boolean capturesInput() {
        return capturing();
    }

    @Override
    public void dismiss() {
        capturing = false;
    }

    /**
     * Consumes a mouse button as the bind while capturing.
     *
     * <p>The button is stored as its <b>raw GLFW code</b> (0 = LMB, 1 = RMB, 2 = MMB), which is the
     * code the whole client matches against: {@code KeyUtils.getKey} names the mouse buttons by it,
     * {@code KeyUtils.isKeyPressed} reads the mouse when the code is in that range, and the panels
     * screen's own capture stores the same code. This chip used to keep adin's {@code -100} offset
     * instead, so binding the right mouse button wrote -99: the chip fell through to "None" and the
     * module never saw the button - the "new gui me keybind rmb nahi rakh para" report.
     */
    public boolean captureMouse(int button) {
        if (!capturing()) return false;
        set.accept(button);
        capturing = false;
        return true;
    }

    private CharSequence display() {
        if (capturing) {
            int dots = 1 + (int) (System.nanoTime() / 350_000_000L % 3L);
            return "...".substring(0, dots);
        }
        // Never null: an unnameable code draws as "None". A null label used to reach the text
        // renderer and throw inside the frame that was drawing the row.
        CharSequence name = KeyUtils.getKey(get.getAsInt());
        return name == null ? GuiText.NONE : name;
    }

    @Override
    public void draw(float mouseX, float mouseY) {
        listening.set(capturing ? 1.0F : 0.0F);
        float amount = listening.value();
        Draw.rect(x, y, width, height, px(3.0F), Colors.lerp(Theme.FIELD, Theme.CONTROL_ACTIVE, amount));
        Draw.outline(x, y, width, height, px(3.0F), 1.0F,
            Colors.lerp(Theme.HAIRLINE, Theme.accent(0.95F), amount));
        CharSequence label = display();
        float size = px(7.0F);
        int color = Colors.lerp(Theme.TEXT, 0xFF000000 | Theme.ACCENT, amount);
        UiText.drawIn(label, x, y, width, height, size, color, false);
    }

    @Override
    public boolean click(float mouseX, float mouseY, int button) {
        if (button != 0 || !active || !inside(mouseX, mouseY)) return false;
        capturing = true;
        return true;
    }

    @Override
    public boolean key(int keyCode, int modifiers) {
        if (!capturing) return false;
        boolean clear = keyCode == GLFW.GLFW_KEY_ESCAPE
            || keyCode == GLFW.GLFW_KEY_BACKSPACE
            || keyCode == GLFW.GLFW_KEY_DELETE;
        if (!clear) {
            set.accept(keyCode);
        } else {
            // -1 is the code every part of the client reads as "no bind": KeyUtils names it
            // "None", FeatureRegistry ignores codes below zero, and the registry falls back to
            // its own default for the interface's open key.
            set.accept(-1);
        }
        capturing = false;
        return true;
    }
}
