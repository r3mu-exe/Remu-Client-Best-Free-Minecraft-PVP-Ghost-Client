package dev.renderbridge.feature.world.silt;

import dev.renderbridge.feature.FeatureCategory;
import dev.renderbridge.util.ProtectedText;
import dev.renderbridge.config.ChoiceSettingEntry;
import dev.renderbridge.config.BooleanSettingEntry;
import dev.renderbridge.config.NumberSettingEntry;

import net.minecraft.entity.projectile.PersistentProjectileEntity;
import net.minecraft.entity.vehicle.AbstractMinecartEntity;
import net.minecraft.entity.vehicle.TntMinecartEntity;
import net.minecraft.item.BowItem;
import net.minecraft.item.CrossbowItem;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Insta Cart: a flaming arrow's landing cell becomes a rail and a TNT cart before the arrow arrives.
 *
 * <p>This is a combat module and it never shoots for you. You fire a flame-enchanted bow; the module
 * picks up that arrow, re-simulates its flight against the real world, and works out the block and
 * face it is about to hit. As soon as that landing cell is close enough to build on, the build starts
 * there, so the arrow lands on the cart and a lit projectile detonates it on contact.
 *
 * <p>Only the arrows this module can actually finish are used: a player-owned arrow that is on fire
 * (the Flame enchantment lights it) and was fired from a regular bow. Crossbow bolts, plain arrows
 * and other players' arrows are ignored. The landing also has to be within normal block reach —
 * nothing here bypasses reach or moves you: further out the HUD simply says {@code too far}.
 *
 * <p>Timing is the whole point of this module, so the build clicks during the tick's start phase,
 * before the client's own movement packet goes out: the silent aim is put on the player now, that
 * movement packet carries it, and the server reads the click against it in the same tick. The
 * release is read the tick the bow is let go, and the tick after that clicks the rail, the one after
 * places the cart: one tick from the release being seen to the cart being down, where the old order
 * needed two. Every tick carries at most one interaction, and the slot change for a step rides in the
 * same tick directly before its click, which is exactly the order a hotbar key and a right click
 * produce in vanilla.
 *
 * <p>The rail is placed straight from the release estimate, because it only has to sit under the
 * arrow; the cart is not trusted from that estimate. Before it goes out the module adopts the real
 * arrow the client received, whose landing comes from the server's own launch instead of the player's
 * aim, and confirms the cart on that: a different landing, when the flight has the time, moves the
 * build to the real cell and repeats the two placements. The flight is the guard against wasting a
 * cart on a shot that cannot be built in time any more.
 *
 * <p>Mode chooses how the run looks. Silent puts the aim on the movement packets and clicks from the
 * computed face, so the camera never moves. Legit steers the real camera onto the rail and the cart,
 * gives the hotbar handover its own tick, and only clicks once that visible camera is on the face.
 */
public final class SiltWeaveFeature extends SiltFeature {
    private enum Report {
        OFF, READY, PAUSED, NO_RAILS, NO_CARTS, TRACKING, TOO_FAR, MISSED, LOST, BLOCKED, PLACING, NO_RAIL, WAITING_ARROW, AIMING, USING_ITEM, EXPLODED
    }

    /** Arrow drag per tick, as vanilla applies it. */
    private static final double DRAG = 0.99;
    /** Arrow gravity per tick, after the drag. */
    private static final double GRAVITY = 0.05;
    /** Normal block reach, from the eye to the face that is clicked. */
    private static final double MAX_REACH = 4.5;
    /** How far ahead the landing search looks, in ticks. */
    private static final int MAX_PREDICT_TICKS = 100;
    /** Ticks one arrow may stay tracked before it is dropped. */
    private static final int MAX_TRACK_TICKS = 200;
    /** Ticks a build may take before it is dropped, so a refused click can never wedge a run. */
    private static final int MAX_BUILD_TICKS = 20;
    /** Ticks the cart may be held back while the real arrow's spawn packet is still on its way. */
    private static final int MAX_CART_WAIT = 1;
    /** Flight ticks the cart is allowed to wait for the real arrow, from the release estimate. */
    private static final int CART_WAIT_MARGIN = 4;
    /** Flight ticks a real arrow must have left before a build with a down-rail may move on. */
    private static final int RETARGET_MIN_FLIGHT = 4;
    /** Radius of the world scan that looks for a freshly fired arrow. */
    private static final double TRACK_RANGE = 64.0;
    /** Entity age up to which a projectile is still the arrow the bow just loosed. */
    private static final int MAX_ADOPT_AGE = 5;
    /** Ticks the cart is watched after the arrow lands, before it is called a miss. */
    private static final int CONFIRM_TICKS = 12;
    /** Ticks a finished run's word stays on the HUD before it fades back to ready. */
    private static final int RESULT_TICKS = 30;
    /** Ticks the server's cart is given to arrive after the arrow is gone. */
    private static final int ARRIVAL_TICKS = 4;
    /** How far down and up from the landing cell a rail is still looked for. */
    private static final int CELL_SCAN_DOWN = 3;
    private static final int CELL_SCAN_UP = 2;

    private final BooleanSettingEntry swapBack = add(new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x4D, 0x60, 0x6D, 0x75, 0x22, 0x79, 0x51, 0x4A, 0x4D}), true));
    private final NumberSettingEntry originalSlot = add(new NumberSettingEntry(ProtectedText.fromInts(new int[]{0x51, 0x65, 0x65, 0x62, 0x6B, 0x55, 0x51, 0x45, 0x06, 0x0C, 0x38, 0x22, 0x3E}), 1, 9, 1, 1));

    private final ChoiceSettingEntry mode = add(new ChoiceSettingEntry(ProtectedText.fromInts(new int[]{0x53, 0x78, 0x68, 0x60}),
        new CharSequence[]{ProtectedText.fromInts(new int[]{0x4D, 0x7E, 0x60, 0x60, 0x6C, 0x4F}), ProtectedText.fromInts(new int[]{0x52, 0x72, 0x6B, 0x6C, 0x76})}, 0));

    /** The steps of a build, in the order they are placed: at most one interaction per tick. */
    private enum Step {
        RAIL,
        CART
    }

    /** The two interactions every shot needs: the rail, then the cart that rides it. */
    private static final List<Step> PLAN = List.of(Step.RAIL, Step.CART);

    /** Idle, following a shot arrow, building, or watching the cart that was built for it. */
    private enum Stage {
        IDLE,
        TRACK,
        BUILD,
        CONFIRM
    }

    /** Where the arrow will hit, on which face, and how many ticks that takes. */
    private record Landing(BlockPos pos, Direction side, int ticks) {
    }

    /**
     * A rail cell chosen from one landing, with the whole ordered cell list it came from. The
     * choice is built off to the side so that adopting a real arrow cannot disturb a build that is
     * already clicking: only {@link #beginAt} commits it.
     */
    private record RailChoice(BlockPos cell, List<BlockPos> cells, int index) {
    }

    private Stage stage = Stage.IDLE;
    private PersistentProjectileEntity tracked;
    /** The arrow already handled, so a landing arrow can never start a second run. */
    private int handledId = -1;
    private BlockPos railCell;
    /** Every cell the landing search would accept, nearest first, so a refused cell can be left. */
    private List<BlockPos> railCandidates = List.of();
    /** Which of those cells the build is on. */
    private int railIndex;
    /**
     * The cell the arrow itself enters. It is the one cell the build may use without the player
     * looking at its block; every other cell was added for terrain (a ledge, a niche, a pillar top)
     * and is only taken while that exact block is under the crosshair.
     */
    private BlockPos railBase;
    /** The cart this build will place, captured when the run opens. */
    private Pouch.ItemSource cartSource;
    private int stepIndex;
    private int trackTicks;
    private int buildTick;
    /** Flight ticks the release prediction has left, for the wait and the final verdict. */
    private int impactTicks;
    /** Ticks the cart has been held back for the real arrow's spawn packet, at most one. */
    private int cartWaitTicks;
    /** On a tick whose cart click is held back so the real arrow can be adopted first. */
    private boolean holdCart;
    /** Ticks the bow has been drawn, so a release can be read as the arrow the server will spawn. */
    private int bowTicks;
    private boolean wasDrawing;
    /**
     * The release state, captured at the end of the last tick the bow was still drawn. The release
     * packet leaves at the start of the next tick, before its movement packet, so the server spawns
     * the arrow from the last movement packet it already has - exactly this captured state.
     */
    private double drawX;
    private double drawEyeY;
    private double drawZ;
    private float drawYaw;
    private float drawPitch;
    private double drawMotionX;
    private double drawMotionY;
    private double drawMotionZ;
    private boolean drawOnGround;
    private boolean drawCaptured;
    /** The bow's own use time at the last drawn tick: the tick count the server will fire with. */
    private int drawUseTicks;
    private int confirmTicks;
    private boolean cartSeen;
    /** Set when a cart click was accepted: from then on that cart is never placed twice. */
    private boolean cartPlaced;
    /** Whether the landing was out of reach, so the run can name it when it ends. */
    private boolean outOfReach;
    private int landedTicks;
    private int holdTicks;
    /** Whether this run has already moved its build once to where the real arrow is landing. */
    private boolean retargeted;
    /**
     * An armed step's placement is due this tick: the click is sent during the tick's start phase,
     * before the movement packet, so the server reads it with the rotation that packet carries.
     */
    private boolean clickArmed;
    /**
     * Whether this tick's bow release opened a build, so the placement click it armed waits for the
     * tick after: a release and a placement may never share a tick.
     */
    private boolean releasedThisTick;
    /** Set by a step that actually sent a placement, so no tick ever carries two interactions. */
    private boolean stepClicked;
    /** Set when the run ended mid-click, so the slot is handed back once the hand is quiet. */
    private boolean swapBackPending;
    /** The last landing column scanned, kept so a flight that holds one column is not rebuilt. */
    private BlockPos scanBase;
    private List<BlockPos> scanCells = List.of();
    private Report status = Report.OFF;

    public SiltWeaveFeature() {
        super(ProtectedText.fromInts(new int[]{0x57, 0x79, 0x7F, 0x71, 0x63, 0x1B, 0x73, 0x48, 0x54, 0x2B}),
            ProtectedText.fromInts(new int[]{0x5D, 0x76, 0x7E, 0x71, 0x38, 0x1B, 0x51, 0x09, 0x40, 0x33, 0x35, 0x20, 0x23, 0x2D, 0x1F, 0x51, 0x0C, 0x08, 0xEB, 0xB5, 0xF3, 0xF9, 0xF2, 0xD6, 0xC1, 0x88, 0xD7, 0xFD, 0xB6, 0xB2, 0xA6, 0xA5, 0x97, 0x99, 0x8B, 0xC5, 0x80, 0x7E, 0x73, 0x66, 0x6B, 0x5A, 0x47, 0x0D, 0x4B, 0x03, 0x2A, 0x30, 0x27, 0x2B, 0x5C, 0x14, 0x1C, 0x0F, 0x40, 0xF8, 0xB6, 0xDB, 0xCA, 0xE9, 0x9A, 0xD0, 0xC9, 0xD3, 0xAA, 0xFB, 0xEC, 0xB6, 0xAD, 0xDB, 0x99, 0x9D, 0xC6, 0x7B, 0x71, 0x79, 0x65, 0x6D, 0x59, 0x45, 0x4B, 0x54}),
            GLFW.GLFW_KEY_UNKNOWN, FeatureCategory.AUTO);
        swapBack.setDescription(ProtectedText.fromInts(new int[]{0x4C, 0x72, 0x78, 0x70, 0x70, 0x55, 0x10, 0x5D, 0x49, 0x7F, 0x20, 0x25, 0x2F, 0x63, 0x17, 0x03, 0x07, 0x00, 0xF5, 0xFB, 0xF3, 0xE7, 0xA0, 0xCA, 0xDA, 0xC0, 0xD0, 0xFD, 0xAD, 0xBB, 0xAD, 0xAF, 0xDE, 0x83, 0x84, 0x80, 0xC2, 0x69, 0x65, 0x67, 0x26, 0x5A, 0x5A, 0x49, 0x59}));
        originalSlot.setDescription(ProtectedText.fromInts(new int[]{0x56, 0x78, 0x78, 0x67, 0x63, 0x49, 0x10, 0x5A, 0x4A, 0x30, 0x20, 0x6D, 0x3E, 0x2B, 0x1D, 0x51, 0x1C, 0x12, 0xF2, 0xB5, 0xFA, 0xEA, 0xEE, 0xDD, 0xC5, 0x8F, 0xC6, 0xBC, 0xB9, 0xB8, 0xE8, 0xB5, 0x91, 0xD7, 0xC4, 0xD4, 0xCF, 0x22, 0x39}));
        mode.setDescription(ProtectedText.fromInts(new int[]{0x4D, 0x7E, 0x60, 0x60, 0x6C, 0x4F, 0x0A, 0x09, 0x43, 0x27, 0x35, 0x2E, 0x3E, 0x63, 0x1B, 0x1D, 0x07, 0x04, 0xF7, 0xE6, 0xBE, 0xAB, 0xE3, 0xD8, 0xDB, 0xCA, 0xD6, 0xBC, 0xFA, 0xBD, 0xAD, 0xB7, 0x9B, 0x85, 0xCC, 0x88, 0x8D, 0x6D, 0x75, 0x7A, 0x28, 0x1F, 0x78, 0x48, 0x4D, 0x4A, 0x2C, 0x6B, 0x6E, 0x33, 0x14, 0x10, 0x52, 0x08, 0x01, 0xF4, 0xF3, 0xFD, 0xE5, 0x9D, 0xCC, 0xDA, 0xDB, 0xC8, 0xBC, 0xBB, 0xB5, 0xE5, 0xB6, 0x8E, 0x82, 0x87, 0x95, 0x3F, 0x60, 0x62, 0x2A, 0x77, 0x50, 0x54, 0x0E, 0x45, 0x29, 0x3C, 0x3E, 0x2F}));
        setHidden(true);
    }

    @Override
    public void onEnable() {
        // Retained only as a positional configuration tombstone after the Echo AutoCart port.
        setEnabledStatus(false);
    }

    @Override
    public void onDisable() {
        Arc.cancel();
        if (stage != Stage.IDLE && swapBack.getValue()) {
            Pouch.select(originalSlot.getValueInt() - 1);
        }
        reset();
        holdTicks = 0;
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

        // One flight tick goes by on every tick, whatever stage the run is in. The build uses this
        // only to budget the wait for the real arrow; the confirm stage uses it as the flight clock
        // when the arrow object itself was never received.
        if (impactTicks > 0) {
            impactTicks--;
        }

        // Read the shot from the bow itself, not from the arrow: the arrow reaches the client after
        // the server has already flown it, which is exactly the tick or three a cart needs.
        watchBowStart();
        if (mc.player.isUsingItem()) {
            // A draw, a shield or another item use owns the hand. Starting a build here would put a
            // silent aim on movement packets the eventual release would inherit, so nothing moves.
            return;
        }

        switch (stage) {
            case IDLE -> tickIdle();
            case TRACK -> tickTrack();
            case BUILD -> tickBuildStart();
            case CONFIRM -> tickConfirm();
        }
    }

    @Override
    public void onTickEnd() {
        if (mc.player == null || mc.world == null || mc.interactionManager == null) {
            return;
        }
        if (mc.currentScreen != null) {
            return;
        }

        // Capture the draw at the end of the tick: the movement packet for this tick is already on
        // the wire, so this is exactly the state the server will hand the arrow when it is released.
        watchBowEnd();
    }


    private void reset() {
        stage = Stage.IDLE;
        tracked = null;
        railCell = null;
        railCandidates = List.of();
        railIndex = 0;
        railBase = null;
        cartSource = Pouch.ItemSource.NONE;
        stepIndex = 0;
        trackTicks = 0;
        buildTick = 0;
        impactTicks = 0;
        cartWaitTicks = 0;
        holdCart = false;
        bowTicks = 0;
        wasDrawing = false;
        drawCaptured = false;
        drawUseTicks = 0;
        confirmTicks = 0;
        cartSeen = false;
        cartPlaced = false;
        outOfReach = false;
        landedTicks = 0;
        retargeted = false;
        clickArmed = false;
        releasedThisTick = false;
        stepClicked = false;
        swapBackPending = false;
        scanBase = null;
        scanCells = List.of();
    }

    /**
     * Nothing to do yet: wait for a flame arrow and say what the hotbar is missing. A finished run's
     * word is held for a moment and then fades back to ready, so no status can ever freeze on the HUD.
     */
    private void tickIdle() {
        if (swapBackPending && Pouch.canChangeSlot()) {
            // The run ended while a click was still being handled; this is where it is finished.
            Pouch.select(originalSlot.getValueInt() - 1);
            swapBackPending = false;
        }
        if (holdTicks > 0) {
            holdTicks--;
        } else if (Pouch.railSource().isNone()) {
            status = Report.NO_RAILS;
        } else if (Pouch.tntCartSource().isNone()) {
            status = Report.NO_CARTS;
        } else {
            status = Report.READY;
        }
        PersistentProjectileEntity arrow = findArrow();
        if (arrow == null) {
            return;
        }
        tracked = arrow;
        trackTicks = 0;
        outOfReach = false;
        stage = Stage.TRACK;
        status = Report.TRACKING;
    }

    /**
     * Our own live, flaming arrow, without asking what is in hand. A running build has already swapped
     * the bow out of the hotbar, so the hand check would hide the very arrow the build is waiting for.
     *
     * <p>The youngest qualifying arrow is the one this shot just made: an older arrow from an earlier
     * shot may still be in range, and adopting it would move the build to the wrong landing. A real
     * arrow is only a few ticks old when its spawn packet arrives, so anything older than
     * {@link #MAX_ADOPT_AGE} is an earlier shot's; among fresh arrows age is the client's own spawn
     * clock, so the newest one always wins, and the release origin breaks a tie.
     */
    private PersistentProjectileEntity findShotArrow() {
        if (mc.player == null || mc.world == null) {
            return null;
        }
        Vec3d origin = drawCaptured
                ? new Vec3d(drawX, drawEyeY - 0.1, drawZ)
                : mc.player.getEyePos();
        PersistentProjectileEntity best = null;
        int bestAge = Integer.MAX_VALUE;
        double bestDistance = Double.MAX_VALUE;
        Box box = mc.player.getBoundingBox().expand(TRACK_RANGE);
        for (PersistentProjectileEntity arrow : mc.world.getEntitiesByClass(
                PersistentProjectileEntity.class, box, candidate -> true)) {
            if (arrow.isRemoved() || arrow.getId() == handledId || arrow.getOwner() != mc.player) {
                continue;
            }
            if (!arrow.isOnFire() || arrow.getVelocity().lengthSquared() < 0.01) {
                continue;
            }
            if (arrow.age > MAX_ADOPT_AGE) {
                // An arrow from an earlier shot is still in the air. It is not the one just released,
                // and adopting it would move this build to a landing that is already in the past.
                continue;
            }
            ItemStack weapon = arrow.getWeaponStack();
            if (weapon != null && weapon.getItem() instanceof CrossbowItem) {
                continue;
            }
            double distance = arrow.squaredDistanceTo(origin);
            if (arrow.age < bestAge || (arrow.age == bestAge && distance < bestDistance)) {
                best = arrow;
                bestAge = arrow.age;
                bestDistance = distance;
            }
        }
        return best;
    }

    /**
     * The arrow worth following: yours, on fire, and fired from a regular bow.
     *
     * <p>The weapon stack an arrow was fired from is not sent to the client, so the bow is read from
     * the hand instead — a crossbow bolt is rejected both when the stack is present and when a bow is
     * not what you are holding. An arrow that already landed is never picked up again.
     */
    private PersistentProjectileEntity findArrow() {
        if (mc.player == null || mc.world == null) {
            return null;
        }
        Box box = mc.player.getBoundingBox().expand(TRACK_RANGE);
        List<PersistentProjectileEntity> arrows =
                mc.world.getEntitiesByClass(PersistentProjectileEntity.class, box, arrow -> true);
        for (PersistentProjectileEntity arrow : arrows) {
            if (arrow.isRemoved() || arrow.getId() == handledId) {
                continue;
            }
            if (arrow.getOwner() != mc.player) {
                continue;
            }
            // The Flame enchantment is what lights the arrow; without it the cart could not explode.
            if (!arrow.isOnFire()) {
                continue;
            }
            ItemStack weapon = arrow.getWeaponStack();
            if (weapon != null && weapon.getItem() instanceof CrossbowItem) {
                continue;
            }
            if (!holdsBow()) {
                continue;
            }
            if (arrow.getVelocity().lengthSquared() < 0.01) {
                // Already stuck in the ground: nothing to place in front of it any more.
                handledId = arrow.getId();
                continue;
            }
            return arrow;
        }
        return null;
    }

    /** A regular bow in either hand — what the arrow had to come from. */
    private boolean holdsBow() {
        if (mc.player == null) {
            return false;
        }
        return mc.player.getMainHandStack().getItem() instanceof BowItem
                || mc.player.getOffHandStack().getItem() instanceof BowItem;
    }

    /** Re-predicts the landing every tick and starts building the moment that cell is within reach. */
    private void tickTrack() {
        PersistentProjectileEntity arrow = tracked;
        if (arrow == null || mc.player == null || mc.world == null) {
            finish(Report.READY);
            return;
        }
        // A landed or gone arrow ends the run: the window is closed, and no status may outlive it.
        if (!arrowFlying()) {
            handledId = arrow.getId();
            finish(outOfReach ? Report.TOO_FAR : Report.MISSED);
            return;
        }
        if (++trackTicks > MAX_TRACK_TICKS) {
            handledId = arrow.getId();
            finish(Report.LOST);
            return;
        }

        Landing landing = predictFlight(arrow);
        if (landing == null) {
            status = Report.TRACKING;
            return;
        }
        RailChoice choice = findRailCell(landing);
        if (choice == null) {
            outOfReach = false;
            status = Report.BLOCKED;
            return;
        }
        if (!inReach(choice.cell())) {
            // Reach is never stretched: this shot simply cannot be finished from here. The run keeps
            // following the arrow, because the landing comes closer with every tick it flies.
            outOfReach = true;
            status = Report.TOO_FAR;
            return;
        }

        impactTicks = landing.ticks();
        beginAt(choice);
    }

    /** Commits a rail choice and opens the build at that cell. */
    private void beginAt(RailChoice choice) {
        outOfReach = false;
        railCandidates = choice.cells();
        railIndex = choice.index();
        railBase = choice.cells().isEmpty() ? null : choice.cells().get(0);
        railCell = choice.cell();
        startBuild();
    }

    /** Whether the player is drawing a regular bow right now. */
    private boolean isDrawingBow() {
        return mc.player != null
                && mc.player.isUsingItem()
                && mc.player.getActiveItem().getItem() instanceof BowItem;
    }

    /**
     * Reads the bow at the start of the tick. A draw that has ended since the last tick is the shot:
     * the release packet was sent by the client's own input handling, before this tick's movement
     * packet, and the server spawned the arrow from the last drawn tick's movement. That state was
     * captured at the end of that tick, so the virtual shot below starts from exactly where the real
     * one did. The tick a build opened in never clicks, so the placement armed by that release waits
     * for the next tick's start phase.
     */
    private void watchBowStart() {
        releasedThisTick = false;
        if (mc.player == null) {
            return;
        }
        if (isDrawingBow()) {
            if (!wasDrawing) {
                beginDraw();
            }
            return;
        }
        if (!wasDrawing) {
            return;
        }
        wasDrawing = false;
        int charge = bowTicks;
        bowTicks = 0;
        if (charge < 3 || !drawCaptured) {
            drawCaptured = false;
            return;
        }
        releasedThisTick = true;
        virtualShot(charge);
        drawCaptured = false;
    }

    /**
     * Reads the bow at the end of the tick, after the player has been ticked and this tick's movement
     * packet has already gone out. Capturing here - rather than at the start of the release tick -
     * keeps any mouse movement made after the packet out of the prediction.
     */
    private void watchBowEnd() {
        if (mc.player == null || !isDrawingBow()) {
            return;
        }
        if (!wasDrawing) {
            beginDraw();
        }
        bowTicks++;
        captureDraw();
    }

    /**
     * A new draw starts a new arrow. Whatever run was open belonged to the last one, and the id
     * remembered as handled was that arrow's: both are dropped here, so the tenth shot at the same
     * spot starts exactly like the first. Nothing about the last run can make this one go quiet.
     */
    private void beginDraw() {
        handledId = -1;
        if (stage != Stage.IDLE) {
            Arc.cancel();
            reset();
            status = Report.READY;
        }
        wasDrawing = true;
        bowTicks = 0;
        drawCaptured = false;
    }

    /**
     * Saves the state the server will use for this arrow: the last movement packet before the
     * release, which is this tick's position, rotation, motion and bow use time.
     */
    private void captureDraw() {
        if (mc.player == null) {
            return;
        }
        drawX = mc.player.getX();
        drawEyeY = mc.player.getEyeY();
        drawZ = mc.player.getZ();
        drawYaw = mc.player.getYaw();
        drawPitch = mc.player.getPitch();
        Vec3d motion = mc.player.getVelocity();
        drawMotionX = motion.x;
        drawMotionY = motion.y;
        drawMotionZ = motion.z;
        drawOnGround = mc.player.isOnGround();
        // The bow's own use time is the exact tick count the server has at the release: the drawn
        // counter here is only a fallback if the game has already ticked the use away.
        drawUseTicks = mc.player.getItemUseTime();
        drawCaptured = true;
    }

    /** Re-fires the shot the bow just loosed, from its release point and charge, and builds on it. */
    private void virtualShot(int drawnTicks) {
        if (mc.player == null || mc.world == null) {
            return;
        }
        int useTicks = drawUseTicks > 0 ? drawUseTicks : drawnTicks;
        float power = pullProgress(useTicks) * 3.0F;
        if (power <= 0.05F) {
            return;
        }
        // The arrow's own spawn point and launch angle, from the state the server had when it made it.
        Vec3d start = new Vec3d(drawX, drawEyeY - 0.1, drawZ);
        // Raw yaw and pitch, not getRotationVec(1.0F): the interpolated vector lags the mouse by half
        // a tick, and half a tick of aim is already a block of error on a long shot.
        Vec3d shot = Vec3d.fromPolar(drawPitch, drawYaw).multiply(power);
        // The game adds your own motion to the shot, dropping only its vertical part when you are
        // standing on the ground, so an arrow loosed while strafing carries that drift with it.
        Vec3d velocity = new Vec3d(
                shot.x + drawMotionX,
                shot.y + (drawOnGround ? 0.0 : drawMotionY),
                shot.z + drawMotionZ);
        Landing landing = predictFlight(start, velocity);
        if (landing == null) {
            return;
        }
        RailChoice choice = findRailCell(landing);
        if (choice == null) {
            status = Report.BLOCKED;
            return;
        }
        if (!inReach(choice.cell())) {
            outOfReach = true;
            status = Report.TOO_FAR;
            return;
        }
        tracked = null;
        impactTicks = landing.ticks();
        beginAt(choice);
    }

    /** The bow's own charge curve: the fraction of full power a draw of {@code useTicks} delivered. */
    private static float pullProgress(int useTicks) {
        float f = MathHelper.clamp(useTicks / 20.0F, 0.0F, 1.0F);
        f = (f * f + f * 2.0F) / 3.0F;
        return Math.min(f, 1.0F);
    }

    private Landing predictFlight(PersistentProjectileEntity arrow) {
        return predictFlight(new Vec3d(arrow.getX(), arrow.getY(), arrow.getZ()), arrow.getVelocity(),
                arrow.getFinalGravity());
    }

    /**
     * The flight of an arrow the client has not been told about yet: the same tick-by-tick physics the
     * real arrow runs, started from the bow's own release point and the charge that was drawn.
     */
    private Landing predictFlight(Vec3d start, Vec3d startVelocity) {
        return predictFlight(start, startVelocity, GRAVITY);
    }

    /**
     * The arrow's own tick, exactly: it first moves by the velocity it already carries, and only then
     * is that velocity dragged by 0.99 and pulled down by gravity. The old order - drag and gravity
     * before the move - ran the whole simulation one tick ahead of the real arrow, so the predicted
     * path was always slightly short. On a long shot that error is most of a block: enough to read the
     * landing one cell early and put the cart down short of where the arrow actually lands.
     */
    private Landing predictFlight(Vec3d start, Vec3d startVelocity, double gravity) {
        if (mc.world == null || mc.player == null) {
            return null;
        }
        Vec3d pos = start;
        Vec3d velocity = startVelocity;
        for (int tick = 1; tick <= MAX_PREDICT_TICKS; tick++) {
            Vec3d next = pos.add(velocity);
            BlockHitResult hit = mc.world.raycast(new RaycastContext(
                    pos, next,
                    RaycastContext.ShapeType.COLLIDER,
                    RaycastContext.FluidHandling.NONE,
                    mc.player));
            if (hit != null && hit.getType() == HitResult.Type.BLOCK) {
                return new Landing(hit.getBlockPos(), hit.getSide(), tick);
            }
            pos = next;
            // The draw the arrow applies after it has moved: drag first, then gravity.
            velocity = new Vec3d(velocity.x * DRAG, velocity.y * DRAG - gravity, velocity.z * DRAG);
            if (pos.y < mc.world.getBottomY()) {
                return null;
            }
        }
        return null;
    }

    /**
     * The rail cell for a landing, with every cell the search may try. The first cell is the one the
     * arrow itself enters: above the block it hits, or in front of the face it hits. That cell is
     * the only one guaranteed to be on the arrow's line, so it always wins; the cells around it on
     * the same surface come next, then the surface one block down, and so on. A flight that lands
     * on a ledge, in a wall niche or on a raised platform therefore keeps its build on that surface
     * instead of dropping to the floor below it. Those extra cells are only considered while the
     * player is looking at the block that would hold them, so a ledge or pillar is never built on by
     * accident. The rest of the list stays for a refused click, so an unusable cell is left for its
     * neighbour rather than retried until the run times out.
     */
    private RailChoice findRailCell(Landing landing) {
        BlockPos base = landingCell(landing);
        // A flight usually holds one column for many ticks: rebuild the ring only when it moves.
        if (!base.equals(scanBase) || scanCells.isEmpty()) {
            scanBase = base;
            scanCells = candidateCells(landing, base);
        }
        for (int index = 0; index < scanCells.size(); index++) {
            BlockPos cell = scanCells.get(index);
            // The arrow's own cell needs no aim. Every other cell is a terrain choice, and only
            // counts while its block is the one under the crosshair.
            if (index > 0 && !aimedAt(cell)) {
                continue;
            }
            if (canHoldRail(cell)) {
                return new RailChoice(cell, scanCells, index);
            }
        }
        return null;
    }

    /**
     * Whether the player is looking at the block that would hold this cell: the block underneath it,
     * or the cell itself when it already carries a rail. Terrain placements - a raised block, a
     * niche floor, a ledge, a pillar top - are deliberate: they are only taken when that exact block
     * is under the crosshair, never because a flight happened to pass over it.
     */
    private boolean aimedAt(BlockPos cell) {
        if (cell == null || !(mc.crosshairTarget instanceof BlockHitResult hit)) {
            return false;
        }
        BlockPos looked = hit.getBlockPos();
        return looked.equals(cell) || looked.equals(cell.down());
    }

    /** The cell the arrow enters: above the block it hits, or in front of the face it hits. */
    private static BlockPos landingCell(Landing landing) {
        return landing.side() == Direction.UP
                ? landing.pos().up()
                : landing.pos().offset(landing.side());
    }

    /**
     * Every cell the landing search may try, nearest first. The arrow's own cell leads; the ring
     * around it on the same surface follows, so a cell taken by an older cart moves the build to
     * the next cell of the same ledge instead of to the floor underneath. Only then does the search
     * step down one surface at a time. A side hit finally offers the top of the block it hit: a
     * step, a ledge or a wall top is where a hand would build, and it is the last surface that can
     * still catch an arrow whose centre ray met the side just under the edge.
     */
    private static List<BlockPos> candidateCells(Landing landing, BlockPos base) {
        Set<BlockPos> out = new LinkedHashSet<>();
        out.add(base);
        for (int radius = 1; radius <= 2; radius++) {
            out.addAll(ring(base, radius));
        }
        for (int down = 1; down <= CELL_SCAN_DOWN; down++) {
            out.add(base.down(down));
            for (int radius = 1; radius <= 2; radius++) {
                for (BlockPos column : ring(base, radius)) {
                    out.add(column.down(down));
                }
            }
        }
        if (landing.side() != Direction.UP) {
            out.add(landing.pos().up());
        }
        for (int up = 1; up <= CELL_SCAN_UP; up++) {
            out.add(base.up(up));
            for (BlockPos column : ring(base, 1)) {
                out.add(column.up(up));
            }
        }
        return new ArrayList<>(out);
    }

    /**
     * Moves the build to the next candidate cell, for a rail or cart click the world refused there.
     * The cells come from the same landing search, nearest first, so the cart stays in the same
     * place as far as the fight is concerned instead of the run dying on a cell that will never take it.
     */
    private boolean advanceRailCell() {
        for (int next = railIndex + 1; next < railCandidates.size(); next++) {
            BlockPos cell = railCandidates.get(next);
            if (cell == null) {
                continue;
            }
            // A refused click may only move to another terrain cell while that block is still the
            // one being looked at; the arrow's own cell is always allowed.
            if (!cell.equals(railBase) && !aimedAt(cell)) {
                continue;
            }
            if (!canHoldRail(cell) || !inReach(cell)) {
                continue;
            }
            railIndex = next;
            railCell = cell;
            cartPlaced = false;
            return true;
        }
        return false;
    }

    /** The horizontal cells exactly {@code radius} steps out from {@code base}, nearest ring first. */
    private static List<BlockPos> ring(BlockPos base, int radius) {
        List<BlockPos> out = new ArrayList<>(radius * 8);
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                if (Math.max(Math.abs(dx), Math.abs(dz)) == radius) {
                    out.add(base.add(dx, 0, dz));
                }
            }
        }
        return out;
    }

    /**
     * Air (or an existing rail) with a solid floor, a free cart space, and a face the eye can
     * actually click. Visibility belongs to the choice, not to the click: a cell in a niche or
     * behind a lip can be within reach and still be hidden, and a clicked face the server cannot
     * see is a block placed against whatever the real ray meets instead.
     */
    private boolean canHoldRail(BlockPos cell) {
        if (mc.world == null || mc.player == null || cell == null) {
            return false;
        }
        if (mc.player.getBoundingBox().intersects(box(cell))) {
            return false;
        }
        if (mc.world.getBlockState(cell).isIn(BlockTags.RAILS)) {
            // Already a rail: the cart can go down on it without placing anything. The rail itself
            // still has to be in sight, because the cart is used against that block.
            return !occupiedByCart(cell) && FaceResolver.useHit(cell, MAX_REACH) != null;
        }
        if (!FaceResolver.canPlaceAt(cell)) {
            return false;
        }
        BlockPos below = cell.down();
        if (!mc.world.getBlockState(below).isSideSolidFullSquare(mc.world, below, Direction.UP)) {
            return false;
        }
        if (occupiedByCart(cell)) {
            // A cart from an earlier run still stands here, rail or no rail: another cart cannot go
            // in the same cell either. Leaving the cell is the only thing that keeps the spot alive.
            return false;
        }
        return FaceResolver.findPlacement(cell, MAX_REACH) != null;
    }

    /** A minecart standing in this cell, which makes the cell no good for a rail. */
    private boolean occupiedByCart(BlockPos cell) {
        return mc.world != null && !mc.world.getEntitiesByClass(
                AbstractMinecartEntity.class, box(cell).contract(0.15), cart -> true).isEmpty();
    }

    private boolean inReach(BlockPos cell) {
        return mc.player != null
                && mc.player.getEyePos().distanceTo(Vec3d.ofCenter(cell)) <= MAX_REACH;
    }

    /**
     * Opens the build. The rail is first and the cart second: the two placements that make the arrow
     * detonate, one interaction per tick, with the slot change sent in the same tick immediately
     * before the click. The rail aim is put on the player now, so this tick's movement packet carries
     * it and the click made during this tick's start phase is read by the server against it. The click
     * the release just armed waits for the next tick, so the release and the placement never share a
     * tick.
     */
    private void startBuild() {
        if (mc.player == null || railCell == null) {
            finish(Report.READY);
            return;
        }
        if (Pouch.railSource().isNone()) {
            finish(Report.NO_RAILS);
            return;
        }
        cartSource = Pouch.tntCartSource();
        if (cartSource.isNone()) {
            finish(Report.NO_CARTS);
            return;
        }
        stepIndex = 0;
        buildTick = 0;
        cartSeen = !cartsAt(railCell).isEmpty();
        cartPlaced = false;
        stepClicked = false;
        holdCart = false;
        cartWaitTicks = 0;
        clickArmed = true;
        angleToRail();
        stage = Stage.BUILD;
        status = Report.PLACING;
    }

    /**
     * Puts a step's item in the hand and tells the server in the same tick, immediately before the
     * click. The selected-slot packet is processed by the server before the interaction packet that
     * follows it, exactly the order a hotbar key and a right click produce in vanilla, so there is no
     * reason to spend a whole tick on the swap. The hotbar still visibly walks rail -> cart.
     *
     * <p>Legit mode gives the handover its own tick on purpose: the hotbar really changes now, and
     * the click waits until the server has that slot, so a spectator sees the hand move first.
     */
    private boolean hold(Pouch.ItemSource source) {
        if (source == null || source.isNone() || source.offhand()) {
            // Nothing to change: an offhand item is already in the hand being used.
            return true;
        }
        if (Pouch.selectedSlot() == source.slot()) {
            return true;
        }
        if (legit()) {
            if (Pouch.canChangeSlot()) {
                Pouch.select(source.slot());
            }
            return false;
        }
        return Pouch.selectNow(source.slot());
    }

    /** Aims the visible or silent rotation at the rail face that will be clicked on this build. */
    private Arc.Angles angleToRail() {
        BlockHitResult hit = FaceResolver.findPlacement(railCell, MAX_REACH);
        Vec3d point = hit != null ? Contact.aimPoint(hit) : Vec3d.ofCenter(railCell);
        return holdAim(point);
    }

    /** Aims the visible or silent rotation at the top of the rail, where the cart is clicked. */
    private Arc.Angles angleToCart() {
        return holdAim(Vec3d.ofCenter(railCell).add(0.0, 0.41, 0.0));
    }

    private Arc.Angles holdAim(Vec3d point) {
        if (mc.player == null) {
            return null;
        }
        Arc.Angles aim = Arc.look(mc.player.getEyePos(), point);
        Arc.hold(aim.yaw(), aim.pitch(), legit());
        return aim;
    }

    /** Whether this run should be on the real camera rather than on hidden packets. */
    private boolean legit() {
        return mode.index() == 1;
    }

    /**
     * The start-of-tick half of a build: adopt the real arrow when it appears, move the build to its
     * landing when the release estimate turned out wrong, and click the step the build is at, during
     * this tick's start phase and before the movement packet. No flight is re-simulated on every
     * build tick: the release already gave the landing, and the only thing a later prediction is
     * needed for is moving the build before the first click or before the cart is made.
     */
    private void tickBuildStart() {
        if (railCell == null) {
            finish(Report.READY);
            return;
        }
        if (++buildTick > MAX_BUILD_TICKS) {
            finish(Report.NO_RAIL);
            return;
        }

        if (tracked == null) {
            // A build opened from the bow's release has no arrow object yet: adopt it when it arrives.
            // By then the rail is already down from the release estimate, so the real arrow settles the
            // cart - and only the cart - and the build may move on from there.
            tracked = findShotArrow();
            if (tracked != null && adopt(tracked)) {
                return;
            }
        }
        if (tracked != null && !arrowFlying()) {
            if (cartPlaced) {
                toConfirm();
            } else {
                // The arrow is already down and the cart is not: no click from here can get in front
                // of the impact, so the run is dropped instead of spending a cart on a dead shot.
                handledId = tracked.getId();
                finish(Report.MISSED);
            }
            return;
        }
        if (stepIndex >= PLAN.size()) {
            toConfirm();
            return;
        }

        // The rail is already down, so this tick would end on the cart. A flight that has room holds
        // the cart back a tick for the real arrow: its landing is the only one the cart should confirm.
        // A short shot is never held - the launch spread has not grown into a block yet - and is
        // clicked from the release estimate, which is already the cart's answer.
        holdCart = false;
        if (tracked == null && stepIndex == 1 && cartWaitTicks < MAX_CART_WAIT
                && impactTicks > CART_WAIT_MARGIN) {
            cartWaitTicks++;
            holdCart = true;
            status = Report.WAITING_ARROW;
            return;
        }

        // The aim for the click is put on the player now, so this tick's movement packet carries it
        // and the server reads the click against it in the same tick. The click itself leaves during
        // this tick's start phase, before that packet: the release tick armed it and then let it wait.
        Arc.Angles aim = stepIndex == 0 && !isRail(railCell) ? angleToRail() : angleToCart();

        // A legit click can only be honest once the camera is actually on the face: a real hand
        // cannot place a block it is not looking at. Silent mode places from the computed face, so it
        // never waits. The armed step is kept, and the click goes out on the tick the turn lands.
        if (legit() && (aim == null || !Arc.isAimSettled(aim.yaw(), aim.pitch()))) {
            status = Report.AIMING;
            return;
        }

        if (clickArmed && !releasedThisTick) {
            if (Contact.canInteract()) {
                clickArmed = false;
                stepClicked = false;
                while (stepIndex < PLAN.size()) {
                    boolean done = switch (PLAN.get(stepIndex)) {
                        case RAIL -> ensureRail();
                        case CART -> placeCart();
                    };
                    if (!done) {
                        // Not spent yet - the cell refused or the hand held the item - so the step
                        // waits for the next tick's start phase and is clicked again from there.
                        clickArmed = true;
                        break;
                    }
                    stepIndex++;
                    if (stepClicked) {
                        // One interaction per tick. The next step belongs to the next tick, where it
                        // has the server's whole tick to itself, and is armed for that tick's start phase.
                        clickArmed = true;
                        break;
                    }
                }
            } else {
                // An item use is still active (a bow draw, a crossbow charge, a shield): the game sends
                // its release later this tick, so a placement now would reach the server before that
                // release in the same tick window. Wait for a free hand; no step or build tick is spent.
                status = Report.USING_ITEM;
            }
        }

        status = Report.PLACING;
        if (stepIndex >= PLAN.size()) {
            toConfirm();
        }
    }

    /**
     * Uses the real arrow the client finally received to confirm or correct the release prediction.
     * The rail has already been placed from the release estimate by the time this runs, so only the
     * landing behind the cart is decided here: when the real arrow lands on the cell the build is
     * already pointing at, the cart is confirmed on it at once; when it lands elsewhere and the
     * flight has the time, the build moves itself to that cell and repeats its two placements.
     *
     * @return whether the build moved and was reopened at the real cell
     */
    private boolean adopt(PersistentProjectileEntity arrow) {
        if (retargeted || cartPlaced) {
            // The real landing is already committed, or the cart is down: nothing moves any more.
            return false;
        }
        if (stepIndex > 1) {
            // Both placements are spent; the run now only has to watch the explosion.
            return false;
        }
        Landing landing = predictFlight(arrow);
        if (landing == null) {
            return false;
        }
        impactTicks = landing.ticks();
        RailChoice choice = findRailCell(landing);
        if (choice == null || choice.cell().equals(railCell) || !inReach(choice.cell())) {
            return false;
        }
        if (stepIndex == 1) {
            // The rail is already down, so moving means a fresh rail in this tick and a cart in the
            // next: the real arrow must still be this close to impact for that to be worth it.
            if (landing.ticks() < RETARGET_MIN_FLIGHT) {
                return false;
            }
        }
        // The real landing is known now and does not match what is built: move the build to it.
        retargeted = true;
        beginAt(choice);
        return true;
    }

    /** Places the rail if the cell does not already hold one. A refused click is simply retried. */
    private boolean ensureRail() {
        if (isRail(railCell)) {
            return true;
        }
        Pouch.ItemSource rail = Pouch.railSource();
        if (rail.isNone()) {
            return false;
        }
        BlockHitResult hit = FaceResolver.findPlacement(railCell, MAX_REACH);
        if (hit == null) {
            // The cell stopped being placeable after the scan (a block appeared, the floor went):
            // leave it for the next column instead of retrying it until the run times out.
            advanceRailCell();
            return false;
        }
        if (!hold(rail)) {
            return false;
        }
        stepClicked = true;
        click(hit, rail.hand());
        if (isRail(railCell)) {
            return true;
        }
        // The cell would not take the rail: leave it for the next column rather than retrying the
        // same cell until the run times out on Report.NO_RAIL.
        advanceRailCell();
        return false;
    }

    /**
     * Places the cart on the rail. Only a refused click is retried, so a single arrow can never cost
     * more than one cart.
     */
    private boolean placeCart() {
        if (railCell == null || cartSource.isNone()) {
            return true;
        }
        if (!FaceResolver.clearOfPlayer(railCell, 0.05)) {
            // A cart is a body with collision. If it appeared in the cell the player is standing in
            // or about to step into, only the server would push the two apart, and Grim reads that
            // unpredicted nudge as a Simulation offset. Wait for the cell to clear; no tick of the
            // build is spent and the cart is not thrown away on a refused cell.
            return false;
        }
        if (!isRail(railCell)) {
            // The rail this run placed is no longer a rail: move the build on instead of clicking the
            // cart against a state that is not a rail any more.
            if (advanceRailCell()) {
                stepIndex = 0;
                buildTick = 0;
            }
            return false;
        }
        if (!hold(cartSource)) {
            return false;
        }
        stepClicked = true;
        BlockHitResult hit = FaceResolver.useHit(railCell, MAX_REACH);
        if (hit == null) {
            // The rail has no visible outline point (an unusually steep angle or a rail hidden by
            // its own lip). The synthetic hit still names the rail block, which is what the server
            // needs to put the cart on it; the aim below is what keeps the click honest.
            hit = new BlockHitResult(Vec3d.ofCenter(railCell), Direction.UP, railCell, false);
        }
        boolean placed = click(hit, cartSource.hand());
        if (placed) {
            cartPlaced = true;
            return true;
        }
        // The same cell that refused the cart still refuses it: move the build one column over and
        // start its plan again there, because the new column has no rail of its own yet.
        if (advanceRailCell()) {
            stepIndex = 0;
            buildTick = 0;
        }
        return false;
    }

    /**
     * The click itself. In silent mode the aim was put on the player during this tick's start phase,
     * so the movement packet carries it and nothing here touches the camera. In legit mode the same
     * aim is real, and the interaction is made from the camera the player can see.
     */
    private boolean click(BlockHitResult hit, Hand hand) {
        if (mc.player == null || !inReach(hit.getBlockPos())) {
            return false;
        }
        return legit() ? Contact.placeVisible(hit, hand) : Contact.placeSilently(hit, hand);
    }

    private void toConfirm() {
        stage = Stage.CONFIRM;
        confirmTicks = 0;
        landedTicks = 0;
        status = Report.PLACING;
    }

    /**
     * Watches the carts. Seen and then gone is the arrow detonating them; still standing after the
     * arrow has landed is a miss. The clock is never reset here, which is what used to leave the HUD
     * frozen on Report.PLACING.
     */
    private void tickConfirm() {
        if (railCell == null) {
            finish(Report.READY);
            return;
        }
        if (tracked == null) {
            // A short flight can finish its build before the arrow's spawn packet arrives. Adopt the
            // arrow here as well, so a later run can never pick the same one up and the real flight
            // clock is used when it is available.
            tracked = findShotArrow();
        }
        // The aim stays on the cart until it explodes: the silent aim is not dropped when the build
        // ends, so moving your own mouse cannot take the server's rotation off the cart.
        Arc.Angles aim = cartAim();
        if (aim != null) {
            Arc.hold(aim.yaw(), aim.pitch(), legit());
        }
        if (!cartsAt(railCell).isEmpty()) {
            cartSeen = true;
            status = Report.PLACING;
            // The cart is standing: the arrow lands on it and it goes up. While the arrow is still in
            // flight there is nothing to conclude, so the clock only runs out once the flight is over.
            if (arrowDone() && ++confirmTicks > CONFIRM_TICKS) {
                finish(Report.MISSED);
            }
            return;
        }
        if (cartSeen) {
            finish(Report.EXPLODED);
            return;
        }
        if (arrowDone()) {
            // The arrow is gone and no cart is standing. Give the server's cart a few ticks to
            // arrive before calling it: a cart placed in time detonates before it is ever seen.
            if (cartPlaced && ++landedTicks < ARRIVAL_TICKS) {
                status = Report.PLACING;
                if (++confirmTicks > CONFIRM_TICKS) {
                    finish(Report.MISSED);
                }
                return;
            }
            finish(cartPlaced ? Report.EXPLODED : Report.MISSED);
            return;
        }
        if (++confirmTicks > CONFIRM_TICKS) {
            finish(Report.MISSED);
        }
    }

    /**
     * Whether the shot's arrow is certainly over: the adopted arrow when the spawn packet has arrived,
     * otherwise the release estimate's remaining flight. This keeps a build that never saw its arrow
     * object from being called a miss while that arrow is still on its way.
     */
    private boolean arrowDone() {
        return tracked != null ? !arrowFlying() : impactTicks <= 0;
    }

    /** Yaw/pitch that points at the cart this run built, or at where it is about to be. */
    private Arc.Angles cartAim() {
        if (mc.player == null || railCell == null) {
            return null;
        }
        List<TntMinecartEntity> carts = cartsAt(railCell);
        Vec3d target = carts.isEmpty()
                ? Vec3d.ofCenter(railCell).add(0.0, 0.41, 0.0)
                : carts.get(0).getBoundingBox().getCenter();
        return Arc.look(mc.player.getEyePos(), target);
    }

    private boolean arrowFlying() {
        return tracked != null && !tracked.isRemoved()
                && tracked.getVelocity().lengthSquared() >= 1.0E-4;
    }

    /** Ends this run and remembers the arrow, so a landed arrow never starts another one. */
    private void finish(Report result) {
        Arc.cancel();
        if (tracked != null) {
            handledId = tracked.getId();
        }
        reset();
        if (swapBack.getValue()) {
            if (Pouch.canChangeSlot()) {
                Pouch.select(originalSlot.getValueInt() - 1);
            } else {
                // A click from this run is still being handled: handing the slot back now would change
                // it in the middle of the use. tickIdle finishes it once the hand is quiet.
                swapBackPending = true;
            }
        }
        status = result;
        holdTicks = RESULT_TICKS;
    }

    private boolean isRail(BlockPos cell) {
        return mc.world != null && cell != null && mc.world.getBlockState(cell).isIn(BlockTags.RAILS);
    }

    /** The carts standing on the rail right now, as the client sees them. */
    private List<TntMinecartEntity> cartsAt(BlockPos cell) {
        if (mc.world == null || cell == null) {
            return List.of();
        }
        return mc.world.getEntitiesByClass(TntMinecartEntity.class, box(cell).expand(0.75), cart -> true);
    }

    private static Box box(BlockPos cell) {
        return new Box(cell.getX(), cell.getY(), cell.getZ(),
                cell.getX() + 1, cell.getY() + 1, cell.getZ() + 1);
    }
}
