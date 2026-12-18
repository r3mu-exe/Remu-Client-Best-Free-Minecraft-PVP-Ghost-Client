package dev.renderbridge.mixin;

import dev.renderbridge.util.InputState;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(KeyBinding.class)
public abstract class InkMixin {

	@Shadow
	private InputUtil.Key boundKey;

	@Inject(method = "isPressed", at = @At("HEAD"), cancellable = true)
	private void renderbridge$heldButtonPressed(CallbackInfoReturnable<Boolean> cir) {
		int code = boundKey.getCode();
		if (isMouseButton(code) && InputState.isPressed(code)) {
			cir.setReturnValue(true);
		}
	}

	private static boolean isMouseButton(int code) {
		return code >= GLFW.GLFW_MOUSE_BUTTON_1 && code <= GLFW.GLFW_MOUSE_BUTTON_LAST;
	}
}
