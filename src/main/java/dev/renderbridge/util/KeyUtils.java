package dev.renderbridge.util;

import org.apache.commons.lang3.StringUtils;
import org.lwjgl.glfw.GLFW;

import static dev.renderbridge.engine.DynamicLightingEngine.mc;

public final class KeyUtils {
	/** The first side button ("mouse 4"), the one a browser uses for Back. */
	public static final int SIDE_BACK = GLFW.GLFW_MOUSE_BUTTON_4;
	/** The second side button ("mouse 5"), the one a browser uses for Forward. */
	public static final int SIDE_FORWARD = GLFW.GLFW_MOUSE_BUTTON_5;

	public static CharSequence getKey(int key) {
		switch (key) {
			case GLFW.GLFW_MOUSE_BUTTON_3 -> {
				return "MMB";
			}
			case GLFW.GLFW_MOUSE_BUTTON_4 -> {
				return "MOUSE 4";
			}
			case GLFW.GLFW_MOUSE_BUTTON_5 -> {
				return "MOUSE 5";
			}
			case GLFW.GLFW_MOUSE_BUTTON_6 -> {
				return "MOUSE 6";
			}
			case GLFW.GLFW_MOUSE_BUTTON_7 -> {
				return "MOUSE 7";
			}
			case GLFW.GLFW_MOUSE_BUTTON_8 -> {
				return "MOUSE 8";
			}
			case GLFW.GLFW_KEY_UNKNOWN -> {
				return ProtectedText.fromInts(new int[]{0x4B,0x79,0x67,0x6B,0x6D,0x4C,0x5E});
			}
			case GLFW.GLFW_KEY_ESCAPE -> {
				return ProtectedText.fromInts(new int[]{0x5B,0x64,0x6F});
			}
			case GLFW.GLFW_KEY_GRAVE_ACCENT -> {
				return ProtectedText.fromInts(new int[]{0x59,0x65,0x6D,0x73,0x67,0x1B,0x71,0x4A,0x45,0x3A,0x3A,0x39});
			}
			case GLFW.GLFW_KEY_WORLD_1 -> {
				return ProtectedText.fromInts(new int[]{0x49,0x78,0x7E,0x69,0x66,0x1B,0x01});
			}
			case GLFW.GLFW_KEY_WORLD_2 -> {
				return ProtectedText.fromInts(new int[]{0x49,0x78,0x7E,0x69,0x66,0x1B,0x02});
			}
			case GLFW.GLFW_KEY_PRINT_SCREEN -> {
				return ProtectedText.fromInts(new int[]{0x4E,0x65,0x65,0x6B,0x76,0x1B,0x63,0x4A,0x54,0x3A,0x31,0x23});
			}
			case GLFW.GLFW_KEY_PAUSE -> {
				return ProtectedText.fromInts(new int[]{0x4E,0x76,0x79,0x76,0x67});
			}
			case GLFW.GLFW_KEY_INSERT -> {
				return ProtectedText.fromInts(new int[]{0x57,0x79,0x7F,0x60,0x70,0x4F});
			}
			case GLFW.GLFW_KEY_DELETE -> {
				return ProtectedText.fromInts(new int[]{0x5A,0x72,0x60,0x60,0x76,0x5E});
			}
			case GLFW.GLFW_KEY_HOME -> {
				return ProtectedText.fromInts(new int[]{0x56,0x78,0x61,0x60});
			}
			case GLFW.GLFW_KEY_PAGE_UP -> {
				return ProtectedText.fromInts(new int[]{0x4E,0x76,0x6B,0x60,0x22,0x6E,0x40});
			}
			case GLFW.GLFW_KEY_PAGE_DOWN -> {
				return ProtectedText.fromInts(new int[]{0x4E,0x76,0x6B,0x60,0x22,0x7F,0x5F,0x5E,0x48});
			}
			case GLFW.GLFW_KEY_END -> {
				return ProtectedText.fromInts(new int[]{0x5B,0x79,0x68});
			}
			case GLFW.GLFW_KEY_TAB -> {
				return ProtectedText.fromInts(new int[]{0x4A,0x76,0x6E});
			}
			case GLFW.GLFW_KEY_LEFT_CONTROL -> {
				return ProtectedText.fromInts(new int[]{0x52,0x72,0x6A,0x71,0x22,0x78,0x5F,0x47,0x52,0x2D,0x3B,0x21});
			}
			case GLFW.GLFW_KEY_RIGHT_CONTROL -> {
				return ProtectedText.fromInts(new int[]{0x4C,0x7E,0x6B,0x6D,0x76,0x1B,0x73,0x46,0x48,0x2B,0x26,0x22,0x26});
			}
			case GLFW.GLFW_KEY_LEFT_ALT -> {
				return ProtectedText.fromInts(new int[]{0x52,0x72,0x6A,0x71,0x22,0x7A,0x5C,0x5D});
			}
			case GLFW.GLFW_KEY_RIGHT_ALT -> {
				return ProtectedText.fromInts(new int[]{0x4C,0x7E,0x6B,0x6D,0x76,0x1B,0x71,0x45,0x52});
			}
			case GLFW.GLFW_KEY_LEFT_SHIFT -> {
				return ProtectedText.fromInts(new int[]{0x52,0x72,0x6A,0x71,0x22,0x68,0x58,0x40,0x40,0x2B});
			}
			case GLFW.GLFW_KEY_RIGHT_SHIFT -> {
				return ProtectedText.fromInts(new int[]{0x4C,0x7E,0x6B,0x6D,0x76,0x1B,0x63,0x41,0x4F,0x39,0x20});
			}
			case GLFW.GLFW_KEY_UP -> {
				return ProtectedText.fromInts(new int[]{0x5F,0x65,0x7E,0x6A,0x75,0x1B,0x65,0x59});
			}
			case GLFW.GLFW_KEY_DOWN -> {
				return ProtectedText.fromInts(new int[]{0x5F,0x65,0x7E,0x6A,0x75,0x1B,0x74,0x46,0x51,0x31});
			}
			case GLFW.GLFW_KEY_LEFT -> {
				return ProtectedText.fromInts(new int[]{0x5F,0x65,0x7E,0x6A,0x75,0x1B,0x7C,0x4C,0x40,0x2B});
			}
			case GLFW.GLFW_KEY_RIGHT -> {
				return ProtectedText.fromInts(new int[]{0x5F,0x65,0x7E,0x6A,0x75,0x1B,0x62,0x40,0x41,0x37,0x20});
			}
			case GLFW.GLFW_KEY_APOSTROPHE -> {
				return ProtectedText.fromInts(new int[]{0x5F,0x67,0x63,0x76,0x76,0x49,0x5F,0x59,0x4E,0x3A});
			}
			case GLFW.GLFW_KEY_BACKSPACE -> {
				return ProtectedText.fromInts(new int[]{0x5C,0x76,0x6F,0x6E,0x71,0x4B,0x51,0x4A,0x43});
			}
			case GLFW.GLFW_KEY_CAPS_LOCK -> {
				return ProtectedText.fromInts(new int[]{0x5D,0x76,0x7C,0x76,0x22,0x77,0x5F,0x4A,0x4D});
			}
			case GLFW.GLFW_KEY_MENU -> {
				return ProtectedText.fromInts(new int[]{0x53,0x72,0x62,0x70});
			}
			case GLFW.GLFW_KEY_LEFT_SUPER -> {
				return ProtectedText.fromInts(new int[]{0x52,0x72,0x6A,0x71,0x22,0x68,0x45,0x59,0x43,0x2D});
			}
			case GLFW.GLFW_KEY_RIGHT_SUPER -> {
				return ProtectedText.fromInts(new int[]{0x4C,0x7E,0x6B,0x6D,0x76,0x1B,0x63,0x5C,0x56,0x3A,0x26});
			}
			case GLFW.GLFW_KEY_ENTER -> {
				return ProtectedText.fromInts(new int[]{0x5B,0x79,0x78,0x60,0x70});
			}
			case GLFW.GLFW_KEY_KP_ENTER -> {
				return ProtectedText.fromInts(new int[]{0x50,0x62,0x61,0x75,0x63,0x5F,0x10,0x6C,0x48,0x2B,0x31,0x3F});
			}
			case GLFW.GLFW_KEY_NUM_LOCK -> {
				return ProtectedText.fromInts(new int[]{0x50,0x62,0x61,0x25,0x4E,0x54,0x53,0x42});
			}
			case GLFW.GLFW_KEY_SPACE -> {
				return ProtectedText.fromInts(new int[]{0x4D,0x67,0x6D,0x66,0x67});
			}
			case GLFW.GLFW_KEY_F1 -> {
				return ProtectedText.fromInts(new int[]{0x58,0x26});
			}
			case GLFW.GLFW_KEY_F2 -> {
				return ProtectedText.fromInts(new int[]{0x58,0x25});
			}
			case GLFW.GLFW_KEY_F3 -> {
				return ProtectedText.fromInts(new int[]{0x58,0x24});
			}
			case GLFW.GLFW_KEY_F4 -> {
				return ProtectedText.fromInts(new int[]{0x58,0x23});
			}
			case GLFW.GLFW_KEY_F5 -> {
				return ProtectedText.fromInts(new int[]{0x58,0x22});
			}
			case GLFW.GLFW_KEY_F6 -> {
				return ProtectedText.fromInts(new int[]{0x58,0x21});
			}
			case GLFW.GLFW_KEY_F7 -> {
				return ProtectedText.fromInts(new int[]{0x58,0x20});
			}
			case GLFW.GLFW_KEY_F8 -> {
				return ProtectedText.fromInts(new int[]{0x58,0x2F});
			}
			case GLFW.GLFW_KEY_F9 -> {
				return ProtectedText.fromInts(new int[]{0x58,0x2E});
			}
			case GLFW.GLFW_KEY_F10 -> {
				return ProtectedText.fromInts(new int[]{0x58,0x26,0x3C});
			}
			case GLFW.GLFW_KEY_F11 -> {
				return ProtectedText.fromInts(new int[]{0x58,0x26,0x3D});
			}
			case GLFW.GLFW_KEY_F12 -> {
				return ProtectedText.fromInts(new int[]{0x58,0x26,0x3E});
			}
			case GLFW.GLFW_KEY_F13 -> {
				return ProtectedText.fromInts(new int[]{0x58,0x26,0x3F});
			}
			case GLFW.GLFW_KEY_F14 -> {
				return ProtectedText.fromInts(new int[]{0x58,0x26,0x38});
			}
			case GLFW.GLFW_KEY_F15 -> {
				return ProtectedText.fromInts(new int[]{0x58,0x26,0x39});
			}
			case GLFW.GLFW_KEY_F16 -> {
				return ProtectedText.fromInts(new int[]{0x58,0x26,0x3A});
			}
			case GLFW.GLFW_KEY_F17 -> {
				return ProtectedText.fromInts(new int[]{0x58,0x26,0x3B});
			}
			case GLFW.GLFW_KEY_F18 -> {
				return ProtectedText.fromInts(new int[]{0x58,0x26,0x34});
			}
			case GLFW.GLFW_KEY_F19 -> {
				return ProtectedText.fromInts(new int[]{0x58,0x26,0x35});
			}
			case GLFW.GLFW_KEY_F20 -> {
				return ProtectedText.fromInts(new int[]{0x58,0x25,0x3C});
			}
			case GLFW.GLFW_KEY_F21 -> {
				return ProtectedText.fromInts(new int[]{0x58,0x25,0x3D});
			}
			case GLFW.GLFW_KEY_F22 -> {
				return ProtectedText.fromInts(new int[]{0x58,0x25,0x3E});
			}
			case GLFW.GLFW_KEY_F23 -> {
				return ProtectedText.fromInts(new int[]{0x58,0x25,0x3F});
			}
			case GLFW.GLFW_KEY_F24 -> {
				return ProtectedText.fromInts(new int[]{0x58,0x25,0x38});
			}
			case GLFW.GLFW_KEY_F25 -> {
				return ProtectedText.fromInts(new int[]{0x58,0x25,0x39});
			}
			case GLFW.GLFW_KEY_SCROLL_LOCK -> {
				return ProtectedText.fromInts(new int[]{0x4D,0x74,0x7E,0x6A,0x6E,0x57,0x10,0x65,0x49,0x3C,0x3F});
			}
			case GLFW.GLFW_KEY_LEFT_BRACKET -> {
				return ProtectedText.fromInts(new int[]{0x52,0x72,0x6A,0x71,0x22,0x79,0x42,0x48,0x45,0x34,0x31,0x39});
			}
			case GLFW.GLFW_KEY_RIGHT_BRACKET -> {
				return ProtectedText.fromInts(new int[]{0x4C,0x7E,0x6B,0x6D,0x76,0x1B,0x72,0x5B,0x47,0x3C,0x3F,0x28,0x3E});
			}
			case GLFW.GLFW_KEY_SEMICOLON -> {
				return ProtectedText.fromInts(new int[]{0x4D,0x72,0x61,0x6C,0x61,0x54,0x5C,0x46,0x48});
			}
			case GLFW.GLFW_KEY_EQUAL -> {
				return ProtectedText.fromInts(new int[]{0x5B,0x66,0x79,0x64,0x6E,0x48});
			}
			case GLFW.GLFW_KEY_BACKSLASH -> {
				return ProtectedText.fromInts(new int[]{0x5C,0x76,0x6F,0x6E,0x71,0x57,0x51,0x5A,0x4E});
			}
			case GLFW.GLFW_KEY_COMMA -> {
				return ProtectedText.fromInts(new int[]{0x5D,0x78,0x61,0x68,0x63});
			}
			case GLFW.GLFW_MOUSE_BUTTON_LEFT -> {
				return "LMB";
			}
			case GLFW.GLFW_MOUSE_BUTTON_RIGHT -> {
				return "RMB";
			}
			default -> {
				String keyName = GLFW.glfwGetKeyName(key, 0);
				if (keyName == null) return ProtectedText.fromInts(new int[]{0x50,0x78,0x62,0x60});
				return StringUtils.capitalize(keyName);
			}
		}
	}

	/**
	 * True for every GLFW mouse button code the client can bind: 0/1/2 (LMB/RMB/MMB) and the side
	 * buttons 3..7 ("mouse 4" .. "mouse 8").
	 *
	 * <p>It exists so there is <b>one</b> definition of "this code is a mouse button": the keybind
	 * capture, the panels screen, the key label table and the mixins each used to carry their own
	 * copy, and a code that one of them forgot is a bind that looks stored and never fires.
	 */
	public static boolean isMouseButton(int keyCode) {
		return keyCode >= GLFW.GLFW_MOUSE_BUTTON_1 && keyCode <= GLFW.GLFW_MOUSE_BUTTON_LAST;
	}

	/**
	 * True while an activation key is held - a keyboard key <b>or any mouse button</b>.
	 *
	 * <p>This is the only way a module should read its own activation key. The mouse buttons are
	 * read from the client's own press state first (so a synthetic click the client is emitting
	 * counts as held) and from GLFW second (the player's finger), which is what makes a side button
	 * behave exactly like a keyboard key here - before, a module that special-cased the right mouse
	 * button silently ignored every other button, and one bound to "mouse 4" never fired at all.
	 */
	public static boolean isActivationHeld(int keyCode) {
		if (keyCode < 0 || keyCode == GLFW.GLFW_KEY_UNKNOWN) return false;
		if (mc == null || mc.getWindow() == null) return false;
		if (isMouseButton(keyCode))
			return NativeMouse.isMouseButtonPressed(keyCode)
					|| GLFW.glfwGetMouseButton(mc.getWindow().getHandle(), keyCode) == GLFW.GLFW_PRESS;

		return GLFW.glfwGetKey(mc.getWindow().getHandle(), keyCode) == GLFW.GLFW_PRESS;
	}

	/**
	 * True while an activation key is held by the player's <b>own finger</b> — never a press this
	 * client emitted itself.
	 *
	 * <p>{@link #isActivationHeld(int)} answers "held", and that answer includes the clicks this
	 * client emits itself: {@code SendInput}/{@code Robot} clicks are ordinary GLFW events at the
	 * window, so they flip {@code glfwGetMouseButton} exactly like a finger does. A module whose
	 * trigger <em>is</em> the button it clicks — the crystal macros, each of which pulses the very
	 * button it reads — therefore read its own click as the player's hand, and a
	 * release-then-re-press pulse that ended after the player let go left the OS button stuck down:
	 * the gate then stayed true forever with nobody touching the mouse ("right click nahi bhi
	 * dabare tab bhi anchor macro work karra hai").
	 *
	 * <p>So the answer comes from {@link SyntheticInput}, which attributes every input event to
	 * either the player or the client's own injection queue: injected edges are announced before
	 * they are sent and consumed when their callback returns, and only an unclaimed event moves the
	 * tracked state. GLFW remains the fallback for a button no event has ever been seen on, where
	 * nothing has been injected yet and it is still honest.
	 */
	public static boolean isActivationPhysicallyHeld(int keyCode) {
		if (keyCode < 0 || keyCode == GLFW.GLFW_KEY_UNKNOWN) return false;
		if (mc == null || mc.getWindow() == null) return false;
		return SyntheticInput.isPlayerDown(keyCode);
	}

	/** Kept as the name the older call sites use; both read the same state. */
	public static boolean isKeyPressed(int keyCode) {
		return isActivationHeld(keyCode);
	}
}
