package dev.renderbridge.feature.world.silt;

import dev.renderbridge.feature.FeatureCategory;
import dev.renderbridge.util.ProtectedText;
import dev.renderbridge.config.ChoiceSettingEntry;
import dev.renderbridge.config.BooleanSettingEntry;
import dev.renderbridge.config.NumberSettingEntry;
import dev.renderbridge.config.KeybindSettingEntry;

import net.minecraft.block.AbstractRailBlock;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.SlabBlock;
import net.minecraft.block.enums.RailShape;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.vehicle.TntMinecartEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * Xbow macro: fire, rail, TNT carts and a bolt, built exactly where the crosshair points.
 *
 * <p>This is a macro, not a fighting module. It never chooses a spot, scores one, or looks at a
 * nearby player: the block under the crosshair is the build.
 *
 * <p>The fire is placed in the cell the bolt is actually standing in at the end of a tick, because
 * that is the only moment the game looks at it — a fire block lights a passing bolt from its entity
 * collision callback, once per tick. A fire on a cell the flight line merely crosses between ticks
 * never lights anything, which is why a fire has to be raised onto a stand when the bolt flies high.
 * The safe layout uses the slab as that stand (fire on top of it); when the bolt is already at ground
 * level the fire simply goes on the ground and the slab, if it is carried, becomes the shield.
 *
 * <p>An accepted click is trusted and the next step starts on the next tick, because a held-item
 * change and an interaction only share a tick in the vanilla order the server expects: the slot
 * packet first, the use second. The shot itself is armed and fired in one call; the aim glide was
 * started on the trigger tick, so it has already settled by the time the bolt is released.
 *
 * <p>Mode changes what a spectator sees. Silent keeps every aim on the movement packets and clicks
 * from the computed face, so the camera never moves. Legit turns the real camera onto each face and
 * onto the cart for the shot, and gives the hotbar handover its own tick, so the whole run looks like
 * a hand moving the mouse, pressing the hotbar key and clicking.
 */
public final class SiltLatticeFeature extends SiltFeature {
    private enum Report {
        NO_PAUSE_AT_ALL, IDLE, READY, OFF, PAUSED, STALLED, NO_RAILS, NO_TNT_CARTS, NO_FLINT, BOW_NOT_CHARGED, BUILD, RAIL, NO_RAIL, SLAB, NO_SLAB, NO_WORLD, NO_TARGET, FOCUS_GROUND, AIM_FURTHER, BLOCKED, NO_FIRE_LINE, BETWEEN, USING_ITEM, WAITING_SPACE, SLOT_WHILE_PLACING, FIRE, NO_FIRE, CART, NO_CART, AIMING, WAITING_CART, DELAY, NO_SHOT, HIT, MISSED, UNCONFIRMED, FIRED, WATCHING, NO_BOW, BOW_EMPTY
    }

    /** Vanilla crossbow bolt launch speed in blocks per tick. */
    private static final double BOLT_SPEED = 3.15;
    /** Block reach, measured from the eye to the face that is clicked. */
    private static final double MAX_REACH = 4.5;
    /** Vertical offset from the rail block's floor to a minecart body's centre. */
    private static final double CART_HEIGHT = 0.0625 + 0.35;
    /** Shortest delay the setting allows, which also means Report.NO_PAUSE_AT_ALL. */
    private static final double FASTEST_DELAY = 0.0;
    /** Longest delay the setting allows, in seconds. */
    private static final double MAX_DELAY = 3.0;
    /** Tries per step before it steps aside. */
    private static final int MAX_ATTEMPTS = 6;
    /** Ticks the shot may wait for a pre-aim glide to settle in silent-aim mode before firing anyway. */
    private static final int AIM_SETTLE_TICKS = 1;
    /** Ticks the shot waits for the placed cart to arrive client-side before firing at its spot. */
    private static final int CART_WAIT_TICKS = 4;
    /**
     * Ticks the shot step gets before the deadline to pick up the crossbow, wait for the cart body
     * and let the glide settle. The bolt itself still waits for the deadline.
     */
    private static final int SHOT_LEAD_TICKS = CART_WAIT_TICKS + 2;
    /** Carts one run may place. */
    private static final int MAX_CARTS = 2;
    /** Ticks a whole run may take before it is considered wedged and dropped. */
    private static final int STALL_TICKS = 600;
    /** Degrees per tick the camera may sweep in legit mode, so the turn reads as a hand move. */
    private static final float LEGIT_TURN_PER_TICK = 45.0F;
    /** Ticks spent watching the cart after the bolt leaves, before it is called a miss. */
    private static final int CONFIRM_TICKS = 12;
    /** Ticks of bolt flight searched for the cell that can hold the fire. */
    private static final int TICK_SEARCH = 8;
    /**
     * Cells further along the aim ray that may hold the rail when the aimed cell itself cannot.
     * The search never turns: nothing beside or behind the crosshair is ever built in.
     */
    private static final int AIM_SEARCH_STEPS = 3;
    /** Closer than this to the cart there is no room for a fire in front of it. */
    private static final double MIN_FIRE_ROOM = 1.5;
    private static final Direction[] HORIZONTALS = {
            Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST
    };

    private final KeybindSettingEntry triggerKey = add(new KeybindSettingEntry(ProtectedText.fromInts(new int[]{0x4A, 0x65, 0x65, 0x62, 0x65, 0x5E, 0x42, 0x09, 0x6D, 0x3A, 0x2D}), GLFW.GLFW_KEY_V, false));
    private final NumberSettingEntry delay = add(new NumberSettingEntry(ProtectedText.fromInts(new int[]{0x5A, 0x72, 0x60, 0x64, 0x7B}), FASTEST_DELAY, MAX_DELAY, FASTEST_DELAY, 0.1));
    private final ChoiceSettingEntry mode = add(new ChoiceSettingEntry(ProtectedText.fromInts(new int[]{0x53, 0x78, 0x68, 0x60}),
        new CharSequence[]{ProtectedText.fromInts(new int[]{0x4D, 0x7E, 0x60, 0x60, 0x6C, 0x4F}), ProtectedText.fromInts(new int[]{0x52, 0x72, 0x6B, 0x6C, 0x76})}, 0));
    private final BooleanSettingEntry safeXbow = add(new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x4D, 0x76, 0x6A, 0x60, 0x22, 0x63, 0x72, 0x46, 0x51}), true));
    private final BooleanSettingEntry doubleCart = add(new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x5A, 0x78, 0x79, 0x67, 0x6E, 0x5E, 0x10, 0x6A, 0x47, 0x2D, 0x20}), false));
    private final BooleanSettingEntry swapBack = add(new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x4D, 0x60, 0x6D, 0x75, 0x22, 0x79, 0x51, 0x4A, 0x4D}), true));
    private final NumberSettingEntry originalSlot = add(new NumberSettingEntry(ProtectedText.fromInts(new int[]{0x51, 0x65, 0x65, 0x62, 0x6B, 0x55, 0x51, 0x45, 0x06, 0x0C, 0x38, 0x22, 0x3E}), 1, 9, 1, 1));
    /**
     * Arm-settling caution. On: the hidden aim is glided onto the cart while the build runs, and the
     * shot gives it up to {@link #AIM_SETTLE_TICKS} ticks to land before firing at the exact angle.
     * Off: the shot fires the instant the build is done. It never changes the packet order: a slot
     * change always goes out before the use it enables, which is vanilla's own order.
     */
    private final BooleanSettingEntry quietTrack = add(new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x4D, 0x7E, 0x60, 0x60, 0x6C, 0x4F, 0x10, 0x68, 0x4F, 0x32}), true));

    // Kept in the module, hidden in the GUI: they shape the aim and the shot timing, and no run
    // should ever need to change them.
    private final NumberSettingEntry silentRot = add(new NumberSettingEntry(ProtectedText.fromInts(new int[]{0x4D, 0x7E, 0x60, 0x60, 0x6C, 0x4F, 0x10, 0x7B, 0x49, 0x2B}), 20, 360, 45, 5));
    private final NumberSettingEntry shotDelay = add(new NumberSettingEntry(ProtectedText.fromInts(new int[]{0x4D, 0x7F, 0x63, 0x71, 0x22, 0x7F, 0x55, 0x45, 0x47, 0x26}), FASTEST_DELAY, 10, FASTEST_DELAY, 0.1));

    private Steps queue;
    private int runTicks;
    /** Client age on the trigger tick, so a log line can report how many ticks a run has cost. */
    private int runStartAge;
    /**
     * Ticks after {@link #runStartAge} at which the bolt may leave, from the Delay setting. The
     * build is paced before it and the shot holds until it, so Delay is a real duration instead of
     * a pause. Zero fires as soon as the one-interaction-per-tick guard allows.
     */
    private int shotDeadline;
    private Report status = Report.IDLE;
    /** A swap-back that had to wait for the tick after a click/slot change. */
    private boolean swapPending;
    /** Whether this run resolved as the safe layout. */
    private boolean safeThisRun;
    /** Resolved on the trigger tick; read by the placement steps that follow. */
    private BuildSite site;
    /** The last placement step, which kicks off the shot aim as soon as its click is accepted. */
    private StepAction lastPlacement;
    /** Whether the run in progress already released a bolt. */
    private boolean runFired;
    /** The block the crosshair itself is on, so a ledge or a wall top can be built on. */
    private BlockPos aimedBlock;

    public SiltLatticeFeature() {
        super(ProtectedText.fromInts(new int[]{0x46, 0x55, 0x63, 0x72, 0x22, 0x78, 0x51, 0x5B, 0x52}),
            ProtectedText.fromInts(new int[]{0x5D, 0x76, 0x7E, 0x71, 0x38, 0x1B, 0x56, 0x40, 0x54, 0x3A, 0x78, 0x6D, 0x38, 0x22, 0x11, 0x1D, 0x42, 0x47, 0xC8, 0xDB, 0xC6, 0xAB, 0xE3, 0xD8, 0xC4, 0xDB, 0xD7, 0xFD, 0xBB, 0xBD, 0xAC, 0xE1, 0x8A, 0x9F, 0x89, 0xC5, 0x80, 0x74, 0x7C, 0x7D, 0x2A, 0x1F, 0x56, 0x58, 0x43, 0x4F, 0x2C, 0x71, 0x2B, 0x3F, 0x1D, 0x16, 0x06, 0x07, 0x19, 0xB9, 0xE1, 0xE7, 0xE1, 0xCF, 0xDF, 0x93, 0xDC, 0xC9, 0xBB, 0xF7, 0xAF, 0xB7, 0xAD, 0x88, 0x83, 0x81, 0x87, 0x76, 0x66, 0x2D, 0x7A, 0x6C, 0x51, 0x5F, 0x5A, 0x54}),
            GLFW.GLFW_KEY_K, FeatureCategory.AUTO);
        triggerKey.setDescription(ProtectedText.fromInts(new int[]{0x55, 0x72, 0x75, 0x25, 0x76, 0x53, 0x51, 0x5D, 0x06, 0x2D, 0x21, 0x23, 0x39, 0x63, 0x17, 0x1F, 0x0B, 0x47, 0xF1, 0xF4, 0xF1, 0xF9, 0xEF}));
        delay.setDescription(ProtectedText.fromInts(new int[]{0x49, 0x7F, 0x63, 0x69, 0x67, 0x1B, 0x42, 0x5C, 0x48, 0x7F, 0x20, 0x24, 0x27, 0x26, 0x58, 0x18, 0x00, 0x47, 0xEF, 0xF0, 0xF1, 0xE4, 0xEE, 0xDD, 0xC5, 0x95, 0x84, 0xED, 0xFA, 0xB5, 0xA1, 0xB3, 0x9B, 0x84, 0xCC, 0x84, 0x91, 0x3B, 0x76, 0x68, 0x75, 0x4B, 0x14, 0x4C, 0x59, 0x03, 0x2C, 0x39, 0x2B, 0x67, 0x1E, 0x00, 0x1B, 0x07, 0x04, 0xB9, 0xF7, 0xE3, 0xE8, 0xD2, 0xCD, 0xC0}));
        mode.setDescription(ProtectedText.fromInts(new int[]{0x4D, 0x7E, 0x60, 0x60, 0x6C, 0x4F, 0x0A, 0x09, 0x52, 0x37, 0x31, 0x6D, 0x29, 0x22, 0x15, 0x14, 0x1C, 0x06, 0xBC, 0xFB, 0xF7, 0xFD, 0xE5, 0xCB, 0x96, 0xC2, 0xCB, 0xAB, 0xBF, 0xA0, 0xE6, 0xE1, 0xB2, 0x92, 0x8B, 0x8C, 0x96, 0x21, 0x30, 0x7D, 0x6E, 0x5A, 0x14, 0x4E, 0x4B, 0x4E, 0x3D, 0x23, 0x2F, 0x67, 0x0E, 0x10, 0x13, 0x07, 0x0C, 0xE0, 0xB6, 0xFB, 0xF1, 0xCF, 0xD4, 0xC0, 0x88, 0xD5, 0xB1, 0xF7, 0xA9, 0xB3, 0xA7, 0x89, 0x89, 0xC9, 0x84, 0x73, 0x7B, 0x6E, 0x61, 0x23, 0x59, 0x5F, 0x4A, 0x07, 0x28, 0x3D, 0x37, 0x6B, 0x33, 0x11, 0x19, 0x1B}));
        safeXbow.setDescription(ProtectedText.fromInts(new int[]{0x4D, 0x7B, 0x6D, 0x67, 0x22, 0x48, 0x58, 0x40, 0x43, 0x33, 0x30, 0x6D, 0x28, 0x26, 0x0C, 0x06, 0x0B, 0x02, 0xF2, 0xB5, 0xEB, 0xE4, 0xF5, 0x99, 0xD7, 0xC1, 0xC0, 0xFD, 0xAE, 0xBB, 0xAD, 0xE1, 0x9D, 0x96, 0x9E, 0x91, 0xCE, 0x3B, 0x67, 0x60, 0x72, 0x57, 0x14, 0x59, 0x42, 0x46, 0x78, 0x37, 0x27, 0x35, 0x19, 0x55, 0x00, 0x0A, 0x09, 0xEA, 0xF3, 0xEB, 0xA4, 0xD2, 0xD4, 0x93, 0xC1, 0xD5}));
        doubleCart.setDescription(ProtectedText.fromInts(new int[]{0x4E, 0x7B, 0x6D, 0x66, 0x67, 0x1B, 0x44, 0x5E, 0x49, 0x7F, 0x37, 0x2C, 0x38, 0x37, 0x0B, 0x51, 0x01, 0x09, 0xBC, 0xE1, 0xFA, 0xEE, 0xA0, 0xCB, 0xD7, 0xC6, 0xC8, 0xE7, 0xFA, 0xBC, 0xA6, 0xA4, 0xDE, 0x91, 0x9E, 0x8A, 0x8F, 0x3B, 0x64, 0x61, 0x63, 0x1F, 0x5C, 0x42, 0x5E, 0x41, 0x39, 0x23, 0x62, 0x67, 0x13, 0x1B, 0x17, 0x4B, 0x06, 0xEB, 0xF9, 0xE2, 0xA4, 0xC9, 0xD2, 0xD6, 0x88, 0xCE, 0xB8, 0xB1, 0xA4, 0xA4, 0xAC, 0x9F}));
        swapBack.setDescription(ProtectedText.fromInts(new int[]{0x4C, 0x72, 0x78, 0x70, 0x70, 0x55, 0x10, 0x5D, 0x49, 0x7F, 0x20, 0x25, 0x2F, 0x63, 0x17, 0x03, 0x07, 0x00, 0xF5, 0xFB, 0xF3, 0xE7, 0xA0, 0xCA, 0xDA, 0xC0, 0xD0, 0xFD, 0xAD, 0xBB, 0xAD, 0xAF, 0xDE, 0x83, 0x84, 0x80, 0xC2, 0x69, 0x65, 0x67, 0x26, 0x5A, 0x5A, 0x49, 0x59}));
        originalSlot.setDescription(ProtectedText.fromInts(new int[]{0x56, 0x78, 0x78, 0x67, 0x63, 0x49, 0x10, 0x5A, 0x4A, 0x30, 0x20, 0x6D, 0x3E, 0x2B, 0x1D, 0x51, 0x1C, 0x12, 0xF2, 0xB5, 0xFA, 0xEA, 0xEE, 0xDD, 0xC5, 0x8F, 0xC6, 0xBC, 0xB9, 0xB8, 0xE8, 0xB5, 0x91, 0xD7, 0xC4, 0xD4, 0xCF, 0x22, 0x39}));
        quietTrack.setDescription(ProtectedText.fromInts(new int[]{0x56, 0x78, 0x60, 0x61, 0x22, 0x4F, 0x58, 0x4C, 0x06, 0x37, 0x3D, 0x29, 0x2E, 0x26, 0x16, 0x51, 0x0F, 0x0E, 0xF1, 0xB5, 0xFD, 0xE5, 0xA0, 0xCD, 0xDE, 0xCA, 0x84, 0xBE, 0xBB, 0xA1, 0xBC, 0xE1, 0x89, 0x9F, 0x85, 0x89, 0x87, 0x3B, 0x72, 0x7C, 0x6F, 0x53, 0x50, 0x44, 0x44, 0x44, 0x63, 0x71, 0x21, 0x21, 0x1A, 0x55, 0x14, 0x02, 0x12, 0xFC, 0xE5, 0xAF, 0xF0, 0xD5, 0xDF, 0x93, 0xCB, 0xCE, 0xB3, 0xA7, 0xB9, 0xB1, 0xA7, 0x9F, 0xD0, 0x88, 0x88, 0x78, 0x78, 0x68, 0x2A, 0x70, 0x4C, 0x43, 0x4F, 0x4E, 0x3B, 0x3D, 0x26, 0x6B, 0x21, 0x0E, 0x17, 0x16}));
        silentRot.setDescription(ProtectedText.fromInts(new int[]{0x53, 0x76, 0x74, 0x25, 0x66, 0x5E, 0x57, 0x5B, 0x43, 0x3A, 0x27, 0x6D, 0x3A, 0x26, 0x0A, 0x51, 0x1A, 0x0E, 0xFF, 0xFE, 0xB2, 0xFF, 0xE8, 0xDC, 0x96, 0xC7, 0xCD, 0xB9, 0xBE, 0xB6, 0xA6, 0xE1, 0x9F, 0x9E, 0x81, 0xC5, 0x8F, 0x7A, 0x69, 0x29, 0x75, 0x48, 0x51, 0x48, 0x5A}));
        shotDelay.setDescription(ProtectedText.fromInts(new int[]{0x4D, 0x72, 0x6F, 0x6A, 0x6C, 0x5F, 0x43, 0x09, 0x52, 0x37, 0x31, 0x6D, 0x22, 0x2A, 0x1C, 0x15, 0x0B, 0x09, 0xBC, 0xF4, 0xFB, 0xE6, 0xA0, 0xD0, 0xC5, 0x8F, 0xCC, 0xB8, 0xB6, 0xB7, 0xE8, 0xA3, 0x9B, 0x91, 0x83, 0x97, 0x87, 0x3B, 0x64, 0x61, 0x63, 0x1F, 0x56, 0x42, 0x46, 0x57, 0x78, 0x38, 0x3D, 0x67, 0x0E, 0x10, 0x1E, 0x0E, 0x01, 0xEA, 0xF3, 0xEB}));
        // Not shown in the GUI: silent aim always runs now. The setting is kept only so an old
        // config keeps a home for its value; nothing reads it, so it can never turn the aim off.
        silentRot.setVisible(false);
        shotDelay.setVisible(false);
        quietTrack.setVisible(false);
    }

    @Override
    public void onEnable() {
        queue = null;
        site = null;
        safeThisRun = false;
        swapPending = false;
        lastPlacement = null;
        runFired = false;
        shotDeadline = 0;
        status = Report.READY;
    }

    @Override
    public void onDisable() {
        if (queue != null) {
            queue.cancel();
        }
        queue = null;
        site = null;
        swapPending = false;
        lastPlacement = null;
        Arc.cancel();
        status = Report.OFF;
    }

    @Override
    public void onTick() {
        if (mc.player == null || mc.world == null || mc.interactionManager == null) {
            return;
        }

        if (mc.currentScreen != null) {
            if (queue != null && queue.isRunning()) {
                queue.cancel();
                Arc.cancel();
                status = Report.PAUSED;
            }
            return;
        }

        boolean triggered = SiltFlow.consumePress(triggerKey.getKey());

        if (queue != null && queue.isRunning()) {
            // A run can never wedge the module: past this it is dropped and the trigger works again.
            if (++runTicks > STALL_TICKS) {
                queue.cancel();
                Arc.cancel();
                status = Report.STALLED;
                return;
            }
            queue.tick();
            if (!queue.isRunning()) {
                endRun();
            }
            return;
        }

        // A swap that ended on the same tick as a click waits here, so the held-item change never
        // reaches the server behind the use that just went out.
        if (swapPending && Pouch.canChangeSlot()) {
            Pouch.select(originalSlot.getValueInt() - 1);
            swapPending = false;
        }

        Arc.cancel();
        status = capabilityStatus();
        if (triggered && status == Report.READY) {
            startCombo();
            // The trigger tick is not an interaction, so the first step can run on it. Waiting for
            // the next tick would add a whole tick to every run and gain nothing: the rail's slot
            // change and click are still the first packets of the tick, before the movement packet.
            if (queue != null && queue.isRunning()) {
                runTicks = 1;
                queue.tick();
                if (!queue.isRunning()) {
                    endRun();
                }
            }
        }
    }


    /** Closes anything the run left open and hands the hotbar back. */
    private void endRun() {
        // After a shot the aim is the last rotation the server was handed, and the movement packet
        // of that tick has to carry it: dropping the aim here, in the same tick, means the next
        // movement packet compares against a rotation the use never had, which is what Grim's
        // BadPacketsJ flags. The idle path cancels it on the next tick, so nothing is held forever.
        if (!runFired) {
            Arc.cancel();
        }
        if (swapBack.getValue()) {
            if (Pouch.canChangeSlot()) {
                Pouch.select(originalSlot.getValueInt() - 1);
            } else {
                // The last step clicked this tick; a slot change now would follow the use.
                swapPending = true;
            }
        }
        site = null;
        lastPlacement = null;
    }

    /** What the hotbar is missing right now, or {@code ready}. */
    private Report capabilityStatus() {
        if (Pouch.railSource().isNone()) {
            return Report.NO_RAILS;
        }
        if (Pouch.tntCartSources().isEmpty()) {
            return Report.NO_TNT_CARTS;
        }
        if (Pouch.flintSource().isNone()) {
            return Report.NO_FLINT;
        }
        // A run is only worth starting with a bolt already loaded. Building the rail, fire and carts
        // for a bow that cannot shoot would just leave the setup standing and waste the run, so an
        // uncharged crossbow is a hard refusal here: no placement is ever started.
        if (Pouch.chargedBowSource().isNone()) {
            return Report.BOW_NOT_CHARGED;
        }
        return Report.READY;
    }

    /** Queues the macro. The order is the trick and never changes: fire, rail, cart, shot. */
    private void startCombo() {
        List<Pouch.ItemSource> carts = Pouch.tntCartSources();
        int cartCount = Math.min(doubleCart.getValue() ? MAX_CARTS : 1, carts.size());
        Pouch.ItemSource rail = Pouch.railSource();
        Pouch.ItemSource slab = Pouch.slabSource();
        Pouch.ItemSource flint = Pouch.flintSource();
        // Only a loaded crossbow runs: the charged gate in capabilityStatus() already refuses an
        // empty one, and this guard makes the same rule hold if the trigger races the check.
        Pouch.ItemSource bow = Pouch.chargedBowSource();
        if (bow.isNone()) {
            status = Report.BOW_NOT_CHARGED;
            return;
        }
        safeThisRun = safeXbow.getValue();

        // Start from a clean aim: a run that ended by firing must not leave the old hold behind.
        Arc.cancel();
        runFired = false;

        // Resolve the build on the trigger tick, not on a queue step: the layout is fixed before the
        // first packet and the run loses the planning tick.
        BuildSite resolved = resolveSite();
        if (resolved == null) {
            return;
        }
        site = resolved;
        runStartAge = mc.player.age;
        // Start the shot's glide now, not after the last placement: the build gives it the whole run
        // to settle, and by the shot tick the server's rotation is already on the cart instead of
        // snapping there on the tick the bolt leaves.
        preAimShot();

        // Delay is a real duration, not a pause between steps: the bolt may not leave before
        // `delay * 20` ticks have gone by. At zero the deadline is the trigger tick and the run is
        // as fast as the one-interaction-per-tick guard allows. The build is spread over the rest
        // of the deadline, so a longer Delay visibly takes longer instead of only delaying the shot.
        shotDeadline = (int) Math.round(
                Math.max(FASTEST_DELAY, Math.min(MAX_DELAY, delay.getValue())) * 20.0);
        // The hidden Shot Delay is the only extra hold the aim gets; it rides inside the deadline.
        int hold = (int) Math.max(0.0, Math.round(shotDelay.getValue() * 20.0) - 2.0);

        runTicks = 0;
        lastPlacement = null;
        // No hand-spacing: Contact already allows one interaction per tick, so a click step waits
        // naturally and a step that needs no click chains in the same tick. The shot step gets the
        // last few ticks so the handover and cart wait fit, then holds the bolt for the deadline.
        int lead = Math.min(shotDeadline, hold + SHOT_LEAD_TICKS);
        Steps combo = new Steps(shotDeadline, lead, 0);
        if (safeThisRun) {
            // Safe: rail, carts, slab, then the fire on top of the slab, which lifts it into the
            // bolt's own cell instead of leaving it on the floor under the shot.
            addRail(combo, rail);
            addCarts(combo, carts, cartCount);
            if (resolved.slabPos() != null && !slab.isNone()) {
                addSlab(combo, slab);
            }
            lastPlacement = addFire(combo, flint);
        } else {
            // Plain: the stand (if any) and the fire first, then the rail and the carts.
            if (resolved.slabPos() != null && !slab.isNone()) {
                addSlab(combo, slab);
            }
            addFire(combo, flint);
            addRail(combo, rail);
            lastPlacement = addCarts(combo, carts, cartCount);
        }
        combo.add(new ShootAction(bow, hold));
        combo.start();
        queue = combo;
        status = Report.BUILD;
    }

    private PlaceBlockAction addRail(Steps combo, Pouch.ItemSource rail) {
        PlaceBlockAction action = new PlaceBlockAction(this::railPos, rail, Report.RAIL, Report.NO_RAIL,
                state -> state.isIn(BlockTags.RAILS), false);
        combo.add(action);
        return action;
    }

    private PlaceBlockAction addSlab(Steps combo, Pouch.ItemSource slab) {
        PlaceBlockAction action = new PlaceBlockAction(this::slabPos, slab, Report.SLAB, Report.NO_SLAB,
                state -> state.getBlock() instanceof SlabBlock, true);
        combo.add(action);
        return action;
    }

    private PlaceCartAction addCarts(Steps combo, List<Pouch.ItemSource> carts, int count) {
        PlaceCartAction last = null;
        for (int index = 0; index < count; index++) {
            last = new PlaceCartAction(carts.get(index), index + 1);
            combo.add(last);
        }
        return last;
    }

    private PlaceFireAction addFire(Steps combo, Pouch.ItemSource flint) {
        PlaceFireAction action = new PlaceFireAction(flint);
        combo.add(action);
        return action;
    }

    /**
     * One block click, by the macro's own rule. Legit mode always turns the real camera onto the face
     * and clicks from there; silent mode never moves the camera and places from the computed face.
     */
    private boolean click(BlockHitResult hit, Hand hand) {
        if (legit()) {
            return Contact.placeVisible(hit, hand);
        }
        // Silent mode always places from the computed face: the camera is never turned onto a
        // block, so looking away mid-build can never move the click off its cell.
        return Contact.placeSilently(hit, hand);
    }

    /** Whether this run is meant to look like a hand did it. */
    private boolean legit() {
        return mode.index() == 1;
    }

    /** Picks the hotbar slot an item lives in; an offhand item is used where it already is. */
    private boolean select(Pouch.ItemSource source) {
        if (source == null || source.isNone() || source.offhand()) {
            return true;
        }
        if (Pouch.serverSlot() == source.slot()) {
            // The server already has this slot. Align only the local copy; sending a redundant
            // UpdateSelectedSlot here would put a slot packet in the same tick as the click.
            if (Pouch.selectedSlot() != source.slot()) {
                Pouch.select(source.slot());
            }
            return true;
        }
        if (legit()) {
            // Visible handover: the hotbar really changes now and the click waits for the next tick,
            // where the game has already told the server which slot is held. A hand does the same.
            if (Pouch.canChangeSlot() && Pouch.selectedSlot() != source.slot()) {
                Pouch.select(source.slot());
            }
            return Pouch.selectedSlot() == source.slot() && Pouch.serverSlot() == source.slot();
        }
        // Send the slot change now and mark it sent, so the use that follows on a later tick carries
        // no HeldItemSlot packet (Vulcan BadPackets J / Grim's conflicting-action order).
        return Pouch.selectNow(source.slot());
    }

    /** Whether the item a step prepared is still the one in the hand it will click with. */
    private static boolean onSource(Pouch.ItemSource source) {
        return source != null && !source.isNone()
                && (source.offhand() || Pouch.selectedSlot() == source.slot());
    }

    /**
     * The resolved layout.
     *
     * @param railPos    the cell the rail goes in
     * @param slabPos    the shield or stand cell, or null when the layout uses none
     * @param groundCell the ground cell under the fire, the cell a slab stand goes in
     * @param raised     whether the fire belongs one block up, on top of that stand
     */
    private record BuildSite(BlockPos railPos, BlockPos slabPos, BlockPos groundCell, boolean raised) {
    }

    private BlockPos railPos() {
        return site == null ? null : site.railPos();
    }

    private BlockPos slabPos() {
        return site == null ? null : site.slabPos();
    }

    /**
     * Works out the build for what the crosshair is on right now, or leaves a status and fails.
     *
     * <p>The pipeline is deterministic: read the aimed cell, put the rail there, check the shot is
     * clear, then find the cell the bolt stands in at a tick boundary. There is no scoring and no
     * other candidate, so the build cannot land anywhere you were not looking.
     */
    private BuildSite resolveSite() {
        if (mc.player == null || mc.world == null) {
            status = Report.NO_WORLD;
            return null;
        }

        BlockPos aimed = aimedCell();
        if (aimed == null) {
            status = Report.NO_TARGET;
            return null;
        }
        BlockPos railPos = railCellAt(aimed);
        if (railPos == null) {
            status = Report.FOCUS_GROUND;
            return null;
        }

        Vec3d eye = mc.player.getEyePos();
        // Everything the bolt is planned on starts where the game actually spawns it, not at the
        // eye: a crossbow bolt leaves one tenth below the eye, and a plan made from the eye is a
        // tenth high all the way down the flight.
        Vec3d origin = spawnOrigin();
        Vec3d cart = targetOn(railPos);
        if (eye.distanceTo(cart) < MIN_FIRE_ROOM) {
            status = Report.AIM_FURTHER;
            return null;
        }
        if (!clearShot(railPos, cart)) {
            status = Report.BLOCKED;
            return null;
        }

        // Safe xbow's reference layout: the slab goes in the cell directly in front of the cart and the
        // fire on top of it, so the flame sits at the cart's own level, the bolt crosses that cell on
        // its way in, and the shield stands between the cart and the player.
        if (safeThisRun) {
            BlockPos stand = frontCell(railPos);
            if (stand != null && !stand.equals(railPos) && canPlaceOnGround(stand)
                    && canPlaceInAir(stand.up())) {
                return layout(railPos, stand.up(), stand, true);
            }
        }

        Trajectory.Solution solution = Trajectory.solve(
                origin.x, origin.y, origin.z,
                cart.x, cart.y, cart.z,
                0.0, 0.0, 0.0,
                BOLT_SPEED, false);
        // The bolt is only inside a block at a tick boundary, so those are the cells the game can
        // light. They are tried nearest the cart first; every cell the flight line merely crosses is
        // kept behind them as a fallback, because a fire that only catches the line is still better
        // than refusing the run outright.
        double cartDistance = origin.squaredDistanceTo(cart);
        List<BlockPos> candidates = new ArrayList<>(TICK_SEARCH * 2);
        List<Trajectory.Sample> ticks = Trajectory.ticks(
                origin.x, origin.y, origin.z, solution.yaw(), solution.pitch(), BOLT_SPEED, TICK_SEARCH);
        for (int index = ticks.size() - 1; index >= 0; index--) {
            addCandidate(candidates, ticks.get(index), railPos, cartDistance);
        }
        List<Trajectory.Sample> flight = Trajectory.flight(
                origin.x, origin.y, origin.z, solution.yaw(), solution.pitch(), BOLT_SPEED, 6);
        for (int index = flight.size() - 1; index >= 0; index--) {
            addCandidate(candidates, flight.get(index), railPos, cartDistance);
        }

        for (BlockPos cell : candidates) {
            if (isFire(cell)) {
                // Already built: keep it, and the fire step has nothing to do.
                return layout(railPos, cell, cell, false);
            }
            if (canPlaceOnGround(cell)) {
                return layout(railPos, cell, cell, false);
            }
            BlockPos stand = cell.down();
            // A fire one block above the rail is inside the cart's own space, and its stand would be
            // the rail cell itself — which is how a slab used to land on the rail. Never that cell.
            if (stand.equals(railPos) || cell.equals(railPos)) {
                continue;
            }
            if (canPlaceInAir(cell) && canPlaceOnGround(stand)) {
                return layout(railPos, cell, stand, true);
            }
        }
        status = Report.NO_FIRE_LINE;
        return null;
    }

    /** A cell that could hold the fire: air, in reach, nearer than the cart, not the rail. */
    private void addCandidate(List<BlockPos> out, Trajectory.Sample sample, BlockPos railPos,
                              double cartDistance) {
        BlockPos cell = BlockPos.ofFloored(sample.x(), sample.y(), sample.z());
        if (cell.equals(railPos) || cell.down().equals(railPos) || out.contains(cell)) {
            return;
        }
        if (mc.player.getEyePos().squaredDistanceTo(Vec3d.ofCenter(cell)) >= cartDistance) {
            return;
        }
        if (isFire(cell)) {
            // A fire already standing on the line is the cell we wanted to build.
            out.add(cell);
            return;
        }
        if (!canPlaceInAir(cell)) {
            return;
        }
        out.add(cell);
    }

    /** The build for a chosen fire cell: a raised cell gets the slab as its stand. */
    private BuildSite layout(BlockPos railPos, BlockPos boltCell, BlockPos groundCell, boolean raised) {
        BlockPos slabPos = null;
        if (raised) {
            // The slab is the stand that puts the fire in the bolt's own cell. Without a slab the
            // fire step falls back to the ground, and the run still shoots.
            slabPos = groundCell;
        } else if (safeThisRun) {
            slabPos = slabCell(railPos, groundCell);
        }
        return new BuildSite(railPos, slabPos, groundCell, raised);
    }

    /**
     * Exactly the cell the crosshair is on: the cell the game itself would build in if you
     * right-clicked right now. Aiming at a body gives that body's feet cell, because that is where
     * the crosshair is.
     */
    private BlockPos aimedCell() {
        aimedBlock = null;
        HitResult hit = mc.crosshairTarget;
        if (hit instanceof BlockHitResult blockHit && hit.getType() == HitResult.Type.BLOCK) {
            BlockPos aimed = blockHit.getBlockPos();
            aimedBlock = aimed;
            // Vanilla's own rule: a replaceable block is built in, anything else is built against
            // the face you are looking at.
            return mc.world.getBlockState(aimed).isReplaceable()
                    ? aimed
                    : aimed.offset(blockHit.getSide());
        }
        if (hit instanceof EntityHitResult entityHit && entityHit.getEntity() instanceof LivingEntity body) {
            aimedBlock = BlockPos.ofFloored(body.getX(), body.getY(), body.getZ());
            return aimedBlock;
        }
        // Nothing on the crosshair — jumping, falling off a ledge, or aiming past the edge of the
        // last block. Walk the view ray out to reach and take the first surface it meets, so a fall
        // cannot stop a run.
        return surfaceCellAlongRay();
    }

    /** The cell on top of the first surface the view ray meets, or null when it meets none. */
    private BlockPos surfaceCellAlongRay() {
        if (mc.player == null || mc.world == null) {
            return null;
        }
        Vec3d eye = mc.player.getEyePos();
        Vec3d direction = mc.player.getRotationVec(1.0F);
        for (double distance = 0.5; distance <= MAX_REACH; distance += 0.25) {
            BlockPos cell = BlockPos.ofFloored(eye.add(direction.multiply(distance)));
            if (!mc.world.getBlockState(cell).isReplaceable()) {
                aimedBlock = cell;
                return cell.up();
            }
        }
        return null;
    }

    /**
     * The rail cell. The aimed cell wins whenever a rail can legally sit there, which is the point
     * of the macro: the cart lands on the block you are looking at. Only when that cell cannot hold
     * a rail (you are aiming at a wall or into the air) does it step further along the aim ray —
     * never sideways, never backwards, never towards whatever happens to be nearby.
     */
    private BlockPos railCellAt(BlockPos aimed) {
        BlockState aimedState = mc.world.getBlockState(aimed);
        if (aimedState.isIn(BlockTags.RAILS)) {
            // An existing rail is exactly what the cart needs: nothing to place, just use it.
            return aimed;
        }
        if (isFire(aimed)) {
            // Keep the fire that is already there and put the rail one cell further along the aim, so
            // the bolt still passes through the fire on its way to the cart.
            BlockPos next = toPos(LatticeGeometry.aheadOf(
                    LatticeGeometry.cellOf(aimed.getX(), aimed.getY(), aimed.getZ()), mc.player.getYaw(), 1));
            if (mc.world.getBlockState(next).isIn(BlockTags.RAILS) || canPlaceOnGround(next)) {
                return next;
            }
        }
        if (canPlaceOnGround(aimed)) {
            return aimed;
        }
        // Aiming at the side of a block — a raised platform, a ledge, a wall top. The place a cart can
        // actually stand is on top of the block you are looking at, so try that before stepping out.
        if (aimedBlock != null) {
            BlockPos top = aimedBlock.up();
            if (canPlaceOnGround(top)) {
                return top;
            }
            BlockPos higher = top.up();
            if (canPlaceOnGround(higher)) {
                return higher;
            }
        }
        LatticeGeometry.Cell start = LatticeGeometry.cellOf(aimed.getX(), aimed.getY(), aimed.getZ());
        for (int step = 1; step <= AIM_SEARCH_STEPS; step++) {
            BlockPos next = toPos(LatticeGeometry.aheadOf(start, mc.player.getYaw(), step));
            if (mc.world.getBlockState(next).isIn(BlockTags.RAILS) || canPlaceOnGround(next)) {
                return next;
            }
            // A step up along the same line: the next rise of a ledge, a platform's upper shelf.
            BlockPos raised = next.up();
            if (canPlaceOnGround(raised)) {
                return raised;
            }
        }
        return null;
    }

    /** The cell one step towards the player from the rail: where the slab shield goes. */
    private BlockPos frontCell(BlockPos railPos) {
        LatticeGeometry.Cell rail = LatticeGeometry.cellOf(
                railPos.getX() + 0.5, railPos.getY() + 0.5, railPos.getZ() + 0.5);
        return toPos(LatticeGeometry.aheadOf(rail, mc.player.getYaw() + 180.0, 1));
    }

    /**
     * The safe-xbow shield, when the fire is already on the ground: the free ground cell between the
     * fire and the cart, closest to the cart, else any free ground cell beside the cart.
     */
    private BlockPos slabCell(BlockPos railPos, BlockPos firePos) {
        Vec3d eye = mc.player.getEyePos();
        double fireDistance = eye.squaredDistanceTo(Vec3d.ofCenter(firePos));
        double railDistance = eye.squaredDistanceTo(Vec3d.ofCenter(railPos));
        LatticeGeometry.Cell rail = LatticeGeometry.cellOf(railPos.getX() + 0.5, railPos.getY() + 0.5, railPos.getZ() + 0.5);

        for (int step = 1; step <= TICK_SEARCH; step++) {
            BlockPos pos = toPos(LatticeGeometry.aheadOf(rail, mc.player.getYaw() + 180.0, step));
            if (pos.equals(railPos) || pos.equals(firePos)) {
                continue;
            }
            double distance = eye.squaredDistanceTo(Vec3d.ofCenter(pos));
            // Strictly beyond the fire and strictly short of the cart: that is Report.BETWEEN.
            if (distance <= fireDistance || distance >= railDistance) {
                continue;
            }
            if (canPlaceOnGround(pos)) {
                return pos;
            }
        }

        for (Direction direction : HORIZONTALS) {
            BlockPos pos = railPos.offset(direction);
            if (pos.equals(firePos) || !canPlaceOnGround(pos)) {
                continue;
            }
            return pos;
        }
        return null;
    }

    /**
     * Whether the real bolt can reach the cart without a block in the way. The straight eye-to-cart
     * line is not the bolt's line: gravity pulls the flight below it, so a ledge the straight line
     * clears can still stop the bolt. The arc is walked in the same samples the game moves it along,
     * and every collision on the way to the cart is a wall in the way.
     */
    private boolean clearShot(BlockPos railPos, Vec3d cart) {
        if (mc.world == null || mc.player == null) {
            return false;
        }
        Vec3d origin = spawnOrigin();
        Trajectory.Solution solution = Trajectory.solve(
                origin.x, origin.y, origin.z,
                cart.x, cart.y, cart.z,
                0.0, 0.0, 0.0,
                BOLT_SPEED, false);
        int ticks = Math.max(1, Math.min(solution.flightTicks(), 20));
        List<Trajectory.Sample> path = Trajectory.flight(
                origin.x, origin.y, origin.z, solution.yaw(), solution.pitch(), BOLT_SPEED, ticks);

        // Stop the trace at the sample nearest the cart. Past it the bolt is already inside the
        // cart, and a block behind the cart must not be read as a wall in the way.
        int end = path.size() - 1;
        double nearest = Double.MAX_VALUE;
        for (int index = 0; index < path.size(); index++) {
            Trajectory.Sample sample = path.get(index);
            double dx = sample.x() - cart.x;
            double dy = sample.y() - cart.y;
            double dz = sample.z() - cart.z;
            double distance = dx * dx + dy * dy + dz * dz;
            if (distance < nearest) {
                nearest = distance;
                end = index;
            }
        }

        Vec3d from = origin;
        for (int index = 0; index <= end; index++) {
            Trajectory.Sample sample = path.get(index);
            Vec3d to = new Vec3d(sample.x(), sample.y(), sample.z());
            BlockHitResult hit = mc.world.raycast(new RaycastContext(
                    from, to,
                    RaycastContext.ShapeType.COLLIDER,
                    RaycastContext.FluidHandling.NONE,
                    mc.player));
            // The rail block is the build itself: a flat rail sits at the bottom of the cell the
            // bolt ends in, so clipping it on the last sample is the cart's own landing, not a wall.
            if (hit != null && hit.getType() == HitResult.Type.BLOCK
                    && !hit.getBlockPos().equals(railPos)) {
                return false;
            }
            from = to;
        }
        return true;
    }

    /** Placeable air, in reach and not inside you. */
    private boolean canPlaceInAir(BlockPos pos) {
        if (mc.world == null || mc.player == null || !FaceResolver.canPlaceAt(pos)) {
            return false;
        }
        return !intersectsPlayer(pos)
                && mc.player.getEyePos().distanceTo(Vec3d.ofCenter(pos)) <= MAX_REACH;
    }

    /** Placeable air with a solid floor under it, in reach, and not inside you. */
    private boolean canPlaceOnGround(BlockPos pos) {
        if (!canPlaceInAir(pos)) {
            return false;
        }
        BlockPos below = pos.down();
        return mc.world.getBlockState(below).isSideSolidFullSquare(mc.world, below, Direction.UP);
    }

    private boolean intersectsPlayer(BlockPos pos) {
        return mc.player != null && mc.player.getBoundingBox().intersects(blockBox(pos));
    }

    private static Box blockBox(BlockPos pos) {
        return new Box(pos.getX(), pos.getY(), pos.getZ(), pos.getX() + 1, pos.getY() + 1, pos.getZ() + 1);
    }

    private static BlockPos toPos(LatticeGeometry.Cell cell) {
        return new BlockPos(cell.x(), cell.y(), cell.z());
    }

    /** Where the game actually spawns a bolt: the eye dropped by a tenth. */
    private Vec3d spawnOrigin() {
        Vec3d eye = mc.player.getEyePos();
        return new Vec3d(eye.x, eye.y - 0.1, eye.z);
    }

    /**
     * The centre of a minecart on this rail. Vanilla spawns the cart 0.0625 above the block and the
     * body is 0.7 high, so the centre sits 0.4125 above the rail block; an ascending rail lifts the
     * whole cart another half block, which a flat centre would miss by half a block.
     */
    private Vec3d cartCentre(BlockPos railPos) {
        double lift = CART_HEIGHT;
        if (mc.world != null) {
            BlockState state = mc.world.getBlockState(railPos);
            if (state.getBlock() instanceof AbstractRailBlock rail) {
                RailShape shape = state.get(rail.getShapeProperty());
                if (shape.isAscending()) {
                    lift += 0.5;
                }
            }
        }
        return new Vec3d(railPos.getX() + 0.5, railPos.getY() + lift, railPos.getZ() + 0.5);
    }

    /**
     * The carts standing on this rail right now, as the client sees them. Only a cart whose centre
     * is over this rail counts: the box reaches into the neighbouring rail, and aiming at the cart
     * there is a guaranteed miss.
     */
    private List<TntMinecartEntity> cartsAt(BlockPos railPos) {
        if (mc.world == null || railPos == null) {
            return List.of();
        }
        double centreX = railPos.getX() + 0.5;
        double centreZ = railPos.getZ() + 0.5;
        Box box = blockBox(railPos).expand(0.75);
        return mc.world.getEntitiesByClass(TntMinecartEntity.class, box,
                cart -> Math.abs(cart.getX() - centreX) <= 0.5
                        && Math.abs(cart.getZ() - centreZ) <= 0.5);
    }

    /** The cart on this rail, or null when the placement has not arrived yet. */
    private TntMinecartEntity cartOn(BlockPos railPos) {
        List<TntMinecartEntity> carts = cartsAt(railPos);
        return carts.isEmpty() ? null : carts.get(0);
    }

    /** What the bolt should hit on this rail: the real cart's body when it is there, else its spot. */
    private Vec3d targetOn(BlockPos railPos) {
        TntMinecartEntity cart = cartOn(railPos);
        return cart == null ? cartCentre(railPos) : cart.getBoundingBox().getCenter();
    }

    /** What the bolt is aimed at: the cart's own body when it is there, else where it will be. */
    private Vec3d shotTarget() {
        BlockPos rail = railPos();
        return rail == null ? null : targetOn(rail);
    }

    /**
     * Yaw/pitch that puts the bolt through the given point. The solve starts where the projectile
     * actually spawns — the eye dropped by a tenth, which is what the game uses — and corrects for
     * gravity, so the angle is the one the real flight needs, not a straight line that falls short.
     */
    private Arc.Angles shotAngles(Vec3d target) {
        Vec3d origin = spawnOrigin();
        Trajectory.Solution solution = Trajectory.solve(
                origin.x, origin.y, origin.z,
                target.x, target.y, target.z,
                0.0, 0.0, 0.0,
                BOLT_SPEED, false);
        // A cart on a slope is already rolling when the bolt leaves. Lead it by the flight time
        // once and solve again from the same origin, so the second answer is gravity-corrected too.
        TntMinecartEntity cart = cartOn(railPos());
        if (cart != null) {
            Vec3d velocity = cart.getVelocity();
            if (velocity.lengthSquared() > 1.0E-8) {
                Vec3d lead = target.add(velocity.multiply(solution.flightTicks()));
                solution = Trajectory.solve(
                        origin.x, origin.y, origin.z,
                        lead.x, lead.y, lead.z,
                        0.0, 0.0, 0.0,
                        BOLT_SPEED, false);
            }
        }
        return new Arc.Angles(solution.yaw(), solution.pitch());
    }

    /** Degrees per tick the shot aim may sweep: the legit hand speed or the hidden cap. */
    private float shotTurnSpeed() {
        return mode.index() == 1
                ? LEGIT_TURN_PER_TICK
                : silentRot.getValueFloat();
    }

    /**
     * Starts the shot glide as soon as the last placement click is accepted. The click's own aim
     * window still covers the server rotation; the glide has already reached the cart by the time
     * the shot step arms, so the shot does not pay for the whole turn itself.
     */
    private void preAimShot() {
        if (site == null || mc.player == null) {
            return;
        }
        // A glide started on the trigger tick is already on its way; restarting it on the last
        // placement would throw away the head start the whole build paid for.
        if (Arc.isGliding()) {
            return;
        }
        Vec3d target = shotTarget();
        if (target == null) {
            return;
        }
        Arc.Angles angles = shotAngles(target);
        Arc.startAim(angles.yaw(), angles.pitch(), shotTurnSpeed(),
                mode.index() == 1);
    }

    private boolean isFire(BlockPos pos) {
        if (mc.world == null || pos == null) {
            return false;
        }
        return mc.world.getBlockState(pos).isOf(Blocks.FIRE)
                || mc.world.getBlockState(pos).isOf(Blocks.SOUL_FIRE);
    }

    /**
     * One step of the build. An accepted client click is trusted, so the queue moves on without
     * waiting for the server's block update; the shot's confirm reports a build the server refused
     * as a miss instead of stalling every step on the round trip.
     */
    private abstract class StepAction implements Steps.Action {
        private final Report stage;
        private final Report failStatus;
        private int attempts;
        private int waits;
        private boolean ran;

        private StepAction(Report stage, Report failStatus) {
            this.stage = stage;
            this.failStatus = failStatus;
        }

        @Override
        public final Steps.Status tick() {
            status = stage;
            if (shouldSkip()) {
                if (this == lastPlacement) {
                    preAimShot();
                }
                return Steps.Status.DONE;
            }
            // One interaction per tick: a step that comes right after another step's click waits
            // here, so no step can put a second use in the same tick.
            if (!ran && Contact.clickedThisTick()) {
                return Steps.Status.RUNNING;
            }
            // An item use that is still active (the player charging the crossbow, drawing a bow or
            // holding a shield) sends its release later this tick. A step now would be ordered
            // before that release, so the step waits with no attempt spent.
            if (!ran && !Contact.canInteract()) {
                status = Report.USING_ITEM;
                return Steps.Status.RUNNING;
            }
            // A body that would appear where the player is standing pushes only on the server: the
            // client predicts nothing, so the next movement packet disagrees (Simulation). Wait for
            // the cell to clear instead of spending an attempt on a click that must not be made.
            if (!ran && blockedByPlayer()) {
                status = Report.WAITING_SPACE;
                return Steps.Status.RUNNING;
            }
            if (!ran) {
                ran = true;
                attempts++;
                boolean done = run();
                if (done) {
                    if (this == lastPlacement) {
                        // The build is complete: make sure the shot glide is running (it normally
                        // started on the trigger tick and has already settled by now).
                        preAimShot();
                    }
                    return Steps.Status.DONE;
                }
                return nextAttempt();
            }
            if (verify()) {
                return Steps.Status.DONE;
            }
            if (waits < graceTicks()) {
                waits++;
                return Steps.Status.RUNNING;
            }
            return nextAttempt();
        }

        private Steps.Status nextAttempt() {
            ran = false;
            waits = 0;
            if (attempts >= MAX_ATTEMPTS) {
                status = failStatus;
                return Steps.Status.DONE;
            }
            return Steps.Status.RUNNING;
        }

        /** Steps with nothing to do (a layout without that cell) step aside silently. */
        protected boolean shouldSkip() {
            return false;
        }

        /**
         * Whether this step must wait because its body would land on the player. A block or cart
         * that overlaps the player is pushed out by the server but not by the client, which is the
         * mismatch Grim reports as a Simulation offset. Each step names its own body.
         */
        protected boolean blockedByPlayer() {
            return false;
        }

        /** Ticks allowed for the server's answer to arrive before the step is tried again. */
        protected int graceTicks() {
            // One quiet tick after a step: the use is finished by then, and the next step's slot
            // change goes out after the movement packet that follows it.
            return 1;
        }

        protected abstract boolean run();

        protected boolean verify() {
            return true;
        }
    }

    private final class PlaceBlockAction extends StepAction {
        private final Supplier<BlockPos> target;
        private final Pouch.ItemSource source;
        private final Predicate<BlockState> expected;
        /** Whether the block is a solid body, which can never appear where the player stands. */
        private final boolean solid;
        /** Whether this step's item has already been handed into the hotbar. */
        private boolean prepared;

        private PlaceBlockAction(Supplier<BlockPos> target, Pouch.ItemSource source, Report stage,
                                 Report failStatus, Predicate<BlockState> expected, boolean solid) {
            super(stage, failStatus);
            this.target = target;
            this.source = source;
            this.expected = expected;
            this.solid = solid;
        }

        @Override
        protected boolean shouldSkip() {
            BlockPos pos = target.get();
            // A block already standing in the cell is the step done: aiming at an existing rail or an
            // existing slab must not try to put a second one over it.
            return pos == null || (mc.world != null && expected.test(mc.world.getBlockState(pos)));
        }

        @Override
        protected boolean blockedByPlayer() {
            BlockPos pos = target.get();
            // A rail has no collision and cannot push anyone; the slab is a real body.
            return solid && pos != null && !FaceResolver.clearOfPlayer(pos, 0.01);
        }

        @Override
        protected boolean run() {
            BlockPos pos = target.get();
            if (pos == null || source == null || source.isNone()) {
                return false;
            }
            if (!prepared) {
                // The slot change goes out first, and the use follows it in this same tick. That is
                // vanilla's own order for a hotbar key and the click after it: Grim only flags a
                // held-item change that arrives after an interaction (PacketOrderE), and Vulcan's
                // Report.SLOT_WHILE_PLACING is the same reversed order. Sending the slot first keeps
                // both clean, and it saves the handover tick the old code paid for every step.
                if (!select(source)) {
                    return false;
                }
                prepared = true;
            }
            if (!onSource(source)) {
                // The player scrolled during the handover. Hand the item over again rather than
                // clicking with whatever is in the hand now.
                prepared = false;
                return false;
            }
            BlockHitResult hit = FaceResolver.findPlacement(pos, MAX_REACH);
            return hit != null && click(hit, source.hand());
        }

        @Override
        protected boolean verify() {
            BlockPos pos = target.get();
            // The cell must hold the block this step is for, not merely stop being air: a slab or a
            // fire in the rail's cell would otherwise pass as a placed rail.
            return pos != null && mc.world != null && expected.test(mc.world.getBlockState(pos));
        }
    }

    /**
     * Puts the fire down where the bolt is a tick later. The slab's top face is clicked first — a
     * bottom slab is not solid on top by vanilla's rule, but the fire is still allowed there because
     * the slab is flammable — then the ground cell, then the cell above it.
     */
    private final class PlaceFireAction extends StepAction {
        private final Pouch.ItemSource source;
        private List<BlockHitResult> hits = List.of();
        private boolean prepared;
        /** Which prepared face to try this attempt; one click per tick, never a burst. */
        private int hitIndex;

        private PlaceFireAction(Pouch.ItemSource source) {
            super(Report.FIRE, Report.NO_FIRE);
            this.source = source;
        }

        @Override
        protected boolean shouldSkip() {
            BuildSite build = site;
            if (build == null || source == null || source.isNone()) {
                return true;
            }
            // A fire already on the line is the thing we were going to build.
            return isFire(build.groundCell()) || isFire(build.groundCell().up());
        }

        @Override
        protected boolean run() {
            if (source == null || source.isNone()) {
                return false;
            }
            if (!prepared) {
                // Slot packet first, use second, in the same tick: the vanilla hotbar-key order.
                if (!select(source)) {
                    return false;
                }
                prepared = true;
            }
            if (!onSource(source)) {
                prepared = false;
                return false;
            }
            hits = prepare();
            if (hits.isEmpty()) {
                return false;
            }
            // One prepared face per attempt. A rejected click waits for the next tick instead of
            // sending a second block-place packet in the same tick.
            BlockHitResult hit = hits.get(Math.min(hitIndex, hits.size() - 1));
            if (click(hit, source.hand())) {
                return true;
            }
            if (hitIndex + 1 < hits.size()) {
                hitIndex++;
            }
            return false;
        }

        private List<BlockHitResult> prepare() {
            BuildSite build = site;
            List<BlockHitResult> prepared = new ArrayList<>(3);
            // Nothing may be clicked onto the rail cell: the fire belongs on the bolt's line, and the
            // rail cell belongs to the cart.
            if (build.raised() && build.slabPos() != null && !build.slabPos().equals(build.railPos())) {
                BlockHitResult onSlab = FaceResolver.faceOn(build.slabPos(), Direction.UP, MAX_REACH);
                if (onSlab != null) {
                    prepared.add(onSlab);
                }
            }
            if (!build.groundCell().equals(build.railPos())) {
                BlockHitResult onGround = FaceResolver.findPlacement(build.groundCell(), MAX_REACH);
                if (onGround != null) {
                    prepared.add(onGround);
                }
            }
            BlockPos above = build.groundCell().up();
            if (!above.equals(build.railPos())) {
                BlockHitResult high = FaceResolver.findPlacement(above, MAX_REACH);
                if (high != null) {
                    prepared.add(high);
                }
            }
            return prepared;
        }

        @Override
        protected boolean verify() {
            BuildSite build = site;
            return build != null && (isFire(build.groundCell()) || isFire(build.groundCell().up()));
        }
    }

    /**
     * Places a cart on the rail. An offhand cart is used where it is; if that hand is refused the
     * same cart goes down from a hotbar slot, and the carts at the rail are counted to know whether
     * it worked at all.
     */
    private final class PlaceCartAction extends StepAction {
        private final Pouch.ItemSource cart;
        private final int expected;
        private int carried;
        private boolean prepared;
        /** Set when the offhand refused and the next attempt must use a hotbar cart. */
        private boolean useHotbar;
        /** The hotbar cart used by that fallback, and its count before the click. */
        private int hotbarSlot = -1;
        private int hotbarCarried;

        private PlaceCartAction(Pouch.ItemSource cart, int expected) {
            super(Report.CART, Report.NO_CART);
            this.cart = cart;
            this.expected = expected;
        }

        @Override
        protected boolean shouldSkip() {
            BlockPos pos = railPos();
            // A cart already standing on that rail is exactly what this step is for.
            return pos == null || cartsAt(pos).size() >= expected;
        }

        @Override
        protected int graceTicks() {
            // The item is consumed client-side right away; the entity itself can arrive a tick later.
            return 1;
        }

        @Override
        protected boolean blockedByPlayer() {
            BlockPos pos = railPos();
            // A minecart is a solid body on the rail, so it may never appear under the player.
            return pos != null && !FaceResolver.clearOfPlayer(pos, 0.05);
        }

        @Override
        protected boolean run() {
            BlockPos pos = railPos();
            if (pos == null) {
                return false;
            }
            BlockHitResult hit = FaceResolver.useHit(pos, MAX_REACH);
            if (hit == null) {
                hit = new BlockHitResult(Vec3d.ofCenter(pos), Direction.UP, pos, false);
            }
            if (useHotbar) {
                int slot = Pouch.hotbarCartSlot();
                if (slot < 0) {
                    return false;
                }
                if (Pouch.serverSlot() != slot) {
                    if (legit()) {
                        // The hotbar change is on screen now; the cart click waits for the tick in
                        // which the server already knows that slot.
                        if (Pouch.canChangeSlot() && Pouch.selectedSlot() != slot) {
                            Pouch.select(slot);
                        }
                        return false;
                    }
                    // Slot packet first, then the cart click in this same tick.
                    if (!Pouch.selectNow(slot)) {
                        return false;
                    }
                }
                if (Pouch.selectedSlot() != slot) {
                    Pouch.select(slot);
                }
                hotbarSlot = slot;
                hotbarCarried = Pouch.stackAt(
                        new Pouch.ItemSource(Hand.MAIN_HAND, slot)).getCount();
                return click(hit, Hand.MAIN_HAND);
            }
            if (!prepared) {
                // Slot packet first, cart use second, in the same tick.
                if (!select(cart)) {
                    return false;
                }
                prepared = true;
            }
            if (!onSource(cart)) {
                prepared = false;
                return false;
            }
            carried = Pouch.stackAt(cart).getCount();
            if (!cart.offhand()) {
                return click(hit, Hand.MAIN_HAND);
            }
            if (click(hit, Hand.OFF_HAND)) {
                return true;
            }
            if (cartsAt(pos).size() >= expected) {
                return true;
            }
            if (Pouch.hotbarCartSlot() < 0) {
                return false;
            }
            // The offhand use is already on the wire. Selecting a hotbar slot in this same tick
            // would put a held-item change after that use, the order Vulcan/Grim flag, so the
            // handover starts on the next tick and the hotbar cart is clicked straight after it.
            useHotbar = true;
            return false;
        }

        @Override
        protected boolean verify() {
            BlockPos pos = railPos();
            if (pos == null) {
                return false;
            }
            // The cart item is consumed on a successful placement, which is the fastest proof that
            // the server accepted it; the entity itself can take a tick or two to arrive.
            boolean spawned = cartsAt(pos).size() >= expected;
            boolean offhandUsed = Pouch.stackAt(cart).getCount() < carried;
            boolean hotbarUsed = hotbarSlot >= 0
                    && Pouch.stackAt(new Pouch.ItemSource(Hand.MAIN_HAND, hotbarSlot))
                    .getCount() < hotbarCarried;
            return spawned || offhandUsed || hotbarUsed;
        }
    }

    /**
     * Fires the loaded crossbow. The aim glides on the wire, and the use packet — which carries the
     * yaw and pitch it was built with — is sent with the aim applied for exactly that call, so the
     * bolt goes where the macro pointed it and the camera never moves.
     */
    private final class ShootAction implements Steps.Action {
        private final Pouch.ItemSource bow;
        private final int holdTicks;
        /** The crossbow this shot settled on, re-resolved at the shot itself. */
        private Pouch.ItemSource active;
        private boolean armed;
        /** Set the instant a bolt is released: one bolt per run, never a second. */
        private boolean attempted;
        /** Ticks spent on the pre-aim glide before the shot is taken. */
        private int preTicks;
        /** Ticks spent waiting for the glide to land before the shot is pressed anyway. */
        private int aimWaits;
        /** Ticks spent watching the cart after the bolt left, so the HUD can say if it landed. */
        private int confirmTicks;
        /** Ticks spent waiting for the placed cart to appear before firing at its predicted spot. */
        private int cartWaits;
        /** Whether a cart was seen on the rail at any point: an empty rail alone is not a hit. */
        private boolean cartSeen;
        /** Most carts seen standing on the rail, so a drop is the cart going up. */
        private int cartsSeen;

        private ShootAction(Pouch.ItemSource bow, int holdTicks) {
            this.bow = bow;
            this.holdTicks = Math.max(0, holdTicks);
        }

        @Override
        public Steps.Status tick() {
            if (attempted) {
                // The bolt is gone. Nothing here is ever tried twice: one run costs one bolt; this
                // only watches what the cart does next.
                return confirm();
            }
            // The player's own use is still active: the release packet goes out later this tick,
            // and a shot now would be read as an invalid release order. Wait for a free hand.
            if (!Contact.canInteract()) {
                status = Report.USING_ITEM;
                return Steps.Status.RUNNING;
            }
            // One interaction per tick. The last placement click normally went out on the previous
            // tick; this guard still keeps a use from following a place in the same tick when the
            // build ended on a skipped step.
            if (Contact.clickedThisTick()) {
                status = Report.AIMING;
                return Steps.Status.RUNNING;
            }
            // The cart entity can arrive a tick or two after the placement click. Firing before
            // that aims at the predicted spot; waiting for the real body and its live velocity is
            // what makes the bolt land on the cart instead of an inch beside it. The wait is
            // capped so a refused placement can never wedge the shot.
            if (!noteCarts() && cartWaits++ < CART_WAIT_TICKS) {
                status = Report.WAITING_CART;
                return Steps.Status.RUNNING;
            }
            if (!armed) {
                Steps.Status armedStatus = arm();
                if (armedStatus != Steps.Status.RUNNING || !armed) {
                    return armedStatus;
                }
                // Armed on this tick: shoot now instead of paying the old arm tick. arm() already
                // sent the bow's held-item change (if it needed one), so the slot packet is ahead of
                // the use in this same tick, which is the vanilla hotbar-key order.
            }
            // A pre-aim tick only when Shot Delay asks for one. The shot aims again at the exact
            // angle in the tick it fires, so this is never what the bolt depends on.
            if (preTicks++ < Math.max(0, holdTicks)) {
                return Steps.Status.RUNNING;
            }
            // Delay is a duration, not a pause: the bolt may not leave before the run's deadline.
            // The build is paced to finish before it, so this is the only wait left; at 0 the
            // deadline is already behind us and the shot goes as soon as the steps allow.
            if (mc.player.age - runStartAge < shotDeadline) {
                status = Report.DELAY;
                return Steps.Status.RUNNING;
            }
            // Silent Aim lets the glide settle before pressing, so the last rotation the server sees
            // is an ordinary mouse step rather than the whole turn on the tick the bolt leaves. The
            // glide started on the trigger tick and the build normally finishes it; the small cap
            // only stops a bad solve from wedging the run.
            if (!Arc.isGlideArrived() && aimWaits++ < AIM_SETTLE_TICKS) {
                status = Report.AIMING;
                return Steps.Status.RUNNING;
            }
            Arc.Angles target = liveAngles();
            if (target != null && !onBow(active)) {
                // The crossbow is not the item in the hand yet. Firing now would use whatever is
                // there, so the server reads a use with the wrong item and no bolt leaves at all.
                // Hand it over now and shoot on the next tick, after the server has the change.
                if (!select(active)) {
                    return Steps.Status.RUNNING;
                }
                return Steps.Status.RUNNING;
            }
            boolean released = target != null && fire(target);
            // The aim is never dropped here: confirm() keeps it crossed on the cart until it goes up.
            armed = false;
            if (!released) {
                status = Report.NO_SHOT;
                return Steps.Status.DONE;
            }
            confirmTicks = 0;
            return confirm();
        }

        /** Watches the cart for a moment, so the HUD reports whether the bolt actually landed. */
        private Steps.Status confirm() {
            // The aim is held on the cart rather than on the camera, so moving the mouse can never
            // take it back while the bolt is on its way. In legit mode the camera itself eases back
            // onto the cart and stays there until it goes up.
            Arc.Angles live = liveAngles();
            if (live != null) {
                Arc.hold(live.yaw(), live.pitch(), legit());
            }
            noteCarts();
            List<TntMinecartEntity> carts = cartsAt(railPos());
            // A flaming bolt explodes the cart at once, so a cart that was standing there and is now
            // gone is the hit. An empty rail that never held a visible cart proves nothing: the old
            // code called that a hit without ever seeing the cart it claimed to hit.
            if (cartSeen && carts.size() < cartsSeen) {
                Arc.stopHold();
                status = Report.HIT;
                return Steps.Status.DONE;
            }
            if (++confirmTicks > CONFIRM_TICKS) {
                status = cartSeen ? Report.MISSED : Report.UNCONFIRMED;
                return Steps.Status.DONE;
            }
            status = cartSeen ? Report.FIRED : Report.WATCHING;
            return Steps.Status.RUNNING;
        }

        /**
         * Notes the carts on the rail and whether one is visible now. The high-water count is kept
         * so a cart that explodes can be told apart from a rail that never had one.
         */
        private boolean noteCarts() {
            List<TntMinecartEntity> carts = cartsAt(railPos());
            if (carts.isEmpty()) {
                return false;
            }
            cartSeen = true;
            cartsSeen = Math.max(cartsSeen, carts.size());
            return true;
        }

        /** The angle to the cart as it stands right now, or null when there is nothing to aim at. */
        private Arc.Angles liveAngles() {
            Vec3d target = shotTarget();
            return target == null ? null : shotAngles(target);
        }

        /** Whether the item this run settled on is the one actually in the hand. */
        private boolean onBow(Pouch.ItemSource source) {
            if (source == null || source.isNone()) {
                return false;
            }
            return source.offhand() || Pouch.selectedSlot() == source.slot();
        }

        /** A loaded crossbow from any hotbar slot or the offhand, else whatever we started with. */
        private Pouch.ItemSource currentBow() {
            Pouch.ItemSource charged = Pouch.chargedBowSource();
            if (!charged.isNone()) {
                return charged;
            }
            return bow == null ? Pouch.ItemSource.NONE : bow;
        }

        private Steps.Status arm() {
            // Resolved now, not when the key was pressed: an unloaded crossbow in the first slot must
            // never stop a loaded one further along the hotbar from firing.
            Pouch.ItemSource held = currentBow();
            if (held.isNone()) {
                status = Report.NO_BOW;
                return Steps.Status.DONE;
            }
            select(held);
            active = held;
            if (!Pouch.isCharged(Pouch.stackAt(held))) {
                // Nothing is ever loaded for the player and the run never waits on it: an empty
                // crossbow ends the run here, with the build already standing.
                status = Report.BOW_EMPTY;
                return Steps.Status.DONE;
            }
            Vec3d target = shotTarget();
            if (target == null) {
                status = Report.NO_CART;
                return Steps.Status.DONE;
            }
            Arc.Angles angles = shotAngles(target);
            if (!Arc.isGliding()) {
                // No pre-aim was started by the last placement; start the glide now. If one is
                // already in flight, keep it: restarting would throw away its head start.
                Arc.startAim(angles.yaw(), angles.pitch(), shotTurnSpeed(),
                        mode.index() == 1);
            }
            armed = true;
            preTicks = 0;
            aimWaits = 0;
            status = Report.AIMING;
            return Steps.Status.RUNNING;
        }

        /**
         * Fires at the cart as it is right now: the aim is rebuilt from the live cart and the live
         * eye, so a player who is falling, or a cart nudged by the bolt, is still hit.
         *
         * <p>The use is sent in the same call under exactly this angle, whichever way the camera is
         * facing and wherever the pre-aim glide got to.
         */
        private boolean fire(Arc.Angles angles) {
            if (attempted) {
                return false;
            }
            Pouch.ItemSource held = active == null ? currentBow() : active;
            if (held == null || held.isNone()) {
                return false;
            }
            // Marked before the click, so no path anywhere can release a second bolt for this run.
            attempted = true;
            runFired = true;
            // The use is made under the aim: silently on the wire in silent mode, or on the real
            // camera in legit mode, which is snapped onto the exact bolt angle for this tick.
            // Silent aim is always on, so the hidden hold is always placed; the use packet carries
            // this exact angle either way.
            Arc.hold(angles.yaw(), angles.pitch(), legit());
            return Contact.use(held.hand(), angles, legit());
        }
    }
}
