package dev.renderbridge.util;

/**
 * Holds a macro's switch-back off the tick its interaction went out in, and sends it on the
 * next tick instead.
 *
 * <p>A hotbar switch and the interaction it belongs to are two packets, and their order in the
 * same tick is what a packet-order check reads. Sending the interaction first and the slot
 * packet second is the exact shape a client's "switch back after the hit" macro produces — the
 * check flags it as <i>changing the held slot during a conflicting action</i>, and when the tick
 * also carried a use it is not just a flag but a setback (a rubberband). Vanilla orders it the
 * other way: a tick that changes the slot announces the change and <em>then</em> acts from it.
 *
 * <p>So the switch-back is armed here and sent by {@link #flush()} on the following tick. Arming
 * is safe at any point of a tick — the interaction that armed it has already gone out — and the
 * flush is meant to run at the head of the module's own tick, i.e. before anything else that tick
 * can act, which is what puts the slot packet first in its tick.
 *
 * <p>A hold with nothing armed is a no-op, so a module may call {@link #flush()} unconditionally.
 */
public final class SlotRestoreHold {

	/** The slot to switch back to, or -1 when nothing is armed. */
	private int slot = -1;
	/** Ticks left before the switch-back may be sent. */
	private int ticksLeft;

	/**
	 * Arms a switch-back to {@code slot}, effective from the next tick.
	 *
	 * @return true when the slot is a real hotbar slot and the restore was armed
	 */
	public boolean arm(int slot) {
		if (slot < 0 || slot > 8) {
			return false;
		}
		this.slot = slot;
		this.ticksLeft = 1;
		return true;
	}

	/**
	 * Sends the armed switch-back when its tick has come. Call once a tick, at the point in the
	 * module's own tick where a slot packet belongs: before everything else it may do.
	 */
	public void flush() {
		if (slot < 0) {
			return;
		}
		if (ticksLeft > 0) {
			ticksLeft--;
			return;
		}
		InventoryUtils.setInvSlot(slot);
		clear();
	}

	/**
	 * Sends an armed switch-back right now, ignoring the wait. Only for the path where the module
	 * is going away and nothing of its own is in flight any more — a run that is still working
	 * must go through {@link #flush()}.
	 */
	public void flushNow() {
		if (slot < 0) {
			return;
		}
		InventoryUtils.setInvSlot(slot);
		clear();
	}

	/** The armed slot, or -1. Read-only: it never arms or advances the hold. */
	public int slot() {
		return slot;
	}

	public boolean isArmed() {
		return slot >= 0;
	}

	/** Drops an armed switch-back without sending it (the module is going away). */
	public void clear() {
		slot = -1;
		ticksLeft = 0;
	}
}
