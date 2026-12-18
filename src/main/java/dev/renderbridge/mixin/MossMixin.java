package dev.renderbridge.mixin;

import dev.renderbridge.compat.SpanCompat;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(PlayerEntity.class)
public class MossMixin {

    @Inject(method = "getEntityInteractionRange", at = @At("RETURN"), cancellable = true)
    private void onGetEntityInteractionRange(CallbackInfoReturnable<Double> cir) {
        PlayerEntity self = (PlayerEntity) (Object) this;
        if (self == MinecraftClient.getInstance().player && SpanCompat.spanReach
                && (!SpanCompat.spanReachGate || SpanCompat.spanHeld())) {
            cir.setReturnValue(cir.getReturnValueD() + (SpanCompat.spanLength - 3.0));
        }
    }
}
