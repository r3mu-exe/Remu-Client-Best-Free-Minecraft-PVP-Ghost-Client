package dev.renderbridge.util;

import dev.renderbridge.util.rotation.Rotation;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.block.RespawnAnchorBlock;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;

import java.util.List;
import java.util.stream.Stream;

import static dev.renderbridge.engine.DynamicLightingEngine.mc;


public final class BlockUtils {
	public static boolean isBlock(BlockPos pos, Block block) {
		return mc.world.getBlockState(pos).getBlock() == block;
	}

	public static void rotateToBlock(BlockPos pos) {
        assert mc.player != null; //WTF!!!
        Rotation rotation = RotationUtils.getDirection(mc.player, pos.toCenterPos());

		mc.player.setPitch((float) rotation.pitch());
		mc.player.setYaw((float) rotation.yaw());
	}

	public static boolean isFlareCharged(BlockPos pos) {
		if (isBlock(pos, Blocks.RESPAWN_ANCHOR)) {
			return mc.world.getBlockState(pos).get(RespawnAnchorBlock.CHARGES) != 0;
		}
		return false;
	}

	public static boolean isFlareUncharged(BlockPos pos) {
		if (isBlock(pos, Blocks.RESPAWN_ANCHOR)) {
			return mc.world.getBlockState(pos).get(RespawnAnchorBlock.CHARGES) == 0;
		}

		return false;
	}

	/**
	 * Where a block placed against {@code clicked} would go — vanilla's own rule: into the
	 * clicked block when it can be replaced (grass, snow, a fluid, ...), otherwise against
	 * the face the crosshair hit. A module that answers "can this placement happen at all"
	 * has to use this position, not the clicked one.
	 */
	public static BlockPos placementPos(BlockPos clicked, Direction side, boolean clickedReplaceable) {
		return clickedReplaceable ? clicked : clicked.offset(side);
	}

	/** True when a block could go down at {@code pos} — air, or something replaceable. */
	public static boolean isReplaceable(BlockPos pos) {
		return pos != null && mc.world != null && mc.world.getBlockState(pos).isReplaceable();
	}

	/**
	 * The block a ray along {@code yaw}/{@code pitch} lands on, or null. Blocks only — an
	 * entity in the way is ignored, because that is what a block interaction is resolved
	 * against on the server.
	 *
	 * <p>A module that is about to send a block interaction can point this at the rotation
	 * the packet will carry and refuse to act when the ray does not reach the block it means
	 * to click.
	 */
	public static BlockHitResult raycastFromRotation(float yaw, float pitch) {
		if (mc == null || mc.player == null || mc.world == null) return null;

		Vec3d eye = mc.player.getCameraPosVec(RenderUtils.tickProgress());
		Vec3d end = eye.add(RotationUtils.getPlayerLookVec(yaw, pitch).multiply(mc.player.getBlockInteractionRange()));
		HitResult hit = mc.world.raycast(new RaycastContext(eye, end,
				RaycastContext.ShapeType.OUTLINE, RaycastContext.FluidHandling.NONE, mc.player));
		return hit instanceof BlockHitResult blockHit && blockHit.getType() == HitResult.Type.BLOCK ? blockHit : null;
	}

	public static boolean canPlaceBlockClient(BlockPos block) {
		BlockPos up = block.up();

		if(!mc.world.isAir(up))
			return false;

		double x = up.getX();
		double y = up.getY();
		double z = up.getZ();

		List<Entity> list = mc.world.getOtherEntities(null, new Box(x, y, z, x + 1, y + 1, z + 1));
		list.removeIf(entity -> entity instanceof ItemEntity);

		return list.isEmpty();
	}

	public static Stream<BlockPos> getAllInBoxStream(BlockPos from, BlockPos to) {
		BlockPos min = new BlockPos(Math.min(from.getX(), to.getX()), Math.min(from.getY(), to.getY()), Math.min(from.getZ(), to.getZ()));
		BlockPos max = new BlockPos(Math.max(from.getX(), to.getX()), Math.max(from.getY(), to.getY()), Math.max(from.getZ(), to.getZ()));

		Stream<BlockPos> stream = Stream.iterate(min, (pos) -> {
			int x = pos.getX();
			int y = pos.getY();
			int z = pos.getZ();

			++x;

			if (x > max.getX()) {
				x = min.getX();
				++y;
			}

			if (y > max.getY()) {
				y = min.getY();
				++z;
			}

			if (z > max.getZ())
				throw new IllegalStateException("Stream limit didn't work.");
			else return new BlockPos(x, y, z);
		});
		int limit = (max.getX() - min.getX() + 1) * (max.getY() - min.getY() + 1) * (max.getZ() - min.getZ() + 1);

		return stream.limit(limit);
	}
}

