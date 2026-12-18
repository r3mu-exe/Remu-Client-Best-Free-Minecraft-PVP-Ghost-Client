package dev.renderbridge.mixin;

import dev.renderbridge.engine.hit.AnimationLock;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.entity.damage.DamageSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import static dev.renderbridge.engine.hit.HitTracker.client;
import static dev.renderbridge.engine.hit.HitTracker.isToggled;
import static dev.renderbridge.engine.hit.HitTracker.lastAttack;
import static dev.renderbridge.engine.hit.HitTracker.withinFight;

@Mixin(ClientPlayNetworkHandler.class)
public abstract class MicaMixin {
	@ModifyArg(method = "onEntityDamage(Lnet/minecraft/network/packet/s2c/play/EntityDamageS2CPacket;)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/Entity;onDamaged(Lnet/minecraft/entity/damage/DamageSource;)V"))
	private DamageSource onEntityDamage(DamageSource damageSource) {
		if (damageSource != null && damageSource.getAttacker() != null && client != null && client.player != null
				&& client.player.getId() == damageSource.getAttacker().getId()
				&& isToggled() && withinFight && System.currentTimeMillis() - lastAttack <= 1000) {
			return new AnimationLock(damageSource);
		}
		return damageSource;
	}
}
