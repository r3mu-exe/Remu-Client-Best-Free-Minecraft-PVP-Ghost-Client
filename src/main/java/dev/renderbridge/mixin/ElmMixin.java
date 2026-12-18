package dev.renderbridge.mixin;

import dev.renderbridge.compat.CompatFacade;
import net.minecraft.client.MinecraftClient;
import org.spongepowered.asm.mixin.Unique;
import dev.renderbridge.engine.hit.AnimationLock;
import dev.renderbridge.engine.hit.HitTracker;
import dev.renderbridge.engine.hit.AnimationScope;
import net.minecraft.entity.LimbAnimator;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.sound.SoundEvent;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LivingEntity.class)
public abstract class ElmMixin {
	@Unique private boolean renderbridge$movementAnglesApplied;
	@Unique private float renderbridge$movementYaw;
	@Unique private float renderbridge$movementPitch;

	// Apply Echo's movement query after reading input, and restore the camera angles on return.
	@Inject(method = "tickMovement", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/entity/LivingEntity;tickMovementInput()V", shift = At.Shift.AFTER))
	private void renderbridge$applyMovementAngles(CallbackInfo ci) {
		LivingEntity entity = (LivingEntity) (Object) this;
		if (entity != MinecraftClient.getInstance().player || CompatFacade.quellDispatch == null) return;
		float yaw = entity.getYaw();
		float pitch = entity.getPitch();
		float[] angles = CompatFacade.quellAngles(6, yaw, pitch, 1.0F);
		if (angles[0] == yaw && angles[1] == pitch) return;
		renderbridge$movementAnglesApplied = true;
		renderbridge$movementYaw = yaw;
		renderbridge$movementPitch = pitch;
		entity.setYaw(angles[0]);
		entity.setPitch(angles[1]);
	}

	@Inject(method = "tickMovement", at = @At("RETURN"))
	private void renderbridge$restoreMovementAngles(CallbackInfo ci) {
		if (!renderbridge$movementAnglesApplied) return;
		renderbridge$movementAnglesApplied = false;
		LivingEntity entity = (LivingEntity) (Object) this;
		entity.setYaw(renderbridge$movementYaw);
		entity.setPitch(renderbridge$movementPitch);
	}

	@Shadow @Nullable private DamageSource lastDamageSource;
	@Shadow private long lastDamageTime;
	@Shadow @Final public LimbAnimator limbAnimator;
	@Shadow public int maxHurtTime;
	@Shadow public int hurtTime;
	@Shadow protected abstract void playHurtSound(DamageSource damageSource);

	@Inject(method = "onDamaged", at = @At("HEAD"), cancellable = true)
	private void onPlayerDamaged(DamageSource damageSource, CallbackInfo ci) {
		if (damageSource instanceof AnimationLock) {
			LivingEntity entity = (LivingEntity) (Object) this;
			entity.timeUntilRegen = 20;
			lastDamageSource = damageSource;
			lastDamageTime = entity.getEntityWorld().getTime();
			if (HitTracker.client != null && HitTracker.client.player != null
					&& HitTracker.client.player.getId() == entity.getId()) playHurtSound(damageSource);
			ci.cancel();
		}

		if (damageSource instanceof AnimationScope) {
			limbAnimator.setSpeed(1.5F);
			maxHurtTime = 10;
			hurtTime = maxHurtTime;
			ci.cancel();
		}
	}
}
