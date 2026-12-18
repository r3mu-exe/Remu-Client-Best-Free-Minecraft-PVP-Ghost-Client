package dev.renderbridge.mixin;

import dev.renderbridge.compat.CompatFacade;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LivingEntity.class)
public abstract class KnotMixin {
    @Inject(method = "jump", at = @At("RETURN"))
    private void onLocalJump(CallbackInfo ci) {
        var player = MinecraftClient.getInstance().player;
        if (player != null && (Object) this == player) {
            CompatFacade.visualJumpOrigin = player.getEntityPos();
            CompatFacade.visualJumpSequence++;
        }
    }
    @Inject(method = "getHandSwingDuration", at = @At("HEAD"), cancellable = true)
    private void renderbridge$swingDuration(CallbackInfoReturnable<Integer> cir) {
        if ((Object) this != MinecraftClient.getInstance().player || !CompatFacade.overridesSwingDuration()) return;
        cir.setReturnValue(CompatFacade.swingDurationTicks());
    }
}
