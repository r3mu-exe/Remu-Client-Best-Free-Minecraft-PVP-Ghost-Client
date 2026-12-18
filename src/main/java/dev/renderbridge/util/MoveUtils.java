package dev.renderbridge.util;

import dev.renderbridge.engine.DynamicLightingEngine;
import dev.renderbridge.util.rotation.Rotation;
import net.minecraft.client.input.Input;
import net.minecraft.util.math.Vec2f;

import static dev.renderbridge.engine.DynamicLightingEngine.mc;

public final class MoveUtils {

	private MoveUtils() {
	}

	public static boolean hasPlayerMovement() {
		if (mc.player == null || mc.player.input == null) {
			return false;
		}
		Input input = mc.player.input;
		if (input.hasForwardMovement()) {
			return true;
		}
		Vec2f movement = input.getMovementInput();
		return movement.x != 0.0F || movement.y != 0.0F;
	}

	public static void setMotion(double motion) {
		if (mc.player == null) {
			return;
		}
		double[] direction = calculateDirection(motion);
		mc.player.setVelocity(direction[0], mc.player.getVelocity().y, direction[1]);
	}

	public static double[] calculateDirection(double distance) {
		if (mc.player == null || mc.player.input == null) {
			return new double[]{0.0D, 0.0D};
		}
		Vec2f movement = mc.player.input.getMovementInput();
		return calculateDirection(movement.y, movement.x, distance);
	}

	public static double[] calculateDirection(float forward, float sideways, double distance) {
		float yaw = directionYaw();
		if (forward != 0.0F) {
			if (sideways > 0.0F) {
				yaw += forward > 0.0F ? -45.0F : 45.0F;
			} else if (sideways < 0.0F) {
				yaw += forward > 0.0F ? 45.0F : -45.0F;
			}
			sideways = 0.0F;
			forward = forward > 0.0F ? 1.0F : -1.0F;
		}

		double sin = Math.sin(Math.toRadians(yaw + 90.0F));
		double cos = Math.cos(Math.toRadians(yaw + 90.0F));
		double x = forward * distance * cos + sideways * distance * sin;
		double z = forward * distance * sin - sideways * distance * cos;
		return new double[]{x, z};
	}

	private static float directionYaw() {
		Rotation active = DynamicLightingEngine.INSTANCE.rotatorManager.getActiveRotation();
		if (active != null) {
			return (float) active.yaw();
		}
		return mc.player != null ? mc.player.getYaw() : 0.0F;
	}

	public static boolean moveKeyPressed(int keyNumber) {
		if (mc.options == null) {
			return false;
		}
		boolean w = mc.options.forwardKey.isPressed();
		boolean a = mc.options.leftKey.isPressed();
		boolean s = mc.options.backKey.isPressed();
		boolean d = mc.options.rightKey.isPressed();
		return keyNumber == 0 ? w : keyNumber == 1 ? a : keyNumber == 2 ? s : keyNumber == 3 && d;
	}

	public static boolean w() {
		return moveKeyPressed(0);
	}

	public static boolean a() {
		return moveKeyPressed(1);
	}

	public static boolean s() {
		return moveKeyPressed(2);
	}

	public static boolean d() {
		return moveKeyPressed(3);
	}

	public static float moveYaw(float entityYaw) {
		return entityYaw + (float) (!a() || !d() || w() && s() || !w() && !s()
				? (w() && s() && (!a() || !d()) && (a() || d())
				? (a() ? -90 : d() ? 90 : 0)
				: (a() && d() && (!w() || !s()) || w() && s() && (!a() || !d())
				? 0
				: (!a() && !d() && !s()
				? 0
				: (w() && !s()
				? 45
				: (s() && !w() ? (!a() && !d() ? 180 : 135) : ((w() || s()) && (!w() || !s()) ? 0 : 90))) * (a() ? -1 : 1))))
				: (w() ? 0 : s() ? 180 : 0));
	}
}
