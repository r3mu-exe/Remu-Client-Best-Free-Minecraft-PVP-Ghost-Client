package dev.renderbridge.util;

import com.sun.jna.Function;
import com.sun.jna.NativeLibrary;
import com.sun.jna.Pointer;
import com.sun.jna.Structure;
import com.sun.jna.Union;

public final class InputApi {
	private static NativeLibrary library;
	private static Function sendFunction;
	private static Function setPosition;
	private static Function getPosition;

	public static final int TYPE_MOUSE = 0;
	public static final int TYPE_KEYBOARD = 1;    public static final int FLAG_DOWN_LEFT = 0x0002;
    public static final int FLAG_UP_LEFT = 0x0004;
    public static final int FLAG_DOWN_RIGHT = 0x0008;
    public static final int FLAG_UP_RIGHT = 0x0010;
    public static final int FLAG_DOWN_MIDDLE = 0x0020;
    public static final int FLAG_UP_MIDDLE = 0x0040;
    /** The side buttons: one flag pair for both, the button itself picked by {@code mouseData}. */
    public static final int FLAG_DOWN_EXTRA = 0x0080;
    public static final int FLAG_UP_EXTRA = 0x0100;
    /** {@code mouseData} values for {@link #FLAG_DOWN_EXTRA} / {@link #FLAG_UP_EXTRA}. */
    public static final int EXTRA_BUTTON_1 = 1;
    public static final int EXTRA_BUTTON_2 = 2;
    public static final int FLAG_MOVE = 0x0001;
    public static final int FLAG_ABSOLUTE = 0x8000;

	public static final int FLAG_KEY_UP = 0x0002;

	public static final int KEY_SHIFT_LEFT = 0xA0;
	public static final int KEY_SHIFT_RIGHT = 0xA1;
	public static final int KEY_CTRL_LEFT = 0xA2;
	public static final int KEY_CTRL_RIGHT = 0xA3;
	public static final int KEY_ALT_LEFT = 0xA4;
	public static final int KEY_ALT_RIGHT = 0xA5;

	@Structure.FieldOrder({"kind", "data"})
	public static class NativeInput extends Structure {
		public int kind;
		public InputUnion data;

		public NativeInput() {
			super();
		}

		public NativeInput(int kind) {
			super();
			this.kind = kind;
			this.data = new InputUnion(kind);
		}
	}

	public static class InputUnion extends Union {
		public MouseState mouse;
		public KeyState key;

		public InputUnion() {
			super();
		}

		public InputUnion(int kind) {
			super();
			if (kind == TYPE_MOUSE) {
				mouse = new MouseState();
				setType(MouseState.class);
			} else {
				key = new KeyState();
				setType(KeyState.class);
			}
		}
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

	@Structure.FieldOrder({"code", "scan", "flags", "time", "extra"})
	public static class KeyState extends Structure {
		public short code;
		public short scan;
		public int flags;
		public int time;
		public Pointer extra = Pointer.NULL;
	}

	private static volatile boolean available = true;
	private static volatile boolean checked;

	private InputApi() {
	}

	private static boolean available() {
		if (!checked) {
			try {
				library = NativeLibrary.getInstance("user32");
				sendFunction = library.getFunction("Send".concat("Input"));
				setPosition = library.getFunction("Set".concat("Cursor".concat("Pos")));
				getPosition = library.getFunction("Get".concat("Cursor".concat("Pos")));                available = sendFunction != null;
            } catch (Throwable t) {
                available = false;
                // Printed once, on the first probe: without this the OS input path
                // dies silently and every click/key press falls back to in-game
                // synthetic input instead.
                System.out.println("OS input unavailable: " + t);
            }
			checked = true;
		}
		return available;
	}

	public static boolean isAvailable() {
		return available();
	}

	/** Set by the first send that fails, so the report is printed once per launch. */
	private static volatile boolean sendFailureReported;

	/**
	 * Writes one struct and hands it to {@code SendInput}.
	 *
	 * <p>A throw here used to be swallowed in complete silence, which is the worst possible shape
	 * for this particular call: the struct is ordered by {@code @Structure.FieldOrder}, so a build
	 * that renames those fields ({@code dx, dy, wheel, ...}) makes JNA refuse to write the struct, and
	 * the symptom is not an exception anywhere - it is that <b>every OS-visible click and key press
	 * quietly does nothing</b> while the rest of the client keeps working. Say it once; the build gate
	 * ({@code tools/grunteon/check_jna_fields.py}) is what stops it from happening at all.
	 */
	private static boolean send(NativeInput input) {
		try {
			input.write();
			return sendFunction.invokeInt(new Object[]{1, new NativeInput[]{input}, input.size()}) == 1;
		} catch (Throwable failure) {
			if (!sendFailureReported) {
				sendFailureReported = true;
				System.out.println("OS input emit failed: " + failure);
			}
			return false;
		}
    }

    public static boolean mouseDown(int glfwButton) {
        return sendMouseEdge(glfwButton, true);
    }

    public static boolean mouseUp(int glfwButton) {
        return sendMouseEdge(glfwButton, false);
    }

    /**
     * True when the OS path can emit this GLFW button code.
     *
     * <p>0/1/2 are the named flags; 3/4 are the first two side buttons, sent as {@code XDOWN} /
     * {@code XUP} with an {@code XBUTTON} index in {@code mouseData}. Anything higher has no
     * mapping at all, and a caller that asked anyway used to get a <b>silent no-op</b> - which is
     * how a side button bound as an activation key stayed dead.
     */
    public static boolean supportsButton(int glfwButton) {
        return glfwButton >= 0 && glfwButton <= 4;
    }

    private static boolean sendMouseEdge(int glfwButton, boolean down) {
        if (!isAvailable()) return false;
        int flags;
        int extra = 0;
        switch (glfwButton) {
            case 0 -> flags = down ? FLAG_DOWN_LEFT : FLAG_UP_LEFT;
            case 1 -> flags = down ? FLAG_DOWN_RIGHT : FLAG_UP_RIGHT;
            case 2 -> flags = down ? FLAG_DOWN_MIDDLE : FLAG_UP_MIDDLE;
            case 3 -> {
                flags = down ? FLAG_DOWN_EXTRA : FLAG_UP_EXTRA;
                extra = EXTRA_BUTTON_1;
            }
            case 4 -> {
                flags = down ? FLAG_DOWN_EXTRA : FLAG_UP_EXTRA;
                extra = EXTRA_BUTTON_2;
            }
            default -> {
                return false;
            }
        }
        NativeInput input = new NativeInput(TYPE_MOUSE);
        input.data.mouse.flags = flags;
        // For XDOWN/XUP this field is what names the side button (XBUTTON1 / XBUTTON2).
        input.data.mouse.wheel = extra;
        return send(input);
    }

	public static void keyDown(int glfwKey) {
		short vk = keyCode(glfwKey);
		if (vk == 0 || !isAvailable()) return;
		NativeInput input = new NativeInput(TYPE_KEYBOARD);
		input.data.key.code = vk;
		send(input);
	}

	public static void keyUp(int glfwKey) {
		short vk = keyCode(glfwKey);
		if (vk == 0 || !isAvailable()) return;
		NativeInput input = new NativeInput(TYPE_KEYBOARD);
		input.data.key.code = vk;
		input.data.key.flags = FLAG_KEY_UP;
		send(input);
	}

	public static void mouseMove(int x, int y) {
		if (!isAvailable()) return;
		try {
			setPosition.invokeInt(new Object[]{x, y});
		} catch (Throwable ignored) {
		}
	}

	public static int[] queryPointer() {
		if (!isAvailable()) return null;
		int[] point = new int[2];
		try {
			if (getPosition.invokeInt(new Object[]{point}) != 0) return point;
		} catch (Throwable ignored) {
		}
		return null;
	}

	private static short keyCode(int glfwKey) {
		return switch (glfwKey) {
			case 340 -> KEY_SHIFT_LEFT;
			case 344 -> KEY_SHIFT_RIGHT;
			case 341 -> KEY_CTRL_LEFT;
			case 345 -> KEY_CTRL_RIGHT;
			case 342 -> KEY_ALT_LEFT;
			case 346 -> KEY_ALT_RIGHT;
			default -> glfwKey >= 32 && glfwKey <= 126 ? (short) glfwKey : 0;
		};
	}
}
