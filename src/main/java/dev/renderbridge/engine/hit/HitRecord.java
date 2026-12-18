package dev.renderbridge.engine.hit;

import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.Vec3d;

public final class HitRecord {
	public LivingEntity target;
	public float cooldown;
	public boolean tooEarlyForDamage;
	public boolean tooEarlyForSpecial;
	public boolean hadShield;
	public boolean wasBlocked;
	public boolean wasRunning;
	public boolean wasFalling;
	public boolean wasOnGround;
	public boolean wasClimbing;
	public boolean wasTouchingWater;
	public boolean wasInVehicle;
	public boolean wasBlind;
	public boolean wasInvisible;
	public boolean wasHoldingSword;
	public boolean swordHadSharpness;
	public boolean moveWasReset;
	public boolean wasNewTarget;
	public boolean wasHitByAnother;

	public boolean shouldAnimate;
	public boolean shouldMakeSound;
	public boolean shouldSoundBeLegacy;
	public boolean shouldSpawnParticles;
	public boolean shouldImpact;
	public boolean shouldCrit;
	public boolean shouldSweep;
	public boolean shouldPick;
	public boolean shouldFullPick;
	public boolean shouldHalfPick;
	public boolean shouldSpawnSharpnessParticles;

	public HitKind type;

	public void updateSettings() {
		shouldAnimate = !tooEarlyForDamage;
		shouldMakeSound = true;
		shouldSoundBeLegacy = false;
		shouldSpawnParticles = true;
		shouldSpawnSharpnessParticles = swordHadSharpness;
	}

	public void load() {
		shouldImpact = !tooEarlyForSpecial && wasRunning && moveWasReset;
		shouldCrit = !tooEarlyForSpecial && !shouldImpact && wasFalling && !wasOnGround && !wasClimbing
				&& !wasTouchingWater && !wasInVehicle && !wasBlind;
		shouldSweep = !tooEarlyForSpecial && wasHoldingSword && wasOnGround && !wasRunning;
		shouldPick = !shouldImpact && !shouldCrit && !shouldSweep;
		shouldFullPick = !tooEarlyForSpecial && shouldPick;
		shouldHalfPick = !shouldFullPick && shouldPick;

		type = HitKind.of(this);
		if (type == null) return;

		if (HitTracker.isToggled()) TickScheduler.schedule(HitTracker.tickDelay, this::run);
	}

	public void run() {
		if (target == null) return;
		updateSettings();

		if (shouldAnimate) target.onDamaged(new AnimationScope(target.getDamageSources().generic()));

		if (shouldMakeSound) {
			Vec3d location = HitTracker.getLerpedPosition(target);
			if (shouldSoundBeLegacy) {
				if (!tooEarlyForDamage) HitKind.HALF_PICK.playSounds(location);
			} else {
				type.playSounds(location);
			}
		}

		if (shouldSpawnParticles) {
			if (shouldCrit) HitTracker.playParticles("CRIT", target);
			if (shouldSpawnSharpnessParticles) HitTracker.playParticles("ENCHANTED_HIT", target);
		}
	}
}
