package dev.renderbridge.compat;

import net.minecraft.client.render.entity.state.ItemEntityRenderState;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Item Physics' own memory, on the loader's side of the client.
 *
 * <p>The module it belongs to lives in {@code core.bin} and the mixin that reads it here, in the
 * loader jar; the two meet through {@link CompatFacade#itemPhysics} exactly as Aspect Ratio's ratio
 * does. What is kept here is the source's own state: which of the two items being drawn is resting
 * on the ground, and for how long a dropped item keeps being treated as resting after it stops
 * moving.
 *
 * <p><b>A dropped item is laid flat when it is on the ground, and stays laid down for a moment
 * after it leaves it.</b> The source's own shape is the source's: {@code onGround} sets the hold to
 * {@value #GROUND_HOLD_TICKS} ticks; without it, the hold is spent one tick at a time, and it is
 * dropped outright the moment the item moves faster than {@value #STILL_SPEED} per tick. Both halves
 * are needed - an item that is thrown and lands must not snap upright for the frame its
 * {@code onGround} flag is still being worked out, and one that is kicked into the air must not be
 * drawn flat while it is flying.
 *
 * <p>The pure arithmetic lives in this class rather than in the mixin so it can be pinned without a
 * game window: a mixin may only carry injection handlers and private members, and the hold rule is
 * the part a wrong port gets wrong.
 */
public final class CradleHold {

    /** How long an item is treated as resting after its own {@code onGround} goes false. */
    public static final int GROUND_HOLD_TICKS = 8;
    /** Faster than this (per axis, per tick) and the item is flying, not settling. */
    public static final double STILL_SPEED = 0.08D;
    /** The hold table is trimmed once it is this large; the source's own ceiling. */
    public static final int MAP_LIMIT = 4096;
    /** How far off the ground a resting item is drawn, in blocks - the source's own lift. */
    public static final float REST_LIFT = 0.0625F;

    /** The resting flag of the state being drawn this frame, keyed by the state itself. */
    private static final Map<ItemEntityRenderState, Boolean> GROUND_STATE =
            Collections.synchronizedMap(new WeakHashMap<>());
    /** The per-entity hold countdown, keyed by entity id. */
    private static final Map<Integer, Integer> GROUND_HOLD = new HashMap<>();

    private CradleHold() {}

    /* ── The mixin's two calls ── */

    /** Remembers whether the item being extracted into {@code state} is resting, before it is drawn. */
    public static void captureGroundState(ItemEntityRenderState state, int entityId, boolean onGround,
                                          double motionX, double motionY, double motionZ) {
        if (state == null) {
            return;
        }
        boolean resting = resolveGroundState(entityId, onGround, motionX, motionY, motionZ);
        GROUND_STATE.put(state, resting);
    }

    /** Whether the state being drawn is resting - a state that was never captured is not. */
    public static boolean isResting(ItemEntityRenderState state) {
        return state != null && Boolean.TRUE.equals(GROUND_STATE.get(state));
    }

    /** Forgets every remembered item; the module's teardown. */
    public static void clear() {
        GROUND_STATE.clear();
        GROUND_HOLD.clear();
    }

    /* ── The hold rule (pure, pinned by the tests) ── */

    /**
     * The hold a tick of this entity leaves behind: {@value #GROUND_HOLD_TICKS} while it is on the
     * ground, one less while it is still drifting down from one, and none at all once it is moving.
     *
     * @param hold     the hold the last tick left (0 = the item is not resting)
     * @param onGround whether the item's own ground flag is set this tick
     * @param motionX  its own motion, per axis
     * @param motionY  and
     * @param motionZ  the third one
     * @return the hold to keep, 0 meaning "not resting"
     */
    public static int nextHold(int hold, boolean onGround, double motionX, double motionY, double motionZ) {
        if (onGround) {
            return GROUND_HOLD_TICKS;
        }
        if (hold <= 0) {
            return 0;
        }
        return still(motionX, motionY, motionZ) ? hold - 1 : 0;
    }

    /** Whether every axis is under {@value #STILL_SPEED} - the source's own stillness test. */
    public static boolean still(double motionX, double motionY, double motionZ) {
        return Math.abs(motionX) <= STILL_SPEED
                && Math.abs(motionY) <= STILL_SPEED
                && Math.abs(motionZ) <= STILL_SPEED;
    }

    /** Where a resting item's origin goes: its model's own floor, lifted by {@value #REST_LIFT}. */
    public static float flatOffset(float modelMinY) {
        return -modelMinY + REST_LIFT;
    }

    /** Where the stacked model goes once it is turned flat: half its own height above the floor. */
    public static float stackOffset(float modelHeight) {
        return -(modelHeight / 2.0F) + REST_LIFT;
    }

    /** The tumble a flying item is drawn at, the source's own {@code age * 15 + offset * 360}. */
    public static float tumbleDegrees(float age, float uniqueOffset) {
        return (age * 15.0F + uniqueOffset * 360.0F) % 360.0F;
    }

    /* ── Internals ── */

    private static boolean resolveGroundState(int entityId, boolean onGround, double motionX, double motionY,
                                              double motionZ) {
        int hold = GROUND_HOLD.getOrDefault(entityId, 0);
        int next = nextHold(hold, onGround, motionX, motionY, motionZ);
        if (next <= 0) {
            GROUND_HOLD.remove(entityId);
        } else {
            if (GROUND_HOLD.isEmpty() && onGround) {
                trimGroundMap();
            }
            GROUND_HOLD.put(entityId, next);
        }
        return next > 0;
    }

    private static void trimGroundMap() {
        if (GROUND_HOLD.size() > MAP_LIMIT) {
            GROUND_HOLD.clear();
        }
    }
}
