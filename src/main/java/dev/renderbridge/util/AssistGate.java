package dev.renderbridge.util;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;

/**
 * Pauses the aim assist while another module owns the view.
 *
 * <p>Remu's aim assist rewrites the player's rotation every frame it has a target. Some
 * movement techniques (the 45° run) are only faster while the rotation is <em>not</em>
 * being corrected, so a module that needs the view to itself holds this gate and the aim
 * assist simply steps aside for as long as it is held.
 *
 * <p>The gate is owner-based instead of a single boolean so that several modules can hold
 * it independently: releasing one never releases another.
 */
public final class AssistGate {

	private static final Set<Object> HOLDERS = Collections.newSetFromMap(new IdentityHashMap<>());

	private AssistGate() {
	}

	/** Marks {@code owner} as needing the view; the aim assist pauses until it releases. */
	public static void hold(Object owner) {
		if (owner == null) {
			return;
		}
		synchronized (HOLDERS) {
			HOLDERS.add(owner);
		}
	}

	/** Releases {@code owner}'s hold (no-op when it held nothing). */
	public static void release(Object owner) {
		if (owner == null) {
			return;
		}
		synchronized (HOLDERS) {
			HOLDERS.remove(owner);
		}
	}

	/** True while at least one module is holding the view. */
	public static boolean isHeld() {
		synchronized (HOLDERS) {
			return !HOLDERS.isEmpty();
		}
	}
}
