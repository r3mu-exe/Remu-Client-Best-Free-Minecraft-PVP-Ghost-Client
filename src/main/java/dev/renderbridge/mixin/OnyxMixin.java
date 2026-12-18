package dev.renderbridge.mixin;

import dev.renderbridge.engine.hit.HitTracker;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.network.packet.s2c.play.PlaySoundS2CPacket;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPlayNetworkHandler.class)
public abstract class OnyxMixin {
	@Inject(method = "onPlaySound(Lnet/minecraft/network/packet/s2c/play/PlaySoundS2CPacket;)V", at = @At("HEAD"), cancellable = true)
	private void onPlaySound(PlaySoundS2CPacket packet, CallbackInfo ci) {
		if (!MinecraftClient.getInstance().isOnThread()) return;
		if (!HitTracker.isToggled()) return;
		if (HitTracker.client == null || HitTracker.client.player == null || HitTracker.target == null) return;
		if (System.currentTimeMillis() - HitTracker.lastAttack > 1000) return;

		String id = packet.getSound().getKey().isPresent() ? packet.getSound().getKey().get().toString() : "";
		if (!id.contains("hurt") && !id.contains("attack") && !id.contains("hit")) return;

		Vec3d location = new Vec3d(packet.getX(), packet.getY(), packet.getZ());
		Vec3d targetPos = HitTracker.getBasePosition(HitTracker.target);
		if (location.squaredDistanceTo(targetPos) > 40) return;

		ci.cancel();
	}
}
