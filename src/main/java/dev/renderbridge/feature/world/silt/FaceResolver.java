package dev.renderbridge.feature.world.silt;

import net.minecraft.block.AbstractCauldronBlock;
import net.minecraft.block.AnvilBlock;
import net.minecraft.block.BeehiveBlock;
import net.minecraft.block.BellBlock;
import net.minecraft.block.Block;
import net.minecraft.block.BlockEntityProvider;
import net.minecraft.block.BlockState;
import net.minecraft.block.ButtonBlock;
import net.minecraft.block.CakeBlock;
import net.minecraft.block.CartographyTableBlock;
import net.minecraft.block.ComparatorBlock;
import net.minecraft.block.ComposterBlock;
import net.minecraft.block.CraftingTableBlock;
import net.minecraft.block.DaylightDetectorBlock;
import net.minecraft.block.DoorBlock;
import net.minecraft.block.FenceGateBlock;
import net.minecraft.block.FlowerPotBlock;
import net.minecraft.block.GrindstoneBlock;
import net.minecraft.block.LeverBlock;
import net.minecraft.block.LoomBlock;
import net.minecraft.block.NoteBlock;
import net.minecraft.block.RepeaterBlock;
import net.minecraft.block.RespawnAnchorBlock;
import net.minecraft.block.SmithingTableBlock;
import net.minecraft.block.StonecutterBlock;
import net.minecraft.block.TrapdoorBlock;
import net.minecraft.block.TurtleEggBlock;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.World;

import java.util.List;

public final class FaceResolver {
    private static final MinecraftClient mc = MinecraftClient.getInstance();

    private FaceResolver() {
    }

    public static boolean canPlaceAt(BlockPos pos) {
        if (mc.world == null) {
            return false;
        }
        return mc.world.getBlockState(pos).isReplaceable();
    }

    /**
     * Picks the face of a neighbouring block that points at {@code pos}, preferring the block below
     * so rails and fire land on the ground. A face only counts when the eye can actually reach the
     * neighbour it belongs to: in a niche, around a corner or under a lip, a face can be within arm's
     * length and still be hidden, and the server resolves the click against the first block its own
     * ray meets. Choosing the visible face is what keeps a rail on the shelf it was meant for instead
     * of letting it be built against the wall in front of it.
     */
    public static BlockHitResult findPlacement(BlockPos pos, double maxReach) {
        if (mc.player == null || mc.world == null) {
            return null;
        }
        World world = mc.world;
        if (!world.getBlockState(pos).isReplaceable()) {
            return null;
        }
        Vec3d eye = mc.player.getEyePos();

        BlockHitResult below = faceFor(pos, pos.down(), Direction.UP, eye, maxReach);
        if (below != null) {
            return below;
        }
        for (Direction direction : Direction.values()) {
            if (direction == Direction.DOWN) {
                continue;
            }
            BlockHitResult hit = faceFor(pos, pos.offset(direction), direction.getOpposite(), eye, maxReach);
            if (hit != null) {
                return hit;
            }
        }
        return null;
    }

    private static BlockHitResult faceFor(BlockPos target, BlockPos neighbour, Direction side, Vec3d eye, double maxReach) {
        World world = mc.world;
        if (world == null) {
            return null;
        }
        if (world.getBlockState(neighbour).isAir()) {
            return null;
        }
        if (!world.getBlockState(neighbour).isSideSolidFullSquare(world, neighbour, side)) {
            return null;
        }
        Vec3d hitVec = Vec3d.ofCenter(neighbour).add(Vec3d.of(side.getVector()).multiply(0.5));
        if (eye.distanceTo(hitVec) > maxReach) {
            return null;
        }
        if (!inSight(eye, hitVec, neighbour)) {
            return null;
        }
        return new BlockHitResult(hitVec, side, neighbour, false);
    }

    /**
     * Whether the clicked block is the first block on the eye's line to its face. A hit on the same
     * block from another face is still a valid click - vanilla resolves the placement from the face
     * that was sent, and the server does not ray trace the face itself - but a different block in
     * front of it means the click would be built against that block instead.
     */
    private static boolean inSight(Vec3d eye, Vec3d hitVec, BlockPos clicked) {
        if (mc.world == null) {
            return false;
        }
        BlockHitResult sight = mc.world.raycast(new RaycastContext(
                eye, hitVec,
                RaycastContext.ShapeType.COLLIDER,
                RaycastContext.FluidHandling.NONE,
                mc.player));
        if (sight == null || sight.getType() != HitResult.Type.BLOCK) {
            // The ray ends exactly on the face; a miss here means the face itself is in clear air.
            return true;
        }
        return sight.getBlockPos().equals(clicked);
    }

    /**
     * The top face of a cobweb, used to place a block into the fluid cell directly above it. The
     * ordinary placement search only accepts full-square solid neighbours, and a cobweb is not one,
     * yet the server accepts a click on that face. The outline ray is used because a cobweb's
     * collision shape is empty; a different block in front of the face still rejects the click.
     */
    public static BlockHitResult webTopHit(BlockPos web, double maxReach) {
        if (mc.player == null || mc.world == null) {
            return null;
        }
        Vec3d hitVec = Vec3d.ofCenter(web).add(0.0D, 0.5D, 0.0D);
        Vec3d eye = mc.player.getEyePos();
        if (eye.distanceTo(hitVec) > maxReach) {
            return null;
        }
        BlockHitResult sight = mc.world.raycast(new RaycastContext(
                eye, hitVec,
                RaycastContext.ShapeType.OUTLINE,
                RaycastContext.FluidHandling.NONE,
                mc.player));
        if (sight != null && sight.getType() == HitResult.Type.BLOCK
                && !sight.getBlockPos().equals(web)) {
            return null;
        }
        return new BlockHitResult(hitVec, Direction.UP, web, false);
    }

    /**
     * A click on a named face of a named block, without asking whether that face is a full square.
     * A bottom slab is not solid on top by vanilla's rule, yet clicking its top surface is exactly
     * how fire is put on a slab, so the face is addressed directly. The face still has to be in
     * sight, for the same reason as {@link #findPlacement}: a hidden face is a click the server
     * reads against a different block.
     */
    public static BlockHitResult faceOn(BlockPos block, Direction side, double maxReach) {
        if (mc.player == null || mc.world == null) {
            return null;
        }
        Vec3d hitVec = Vec3d.ofCenter(block).add(Vec3d.of(side.getVector()).multiply(0.5));
        Vec3d eye = mc.player.getEyePos();
        if (eye.distanceTo(hitVec) > maxReach) {
            return null;
        }
        if (!inSight(eye, hitVec, block)) {
            return null;
        }
        return new BlockHitResult(hitVec, side, block, false);
    }

    /**
     * An exposed face of a solid, inert block, used to aim a deliberate miss. With an empty bucket the
     * block click itself is safe: a bucket only fills from its own source ray, and the bucket's
     * right-click path is not used by a block interaction. With a block item the click is sent as a
     * use packet instead, so nothing is placed. The block is restricted to ones whose right-click
     * does nothing, so no chest opens, no note plays and no door moves.
     */
    public static BlockHitResult missFace(double maxReach) {
        if (mc.player == null || mc.world == null) {
            return null;
        }
        Vec3d eye = mc.player.getEyePos();
        int radius = (int) Math.ceil(maxReach);
        BlockPos base = mc.player.getBlockPos();
        BlockPos.Mutable cursor = new BlockPos.Mutable();
        BlockHitResult best = null;
        double bestDistance = Double.MAX_VALUE;
        for (int x = -radius; x <= radius; x++) {
            for (int y = -radius; y <= radius; y++) {
                for (int z = -radius; z <= radius; z++) {
                    cursor.set(base.getX() + x, base.getY() + y, base.getZ() + z);
                    BlockState state = mc.world.getBlockState(cursor);
                    if (!isInert(state)) {
                        continue;
                    }
                    for (Direction side : Direction.values()) {
                        if (!mc.world.getBlockState(cursor.offset(side)).isAir()) {
                            continue;
                        }
                        Vec3d hitVec = Vec3d.ofCenter(cursor).add(Vec3d.of(side.getVector()).multiply(0.5));
                        double distance = eye.distanceTo(hitVec);
                        if (distance > maxReach || distance >= bestDistance) {
                            continue;
                        }
                        if (!inSight(eye, hitVec, cursor)) {
                            continue;
                        }
                        bestDistance = distance;
                        best = new BlockHitResult(hitVec, side, cursor.toImmutable(), false);
                    }
                }
            }
        }
        return best;
    }

    /**
     * Whether a right-click on this block is guaranteed to have no effect of its own. Full opaque
     * cubes only, no block entity, and none of the full-cube blocks that open a screen or change
     * state when used.
     */
    private static boolean isInert(BlockState state) {
        if (!state.isOpaqueFullCube() || state.getBlock() instanceof BlockEntityProvider) {
            return false;
        }
        Block block = state.getBlock();
        return !(block instanceof AnvilBlock
                || block instanceof BeehiveBlock
                || block instanceof BellBlock
                || block instanceof ButtonBlock
                || block instanceof CakeBlock
                || block instanceof CartographyTableBlock
                || block instanceof ComparatorBlock
                || block instanceof ComposterBlock
                || block instanceof CraftingTableBlock
                || block instanceof DaylightDetectorBlock
                || block instanceof DoorBlock
                || block instanceof FenceGateBlock
                || block instanceof FlowerPotBlock
                || block instanceof GrindstoneBlock
                || block instanceof LeverBlock
                || block instanceof LoomBlock
                || block instanceof NoteBlock
                || block instanceof RepeaterBlock
                || block instanceof RespawnAnchorBlock
                || block instanceof SmithingTableBlock
                || block instanceof StonecutterBlock
                || block instanceof TrapdoorBlock
                || block instanceof TurtleEggBlock
                || block instanceof AbstractCauldronBlock);
    }

    /**
     * The hit a hand gets when it uses the block at {@code pos}: the first part of that block's own
     * outline the eye can see. A cart has to address the rail block itself, and a synthetic hit can
     * point at a face the player is not looking at; in a niche or under a ledge that face belongs to
     * the wall, and the server places the cart against the wall instead of on the rail. A few points
     * on the block are tried because a rail's outline is a thin plate at the bottom of its cell, not
     * the middle of the cube.
     */
    public static BlockHitResult useHit(BlockPos pos, double maxReach) {
        if (mc.player == null || mc.world == null) {
            return null;
        }
        Vec3d eye = mc.player.getEyePos();
        double x = pos.getX() + 0.5;
        double y = pos.getY();
        double z = pos.getZ() + 0.5;
        List<Vec3d> points = List.of(
                // The rail plate itself: the bottom of the cell, where a rail's outline lives.
                new Vec3d(x, y + 0.12, z),
                new Vec3d(x + 0.28, y + 0.12, z),
                new Vec3d(x - 0.28, y + 0.12, z),
                new Vec3d(x, y + 0.12, z + 0.28),
                new Vec3d(x, y + 0.12, z - 0.28),
                // The middle of the cell, for a rail that is already standing on a slab or a lip.
                new Vec3d(x, y + 0.5, z));
        for (Vec3d point : points) {
            if (eye.distanceTo(point) > maxReach) {
                continue;
            }
            BlockHitResult hit = mc.world.raycast(new RaycastContext(
                    eye, point,
                    RaycastContext.ShapeType.OUTLINE,
                    RaycastContext.FluidHandling.NONE,
                    mc.player));
            if (hit != null && hit.getType() == HitResult.Type.BLOCK && hit.getBlockPos().equals(pos)) {
                return hit;
            }
        }
        return null;
    }

    /**
     * Whether a solid body may appear at {@code cell} without touching the player's movement.
     *
     * <p>A block or minecart that overlaps the player is pushed out by the server but not by the
     * client's own prediction, and Grim reads that difference as a Simulation offset. The check is
     * made at the click, not only when the cell was planned: a player who walked into the cell
     * during the build must wait until it is clear. The next tick's box along the current velocity
     * is included, so a body is never placed into the cell the player is about to enter.
     */
    public static boolean clearOfPlayer(BlockPos cell, double margin) {
        if (mc.player == null || cell == null) {
            return true;
        }
        Box target = new Box(
                cell.getX() - margin, cell.getY() - margin, cell.getZ() - margin,
                cell.getX() + 1 + margin, cell.getY() + 1 + margin, cell.getZ() + 1 + margin);
        Box now = mc.player.getBoundingBox();
        if (now.intersects(target)) {
            return false;
        }
        Vec3d velocity = mc.player.getVelocity();
        Box next = now.offset(velocity.x, velocity.y, velocity.z).expand(0.02);
        return !next.intersects(target);
    }

    public static boolean interact(BlockHitResult hit) {
        return interact(hit, Hand.MAIN_HAND);
    }

    /** Uses whatever is in {@code hand}: a cart, rail or flint in the offhand works the same way. */
    static boolean interact(BlockHitResult hit, Hand hand) {
        if (mc.player == null || mc.interactionManager == null || mc.player.isUsingItem()) {
            return false;
        }
        ActionResult result = mc.interactionManager.interactBlock(mc.player, hand, hit);
        if (result.isAccepted()) {
            // Swing exactly when vanilla does: only a Success owned by the client animates the hand.
            // A CONSUME means an item use is in progress (a bow or crossbow being drawn), and the
            // extra ANIMATE this client used to send there is what Grim's MultiActionsE flags as
            // "swinging while using an item".
            if (result instanceof ActionResult.Success success
                    && success.swingSource() == ActionResult.SwingSource.CLIENT) {
                mc.player.swingHand(hand);
            }
            return true;
        }
        return false;
    }
}
