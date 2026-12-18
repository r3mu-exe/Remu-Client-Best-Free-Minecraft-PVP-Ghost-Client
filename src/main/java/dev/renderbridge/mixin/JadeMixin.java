package dev.renderbridge.mixin;

import dev.renderbridge.compat.CompatFacade;
import dev.renderbridge.event.EventDispatcher;
import dev.renderbridge.event.events.InputCallbackHolder;
import dev.renderbridge.event.events.SprintListener;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Echo-style sprint key interception.
 *
 * When vanilla checks keySprint.isPressed() to decide if player wants to sprint,
 * we intercept and fire a SprintEvent. If HitLightingColor sets the flag,
 * the event returns false → vanilla thinks sprint key is NOT held → doesn't sprint.
 *
 * This is MUCH less invasive than:
 * - SprintBlockMixin (canceling setSprinting at entity level)
 * - KeyboardInputMixin (overriding key state globally)
 *
 * It also carries CritAssist's forward-key hand-off: for the one swing the
 * Triggerbot's airborne-forward guard would refuse, the forward key reads as
 * released so the guard lets the crit land.
 */
@Mixin(KeyBinding.class)
public class JadeMixin {

    @Shadow
    private boolean pressed;

    @Inject(method = "isPressed", at = @At("HEAD"), cancellable = true)
    private void onIsPressed(CallbackInfoReturnable<Boolean> cir) {
        var mc = MinecraftClient.getInstance();
        if (mc == null || mc.options == null || mc.player == null) return;

        // CritAssist handed the forward key off (see SparkColorMapper.airWReleaseWanted).
        if (InputCallbackHolder.releasedForwardForCrit && (Object) this == mc.options.forwardKey) {
            cir.setReturnValue(false);
            return;
        }

        var movementState = CompatFacade.movementKeyState;
        if (movementState != null) {
            Boolean simulated = movementState.apply((KeyBinding) (Object) this);
            if (simulated != null) {
                cir.setReturnValue(simulated);
                return;
            }
        }

        // Only intercept the sprint key
        if ((Object) this != mc.options.sprintKey) return;

        SprintListener.SprintEvent event = new SprintListener.SprintEvent(this.pressed);
        EventDispatcher.fire(event);

        if (event.isOverridden()) {
            cir.setReturnValue(event.shouldSprint());
        }
    }
}
