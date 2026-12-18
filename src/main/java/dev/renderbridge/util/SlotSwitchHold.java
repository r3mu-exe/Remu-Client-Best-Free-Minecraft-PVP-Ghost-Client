package dev.renderbridge.util;

import static dev.renderbridge.engine.DynamicLightingEngine.mc;

/**
 * Keeps a macro's hotbar switch on screen before the macro acts on it.
 *
 * <p>The anchor macros used to select the glowstone slot and fire the placement in
 * the same tick. The server resolved that interaction correctly, but the client only
 * ever rendered the <em>end</em> state of the tick: the selection had already moved on
 * (or back to the original slot) before the hotbar was drawn, so the switch the player
 * asked for was never visible — the anchor charged "out of nowhere".
 *
 * <p>This helper holds the target slot selected for a configured number of ticks before
 * letting the caller act. A hold of {@code 0} keeps the old behaviour (select and act in
 * the same tick); every tick above that is one client frame in which the hotbar really
 * shows the switched item.
 *
 * <p>Selection goes through {@link InventoryUtils#setInvSlot(int)}, so the server is told
 * about the slot immediately — the interaction that follows is still resolved against the
 * item the player sees.
 */
public final class SlotSwitchHold {

	/** The slot the hold window is currently running for; -1 = idle. */
	private int heldSlot = -1;
	/** Ticks left before the caller may act; 0 = ready. */
	private int ticksLeft;

	/**
	 * @return {@code true} once {@code slot} has stayed selected for {@code holdTicks} ticks
	 */
	public boolean ready(int slot, int holdTicks) {
		if (slot < 0 || slot > 8 || mc == null || mc.player == null) {
			return false;
		}
		if (mc.player.getInventory().getSelectedSlot() != slot) {
			InventoryUtils.setInvSlot(slot);
		}
		return step(slot, holdTicks);
	}

	/**
	 * The hold window on its own — no client involved.
	 *
	 * <p>Re-arms whenever the target slot changes, or when something else (the player's
	 * own hotbar scroll, another macro, a server slot update) moved the selection away
	 * from the slot this window was opened for.
	 */
	boolean step(int slot, int holdTicks) {
		if (heldSlot != slot) {
			heldSlot = slot;
			ticksLeft = Math.max(0, holdTicks);
		}
		if (ticksLeft > 0) {
			ticksLeft--;
			return false;
		}
		return true;
	}

	/** True while the hold window is still running, without changing it. */
	public boolean isHolding() {
		return ticksLeft > 0;
	}

	public void reset() {
		heldSlot = -1;
		ticksLeft = 0;
	}
}
