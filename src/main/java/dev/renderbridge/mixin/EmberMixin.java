package dev.renderbridge.mixin;

import dev.renderbridge.compat.SpanCompat;
import dev.renderbridge.compat.CompatFacade;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Entity.class)
public class EmberMixin {

	@Inject(method = "getRotationVec", at = @At("HEAD"), cancellable = true)
	private void renderbridge$lookVector(float tickProgress, CallbackInfoReturnable<Vec3d> cir) {
		Entity entity = (Entity) (Object) this;
		if (entity != MinecraftClient.getInstance().player) return;
		float yaw = entity.getYaw(tickProgress);
		float pitch = entity.getPitch(tickProgress);
		float[] angles = CompatFacade.quellAngles(0, yaw, pitch, tickProgress);
		if (angles[0] != yaw || angles[1] != pitch) {
			cir.setReturnValue(Vec3d.fromPolar(angles[1], angles[0]));
		}
	}

	@Inject(method = "getHeadRotationVector", at = @At("HEAD"), cancellable = true)
	private void renderbridge$headVector(CallbackInfoReturnable<Vec3d> cir) {
		Entity entity = (Entity) (Object) this;
		if (entity != MinecraftClient.getInstance().player) return;
		float yaw = entity.getHeadYaw();
		float pitch = entity.getPitch();
		float[] angles = CompatFacade.quellAngles(0, yaw, pitch, 1.0F);
		if (angles[0] != yaw || angles[1] != pitch) {
			cir.setReturnValue(Vec3d.fromPolar(angles[1], angles[0]));
		}
	}

	@Inject(method = "getTargetingMargin", at = @At("HEAD"), cancellable = true)
	private void onGetTargetingMargin(CallbackInfoReturnable<Float> cir) {
		if (!SpanCompat.spanArmed) return;

		MinecraftClient mc = MinecraftClient.getInstance();
		Entity self = (Entity) (Object) this;
		if (mc.player == null || self == mc.player) return;

		boolean isPlayer = self instanceof PlayerEntity;
		boolean isMob = !isPlayer && self instanceof LivingEntity && SpanCompat.spanKinds;
		if (!(isPlayer || isMob)) return;

		// Expansion only applies within the configured max distance.
		if (SpanCompat.spanRange > 0.0F && self.squaredDistanceTo(mc.player) > SpanCompat.spanRange * SpanCompat.spanRange) return;
		if (SpanCompat.spanGate && !SpanCompat.spanHeld()) return;

		cir.setReturnValue(SpanCompat.spanWidth);
	}
}
