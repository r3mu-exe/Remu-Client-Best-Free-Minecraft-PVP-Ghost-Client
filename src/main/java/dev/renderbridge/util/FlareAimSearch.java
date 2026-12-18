package dev.renderbridge.util;

import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;

import java.util.Arrays;
import java.util.concurrent.ThreadLocalRandom;

import static dev.renderbridge.engine.DynamicLightingEngine.mc;

/**
 * Picks an aim point on a respawn anchor that the player can actually click.
 *
 * <p>The naive approach — always aim at the eye-side corner of the eye-facing face — fails
 * as soon as an adjacent block (a block we just placed, obsidian, a wall) covers that
 * corner: the ray lands on the neighbour, and the interaction is resolved against the
 * neighbour by the server even though the client thought it was aiming at the anchor. So
 * every face is walked in most-facing-first order and, for each face, a series of sample
 * points is tried (random near-corner, then inward toward the face centre, then the
 * opposite quadrants), returning the first one whose ray from the eye actually hits the
 * anchor and nothing else.
 *
 * <p>The random near-corner start is deliberate: two sequences in a row then never pick
 * the same yaw/pitch, which is what keeps a repeat-rotation check from lining up across
 * them.
 */
public final class FlareAimSearch {

	private FlareAimSearch() {
	}

	/**
	 * An aim point on {@code flarePos} that raycasts cleanly from the player's eye, or the
	 * block centre when nothing clean exists (the caller still has to validate it before it
	 * acts).
	 */
	public static Vec3d findClearAimPoint(BlockPos flarePos, float partialTick) {
		if (flarePos == null) return null;
		if (mc == null || mc.player == null || mc.world == null) return Vec3d.ofCenter(flarePos);

		Vec3d eye = mc.player.getCameraPosVec(partialTick);
		Vec3d flareCenter = Vec3d.ofCenter(flarePos);
		Vec3d toEye = eye.subtract(flareCenter);

		Direction[] sorted = Direction.values().clone();
		Arrays.sort(sorted, (a, b) -> Double.compare(dotEye(b, toEye), dotEye(a, toEye)));

		for (Direction faceDir : sorted) {
			if (dotEye(faceDir, toEye) <= 0.0D) continue; // back face — unreachable from here
			Vec3d candidate = searchFace(eye, flarePos, flareCenter, faceDir);
			if (candidate != null) return candidate;
		}
		return flareCenter;
	}

	/**
	 * True when {@code aimPoint}, seen from {@code eye}, raycasts onto {@code flarePos}
	 * itself — not onto a neighbour that happens to sit in front of it.
	 */
	public static boolean canHitFlare(Vec3d eye, Vec3d aimPoint, BlockPos flarePos) {
		if (mc == null || mc.player == null || mc.world == null) return false;
		Vec3d dir = aimPoint.subtract(eye);
		if (dir.lengthSquared() < 1.0E-8D) return true;
		Vec3d end = eye.add(dir.normalize().multiply(mc.player.getBlockInteractionRange()));
		BlockHitResult hit = mc.world.raycast(new RaycastContext(
				eye, end,
				RaycastContext.ShapeType.OUTLINE,
				RaycastContext.FluidHandling.NONE,
				mc.player
		));
		return hit.getType() == HitResult.Type.BLOCK && hit.getBlockPos().equals(flarePos);
	}

	private static double dotEye(Direction dir, Vec3d toEye) {
		return dir.getOffsetX() * toEye.x + dir.getOffsetY() * toEye.y + dir.getOffsetZ() * toEye.z;
	}

	private static Vec3d searchFace(Vec3d eye, BlockPos flarePos, Vec3d flareCenter, Direction faceDir) {
		double fcx = flareCenter.x + faceDir.getOffsetX() * 0.5D;
		double fcy = flareCenter.y + faceDir.getOffsetY() * 0.5D;
		double fcz = flareCenter.z + faceDir.getOffsetZ() * 0.5D;
		Direction.Axis axis = faceDir.getAxis();

		double signA;
		double signB;
		switch (axis) {
			case X -> {
				signA = eye.y >= flareCenter.y ? 1.0D : -1.0D;
				signB = eye.z >= flareCenter.z ? 1.0D : -1.0D;
			}
			case Y -> {
				signA = eye.x >= flareCenter.x ? 1.0D : -1.0D;
				signB = eye.z >= flareCenter.z ? 1.0D : -1.0D;
			}
			default -> {
				signA = eye.x >= flareCenter.x ? 1.0D : -1.0D;
				signB = eye.y >= flareCenter.y ? 1.0D : -1.0D;
			}
		}

		double startOff = 0.30D + ThreadLocalRandom.current().nextDouble() * 0.10D; // [0.30, 0.40]

		double[][] sampleOffsets = {
				{signA * startOff, signB * startOff},
				{signA * 0.25D, signB * 0.25D},
				{signA * 0.20D, signB * 0.20D},
				{signA * 0.15D, signB * 0.15D},
				{signA * 0.10D, signB * 0.10D},
				{signA * 0.30D, 0.0D},
				{0.0D, signB * 0.30D},
				{0.0D, 0.0D},
				{-signA * 0.30D, signB * 0.30D},
				{signA * 0.30D, -signB * 0.30D},
				{-signA * 0.30D, -signB * 0.30D},
				{-signA * 0.30D, 0.0D},
				{0.0D, -signB * 0.30D},
		};

		for (double[] off : sampleOffsets) {
			Vec3d candidate = faceSamplePoint(axis, fcx, fcy, fcz, off[0], off[1]);
			if (canHitFlare(eye, candidate, flarePos)) return candidate;
		}
		return null;
	}

	private static Vec3d faceSamplePoint(Direction.Axis axis, double fcx, double fcy, double fcz,
										 double offA, double offB) {
		return switch (axis) {
			case X -> new Vec3d(fcx, fcy + offA, fcz + offB);
			case Y -> new Vec3d(fcx + offA, fcy, fcz + offB);
			case Z -> new Vec3d(fcx + offA, fcy + offB, fcz);
		};
	}
}
