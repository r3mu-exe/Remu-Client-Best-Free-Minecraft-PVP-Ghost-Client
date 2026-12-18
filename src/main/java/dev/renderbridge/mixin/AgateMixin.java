package dev.renderbridge.mixin;

import dev.renderbridge.compat.SpanCompat;
import net.minecraft.client.MinecraftClient;
import net.minecraft.component.type.AttackRangeComponent;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(AttackRangeComponent.class)
public class AgateMixin {

	@Inject(method = "getEffectiveMaxRange", at = @At("RETURN"), cancellable = true)
	private void onGetEffectiveMaxRange(Entity entity, CallbackInfoReturnable<Float> cir) {
		if (SpanCompat.spanReach
				&& entity == MinecraftClient.getInstance().player
				&& (!SpanCompat.spanReachGate || SpanCompat.spanHeld())) {
			cir.setReturnValue(cir.getReturnValueF() + (SpanCompat.spanLength - 3.0F));
		}
	}
}
