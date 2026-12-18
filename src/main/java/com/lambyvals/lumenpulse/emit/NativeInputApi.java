package com.lambyvals.lumenpulse.emit;

import com.sun.jna.Function;
import com.sun.jna.NativeLibrary;
import com.sun.jna.Pointer;
import com.sun.jna.Structure;
import com.sun.jna.Union;
import dev.renderbridge.util.SyntheticInput;
import org.lwjgl.glfw.GLFW;

/** Minimal Windows SendInput bridge used for OS-visible left mouse edges. */
public final class NativeInputApi {
    private static final int TYPE_MOUSE = 0;
    private static final int LEFT_DOWN = 2;
    private static final int LEFT_UP = 4;

    private static NativeLibrary library;
    private static Function sendInput;
    private static volatile boolean checked;
    private static volatile boolean available;

    private NativeInputApi() {
    }

    static boolean isAvailable() {
        if (!checked) {
            initialize();
        }
        return available;
    }

    static boolean emit(PulseEmitPlan.Edge edge) {
        if (!isAvailable()) {
            return false;
        }
        // Announced before SendInput runs, through the OS-aware overload: an edge GLFW already
        // reports fires no callback, and the ghost expectation that would leave behind eats the
        // player's next real edge of this button.
        SyntheticInput.expectOsEdge(
            GLFW.GLFW_MOUSE_BUTTON_LEFT,
            edge == PulseEmitPlan.Edge.PRESS ? GLFW.GLFW_PRESS : GLFW.GLFW_RELEASE
        );
        try {
            NativeInput input = new NativeInput(TYPE_MOUSE);
            input.data.mouse.flags = edge == PulseEmitPlan.Edge.PRESS ? LEFT_DOWN : LEFT_UP;
            input.write();
            return sendInput.invokeInt(new Object[]{1, new NativeInput[]{input}, input.size()}) == 1;
        } catch (Throwable failure) {
            // Reported once by the bridge (which also stops choosing this route); the reason it has
            // to be reported at all is that a struct JNA cannot write throws here and nowhere else,
            // and "OS Click Sim does nothing at all" was the only visible sign of it.
            return false;
        }
    }

    private static synchronized void initialize() {
        if (checked) {
            return;
        }
        try {
            library = NativeLibrary.getInstance("user32");
            sendInput = library.getFunction("SendInput");
            available = sendInput != null;
        } catch (Throwable failure) {
            available = false;
            // Printed once, like InputApi's own probe: a dead Windows route used to be completely
            // silent here, so "OS Click Sim does not work" arrived with nothing in the log to say
            // why. One line per launch, on the first probe, and never again.
            System.out.println("OS click emit unavailable: " + failure);
        } finally {
            checked = true;
        }
    }

    public static class InputUnion extends Union {
        public MouseState mouse;
        public KeyState key;

        public InputUnion() {
        }

        public InputUnion(int kind) {
            if (kind == TYPE_MOUSE) {
                mouse = new MouseState();
                setType(MouseState.class);
            } else {
                key = new KeyState();
                setType(KeyState.class);
            }
        }
    }

    @Structure.FieldOrder({"code", "scan", "flags", "time", "extra"})
    public static class KeyState extends Structure {
        public short code;
        public short scan;
        public int flags;
        public int time;
        public Pointer extra = Pointer.NULL;
    }

    @Structure.FieldOrder({"dx", "dy", "wheel", "flags", "time", "extra"})
    public static class MouseState extends Structure {
        public int dx;
        public int dy;
        public int wheel;
        public int flags;
        public int time;
        public Pointer extra = Pointer.NULL;
    }

    @Structure.FieldOrder({"kind", "data"})
    public static class NativeInput extends Structure {
        public int kind;
        public InputUnion data;

        public NativeInput() {
        }

        public NativeInput(int kind) {
            this.kind = kind;
            data = new InputUnion(kind);
        }
    }
}

