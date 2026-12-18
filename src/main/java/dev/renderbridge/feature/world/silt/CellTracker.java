package dev.renderbridge.feature.world.silt;

import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.fluid.FluidState;
import net.minecraft.fluid.Fluids;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The fluid cells the server has actually changed since the client started, and which of them
 * belong to the local player.
 *
 * <p>A cell is recorded from a block update packet, never from a chunk load: walking into a river
 * therefore cannot make the river look like newly placed enemy water. Fluid placed with the local
 * player's own bucket is marked at the moment of use, before the server's echo of the change can
 * arrive, so an MLG bucket is never drained.
 *
 * <p>Both still and flowing updates are recorded. Draining only ever targets still sources, but the
 * intercept has to see flowing water or lava that has spread into a cell above a cobweb.
 */
public final class CellTracker {
    /** A tracked cell is forgotten once it is this old, even if no update removed it. */
    private static final long ENTRY_LIFETIME_NANOS = 5L * 60L * 1_000_000_000L;
    /** A safety cap for a server that sends a very large number of fluid updates. */
    private static final int MAX_ENTRIES = 4096;
    /** Blocks around the player searched when one of their own bucket uses is being identified. */
    private static final int OWN_USE_RADIUS = 7;
    /** How long the pre-use snapshot is still valid for diffing. */
    private static final long OWN_USE_WINDOW_NANOS = 100_000_000L;
    /**
     * How long an expected own placement is remembered. The server echoes the block update after a
     * round trip, and the client can also place the fluid without predicting it locally, so the
     * expected cell must outlive the click by more than one tick.
     */
    private static final long OWN_EXPECT_NANOS = 2_000_000_000L;
    /** Intercept candidates farther than this cannot be clicked, so they are not looked up. */
    private static final double NEARBY_DISTANCE_SQ = 81.0D;

    private static final MinecraftClient mc = MinecraftClient.getInstance();
    private static final Map<BlockPos, Entry> ENTRIES = new ConcurrentHashMap<>();
    /** Cells the local player's bucket is about to fill, and when that expectation expires. */
    private static final Map<BlockPos, Long> EXPECTED_OWN = new ConcurrentHashMap<>();

    /** The world the entries belong to; a dimension or world change throws them all away. */
    private static World trackedWorld;

    private static Set<BlockPos> ownSnapshot;
    private static boolean ownUsePending;
    private static long ownUseStarted;

    private CellTracker() {
    }

    private record Entry(long createdNanos, boolean own) {
    }

    /**
     * A fluid block update from the server. The first update at a position fixes its age; a later
     * update for the same cell (a level refresh, for example) must not make an old source look new.
     * A non-fluid update removes the entry, so fluid placed again later is a genuinely new target.
     */
    public static void onBlockUpdate(BlockPos pos, BlockState state) {
        syncWorld();
        BlockPos key = pos.toImmutable();
        if (!isWaterCell(state) && !isLavaCell(state)) {
            // The block went away, but an expectation must survive: the client's prediction can be
            // reverted to air before the server's own fluid update arrives, and that revert is not a
            // reason to forget the cell the player just filled.
            ENTRIES.remove(key);
            return;
        }
        long now = System.nanoTime();
        boolean expected = takeExpectedOwn(key, now);
        Entry old = ENTRIES.get(key);
        boolean own = expected || (old != null && old.own());
        long created = old == null || expected ? now : old.createdNanos();
        ENTRIES.put(key, new Entry(created, own));
    }

    /**
     * Every still source placed after {@code sinceNanos} that may be drained. Own fluid is skipped
     * unless {@code includeOwn}, and lava unless {@code includeLava}. Entries whose block is no
     * longer a still source are skipped here but kept, so a source that was drained or covered
     * stops being a target without waiting for another packet.
     */
    public static List<BlockPos> sources(long sinceNanos, boolean includeOwn, boolean includeLava) {
        syncWorld();
        List<BlockPos> out = new ArrayList<>();
        if (mc.world == null || mc.player == null) {
            return out;
        }
        BlockPos origin = mc.player.getBlockPos();
        for (Map.Entry<BlockPos, Entry> stored : ENTRIES.entrySet()) {
            Entry entry = stored.getValue();
            if (entry.createdNanos() <= sinceNanos) {
                continue;
            }
            if (entry.own() && !includeOwn) {
                continue;
            }
            BlockPos pos = stored.getKey();
            if (pos.getSquaredDistance(origin) > NEARBY_DISTANCE_SQ) {
                continue;
            }
            BlockState state = mc.world.getBlockState(pos);
            boolean matched = isWaterSource(state) || (includeLava && isLavaSource(state));
            if (matched) {
                out.add(pos);
            }
        }
        return out;
    }

    /**
     * Tracked fluid cells that sit directly on top of a cobweb. Water Intercept places a cobweb
     * into each returned cell, which replaces the fluid and leaves the web below intact.
     *
     * <p>Only fluid the tracker saw appear after {@code sinceNanos} is considered, so a pond or a
     * farm that already existed is never touched. Own fluid is skipped unless {@code includeOwn};
     * lava is included only when {@code includeLava}.
     */
    public static List<BlockPos> fluidOnCobweb(long sinceNanos, boolean includeOwn, boolean includeLava) {
        syncWorld();
        List<BlockPos> out = new ArrayList<>();
        if (mc.world == null || mc.player == null) {
            return out;
        }
        BlockPos origin = mc.player.getBlockPos();
        for (Map.Entry<BlockPos, Entry> stored : ENTRIES.entrySet()) {
            Entry entry = stored.getValue();
            if (entry.createdNanos() <= sinceNanos) {
                continue;
            }
            if (entry.own() && !includeOwn) {
                continue;
            }
            BlockPos pos = stored.getKey();
            if (pos.getSquaredDistance(origin) > NEARBY_DISTANCE_SQ) {
                continue;
            }
            BlockState state = mc.world.getBlockState(pos);
            boolean matched = isWaterCell(state) || (includeLava && isLavaCell(state));
            if (!matched) {
                continue;
            }
            if (mc.world.getBlockState(pos.down()).isOf(Blocks.COBWEB)) {
                out.add(pos);
            }
        }
        return out;
    }

    /**
     * Tracked fluid cells that an enemy player is standing in. The cobweb fallback uses these when
     * the bucket and block tiers cannot answer a cell, most importantly for flowing water or lava:
     * flowing fluid is not a still source, so the bucket cannot pick it up and the block tier will
     * not replace it, but a cobweb replaces the fluid just the same.
     *
     * <p>Only plain fluid cells are returned. A waterlogged slab or stair fills its own cell, and a
     * cobweb cannot replace the block that is already there. The enemy rule is the same one the
     * module uses for scoring: any other living player, not the local player, not a spectator.
     *
     * <p>Only fluid the tracker saw appear after {@code sinceNanos} is considered. Own fluid is
     * skipped unless {@code includeOwn}; lava is included only when {@code includeLava}.
     */
    public static List<BlockPos> enemyFluidCells(long sinceNanos, boolean includeOwn, boolean includeLava) {
        syncWorld();
        List<BlockPos> out = new ArrayList<>();
        if (mc.world == null || mc.player == null) {
            return out;
        }
        BlockPos origin = mc.player.getBlockPos();
        for (Map.Entry<BlockPos, Entry> stored : ENTRIES.entrySet()) {
            Entry entry = stored.getValue();
            if (entry.createdNanos() <= sinceNanos) {
                continue;
            }
            if (entry.own() && !includeOwn) {
                continue;
            }
            BlockPos pos = stored.getKey();
            if (pos.getSquaredDistance(origin) > NEARBY_DISTANCE_SQ) {
                continue;
            }
            BlockState state = mc.world.getBlockState(pos);
            boolean matched = isWaterCell(state) || (includeLava && isLavaCell(state));
            if (!matched || !state.isReplaceable()) {
                continue;
            }
            Box cell = new Box(pos);
            for (PlayerEntity player : mc.world.getPlayers()) {
                if (player == mc.player || player.isSpectator() || !player.isAlive()) {
                    continue;
                }
                if (player.getBoundingBox().intersects(cell)) {
                    out.add(pos);
                    break;
                }
            }
        }
        return out;
    }

    /**
     * Records where the player's bucket is about to place fluid, before the click happens.
     *
     * <p>The bucket fills the cell it clicked when that cell can take fluid, otherwise the cell in
     * front of the clicked face. Both are recorded: the server's block update at either cell is then
     * known to be the player's own fluid even when the client never predicted the block itself.
     *
     * <p>The click is recomputed with the bucket's own ray ({@code NONE} fluids, block outline), so
     * aiming through water still resolves to the solid block the bucket will actually fill against.
     */
    public static void expectOwnPlacement(PlayerEntity player) {
        syncWorld();
        if (mc.world == null) {
            return;
        }
        Vec3d eye = player.getCameraPosVec(1.0F);
        Vec3d end = eye.add(player.getRotationVec(1.0F).multiply(player.getBlockInteractionRange()));
        BlockHitResult hit = mc.world.raycast(new RaycastContext(
                eye, end,
                RaycastContext.ShapeType.OUTLINE,
                RaycastContext.FluidHandling.NONE,
                player));
        if (hit.getType() != HitResult.Type.BLOCK) {
            return;
        }
        BlockPos clicked = hit.getBlockPos().toImmutable();
        if (player.getEyePos().squaredDistanceTo(Vec3d.ofCenter(clicked)) > 64.0D) {
            return;
        }
        long expires = System.nanoTime() + OWN_EXPECT_NANOS;
        EXPECTED_OWN.merge(clicked, expires, Math::max);
        EXPECTED_OWN.merge(clicked.offset(hit.getSide()), expires, Math::max);
    }

    /** Whether this cell was expected to become the player's fluid, consuming the expectation. */
    private static boolean takeExpectedOwn(BlockPos pos, long now) {
        Long expires = EXPECTED_OWN.remove(pos);
        return expires != null && now <= expires;
    }

    /** The pre-use snapshot: every still source near the player before their bucket is used. */
    public static void beginOwnUse(PlayerEntity player) {
        syncWorld();
        if (mc.world == null) {
            return;
        }
        Set<BlockPos> snapshot = new HashSet<>();
        scanSources(player, snapshot);
        ownSnapshot = snapshot;
        ownUsePending = true;
        ownUseStarted = System.nanoTime();
    }

    /**
     * Marks every still source that appeared during the bucket use as the local player's. The
     * client predicts the new fluid before this returns, so the diff sees it even though the
     * server's block update has not arrived yet.
     */
    public static void endOwnUse(PlayerEntity player) {
        if (!ownUsePending) {
            return;
        }
        boolean recent = System.nanoTime() - ownUseStarted <= OWN_USE_WINDOW_NANOS;
        Set<BlockPos> before = ownSnapshot;
        ownUsePending = false;
        ownSnapshot = null;
        if (!recent || before == null || mc.world == null) {
            return;
        }
        Set<BlockPos> after = new HashSet<>();
        scanSources(player, after);
        long now = System.nanoTime();
        for (BlockPos pos : after) {
            if (!before.contains(pos)) {
                ENTRIES.put(pos, new Entry(now, true));
            }
        }
    }

    /** Whether this position is a still water source at all, plain or waterlogged. */
    public static boolean isWaterSource(BlockState state) {
        if (state.isOf(Blocks.BUBBLE_COLUMN)) {
            return false;
        }
        FluidState fluid = state.getFluidState();
        return fluid.getFluid() == Fluids.WATER && fluid.isStill();
    }

    /** Whether this position is a still lava source. */
    public static boolean isLavaSource(BlockState state) {
        FluidState fluid = state.getFluidState();
        return fluid.getFluid() == Fluids.LAVA && fluid.isStill();
    }

    /** Whether the position can be replaced by a block or cobweb (plain source water, not waterlogged). */
    public static boolean isPlainSource(BlockState state) {
        return state.isOf(Blocks.WATER) && isWaterSource(state);
    }

    /** Whether the position can be replaced by a block or cobweb (plain source lava). */
    public static boolean isPlainLavaSource(BlockState state) {
        return state.isOf(Blocks.LAVA) && isLavaSource(state);
    }

    /** Whether the cell is plain water, still or flowing; the state a cobweb can replace. */
    public static boolean isWaterCell(BlockState state) {
        return state.isOf(Blocks.WATER);
    }

    /** Whether the cell is plain lava, still or flowing; the state a cobweb can replace. */
    public static boolean isLavaCell(BlockState state) {
        return state.isOf(Blocks.LAVA);
    }

    /** Drops entries that no longer have a block update to remove them. */
    public static void prune() {
        syncWorld();
        long now = System.nanoTime();
        EXPECTED_OWN.entrySet().removeIf(entry -> now > entry.getValue());
        if (ENTRIES.size() <= MAX_ENTRIES) {
            return;
        }
        for (Map.Entry<BlockPos, Entry> stored : ENTRIES.entrySet()) {
            if (now - stored.getValue().createdNanos() > ENTRY_LIFETIME_NANOS) {
                ENTRIES.remove(stored.getKey(), stored.getValue());
            }
        }
    }

    /** A world or dimension change invalidates every position: the same coordinates mean nothing. */
    private static void syncWorld() {
        World current = mc.world;
        if (current == trackedWorld) {
            return;
        }
        trackedWorld = current;
        ENTRIES.clear();
        EXPECTED_OWN.clear();
        ownSnapshot = null;
        ownUsePending = false;
    }

    private static void scanSources(PlayerEntity player, Set<BlockPos> out) {
        if (mc.world == null) {
            return;
        }
        BlockPos base = player.getBlockPos();
        BlockPos.Mutable cursor = new BlockPos.Mutable();
        for (int x = -OWN_USE_RADIUS; x <= OWN_USE_RADIUS; x++) {
            for (int y = -OWN_USE_RADIUS; y <= OWN_USE_RADIUS; y++) {
                for (int z = -OWN_USE_RADIUS; z <= OWN_USE_RADIUS; z++) {
                    cursor.set(base.getX() + x, base.getY() + y, base.getZ() + z);
                    BlockState state = mc.world.getBlockState(cursor);
                    if (isWaterSource(state) || isLavaSource(state)) {
                        out.add(cursor.toImmutable());
                    }
                }
            }
        }
    }
}
