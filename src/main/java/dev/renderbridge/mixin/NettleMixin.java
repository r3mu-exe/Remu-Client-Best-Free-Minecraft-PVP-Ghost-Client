package dev.renderbridge.mixin;

import dev.renderbridge.engine.hit.HitTracker;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPlayerEntity.class)
public abstract class NettleMixin {
	@Inject(method = "addCritParticles", at = @At("HEAD"), cancellable = true)
	private void cancelCritParticles(Entity target, CallbackInfo ci) {
		if (HitTracker.isToggled()) ci.cancel();
	}

	@Inject(method = "addEnchantedHitParticles", at = @At("HEAD"), cancellable = true)
	private void cancelEnchantedParticles(Entity target, CallbackInfo ci) {
		if (HitTracker.isToggled()) ci.cancel();
	}
}
