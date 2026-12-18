package dev.renderbridge.gui.sidebar;

import java.util.List;

import dev.renderbridge.gui.kit.Control;
import dev.renderbridge.gui.kit.Slider;

/**
 * Input dispatch for a flat list of kit controls.
 *
 * <p>The port keeps controls in simple lists instead of adin's widget tree. The rules that
 * matter are the same: a control that captures input (an open dropdown, a focused field, a
 * keybind waiting for a key) is asked first, clicks go to the topmost control under the
 * cursor — hence the reverse walk — and popups and tooltips are drawn after everything else
 * so they are never covered.
 */
public final class Controls {
    private Controls() {
    }

    /** The control that captures keyboard input right now, if any. */
    public static Control focused(List<Control> controls) {
        for (Control control : controls) {
            if (control.active && control.visible && control.capturesInput()) return control;
        }
        return null;
    }

    /** Delivers a click; returns true when a control handled it. */
    public static boolean click(List<Control> controls, float mouseX, float mouseY, int button) {
        return click(controls, mouseX, mouseY, button, false);
    }

    public static boolean click(List<Control> controls, float mouseX, float mouseY, int button, boolean doubled) {
        Control captured = focused(controls);
        if (captured != null && click(captured, mouseX, mouseY, button, doubled)) {
            captured.cueClick();
            return true;
        }
        for (int i = controls.size() - 1; i >= 0; i--) {
            Control control = controls.get(i);
            if (!control.active || !control.visible || !control.inside(mouseX, mouseY)) continue;
            if (click(control, mouseX, mouseY, button, doubled)) {
                // One cue per handled click, from the control that handled it - the dispatcher is
                // the only place that has to remember, so a new control cannot be added silently
                // and stay silent.
                control.cueClick();
                return true;
            }
        }
        return false;
    }

    private static boolean click(Control control, float mouseX, float mouseY, int button, boolean doubled) {
        return control instanceof Slider slider ? slider.click(mouseX, mouseY, button, doubled)
            : control.click(mouseX, mouseY, button);
    }

    /** True when any control is under the cursor (used to keep clicks off the panel drag). */
    public static boolean overAny(List<Control> controls, float mouseX, float mouseY) {
        for (Control control : controls) {
            if (control.active && control.visible && control.inside(mouseX, mouseY)) return true;
        }
        return false;
    }

    public static boolean drag(List<Control> controls, float mouseX, float mouseY) {
        boolean handled = false;
        for (Control control : controls) {
            if (control.drag(mouseX, mouseY)) handled = true;
        }
        return handled;
    }

    public static boolean release(List<Control> controls) {
        boolean handled = false;
        for (Control control : controls) {
            if (control.release()) handled = true;
        }
        return handled;
    }

    public static boolean key(List<Control> controls, int keyCode, int modifiers) {
        Control captured = focused(controls);
        if (captured != null) return captured.key(keyCode, modifiers);
        for (int i = controls.size() - 1; i >= 0; i--) {
            Control control = controls.get(i);
            if (control.active && control.visible && control.key(keyCode, modifiers)) return true;
        }
        return false;
    }

    public static boolean typed(List<Control> controls, char character) {
        Control captured = focused(controls);
        return captured != null && captured.typed(character);
    }

    public static boolean scrolled(List<Control> controls, float mouseX, float mouseY, double amount) {
        Control captured = focused(controls);
        if (captured != null && captured.mouseScrolled(mouseX, mouseY, amount)) return true;
        for (int i = controls.size() - 1; i >= 0; i--) {
            Control control = controls.get(i);
            if (control.active && control.visible && control.inside(mouseX, mouseY)
                && control.mouseScrolled(mouseX, mouseY, amount)) return true;
        }
        return false;
    }

    /** Dismisses every control (called when a page or the screen closes). */
    public static void dismiss(List<Control> controls) {
        for (Control control : controls) control.dismiss();
    }

    public static void draw(List<Control> controls, float mouseX, float mouseY) {
        for (Control control : controls) {
            control.updateHover(mouseX, mouseY);
            if (control.visible) control.draw(mouseX, mouseY);
        }
    }

    public static void drawLayers(List<Control> controls, float mouseX, float mouseY) {
        for (Control control : controls) {
            if (control.visible) control.drawLayer(mouseX, mouseY);
        }
    }
}
