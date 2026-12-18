package dev.renderbridge.util;

import java.util.HashMap;

public final class InputState {
	private static final HashMap<Integer, Boolean> mouseButtons = new HashMap<>();
	private static final HashMap<Integer, Long> suppressUntil = new HashMap<>();

	private InputState() {
	}

	public static boolean isPressed(int keyCode) {
		Long until = suppressUntil.get(keyCode);
		if (until != null) {
			if (System.currentTimeMillis() <= until) return true;
			suppressUntil.remove(keyCode);
		}
		Boolean key = mouseButtons.get(keyCode);
		return key != null && key;
	}

	public static void setPressed(int keyCode, boolean pressed) {
		if (pressed) mouseButtons.put(keyCode, true);
		else mouseButtons.remove(keyCode);
	}

	public static void suppress(int keyCode, long millis) {
		suppressUntil.put(keyCode, System.currentTimeMillis() + millis);
	}
}