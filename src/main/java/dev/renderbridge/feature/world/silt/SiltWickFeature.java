package dev.renderbridge.feature.world.silt;

import dev.renderbridge.feature.FeatureCategory;
import dev.renderbridge.util.ProtectedText;
import dev.renderbridge.config.ChoiceSettingEntry;
import dev.renderbridge.config.BooleanSettingEntry;
import dev.renderbridge.config.NumberSettingEntry;

import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.FallingBlock;
import net.minecraft.block.RespawnAnchorBlock;
import net.minecraft.block.TntBlock;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.BlockItem;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.state.property.Properties;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.World;
import org.lwjgl.glfw.GLFW;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Auto Drain: removes new enemy water in strict priority order.
 *
 * <p>An empty bucket is used first, then a safe full block is placed into the source cell, and only
 * then is cobweb used. A bucket removes the source outright; a block or cobweb replaces the source
 * cell, which also stops the flow that depended on it. Waterlogged blocks count as sources for the
 * bucket only, because a block or cobweb cannot replace a waterlogged cell.
 *
 * <p>A source is a target only when it appeared after this module was enabled. The tracker is fed
 * by the server's block update packets, not by a world scan, so walking past a river cannot make
 * its water look new. Water placed with the local player's own bucket is marked as theirs at the
 * moment of use, so an MLG bucket is never drained.
 *
 * <p>Water Intercept is the answer to an enemy washing a cobweb trap: when new water or lava (with
 * Also Lava) appears directly on top of a cobweb, cobweb is placed into that fluid cell before the
 * bucket and block tiers, and before the configured delay. Only fluid seen appear after the module
 * was enabled is considered, so pre-existing map water is never touched, and the cell's fluid is
 * not reserved: if no cobweb is held, the ordinary chain may still bucket or block it.
 *
 * <p>The last tier is the entity trap: when the bucket and block tiers have no answer, a cobweb is
 * placed into tracked fluid an enemy player is actually standing in. This is what covers flowing
 * water and lava, which are not still sources and therefore cannot be bucketed or plugged by the
 * ordinary chain. A waterlogged cell is not eligible: the block is still there and a cobweb cannot
 * replace it.
 *
 * <p>Every interaction - drain, intercept or trap - can miss. Miss Chance is rolled once, just
 * before the click, and a miss is a real click that the game refuses: a block item is used in the
 * air, or an empty bucket is clicked against an inert solid face. Nothing is placed, nothing is
 * filled, and no block is used. The cell is then left alone for a random 5 to 10 ticks.
 *
 * <p>Everything is clicked in the tick's start phase, before the movement packet, and at most one
 * interaction is made per tick. A hotbar slot change is sent on its own tick, before the click it
 * enables, so a held-item change never shares a tick with an interaction. The module never swaps
 * back after a drain: the last item used stays in the hand.
 */
public final class SiltWickFeature extends SiltFeature {
    private enum Report {
        OFF, READY, PAUSED, USING, NO_COBWEB, DELAY, TRAP_FAR, TRAP_WAIT, NO_FACE, HAND_BUSY, SWAP, MISS, INTERCEPT, BUCKET, BLOCK, COBWEB, RETRY, ALL_OFF, NO_ITEM, BLOCKED
    }

    /** Normal block reach, matching the other combat modules. */
    private static final double MAX_REACH = 4.5D;
    /** Ticks before a refused cell is tried again. */
    private static final int RETRY_TICKS = 4;
    /** A cell refused this many times is left alone for a while. */
    private static final int MAX_ATTEMPTS = 3;
    /** Ticks a repeatedly refused cell is ignored for. */
    private static final int IGNORE_TICKS = 200;
    /** Ticks before a refused intercept is tried again; answered on the very next tick. */
    private static final int INTERCEPT_RETRY_TICKS = 1;
    /** Ticks after a deliberate miss before that cell is tried again. */
    private static final int MISS_RETRY_MIN_TICKS = 5;
    private static final int MISS_RETRY_MAX_TICKS = 10;
    /** Ticks an idle attempt record is kept before it is pruned. */
    private static final int ATTEMPT_LIFETIME_TICKS = 400;
    /** A legit camera only turns to water already inside this cone (about 75 degrees). */
    private static final double LEGIT_MIN_DOT = 0.25D;

    private final NumberSettingEntry delay = add(new NumberSettingEntry(ProtectedText.fromInts(new int[]{0x5A, 0x72, 0x60, 0x64, 0x7B}), 0.0D, 3.0D, 0.0D, 0.1D));
    private final NumberSettingEntry missChance = add(new NumberSettingEntry(ProtectedText.fromInts(new int[]{0x53, 0x7E, 0x7F, 0x76, 0x22, 0x78, 0x58, 0x48, 0x48, 0x3C, 0x31}), 0.0D, 100.0D, 10.0D, 1.0D));
    private final ChoiceSettingEntry mode = add(new ChoiceSettingEntry(ProtectedText.fromInts(new int[]{0x53, 0x78, 0x68, 0x60}),
        new CharSequence[]{ProtectedText.fromInts(new int[]{0x4D, 0x7E, 0x60, 0x60, 0x6C, 0x4F}), ProtectedText.fromInts(new int[]{0x52, 0x72, 0x6B, 0x6C, 0x76})}, 0));
    private final BooleanSettingEntry useBucket = add(new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x4B, 0x64, 0x69, 0x25, 0x40, 0x4E, 0x53, 0x42, 0x43, 0x2B}), true));
    private final BooleanSettingEntry useBlock = add(new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x4B, 0x64, 0x69, 0x25, 0x40, 0x57, 0x5F, 0x4A, 0x4D}), true));
    private final BooleanSettingEntry useCobweb = add(new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x4B, 0x64, 0x69, 0x25, 0x41, 0x54, 0x52, 0x5E, 0x43, 0x3D}), true));
    private final BooleanSettingEntry waterIntercept = add(new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x49, 0x76, 0x78, 0x60, 0x70, 0x1B, 0x79, 0x47, 0x52, 0x3A, 0x26, 0x2E, 0x2F, 0x33, 0x0C}), true));
    private final BooleanSettingEntry detectMyWater = add(new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x5A, 0x72, 0x78, 0x60, 0x61, 0x4F, 0x10, 0x64, 0x5F, 0x7F, 0x03, 0x2C, 0x3E, 0x26, 0x0A}), false));
    private final BooleanSettingEntry alsoLava = add(new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x5F, 0x7B, 0x7F, 0x6A, 0x22, 0x77, 0x51, 0x5F, 0x47}), false));

    /** The three drain actions, in the strict order they are tried. */
    private enum Action {
        BUCKET,
        BLOCK,
        COBWEB
    }

    /** Why a target is being clicked: the ordinary chain, the intercept, or the entity trap. */
    private enum Purpose {
        DRAIN,
        INTERCEPT,
        FALLBACK
    }

    private record Target(BlockPos pos, Action action, Pouch.ItemSource source,
                          BlockHitResult hit, Arc.Angles aim) {
    }

    private record Attempt(int failures, int retryTick, int lastTick, boolean missed) {
    }

    private final Map<BlockPos, Attempt> attempts = new HashMap<>();
    private long enabledAtNanos;
    /**
     * This module's own tick clock. The player's age is not usable for scheduling: a respawn
     * creates a new player entity whose age starts again at zero, so a delay stored as an age would
     * outlive its life and leave the module waiting for the old age to be reached again.
     */
    private int ticks;
    private int nextActionTick;
    private World world;
    private Report status = Report.OFF;

    public SiltWickFeature() {
        super(ProtectedText.fromInts(new int[]{0x5F, 0x62, 0x78, 0x6A, 0x22, 0x7F, 0x42, 0x48, 0x4F, 0x31}),
            ProtectedText.fromInts(new int[]{0x53, 0x72, 0x60, 0x60, 0x67, 0x01, 0x10, 0x4D, 0x54, 0x3E, 0x3D, 0x23, 0x39, 0x63, 0x16, 0x14, 0x19, 0x47, 0xF9, 0xFB, 0xF7, 0xE6, 0xF9, 0x99, 0xC1, 0xCE, 0xD0, 0xB8, 0xA8, 0xF3, 0xBF, 0xA8, 0x8A, 0x9F, 0xCC, 0x84, 0x8C, 0x3B, 0x75, 0x64, 0x76, 0x4B, 0x4D, 0x0D, 0x48, 0x56, 0x3B, 0x3A, 0x2B, 0x33, 0x50, 0x55, 0x13, 0x4B, 0x02, 0xF5, 0xF9, 0xEC, 0xEF, 0x9D, 0xD5, 0xC1, 0x88, 0xC2, 0xB1, 0xB5, 0xBB, 0xA0, 0xA0}),
            GLFW.GLFW_KEY_UNKNOWN, FeatureCategory.WORLD);
        delay.setDescription(ProtectedText.fromInts(new int[]{0x4D, 0x72, 0x6F, 0x6A, 0x6C, 0x5F, 0x43, 0x09, 0x44, 0x3A, 0x20, 0x3A, 0x2F, 0x26, 0x16, 0x51, 0x0A, 0x15, 0xFD, 0xFC, 0xFC, 0xAB, 0xE1, 0xDA, 0xC2, 0xC6, 0xCB, 0xB3, 0xA9, 0xE8, 0xE8, 0xF1, 0xDE, 0x96, 0x8F, 0x91, 0x91, 0x3B, 0x7F, 0x67, 0x26, 0x5A, 0x42, 0x48, 0x58, 0x5A, 0x78, 0x25, 0x27, 0x24, 0x17}));
        missChance.setDescription(ProtectedText.fromInts(new int[]{0x4E, 0x72, 0x7E, 0x66, 0x67, 0x55, 0x44, 0x09, 0x49, 0x39, 0x74, 0x29, 0x38, 0x22, 0x11, 0x1F, 0x42, 0x47, 0xF5, 0xFB, 0xE6, 0xEE, 0xF2, 0xDA, 0xD3, 0xDF, 0xD0, 0xFD, 0xBB, 0xBD, 0xAC, 0xE1, 0x8A, 0x85, 0x8D, 0x95, 0xC2, 0x7A, 0x64, 0x7D, 0x63, 0x52, 0x44, 0x59, 0x59, 0x03, 0x2C, 0x39, 0x2F, 0x33, 0x5C, 0x13, 0x13, 0x02, 0x0C, 0xB9, 0xF9, 0xE1, 0xA4, 0xCD, 0xCF, 0xC1, 0xD8, 0xCE, 0xAD, 0xB2}));
        mode.setDescription(ProtectedText.fromInts(new int[]{0x4D, 0x7E, 0x60, 0x60, 0x6C, 0x4F, 0x0A, 0x09, 0x4E, 0x36, 0x30, 0x29, 0x2F, 0x2D, 0x58, 0x10, 0x07, 0x0A, 0xB2, 0xB5, 0xDE, 0xEE, 0xE7, 0xD0, 0xC2, 0x95, 0x84, 0xA9, 0xB2, 0xB6, 0xE8, 0xA2, 0x9F, 0x9A, 0x89, 0x97, 0x83, 0x3B, 0x64, 0x7C, 0x74, 0x51, 0x47, 0x0D, 0x45, 0x4D, 0x34, 0x28, 0x6E, 0x33, 0x13, 0x55, 0x05, 0x0A, 0x14, 0xFC, 0xE4, 0xAF, 0xE5, 0xD1, 0xC8, 0xD6, 0xC9, 0xC5, 0xA7, 0xF7, 0xA5, 0xAB, 0xE2, 0x9D, 0x82, 0x86, 0x88, 0x6B, 0x34, 0x62, 0x6C, 0x23, 0x41, 0x5E, 0x5B}));
        useBucket.setDescription(ProtectedText.fromInts(new int[]{0x4E, 0x7E, 0x6F, 0x6E, 0x22, 0x4F, 0x58, 0x4C, 0x06, 0x2C, 0x3B, 0x38, 0x38, 0x20, 0x1D, 0x51, 0x1B, 0x17, 0xBC, 0xE2, 0xFB, 0xFF, 0xE8, 0x99, 0xD7, 0xC1, 0x84, 0xB8, 0xB7, 0xA3, 0xBC, 0xB8, 0xDE, 0x95, 0x99, 0x86, 0x89, 0x7E, 0x64, 0x29, 0x60, 0x56, 0x46, 0x5E, 0x5E}));
        useBlock.setDescription(ProtectedText.fromInts(new int[]{0x4E, 0x7B, 0x79, 0x62, 0x22, 0x4F, 0x58, 0x4C, 0x06, 0x2C, 0x3B, 0x38, 0x38, 0x20, 0x1D, 0x51, 0x19, 0x0E, 0xE8, 0xFD, 0xB2, 0xEA, 0xA0, 0xCA, 0xD7, 0xC9, 0xC1, 0xFD, 0xBC, 0xA6, 0xA4, 0xAD, 0xDE, 0x95, 0x80, 0x8A, 0x81, 0x70, 0x30, 0x7A, 0x63, 0x5C, 0x5B, 0x43, 0x4E}));
        useCobweb.setDescription(ProtectedText.fromInts(new int[]{0x4C, 0x72, 0x7C, 0x69, 0x63, 0x58, 0x55, 0x09, 0x52, 0x37, 0x31, 0x6D, 0x39, 0x2C, 0x0D, 0x03, 0x0D, 0x02, 0xBC, 0xE2, 0xFB, 0xFF, 0xE8, 0x99, 0xD5, 0xC0, 0xC6, 0xAA, 0xBF, 0xB1, 0xE8, 0xAD, 0x9F, 0x84, 0x98}));
        waterIntercept.setDescription(ProtectedText.fromInts(new int[]{0x58, 0x7B, 0x79, 0x6C, 0x66, 0x1B, 0x5F, 0x47, 0x06, 0x2B, 0x3B, 0x3D, 0x6A, 0x2C, 0x1E, 0x51, 0x0F, 0x47, 0xFF, 0xFA, 0xF0, 0xFC, 0xE5, 0xDB, 0x8C, 0x8F, 0xD4, 0xA8, 0xAE, 0xF3, 0xBC, 0xA9, 0x9B, 0xD7, 0x9B, 0x80, 0x80, 0x3B, 0x63, 0x7D, 0x74, 0x5E, 0x5D, 0x4A, 0x42, 0x57, 0x78, 0x33, 0x2F, 0x24, 0x17, 0x55, 0x13, 0x05, 0x04, 0xB9, 0xFD, 0xEA, 0xE1, 0xCD, 0x9A, 0xC7, 0xC0, 0xC4, 0xB3, 0xF7, 0xB8, 0xB7, 0xA3, 0x8B, 0x80, 0x8C, 0x82}));
        detectMyWater.setDescription(ProtectedText.fromInts(new int[]{0x5F, 0x7B, 0x7F, 0x6A, 0x22, 0x5F, 0x42, 0x48, 0x4F, 0x31, 0x74, 0x2C, 0x24, 0x27, 0x58, 0x18, 0x00, 0x13, 0xF9, 0xE7, 0xF1, 0xEE, 0xF0, 0xCD, 0x96, 0xD8, 0xC5, 0xA9, 0xBF, 0xA1, 0xE8, 0xA0, 0x90, 0x93, 0xCC, 0x89, 0x83, 0x6D, 0x71, 0x29, 0x7F, 0x50, 0x41, 0x0D, 0x5A, 0x4F, 0x39, 0x32, 0x2B, 0x67, 0x05, 0x1A, 0x07, 0x19, 0x13, 0xFC, 0xFA, 0xE9}));
        alsoLava.setDescription(ProtectedText.fromInts(new int[]{0x5A, 0x65, 0x6D, 0x6C, 0x6C, 0x1B, 0x51, 0x47, 0x42, 0x7F, 0x3D, 0x23, 0x3E, 0x26, 0x0A, 0x12, 0x0B, 0x17, 0xE8, 0xB5, 0xFE, 0xEA, 0xF6, 0xD8, 0x96, 0xCE, 0xD7, 0xFD, 0xAD, 0xB6, 0xA4, 0xAD, 0xDE, 0x96, 0x9F, 0xC5, 0x95, 0x7A, 0x64, 0x6C, 0x74}));
    }

    @Override
    public void onEnable() {
        enabledAtNanos = System.nanoTime();
        attempts.clear();
        ticks = 0;
        nextActionTick = 0;
        world = null;
        status = Report.READY;
    }

    @Override
    public void onDisable() {
        // The last drain leaves its item in the hand: no swap back and no camera reset.
        attempts.clear();
        status = Report.OFF;
    }

    @Override
    public void onTick() {
        if (mc.player == null || mc.world == null || mc.interactionManager == null) {
            return;
        }
        if (mc.currentScreen != null) {
            status = Report.PAUSED;
            return;
        }
        if (mc.player.isSpectator() || !mc.player.isAlive()) {
            status = Report.READY;
            return;
        }

        CellTracker.prune();
        int now = ++ticks;
        if (mc.world != world) {
            // A new world or a new round reuses coordinates for different blocks; retry records
            // from the old one must not delay a target in the new one.
            world = mc.world;
            attempts.clear();
            nextActionTick = 0;
        }
        pruneAttempts(now);

        if (mc.player.isUsingItem()) {
            status = Report.USING;
            return;
        }
        if (Contact.clickedThisTick()) {
            // This tick's interaction was already made and its status is the one to show.
            return;
        }

        boolean own = detectMyWater.getValue();
        boolean lava = alsoLava.getValue();
        List<BlockPos> sources = CellTracker.sources(enabledAtNanos, own, lava);

        // Water Intercept first, before the configured delay and before any ordinary target: fluid
        // sitting directly on a cobweb is the escape being attempted, and it has to be answered on
        // the tick it appears.
        Report interceptNote = null;
        if (waterIntercept.getValue()) {
            List<BlockPos> traps = CellTracker.fluidOnCobweb(enabledAtNanos, own, lava);
            if (!traps.isEmpty()) {
                Pouch.ItemSource web = Pouch.sourcePreferringOffhand(
                        stack -> stack.isOf(Items.COBWEB));
                Target intercept = web.isNone() ? null
                        : choose(traps, Action.COBWEB, web, now, Purpose.INTERCEPT);
                if (intercept != null) {
                    perform(intercept, now, Purpose.INTERCEPT);
                    return;
                }
                interceptNote = web.isNone() ? Report.NO_COBWEB : interceptStatus(traps);
            }
        }

        // The ordinary drains respect the configured delay.
        if (now < nextActionTick) {
            status = Report.DELAY;
            return;
        }

        Pouch.ItemSource bucket = useBucket.getValue()
                ? Pouch.sourcePreferringOffhand(stack -> stack.isOf(Items.BUCKET))
                : Pouch.ItemSource.NONE;
        Pouch.ItemSource block = useBlock.getValue()
                ? Pouch.sourcePreferringOffhand(this::isSafeBlock)
                : Pouch.ItemSource.NONE;
        Pouch.ItemSource cobweb = useCobweb.getValue()
                ? Pouch.sourcePreferringOffhand(stack -> stack.isOf(Items.COBWEB))
                : Pouch.ItemSource.NONE;

        Target target = choose(sources, bucket, block, cobweb, now);
        if (target == null) {
            // The entity trap is the last tier, after the bucket and block tiers found nothing. It
            // targets tracked fluid an enemy is actually standing in, which is the only way to
            // answer flowing fluid: the bucket cannot pick it up and the block tier will not
            // replace a non-source cell.
            List<BlockPos> occupied = cobweb.isNone()
                    ? List.of()
                    : CellTracker.enemyFluidCells(enabledAtNanos, own, lava);
            target = choose(occupied, Action.COBWEB, cobweb, now, Purpose.FALLBACK);
        }
        if (target == null) {
            if (sources.isEmpty()) {
                status = interceptNote != null ? interceptNote : Report.READY;
            } else {
                status = interceptNote != null ? interceptNote : statusForMissingTarget(bucket, block, cobweb);
            }
            return;
        }
        perform(target, now, Purpose.DRAIN);
    }


    /**
     * Reasons the intercept could not act, in HUD terms. Trap fluid is not reserved: the ordinary
     * chain still gets a chance at it, and this note only shows when that chain has nothing either.
     */
    private Report interceptStatus(List<BlockPos> traps) {
        boolean reached = false;
        boolean waiting = false;
        for (BlockPos pos : traps) {
            if (mc.player.getEyePos().distanceTo(Vec3d.ofCenter(pos)) > reach() + 0.75D) {
                continue;
            }
            reached = true;
            Attempt attempt = attempts.get(pos);
            if (attempt != null && (attempt.missed() || attempt.failures() > 0)
                    && ticks < attempt.retryTick()) {
                waiting = true;
            }
        }
        if (!reached) {
            return Report.TRAP_FAR;
        }
        return waiting ? Report.TRAP_WAIT : Report.NO_FACE;
    }

    /** Strict priority: every bucket target is considered before any block target, then cobweb. */
    private Target choose(List<BlockPos> sources, Pouch.ItemSource bucket,
                          Pouch.ItemSource block, Pouch.ItemSource cobweb, int now) {
        Target target = choose(sources, Action.BUCKET, bucket, now, Purpose.DRAIN);
        if (target == null) {
            target = choose(sources, Action.BLOCK, block, now, Purpose.DRAIN);
        }
        if (target == null) {
            target = choose(sources, Action.COBWEB, cobweb, now, Purpose.DRAIN);
        }
        return target;
    }

    private Target choose(List<BlockPos> sources, Action action, Pouch.ItemSource source,
                          int now, Purpose purpose) {
        if (source.isNone()) {
            return null;
        }
        Target best = null;
        double bestScore = Double.MAX_VALUE;
        for (BlockPos pos : sources) {
            if (!canConsider(pos, now, purpose)) {
                continue;
            }
            Target candidate = targetFor(pos, action, source, purpose);
            if (candidate == null) {
                continue;
            }
            double score = score(pos);
            if (score < bestScore) {
                bestScore = score;
                best = candidate;
            }
        }
        return best;
    }

    private boolean canConsider(BlockPos pos, int now, Purpose purpose) {
        if (mc.player.getEyePos().distanceTo(Vec3d.ofCenter(pos)) > reach() + 0.75D) {
            return false;
        }
        if (mode.index() == 1 && !facing(pos)) {
            return false;
        }
        Attempt attempt = attempts.get(pos);
        if (attempt == null) {
            return true;
        }
        // A successful drain leaves a short ordinary cooldown. An intercept must not inherit it: the
        // enemy's next water on that cell is a fresh escape attempt and has to be answered at once.
        // A deliberate miss is different: its 5 to 10 tick pause applies to every purpose.
        if (purpose == Purpose.INTERCEPT && attempt.failures() == 0 && !attempt.missed()) {
            return true;
        }
        return now >= attempt.retryTick();
    }

    /** The water must already be inside the camera's cone before a visible turn is made. */
    private boolean facing(BlockPos pos) {
        Vec3d eye = mc.player.getEyePos();
        Vec3d to = Vec3d.ofCenter(pos).subtract(eye);
        double length = Math.sqrt(to.x * to.x + to.y * to.y + to.z * to.z);
        if (length < 1.0E-6D) {
            return true;
        }
        Vec3d look = mc.player.getRotationVec(1.0F);
        double dot = (look.x * to.x + look.y * to.y + look.z * to.z) / length;
        return dot >= LEGIT_MIN_DOT;
    }

    private Target targetFor(BlockPos pos, Action action, Pouch.ItemSource source, Purpose purpose) {
        BlockState state = mc.world.getBlockState(pos);
        if (purpose == Purpose.INTERCEPT) {
            // The re-webbing cell is fluid, still or flowing: a cobweb replaces both the source and
            // a flowing level just as well.
            boolean water = CellTracker.isWaterCell(state);
            boolean lavaCell = alsoLava.getValue() && CellTracker.isLavaCell(state);
            if (!water && !lavaCell) {
                return null;
            }
            BlockHitResult hit = placementFor(pos);
            if (hit == null) {
                return null;
            }
            if (!FaceResolver.clearOfPlayer(pos, 0.0D)) {
                return null;
            }
            return new Target(pos, action, source, hit, null);
        }
        if (purpose == Purpose.FALLBACK) {
            // A trap web goes into fluid a player is actually standing in. Flowing fluid is the
            // point: the bucket cannot pick it up and the block tier refuses a non-source. A
            // waterlogged block fills its own cell and cannot be replaced by a cobweb, so only
            // plain fluid cells are eligible.
            boolean water = CellTracker.isWaterCell(state);
            boolean lavaCell = alsoLava.getValue() && CellTracker.isLavaCell(state);
            if (action != Action.COBWEB || (!water && !lavaCell) || !state.isReplaceable()) {
                return null;
            }
            if (!enemyInside(pos)) {
                return null;
            }
            BlockHitResult hit = placementFor(pos);
            if (hit == null || !FaceResolver.clearOfPlayer(pos, 0.0D)) {
                return null;
            }
            return new Target(pos, action, source, hit, null);
        }
        boolean waterSource = CellTracker.isWaterSource(state);
        boolean lavaSource = alsoLava.getValue() && CellTracker.isLavaSource(state);
        if (!waterSource && !lavaSource) {
            return null;
        }
        if (action == Action.BUCKET) {
            Arc.Angles aim = bucketAim(pos);
            return aim == null ? null : new Target(pos, action, source, null, aim);
        }
        boolean plain = waterSource
                ? CellTracker.isPlainSource(state)
                : CellTracker.isPlainLavaSource(state);
        if (!plain) {
            return null;
        }
        BlockHitResult hit = FaceResolver.findPlacement(pos, reach());
        if (hit == null) {
            return null;
        }
        double margin = action == Action.BLOCK ? 0.05D : 0.0D;
        if (!FaceResolver.clearOfPlayer(pos, margin)) {
            return null;
        }
        return new Target(pos, action, source, hit, null);
    }

    /**
     * Whether another living player still overlaps the cell at the moment of the click. The tracker
     * only offers cells an enemy was in when the target was chosen; a swap tick can give them time
     * to step out, and a web in an empty cell is not the trap this tier is for.
     */
    private boolean enemyInside(BlockPos pos) {
        Box cell = new Box(pos);
        for (PlayerEntity player : mc.world.getPlayers()) {
            if (player == mc.player || player.isSpectator() || !player.isAlive()) {
                continue;
            }
            if (player.getBoundingBox().intersects(cell)) {
                return true;
            }
        }
        return false;
    }

    /**
     * A face that places a block into {@code pos}. The ordinary search needs a full solid side, but
     * the intercept cell sits directly on a cobweb, which is not full-square solid even though the
     * server accepts a click on its top face. That face is what makes the direct "fluid on top of a
     * cobweb" re-web possible when nothing else borders the cell.
     */
    private BlockHitResult placementFor(BlockPos pos) {
        BlockHitResult hit = FaceResolver.findPlacement(pos, reach());
        if (hit != null) {
            return hit;
        }
        if (!mc.world.getBlockState(pos.down()).isOf(Blocks.COBWEB)) {
            return null;
        }
        return FaceResolver.webTopHit(pos.down(), reach());
    }

    private Arc.Angles bucketAim(BlockPos pos) {
        Vec3d eye = mc.player.getEyePos();
        if (eye.distanceTo(Vec3d.ofCenter(pos)) > reach() + 1.0D) {
            return null;
        }
        for (Vec3d point : bucketPoints(pos)) {
            if (eye.distanceTo(point) > reach()) {
                continue;
            }
            if (bucketRayHits(eye, point, pos)) {
                return Arc.look(eye, point);
            }
        }
        return null;
    }

    /** Uses the same source-only ray the bucket itself uses before it commits to an angle. */
    private boolean bucketRayHits(Vec3d eye, Vec3d point, BlockPos pos) {
        Vec3d delta = point.subtract(eye);
        double length = Math.sqrt(delta.x * delta.x + delta.y * delta.y + delta.z * delta.z);
        if (length < 1.0E-6D) {
            return false;
        }
        Vec3d end = eye.add(delta.multiply(reach() / length));
        BlockHitResult hit = mc.world.raycast(new RaycastContext(
                eye, end,
                RaycastContext.ShapeType.OUTLINE,
                RaycastContext.FluidHandling.SOURCE_ONLY,
                mc.player));
        return hit != null
                && hit.getType() == HitResult.Type.BLOCK
                && hit.getBlockPos().equals(pos);
    }

    /** Several points inside the cell, so a waterlogged slab, stair, fence or wall can be reached. */
    private List<Vec3d> bucketPoints(BlockPos pos) {
        double x = pos.getX();
        double y = pos.getY();
        double z = pos.getZ();
        return List.of(
                new Vec3d(x + 0.5D, y + 0.5D, z + 0.5D),
                new Vec3d(x + 0.5D, y + 0.9D, z + 0.5D),
                new Vec3d(x + 0.5D, y + 0.1D, z + 0.5D),
                new Vec3d(x + 0.2D, y + 0.5D, z + 0.5D),
                new Vec3d(x + 0.8D, y + 0.5D, z + 0.5D),
                new Vec3d(x + 0.5D, y + 0.5D, z + 0.2D),
                new Vec3d(x + 0.5D, y + 0.5D, z + 0.8D));
    }

    /**
     * Within one priority level the source nearest an enemy wins, then the one nearest the player.
     * The enemy term dominates, so an enemy's water is drained before random water even when the
     * random source is closer to the player.
     */
    private double score(BlockPos pos) {
        double enemy = nearestEnemySq(pos);
        double self = mc.player.squaredDistanceTo(Vec3d.ofCenter(pos));
        return enemy == Double.MAX_VALUE ? self : enemy * 4096.0D + self;
    }

    private double nearestEnemySq(BlockPos pos) {
        Vec3d center = Vec3d.ofCenter(pos);
        double best = Double.MAX_VALUE;
        for (PlayerEntity player : mc.world.getPlayers()) {
            if (player == mc.player || player.isSpectator() || !player.isAlive()) {
                continue;
            }
            double distance = player.squaredDistanceTo(center);
            if (distance < best) {
                best = distance;
            }
        }
        return best;
    }

    private void perform(Target target, int now, Purpose purpose) {
        Pouch.ItemSource source = target.source();
        if (!source.offhand() && source.slot() != Pouch.selectedSlot()) {
            if (Pouch.serverSlot() == source.slot()) {
                // The server already believes this slot is held, so no held-item packet is needed
                // at all: only the client's hand has to catch up, and the click can still go out
                // on this tick even while the right mouse button is held.
                Pouch.select(source.slot());
            } else {
                // The slot packet and the click must not share a tick. This tick only switches;
                // the next tick clicks with the item already in hand and no held-item packet in
                // flight.
                if (!Pouch.selectNow(source.slot())) {
                    status = Report.HAND_BUSY;
                    return;
                }
                status = Report.SWAP;
                return;
            }
        }

        boolean visible = mode.index() == 1;
        if (rollMiss()) {
            sendMiss(target, visible);
            int wait = MISS_RETRY_MIN_TICKS
                    + ThreadLocalRandom.current().nextInt(MISS_RETRY_MAX_TICKS - MISS_RETRY_MIN_TICKS + 1);
            attempts.put(target.pos(), new Attempt(0, now + wait, now, true));
            status = Report.MISS;
            return;
        }

        boolean clicked;
        if (target.action() == Action.BUCKET) {
            clicked = Contact.use(target.source().hand(), target.aim(), visible);
        } else if (visible) {
            clicked = Contact.placeVisible(target.hit(), target.source().hand());
        } else {
            clicked = Contact.placeSilently(target.hit(), target.source().hand());
        }

        if (clicked) {
            if (purpose == Purpose.INTERCEPT) {
                // The web is back. The next water on this cell is a new escape attempt, so it must
                // not inherit the ordinary drain cooldown.
                attempts.remove(target.pos());
                status = Report.INTERCEPT;
                return;
            }
            // Keep a short guard even after success: a server that refuses the drain can put the
            // source back, and the next attempt must not fire on the very next tick.
            attempts.put(target.pos(), new Attempt(0, now + RETRY_TICKS, now, false));
            nextActionTick = now + delayTicks();
            status = switch (target.action()) {
                case BUCKET -> Report.BUCKET;
                case BLOCK -> Report.BLOCK;
                case COBWEB -> Report.COBWEB;
            };
        } else {
            Attempt old = attempts.get(target.pos());
            int failures = old == null ? 1 : old.failures() + 1;
            boolean intercept = purpose == Purpose.INTERCEPT;
            int wait = intercept ? INTERCEPT_RETRY_TICKS
                    : failures >= MAX_ATTEMPTS ? IGNORE_TICKS : RETRY_TICKS;
            int stored = !intercept && failures >= MAX_ATTEMPTS ? 0 : failures;
            attempts.put(target.pos(), new Attempt(stored, now + wait, now, false));
            status = Report.RETRY;
        }
    }

    /** Rolls the configured miss chance once, immediately before an interaction. */
    private boolean rollMiss() {
        double chance = Math.max(0.0D, Math.min(100.0D, missChance.getValue()));
        return chance > 0.0D && ThreadLocalRandom.current().nextDouble(100.0D) < chance;
    }

    /**
     * A real click that cannot succeed, for the configured miss chance.
     *
     * <p>A block item is used in the air: the server receives an ordinary use-item packet and the
     * item does nothing at all. An empty bucket is clicked against an inert solid face: a bucket
     * only fills from its own source ray, so a block click cannot pick up or place fluid, and the
     * face is chosen so the clicked block's own right-click does nothing either. No block is
     * placed, no bucket is filled and no screen opens.
     */
    private void sendMiss(Target target, boolean visible) {
        Hand hand = target.source().hand();
        BlockHitResult face = FaceResolver.missFace(reach());
        if (target.action() == Action.BUCKET) {
            if (face != null) {
                if (visible) {
                    Contact.placeVisible(face, hand);
                } else {
                    Contact.placeSilently(face, hand);
                }
            }
            // Without an inert block in reach, a bucket use could pick up the water the eye is
            // inside, so no click is risked; the miss pause still applies.
            return;
        }
        // A block item is used in the air, where it does nothing. The aim still points at a safe
        // face so the fumble reads like a real click rather than a stare at the sky.
        Arc.Angles aim = face == null
                ? new Arc.Angles(mc.player.getYaw(), -90.0F)
                : Arc.look(mc.player.getEyePos(), face.getPos());
        Contact.use(hand, aim, visible);
    }

    private int delayTicks() {
        return (int) Math.round(delay.getValue() * 20.0D);
    }

    /** The bucket's own raycast only reaches the player's block interaction range. */
    private double reach() {
        return Math.min(MAX_REACH, mc.player.getBlockInteractionRange());
    }

    private Report statusForMissingTarget(Pouch.ItemSource bucket,
                                          Pouch.ItemSource block,
                                          Pouch.ItemSource cobweb) {
        if (!useBucket.getValue() && !useBlock.getValue() && !useCobweb.getValue()) {
            return Report.ALL_OFF;
        }
        if (bucket.isNone() && block.isNone() && cobweb.isNone()) {
            return Report.NO_ITEM;
        }
        return Report.BLOCKED;
    }

    /**
     * A block that actually drains the cell: a full opaque cube that does not waterlog, fall or
     * explode. Wooden planks, cobblestone, dirt and stone pass; slabs, stairs, fences, walls, glass,
     * sand, gravel and TNT do not.
     */
    private boolean isSafeBlock(ItemStack stack) {
        if (stack.isEmpty() || !(stack.getItem() instanceof BlockItem blockItem)) {
            return false;
        }
        BlockState state = blockItem.getBlock().getDefaultState();
        if (state.isAir() || !state.isOpaqueFullCube()) {
            return false;
        }
        if (state.contains(Properties.WATERLOGGED)) {
            return false;
        }
        return !(blockItem.getBlock() instanceof FallingBlock)
                && !(blockItem.getBlock() instanceof TntBlock)
                && !(blockItem.getBlock() instanceof RespawnAnchorBlock);
    }

    private void pruneAttempts(int now) {
        if (attempts.size() < 64) {
            return;
        }
        attempts.entrySet().removeIf(entry -> {
            BlockState state = mc.world.getBlockState(entry.getKey());
            return now - entry.getValue().lastTick() > ATTEMPT_LIFETIME_TICKS
                    && !CellTracker.isWaterSource(state)
                    && !CellTracker.isLavaSource(state);
        });
    }
}
