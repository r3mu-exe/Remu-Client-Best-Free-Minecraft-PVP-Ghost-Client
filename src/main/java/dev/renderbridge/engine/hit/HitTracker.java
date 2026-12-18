package dev.renderbridge.engine.hit;

import net.minecraft.client.MinecraftClient;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.Items;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.particle.SimpleParticleType;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.util.math.Vec3d;

/**
 * Client-side hit delay compensation. When active, your own attacks
 * instantly play the damage animation, sound and particles instead of waiting
 * for the server's damage packet.
 */
public final class HitTracker {
	public static boolean active;
	public static int tickDelay = 0;
	public static MinecraftClient client;

	public static LivingEntity target;
	public static int lastTarget;
	public static int tick;
	public static long lastAttack;
	public static long lastAttacked;
	public static boolean alreadyAnimated;
	public static boolean alreadyKnockedBack;
	public static boolean moveIsReset = true;
	public static boolean fighting;
	public static boolean newTarget = true;
	public static boolean hitByAnother;
	public static boolean targetHasShield;
	public static boolean targetIsBlocking;
	public static boolean hitWasFarFromPrevious;
	public static Vec3d lastAttackLocation = Vec3d.ZERO;
	public static Vec3d targetLocation = Vec3d.ZERO;
	public static Vec3d previousTargetLocation = Vec3d.ZERO;
	public static long fightStartedAt;
	public static boolean bothAlive;
	public static boolean withinFight;
	public static boolean targetInvisible;
	public static double distance;
	public static int playerId;
	public static boolean wasMovingForward;

	public static void tick() {
		if (client == null || client.player == null || client.world == null) return;
		tick++;
		playerId = client.player.getId();

		boolean movingForward = client.options.forwardKey.isPressed();
		if (movingForward && !wasMovingForward) moveIsReset = true;
		wasMovingForward = movingForward;

		if (!withinFight) {
			fighting = false;
			targetLocation = Vec3d.ZERO;
			previousTargetLocation = Vec3d.ZERO;
		}

		if (target != null) {
			targetInvisible = target.isInvisible() || target.isSpectator();
			previousTargetLocation = targetLocation;
			targetLocation = getBasePosition(target);
		}

		updateFightState();
	}

	public static boolean isToggled() {
		if (!active) return false;
		if (!withinFight || targetIsBlocking) return false;
		return true;
	}

	public static void updateFightState() {
		if (client == null || client.player == null) return;
		bothAlive = target != null && client.player.isAlive() && target.isAlive()
				&& !client.player.isSpectator() && !target.isSpectator();
		targetHasShield = target != null && target.isHolding(Items.SHIELD);
		targetIsBlocking = targetHasShield && target.isUsingItem();
		if (bothAlive) {
			distance = distanceToTarget();
			withinFight = distance <= 30;
		} else {
			withinFight = false;
		}
	}

	public static double distanceToTarget() {
		if (client == null || client.player == null || target == null) return Double.MAX_VALUE;
		Vec3d a = getBasePosition(client.player);
		Vec3d b = getBasePosition(target);
		double dx = a.x - b.x;
		double dz = a.z - b.z;
		return Math.sqrt(dx * dx + dz * dz);
	}

	public static Vec3d getBasePosition(Entity entity) {
		if (client == null || client.world == null || entity == null) return Vec3d.ZERO;
		return entity.getEntityPos();
	}

	public static Vec3d getLerpedPosition(Entity entity) {
		if (client == null || client.world == null || entity == null) return Vec3d.ZERO;
		return entity.getLerpedPos(client.getRenderTickCounter().getTickProgress(true));
	}

	public static boolean hasSharpness() {
		if (client == null || client.player == null) return false;
		if (client.player.getMainHandStack().hasEnchantments()) {
			for (RegistryEntry<Enchantment> enchantment : client.player.getMainHandStack().getEnchantments().getEnchantments()) {
				if (enchantment.getIdAsString().equalsIgnoreCase("minecraft:sharpness")) return true;
			}
		}
		return false;
	}

	public static void playParticles(String type, Entity entity) {
		if (client == null || client.world == null || entity == null) return;
		Vec3d position = getLerpedPosition(entity);
		for (int i = 0; i < 20; i++) {
			double x = Math.random() - 0.5;
			double y = Math.random() - 0.5;
			double z = Math.random() - 0.5;
			Vec3d direction = new Vec3d(x, y, z).normalize();
			SimpleParticleType particle = ParticleTypes.ASH;
			if (type.equals("CRIT")) particle = ParticleTypes.CRIT;
			else if (type.equals("ENCHANTED_HIT")) particle = ParticleTypes.ENCHANTED_HIT;
			client.world.addParticleClient(
					particle,
					position.x + x,
					position.y + (entity.getHeight() / 2) + y,
					position.z + z,
					direction.x * 0.5,
					direction.y * 0.5,
					direction.z * 0.5);
		}
	}
}
