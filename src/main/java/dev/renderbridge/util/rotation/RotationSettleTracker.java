package dev.renderbridge.util.rotation;

import net.minecraft.util.math.MathHelper;

import static dev.renderbridge.engine.DynamicLightingEngine.mc;

/**
 * Per-tick rotation deltas, used to keep interactions off the ticks an anti-cheat
 * notices them on.
 *
 * <p>Grim's {@code DuplicateRotPlace} check reads the pitch (XRot) delta of the tick an
 * interaction goes out on: two placements whose rotation delta repeats, or a placement
 * while the view is still being whipped around, is what it looks for. So a module asks
 * this tracker before it sends anything:
 *
 * <ul>
 *   <li>{@link #isSettled(float)} — the view has been nearly still this tick;</li>
 *   <li>{@link #isDuplicateRotPlaceSafe(float)} — the tick is either settled, or the
 *       pitch delta differs from the previous interaction's, so nothing repeats.</li>
 * </ul>
 *
 * <p>{@link #update()} must run once at the head of a tick, before any module acts, and
 * {@link #markInteraction()} after every interaction that went out — the tracker is what
 * remembers that interaction's delta.
 *
 * <p>This reads the rotation the player actually holds, which is the rotation the
 * interaction packet carries (Remu sends no silent rotation: the packet is built from
 * {@code player.getYaw()/getPitch()} at send time). If a silent-rotation source is ever
 * wired back in, the value to sample becomes the rotation that was sent that tick, not
 * the one on screen — everything else here stays the same.
 */
public final class RotationSettleTracker {

	private float prevYaw;
	private float prevPitch;
	/** Delta measured between the two most recent samples; MAX_VALUE until two exist. */
	private float lastDeltaYaw = Float.MAX_VALUE;
	private float lastDeltaPitch = Float.MAX_VALUE;
	private float lastInteractionPitchDelta;
	private boolean primed;
	private boolean hasInteractionPitchDelta;

	/** A new sequence starts with "two samples needed again", so nothing fires early. */
	public void reset() {
		primed = false;
		hasInteractionPitchDelta = false;
		lastDeltaYaw = Float.MAX_VALUE;
		lastDeltaPitch = Float.MAX_VALUE;
	}

	/** Samples this tick's rotation from the player and turns it into this tick's deltas. */
	public void update() {
		if (mc == null || mc.player == null) {
			reset();
			return;
		}

		sample(mc.player.getYaw(), mc.player.getPitch());
	}

	/** One sample of a rotation; the client only feeds it the player's own. */
	void sample(float yaw, float pitch) {
		if (primed) {
			lastDeltaYaw = Math.abs(MathHelper.wrapDegrees(yaw - prevYaw));
			lastDeltaPitch = Math.abs(pitch - prevPitch);
		} else {
			// First sample: there is no delta yet, so nothing may act on it.
			lastDeltaYaw = Float.MAX_VALUE;
			lastDeltaPitch = Float.MAX_VALUE;
		}

		prevYaw = yaw;
		prevPitch = pitch;
		primed = true;
	}

	/** True when the view moved less than {@code threshold} degrees this tick. */
	public boolean isSettled(float threshold) {
		if (!primed) return false;
		return lastDeltaYaw < threshold && lastDeltaPitch < threshold;
	}

	/**
	 * True when an interaction may go out this tick without looking like a repeat.
	 *
	 * <p>A settled tick is always safe. While the view is still moving the delta must
	 * differ from the previous interaction's delta — that case exists because falling
	 * changes the pitch a placement needs on every tick, and refusing to place until the
	 * player lands would be a worse bug than the delta it avoids.
	 */
	public boolean isDuplicateRotPlaceSafe(float threshold) {
		if (!primed) return false;
		if (lastDeltaPitch < threshold) return true;
		return !hasInteractionPitchDelta || Math.abs(lastDeltaPitch - lastInteractionPitchDelta) >= 0.001f;
	}

	/** Remembers the tick this interaction went out on. */
	public void markInteraction() {
		if (!primed) return;
		lastInteractionPitchDelta = lastDeltaPitch;
		hasInteractionPitchDelta = true;
	}

	public float lastPitchDelta() {
		return lastDeltaPitch;
	}

	public float lastYawDelta() {
		return lastDeltaYaw;
	}
}
