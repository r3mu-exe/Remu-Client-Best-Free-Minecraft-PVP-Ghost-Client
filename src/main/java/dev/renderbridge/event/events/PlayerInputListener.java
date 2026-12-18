package dev.renderbridge.event.events;

import dev.renderbridge.event.Event;
import dev.renderbridge.event.Listener;
import net.minecraft.util.PlayerInput;

import java.util.ArrayList;

/**
 * The movement input the game has just built for this tick, offered before it is used.
 *
 * <p>{@code KeyboardInput.tick()} turns the key bindings into a {@link PlayerInput} record and the
 * player's tick consumes it immediately; there is no later point at which a module could both read
 * that input and change it. So the client's input is read here - {@link PlayerInputEvent#getInput()}
 * is the record the tick is about to use, and whoever handles the event may hand a different one
 * back with {@link PlayerInputEvent#setInput(PlayerInput)}.
 *
 * <p>The one caller so far is FreeCam: it turns the player's WASD into camera movement and gives the
 * body back {@link PlayerInput#DEFAULT}, which is what leaves the player standing still while the
 * camera travels. Note that the replacement is <b>unconditional</b> in the event's own terms - a
 * handler that returns {@code null} is treated by the mixin as {@code DEFAULT} - so an event nobody
 * handles changes nothing.
 */
public interface PlayerInputListener extends Listener {
	void onPlayerInput(PlayerInputEvent event);

	class PlayerInputEvent extends Event<PlayerInputListener> {
		public PlayerInput input;

		public PlayerInputEvent(PlayerInput input) {
			this.input = input;
		}

		public PlayerInput getInput() {
			return input;
		}

		public void setInput(PlayerInput input) {
			this.input = input;
		}

		@Override
		public void fire(ArrayList<PlayerInputListener> listeners) {
			listeners.forEach(listener -> listener.onPlayerInput(this));
		}

		@Override
		public Class<PlayerInputListener> getListenerType() {
			return PlayerInputListener.class;
		}
	}
}
