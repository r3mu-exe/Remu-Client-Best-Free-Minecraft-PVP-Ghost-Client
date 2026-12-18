package dev.renderbridge.feature.attack;

import dev.renderbridge.compat.PaleCompat;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.player.PlayerEntity;

public final class LightEdgeDetector {
	private static PlayerEntity lockedTarget;

	private LightEdgeDetector() {
	}

	public static void lock(PlayerEntity target) {
		if (target != null && target.isAlive()) {
			lockedTarget = target;
		}
		PaleCompat.setPaleHold(false);
	}

	public static PlayerEntity get() {
		clearIfStale();
		return lockedTarget;
	}

	public static void clear() {
		lockedTarget = null;
	}

	/**
	 * Drops a stale lock: dead/spectator/removed targets, or a target from a
	 * different world (previous match/session). Prevents the lock from leaking
	 * across matches and ruining the next session's aim.
	 */
	private static void clearIfStale() {
		MinecraftClient client = MinecraftClient.getInstance();
		if (lockedTarget == null) return;
		if (client.player == null || client.world == null
				|| lockedTarget.getEntityWorld() != client.world
				|| lockedTarget.isRemoved()
				|| !lockedTarget.isAlive()
				|| lockedTarget.isSpectator()) {
			lockedTarget = null;
		}
	}

	public static boolean allowed(PlayerEntity target, boolean enabled, double range) {
		return allowed(target, enabled);
	}

	public static boolean allowed(PlayerEntity target, boolean enabled) {
		if (!enabled) return true;

		clearIfStale();

		PlayerEntity player = MinecraftClient.getInstance().player;
		if (player == null || target == null || !target.isAlive()) return false;

		if (lockedTarget != null && (!lockedTarget.isAlive() || lockedTarget.isSpectator())) {
			lockedTarget = null;
		}

		if (lockedTarget == null) {
			lock(target);
			return true;
		}

		return lockedTarget == target;
	}

	public static boolean suppressingManualLock() {
		return PaleCompat.paleHeld();
	}

	public static void setSuppressManualLock(boolean suppressManualLock) {
		PaleCompat.setPaleHold(suppressManualLock);
	}
}
