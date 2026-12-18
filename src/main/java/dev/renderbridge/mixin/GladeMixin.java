package dev.renderbridge.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.renderbridge.event.EventDispatcher;
import dev.renderbridge.event.CursorDragState;
import dev.renderbridge.event.events.HandledScreenMouseListener;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.screen.slot.Slot;
import net.minecraft.screen.slot.SlotActionType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(HandledScreen.class)
public abstract class GladeMixin {

    // --- mouseClicked ---
    @Inject(method = "mouseClicked", at = @At("HEAD"))
    private void onCursorClicked(Click click, boolean bl, CallbackInfoReturnable<Boolean> cir) {
        HandledScreen<?> self = (HandledScreen<?>) (Object) this;
        EventDispatcher.fire(new HandledScreenMouseListener.HandledScreenClickEvent(self, click, bl));
    }

    // Suppress vanilla onMouseClick during RMB drag
    @WrapOperation(
        method = "mouseClicked",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/gui/screen/ingame/HandledScreen;onMouseClick(Lnet/minecraft/screen/slot/Slot;IILnet/minecraft/screen/slot/SlotActionType;)V"
        )
    )
    private void suppressClickDuringRmbDrag(HandledScreen<?> screen, Slot slot, int button, int action, SlotActionType actionType, Operation<Void> original) {
        if (CursorDragState.isRmbDragActive()) {
            return;
        }
        original.call(screen, slot, button, action, actionType);
    }

    // --- mouseDragged ---
    @Inject(method = "mouseDragged", at = @At("HEAD"))
    private void onCursorDragged(Click click, double dx, double dy, CallbackInfoReturnable<Boolean> cir) {
        HandledScreen<?> self = (HandledScreen<?>) (Object) this;
        EventDispatcher.fire(new HandledScreenMouseListener.HandledScreenDragEvent(self, click, dx, dy));
    }

    // --- mouseReleased ---
    @Inject(method = "mouseReleased", at = @At("RETURN"))
    private void onCursorReleased(Click click, CallbackInfoReturnable<Boolean> cir) {
        HandledScreen<?> self = (HandledScreen<?>) (Object) this;
        EventDispatcher.fire(new HandledScreenMouseListener.HandledScreenReleaseEvent(self, click));
    }

    // Suppress ALL vanilla onMouseClick calls in mouseReleased during RMB drag
    @WrapOperation(
        method = "mouseReleased",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/gui/screen/ingame/HandledScreen;onMouseClick(Lnet/minecraft/screen/slot/Slot;IILnet/minecraft/screen/slot/SlotActionType;)V"
        )
    )
    private void suppressReleaseClicksDuringRmbDrag(HandledScreen<?> screen, Slot slot, int button, int action, SlotActionType actionType, Operation<Void> original) {
        if (CursorDragState.isRmbDragActive()) {
            return;
        }
        original.call(screen, slot, button, action, actionType);
    }
}
