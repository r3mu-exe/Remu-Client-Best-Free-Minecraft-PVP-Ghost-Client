package dev.renderbridge.engine.hit;

import dev.renderbridge.compat.Access;
import net.minecraft.client.MinecraftClient;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.Vec3d;

import java.util.Arrays;
import java.util.List;

public enum HitKind {
	TOO_EARLY(SoundEvents.ENTITY_PLAYER_ATTACK_WEAK),
	IMPACT(SoundEvents.ENTITY_PLAYER_ATTACK_KNOCKBACK,
			SoundEvents.ENTITY_PLAYER_ATTACK_STRONG,
			SoundEvents.ENTITY_PLAYER_HURT),
	CRITICAL(SoundEvents.ENTITY_PLAYER_ATTACK_CRIT,
			SoundEvents.ENTITY_PLAYER_HURT),
	SWEEP(SoundEvents.ENTITY_PLAYER_ATTACK_SWEEP,
			SoundEvents.ENTITY_PLAYER_HURT),
	FULL_PICK(SoundEvents.ENTITY_PLAYER_ATTACK_STRONG,
			SoundEvents.ENTITY_PLAYER_HURT),
	HALF_PICK(SoundEvents.ENTITY_PLAYER_HURT);

	private final List<SoundEvent> sounds;

	HitKind(SoundEvent... sounds) {
		this.sounds = Arrays.asList(sounds);
	}

	public void playSounds(Vec3d location) {
		MinecraftClient client = HitTracker.client;
		if (client == null || client.world == null || client.player == null) return;
		for (SoundEvent sound : sounds) {
			if (sound.equals(SoundEvents.ENTITY_PLAYER_HURT)) sound = getHurtSound();
			client.world.playSound(client.player, location.x, location.y, location.z, sound, SoundCategory.PLAYERS, 1, 1);
		}
	}

	public SoundEvent getMainSound() {
		return sounds.getFirst();
	}

	public static HitKind of(HitRecord hit) {
		if (hit.tooEarlyForDamage) return TOO_EARLY;
		if (hit.shouldImpact) return IMPACT;
		if (hit.shouldCrit) return CRITICAL;
		if (hit.shouldSweep) return SWEEP;
		if (hit.shouldFullPick) return FULL_PICK;
		if (hit.shouldHalfPick) return HALF_PICK;
		return null;
	}

	public static SoundEvent getHurtSound() {
		if (HitTracker.target == null) return SoundEvents.ENTITY_PLAYER_HURT;
		return Access.hurtSound(HitTracker.target, HitTracker.target.getDamageSources().generic());
	}
}
