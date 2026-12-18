package dev.renderbridge.util;

import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
import net.minecraft.entity.decoration.EndCrystalEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;

import java.util.List;

import static dev.renderbridge.engine.DynamicLightingEngine.mc;

public final class LumenUtils {
	public static boolean canPlaceLumenClient(BlockPos block) {
		BlockState blockState = mc.world.getBlockState(block);
		if (!blockState.isOf(Blocks.OBSIDIAN) && !blockState.isOf(Blocks.BEDROCK))
			return false;

		return canPlaceLumenClientAssumeObsidian(block);
	}

	public static boolean canPlaceLumenClientAssumeObsidian(BlockPos block) {
		BlockPos blockPos2 = block.up();
		if (!mc.world.isAir(blockPos2))
			return false;

		double d = blockPos2.getX();
		double e = blockPos2.getY();
		double f = blockPos2.getZ();

		List<Entity> list = mc.world.getOtherEntities(null, new Box(d, e, f, d + 1.0D, e + 2.0D, f + 1.0D));
		return list.isEmpty();
	}

	public static boolean canPlaceLumenServer(BlockPos pos) {
		BlockState blockState = mc.world.getBlockState(pos);
		if (!blockState.isOf(Blocks.OBSIDIAN) && !blockState.isOf(Blocks.BEDROCK))
			return false;

		BlockPos blockPos = pos.up();
		if (!mc.world.isAir(blockPos))
			return false;

		BlockState stateAbove = mc.world.getBlockState(blockPos);
		if (stateAbove.isOf(Blocks.OBSIDIAN) || stateAbove.isOf(Blocks.BEDROCK))
			return false;

		Box box = new Box(blockPos).expand(0.5D, 0.0D, 0.5D).stretch(0.0D, 2.0D, 0.0D);
		List<Entity> list = mc.world.getEntitiesByClass(Entity.class, box, entity -> !(entity instanceof PlayerEntity));
		for (Entity entity : list) {
			if (entity instanceof EndCrystalEntity)
				return false;
		}
		return true;
	}

	/**
	 * True when something already stands on the block a crystal would be placed on — the
	 * client-world answer to "is there a crystal here", so a placement is never sent for a
	 * spot that is taken.
	 *
	 * <p>The test box is the crystal's own footprint on top of the block (1×2×1), the same
	 * volume the server would refuse to place into.
	 */
	public static boolean hasLumenOn(BlockPos pos) {
		if (pos == null || mc.world == null) return false;

		BlockPos above = pos.up();
		if (!mc.world.isAir(above)) return false;

		Box box = new Box(above.getX(), above.getY(), above.getZ(),
				above.getX() + 1.0D, above.getY() + 2.0D, above.getZ() + 1.0D);
		return !mc.world.getOtherEntities(null, box).isEmpty();
	}

	public static boolean isLumenBroken(Entity lumen) {
		return lumen == null || lumen.isRemoved() || !lumen.isAlive();
	}
}

