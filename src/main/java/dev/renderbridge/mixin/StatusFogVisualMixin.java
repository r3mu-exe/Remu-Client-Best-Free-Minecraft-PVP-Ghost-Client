package dev.renderbridge.mixin;

import dev.renderbridge.compat.CompatFacade;
import net.minecraft.client.render.fog.StatusEffectFogModifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(StatusEffectFogModifier.class)
public abstract class StatusFogVisualMixin {
    @Inject(method = "shouldApply", at = @At("HEAD"), cancellable = true)
    private void removeStatusFog(CallbackInfoReturnable<Boolean> cir) {
        if (CompatFacade.removesVisual(CompatFacade.REMOVE_EFFECTS)) cir.setReturnValue(false);
    }
}
