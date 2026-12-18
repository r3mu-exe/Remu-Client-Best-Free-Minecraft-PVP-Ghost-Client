package dev.renderbridge.mixin;

import dev.renderbridge.compat.InputCompat;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(KeyBinding.class)
public class NimbusMixin {
    @Shadow @Final private InputUtil.Key defaultKey;
    @Shadow private boolean pressed;

    @Inject(method = "isPressed", at = @At("HEAD"), cancellable = true)
    public void onGetPressed(CallbackInfoReturnable<Boolean> cir) {
        if (!InputCompat.ENABLED) return;

        if (this.defaultKey.getCode() == InputUtil.GLFW_KEY_A) {
            if (this.pressed) {
                if (InputCompat.RIGHT_SIDE_LAST_PRESS_TIME == 0) { cir.setReturnValue(true); cir.cancel(); return; }
                cir.setReturnValue(InputCompat.RIGHT_SIDE_LAST_PRESS_TIME <= InputCompat.LEFT_SIDE_LAST_PRESS_TIME);
                cir.cancel();
            }
        } else if (this.defaultKey.getCode() == InputUtil.GLFW_KEY_D) {
            if (this.pressed) {
                if (InputCompat.LEFT_SIDE_LAST_PRESS_TIME == 0) { cir.setReturnValue(true); cir.cancel(); return; }
                cir.setReturnValue(InputCompat.LEFT_SIDE_LAST_PRESS_TIME <= InputCompat.RIGHT_SIDE_LAST_PRESS_TIME);
                cir.cancel();
            }
        } else if (this.defaultKey.getCode() == InputUtil.GLFW_KEY_W) {
            if (this.pressed) {
                if (InputCompat.BACKWARD_SIDE_LAST_PRESS_TIME == 0) { cir.setReturnValue(true); cir.cancel(); return; }
                cir.setReturnValue(InputCompat.BACKWARD_SIDE_LAST_PRESS_TIME <= InputCompat.FORWARD_SIDE_LAST_PRESS_TIME);
                cir.cancel();
            }
        } else if (this.defaultKey.getCode() == InputUtil.GLFW_KEY_S) {
            if (this.pressed) {
                if (InputCompat.FORWARD_SIDE_LAST_PRESS_TIME == 0) { cir.setReturnValue(true); cir.cancel(); return; }
                cir.setReturnValue(InputCompat.FORWARD_SIDE_LAST_PRESS_TIME <= InputCompat.BACKWARD_SIDE_LAST_PRESS_TIME);
                cir.cancel();
            }
        }
    }

    @Inject(method = "setPressed", at = @At("HEAD"))
    public void setPressed(boolean pressed, CallbackInfo ci) {
        if (!InputCompat.ENABLED) return;

        if (this.defaultKey.getCode() == InputUtil.GLFW_KEY_A) {
            InputCompat.LEFT_SIDE_LAST_PRESS_TIME = pressed ? System.currentTimeMillis() : 0;
        } else if (this.defaultKey.getCode() == InputUtil.GLFW_KEY_D) {
            InputCompat.RIGHT_SIDE_LAST_PRESS_TIME = pressed ? System.currentTimeMillis() : 0;
        } else if (this.defaultKey.getCode() == InputUtil.GLFW_KEY_W) {
            InputCompat.FORWARD_SIDE_LAST_PRESS_TIME = pressed ? System.currentTimeMillis() : 0;
        } else if (this.defaultKey.getCode() == InputUtil.GLFW_KEY_S) {
            InputCompat.BACKWARD_SIDE_LAST_PRESS_TIME = pressed ? System.currentTimeMillis() : 0;
        }
    }
}


