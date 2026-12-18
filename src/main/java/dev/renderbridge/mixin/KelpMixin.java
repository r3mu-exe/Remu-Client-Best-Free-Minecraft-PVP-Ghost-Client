package dev.renderbridge.mixin;

import dev.renderbridge.compat.Access;
import dev.renderbridge.compat.GaitCompat;
import net.minecraft.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LivingEntity.class)
public abstract class KelpMixin {
    /**
     * Jump cooldown reset, applied the instant a jump writes the vanilla cooldown.
     * Mirrors DostiMostClient's {@code KelpMixin} tail inject for NoJumpDelay.
     */
    @Inject(method = "jump", at = @At("TAIL"))
    private void renderbridge$resetJumpCooldown(CallbackInfo ci) {
        if (GaitCompat.gaitJump) {
            Access.jumpingCooldown((LivingEntity) (Object) this, 0);
        }
    }
}
