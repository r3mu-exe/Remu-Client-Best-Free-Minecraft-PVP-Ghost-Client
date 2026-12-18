package dev.renderbridge.event.events;

import dev.renderbridge.event.Event;
import dev.renderbridge.event.Listener;

import java.util.ArrayList;

public interface MovementPacketListener extends Listener {
	/**
	 * Fired at the HEAD of {@code sendMovementPackets}, before the outgoing move packet is built:
	 * a listener that writes the player's angles here puts them <b>into the packet</b>.
	 */
	void onSendMovementPackets();

	/**
	 * Fired at every RETURN of {@code sendMovementPackets}, after the packet has been built and
	 * sent: the mirror of {@link #onSendMovementPackets()}, so a write made on the way in can be
	 * undone on the way out and the camera never renders it. Every return is covered on purpose -
	 * a TAIL-only inject skips early returns, and a pitch that survives the method is a camera
	 * that dives.
	 *
	 * <p>Default so the two listeners that predate it are unaffected.
	 */
	default void onSendMovementPacketsEnd() {
	}

	class MovementPacketEvent extends Event<MovementPacketListener> {
		@Override
		public void fire(ArrayList<MovementPacketListener> listeners) {
			listeners.forEach(MovementPacketListener::onSendMovementPackets);
		}

		@Override
		public Class<MovementPacketListener> getListenerType() {
			return MovementPacketListener.class;
		}
	}

	class MovementPacketEndEvent extends Event<MovementPacketListener> {
		@Override
		public void fire(ArrayList<MovementPacketListener> listeners) {
			listeners.forEach(MovementPacketListener::onSendMovementPacketsEnd);
		}

		@Override
		public Class<MovementPacketListener> getListenerType() {
			return MovementPacketListener.class;
		}
	}
}
