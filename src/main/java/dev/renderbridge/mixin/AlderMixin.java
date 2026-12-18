package dev.renderbridge.mixin;

import dev.renderbridge.engine.hit.HitRecord;
import dev.renderbridge.engine.hit.HitTracker;
import dev.renderbridge.compat.PaleCompat;
import dev.renderbridge.compat.PointerCapture;
import dev.renderbridge.event.EventDispatcher;
import dev.renderbridge.event.events.AttackListener;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerInteractionManager;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.decoration.ArmorStandEntity;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Items;
import net.minecraft.screen.slot.SlotActionType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import static dev.renderbridge.engine.hit.HitTracker.client;
import static dev.renderbridge.engine.hit.HitTracker.fighting;
import static dev.renderbridge.engine.hit.HitTracker.fightStartedAt;
import static dev.renderbridge.engine.hit.HitTracker.hitByAnother;
import static dev.renderbridge.engine.hit.HitTracker.hitWasFarFromPrevious;
import static dev.renderbridge.engine.hit.HitTracker.lastAttack;
import static dev.renderbridge.engine.hit.HitTracker.lastAttackLocation;
import static dev.renderbridge.engine.hit.HitTracker.lastTarget;
import static dev.renderbridge.engine.hit.HitTracker.newTarget;
import static dev.renderbridge.engine.hit.HitTracker.moveIsReset;
import static dev.renderbridge.engine.hit.HitTracker.targetHasShield;
import static dev.renderbridge.engine.hit.HitTracker.targetIsBlocking;
import static dev.renderbridge.engine.hit.HitTracker.updateFightState;

@Mixin(ClientPlayerInteractionManager.class)
public abstract class AlderMixin {
	@Inject(method = "clickSlot", at = @At("HEAD"), cancellable = true)
	private void guardCapturedSlots(int syncId, int slot, int button, SlotActionType action, PlayerEntity player,
	                                CallbackInfo ci) {
		MinecraftClient minecraft = MinecraftClient.getInstance();
		if (minecraft != null && !PointerCapture.allowSlotClick(minecraft.currentScreen, syncId, slot, button, action)) {
			ci.cancel();
		}
	}

	@Inject(method = "attackEntity", at = @At("HEAD"), cancellable = true)
	private static void onPlayerAttack(PlayerEntity player, Entity target, CallbackInfo ci) {
		if (client == null || client.player == null
				|| !(target instanceof LivingEntity) || target instanceof ArmorStandEntity
				|| !target.isAlive() || target.isInvulnerable()) return;

		AttackListener.AttackEvent attackEvent = new AttackListener.AttackEvent(target);
		EventDispatcher.fire(attackEvent);
		if (attackEvent.isCancelled()) {
			ci.cancel();
			return;
		}
		if (target instanceof PlayerEntity playerTarget && !PaleCompat.paleHeld()) {
			PaleCompat.paleLock(playerTarget);
		}

		// ─── Existing hit-tracking logic ──────────────────────────────
		HitTracker.target = (LivingEntity) target;

		long sinceLastHit = System.currentTimeMillis() - lastAttack;
		boolean hitEarly = sinceLastHit < 475;

		HitRecord hit = new HitRecord();
		hit.target = HitTracker.target;
		hit.cooldown = client.player.getAttackCooldownProgress(0.5f);
		hit.tooEarlyForDamage = hitEarly;
		hit.tooEarlyForSpecial = hit.cooldown <= 0.9f;
		hit.hadShield = targetHasShield;
		hit.wasBlocked = targetIsBlocking;
		hit.wasRunning = client.player.isSprinting();
		hit.wasFalling = client.player.getVelocity().getY() < -0.08;
		hit.wasOnGround = client.player.isOnGround();
		hit.wasClimbing = client.player.isClimbing();
		hit.wasTouchingWater = client.player.isTouchingWater();
		hit.wasInVehicle = client.player.hasVehicle();
		hit.wasBlind = client.player.hasStatusEffect(StatusEffects.BLINDNESS);
		hit.wasHoldingSword = client.player.getMainHandStack().getItem().getName().getString().toLowerCase().contains("sword");
		hit.swordHadSharpness = HitTracker.hasSharpness();
		hit.moveWasReset = moveIsReset;
		hit.wasNewTarget = lastTarget != target.getId();
		hit.wasHitByAnother = target.timeUntilRegen > 10 && sinceLastHit >= 1000;
		hit.wasInvisible = target.isInvisible();

		if (!hitEarly) {
			hitWasFarFromPrevious = lastAttackLocation.squaredDistanceTo(HitTracker.getBasePosition(client.player)) >= 2500;
			if (!fighting) fightStartedAt = System.currentTimeMillis();
			fighting = true;
			hitByAnother = hit.wasHitByAnother;
			newTarget = hit.wasNewTarget;
			targetHasShield = HitTracker.target.isHolding(Items.SHIELD);
			targetIsBlocking = targetHasShield && HitTracker.target.isUsingItem();
			lastAttackLocation = HitTracker.getBasePosition(client.player);
			lastAttack = System.currentTimeMillis();
			lastTarget = target.getId();
			moveIsReset = false;
			HitTracker.alreadyAnimated = false;
			HitTracker.alreadyKnockedBack = false;
			updateFightState();
		}

		hit.load();
	}
}
