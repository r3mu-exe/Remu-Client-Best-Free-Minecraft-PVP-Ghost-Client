package dev.renderbridge.mixin;

import dev.renderbridge.compat.CompatFacade;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.network.packet.s2c.play.BlockUpdateS2CPacket;
import net.minecraft.network.packet.s2c.play.EntityVelocityUpdateS2CPacket;
import net.minecraft.network.packet.s2c.play.ExplosionS2CPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPlayNetworkHandler.class)
public class DuneMixin {

	@Inject(method = "onBlockUpdate", at = @At("TAIL"))
	private void renderbridge$cellUpdate(BlockUpdateS2CPacket packet, CallbackInfo ci) {
		var listener = CompatFacade.onCellUpdate;
		if (listener != null) listener.accept(packet.getPos(), packet.getState());
	}

	@Inject(method = "onEntityVelocityUpdate", at = @At("HEAD"))
	private void renderbridge_applyPacket(EntityVelocityUpdateS2CPacket packet, CallbackInfo ci) {
		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc == null || mc.player == null || mc.world == null) return;
		if (packet.getEntityId() != mc.player.getId()) return;

		CompatFacade.handleMovement(packet, ci);
	}

	@Inject(method = "onExplosion", at = @At("HEAD"))
	private void renderbridge_applyBoom(ExplosionS2CPacket packet, CallbackInfo ci) {
		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc == null || mc.player == null || mc.world == null) return;

		CompatFacade.handleExplosion(packet, ci);
	}
}
