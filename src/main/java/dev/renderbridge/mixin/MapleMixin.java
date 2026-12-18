package dev.renderbridge.mixin;

import dev.renderbridge.compat.GaitCompat;
import net.minecraft.client.network.ClientPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ClientPlayerEntity.class)
public class MapleMixin {
	@Inject(method = "getActiveItemSpeedMultiplier", at = @At("HEAD"), cancellable = true)
	private void onItemPace(CallbackInfoReturnable<Float> cir) {
		if (GaitCompat.gaitDrag) {
			cir.setReturnValue(1.0F);
		}
	}
}
