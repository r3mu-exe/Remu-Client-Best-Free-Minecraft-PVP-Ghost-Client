package dev.renderbridge.mixin;

import dev.renderbridge.event.EventDispatcher;
import dev.renderbridge.event.events.ButtonListener;
import dev.renderbridge.util.SyntheticInput;
import net.minecraft.client.Keyboard;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.input.KeyInput;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Keyboard.class)
public class IvoryMixin {
	@Shadow
	@Final
	private MinecraftClient client;

	@Inject(method = "onKey", at = @At("HEAD"))
	private void onPress(long window, int action, KeyInput input, CallbackInfo ci) {
		// Only react to keys while the window is focused — never while minimized or
		// alt-tabbed (prevents toggles from stale/background key state).
		if (GLFW.glfwGetWindowAttrib(window, GLFW.GLFW_FOCUSED) != GLFW.GLFW_TRUE) return;
		SyntheticInput.onButtonEvent(input.key(), action);
		EventDispatcher.fire(new ButtonListener.ButtonEvent(input.key(), window, action));
	}
}

