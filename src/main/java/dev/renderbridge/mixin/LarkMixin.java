package dev.renderbridge.mixin;

import dev.renderbridge.compat.CompatFacade;
import dev.renderbridge.compat.PointerCapture;
import dev.renderbridge.event.EventDispatcher;
import dev.renderbridge.event.events.ButtonListener;
import dev.renderbridge.event.events.MouseMoveListener;
import dev.renderbridge.event.events.MouseUpdateListener;
import dev.renderbridge.util.SyntheticInput;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.Mouse;
import net.minecraft.client.input.MouseInput;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Mouse.class)
public abstract class LarkMixin {
	@Shadow @Final private MinecraftClient client;
	@Shadow public abstract double getX();
	@Shadow public abstract double getY();

	@Unique private double renderbridge$lastMouseX;
	@Unique private double renderbridge$lastMouseY;
	@Unique private boolean renderbridge$initialized;
	/**
	 * Created on first use by {@link #buttonStates()}.
	 *
	 * <p>It used to be a {@code final} field with an initialiser, which never ran: a mixin is
	 * merged into the target class, so the mixin's own constructor - where a field initialiser
	 * lives - is never executed, and the merged field stayed {@code null} until the game threw
	 * {@code NullPointerException: Cannot read the array length} on the first mouse tick. Only
	 * static initialisers are merged; anything else has to be built lazily.
	 */
	@Unique private int[] renderbridge$buttonStates;

	@Unique private int[] buttonStates() {
		int[] states = renderbridge$buttonStates;
		if (states == null) {
			states = new int[GLFW.GLFW_MOUSE_BUTTON_LAST + 1];
			renderbridge$buttonStates = states;
		}
		return states;
	}

	@Inject(method = "onCursorPos", at = @At("HEAD"), cancellable = true)
	private void stopCapturedPointer(long window, double x, double y, CallbackInfo ci) {
		if (window == client.getWindow().getHandle() && PointerCapture.owns(client.currentScreen)) {
			ci.cancel();
		}
	}

	@Inject(method = "onMouseButton", at = @At("HEAD"), cancellable = true)
	private void captureKeybindMouseButton(long window, MouseInput input, int action, CallbackInfo ci) {
		// Deliver mouse-button events straight from the GLFW callback, mirroring how
		// keyboard events are delivered (KeyboardMixin). The previous path only polled
		// glfwGetMouseButton from Mouse.tick() at frame rate, so quick side-button
		// clicks (mouse 4/5+) that started AND ended between two frames were dropped
		// entirely â€” module keybinds and activation keys bound to mouse buttons
		// appeared dead. Syncing the polled state here also stops the tick poll from
		// re-firing the same transition (no double toggles).
		int[] states = buttonStates();
		int button = input.button();
		boolean captured = window == client.getWindow().getHandle() && PointerCapture.owns(client.currentScreen);
		if (button >= 0 && button < states.length) {
			states[button] = action;
			if (GLFW.glfwGetWindowAttrib(window, GLFW.GLFW_FOCUSED) == GLFW.GLFW_TRUE) {
				// Attribute before announcing: a SendInput/Robot edge arrives here as an ordinary
				// GLFW callback, and SyntheticInput is what keeps the two apart.
				SyntheticInput.onButtonEvent(button, action);
				if (!captured) EventDispatcher.fire(new ButtonListener.ButtonEvent(button, window, action));
			}
		}
		if (captured) {
			ci.cancel();
			return;
		}

		// Settings screens live in core.bin (injected after auth), so the check goes
		// through CompatFacade reflection â€” a direct reference would throw
		// NoClassDefFoundError on the first click before core is loaded.
		if (action == GLFW.GLFW_PRESS && CompatFacade.captureMouseKeybind(client.currentScreen, input.button())) {
			ci.cancel();
		}
	}

	@Inject(method = "tick", at = @At("TAIL"))
	private void onMouseUpdate(CallbackInfo ci) {
		boolean captured = PointerCapture.owns(client.currentScreen);
		if (!captured) EventDispatcher.fire(new MouseUpdateListener.MouseUpdateEvent());
		long window = client.getWindow().getHandle();

		// While the window is minimized/unfocused GLFW button state is stale; polling
		// it fires bogus press/release transitions on restore. Only poll when focused.
		if (GLFW.glfwGetWindowAttrib(window, GLFW.GLFW_FOCUSED) != GLFW.GLFW_TRUE) return;

		double x = getX();
		double y = getY();

		if (!renderbridge$initialized) {
			renderbridge$initialized = true;
			renderbridge$lastMouseX = x;
			renderbridge$lastMouseY = y;

			int[] states = buttonStates();
			for (int button = 0; button < states.length; button++) {
				states[button] = GLFW.glfwGetMouseButton(window, button);
			}
			return;
		}

		if (x != renderbridge$lastMouseX || y != renderbridge$lastMouseY) {
			renderbridge$lastMouseX = x;
			renderbridge$lastMouseY = y;
			if (!captured) EventDispatcher.fire(new MouseMoveListener.MouseMoveEvent(window, x, y));
		}

		int[] states = buttonStates();
		for (int button = 0; button < states.length; button++) {
			int state = GLFW.glfwGetMouseButton(window, button);
			if (state != states[button]) {
				states[button] = state;
				SyntheticInput.onButtonEvent(button, state);
				if (!captured) EventDispatcher.fire(new ButtonListener.ButtonEvent(button, window, state));
			}
		}
	}
}
