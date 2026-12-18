package dev.renderbridge.feature.world.silt;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

/**
 * Aiming: silent rotation on the wire, or a real visible turn in legit mode.
 *
 * <p>Silent: the server's copy of you turns, your own view never does.
 *
 * <p>No rotation packet is ever sent by this client. The only channel is the movement packet the game
 * sends for itself, once per tick, so the aim has exactly one place to live: on the player while that
 * packet is built, and nowhere else.
 *
 * <p>That is what {@link #onStartTick} and {@link #onTickEnd} are for. The start of a tick takes the
 * view as it stands and writes the aim onto the player; the tick then builds its movement packet with
 * the aim in it. The end of the tick takes the aim back, before anything is drawn or read from the
 * camera, so the screen, the first-person hand and the crosshair never show the aim, and looking
 * somewhere else can never stop or misplace a step.
 *
 * <p>Mouse movement made during the aimed tick is kept: it was added on top of the aim, so it is added
 * back on top of the view that was captured, and the camera lands exactly where your hand moved it.
 *
 * <p>Three kinds of aim are written this way:
 * <ul>
 *   <li>{@link #startAim} glides the aim, accelerating, braking inside a few degrees and snapping onto
 *       the mouse grid, so the server's rotation sweeps like a hand-moved mouse instead of snapping.</li>
 *   <li>{@link #hold} pins the aim, so moving your own mouse cannot take the server's rotation off a
 *       cart that is about to explode.</li>
 *   <li>{@link #aimForClick} puts an aim on the player for a couple of ticks, for the interaction that
 *       follows it: a placement or a shot carries the aimed rotation in its own packet.</li>
 * </ul>
 *
 * <p>Legit mode asks for the same aims with {@code visibleAim}: the aim is then written onto the
 * camera and left there, so the turn itself is on screen, eased like a hand and never taken back.
 * The modules only interact once that visible camera has settled on the face they computed, so
 * every packet in legit mode is built from a rotation the player can actually see.
 */
public final class Arc {
    public record Angles(float yaw, float pitch) {
    }

    /** Degrees left to turn at which the glide starts braking. */
    private static final float ARRIVAL_ZONE = 12.0F;
    /** Fraction of the speed gap picked up per tick while accelerating. */
    private static final float ACCELERATION = 0.75F;
    /** Fraction of the speed gap given back per tick while braking. */
    private static final float BRAKING = 0.5F;
    /** Smallest rotation step a mouse can produce; the floor for the lattice. */
    private static final float MIN_MOUSE_STEP = 0.05F;
    private static final float EPSILON = 1.0E-4F;
    /** A held aim gives up after five seconds, so nothing can stay crossed after a miss. */
    private static final int HOLD_TICKS = 100;
    /** Degrees per tick a visible hold may sweep, so a legit camera turns like a hand. */
    private static final float LEGIT_HOLD_SPEED = 45.0F;
    /** Angular distance at which a visible aim counts as settled on its target. */
    private static final double AIM_SETTLED_DEGREES = 2.0D;

    // The aim window.
    private static boolean active;
    /** Whether the aim is the visible, legit kind: written to the camera and left there. */
    private static boolean visible;

    // The wire rotation: what the server is told. Never what the client draws in silent mode.
    private static ArcGlide glide;
    /** The glide of a visible hold: a legit camera that keeps easing back onto a cart. */
    private static ArcGlide holdGlide;
    private static float wireYaw;
    private static float wirePitch;
    private static float sentYaw;
    private static float sentPitch;
    private static float maxStep;

    // A held aim: the angle is pinned and carried every tick until the cart it belongs to is gone.
    private static boolean holding;
    private static float holdYaw;
    private static float holdPitch;
    private static int holdTicks;

    // A short aim window: on the player for a tick or two, for the interaction that follows it.
    private static int clickTicks;
    private static float clickYaw;
    private static float clickPitch;

    // The view the tick started with, and the angle put on the player for this tick.
    private static float cameraYaw;
    private static float cameraPitch;
    private static boolean aimOnPlayer;
    private static float aimYaw;
    private static float aimPitch;

    private Arc() {
    }

    /** Yaw/pitch that points from {@code eye} at {@code target}. */
    public static Angles look(Vec3d eye, Vec3d target) {
        double dx = target.x - eye.x;
        double dy = target.y - eye.y;
        double dz = target.z - eye.z;
        double horizontal = Math.sqrt(dx * dx + dz * dz);
        float yaw = (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0);
        float pitch = (float) (-Math.toDegrees(Math.atan2(dy, horizontal)));
        return new Angles(yaw, pitch);
    }

    /**
     * Starts gliding the server's aim to the given angle, up to {@code degreesPerTick} per tick. In
     * silent mode the aim lives on the movement packets only; with {@code visibleAim} it steers the
     * camera itself and stays on screen after it arrives.
     */
    public static void startAim(float yaw, float pitch, float degreesPerTick, boolean visibleAim) {
        ClientPlayerEntity player = MinecraftClient.getInstance().player;
        if (player == null) {
            active = false;
            return;
        }

        // Switching channels must never hand back a view the other channel owned.
        if (visibleAim != visible) {
            aimOnPlayer = false;
            if (visibleAim) {
                // Leaving silent aim behind: no hidden hold or click window may outlive the switch.
                holding = false;
                holdTicks = 0;
                clickTicks = 0;
            } else {
                holdGlide = null;
            }
        }
        visible = visibleAim;

        float baseYaw = player.getYaw();
        float basePitch = player.getPitch();

        active = true;
        maxStep = Math.max(1.0F, degreesPerTick);

        // Aim inside the 360 frame the camera is already in, so the aim never carries a wrap the
        // server would read as an instant spin.
        glide = new ArcGlide(baseYaw, basePitch, ARRIVAL_ZONE, ACCELERATION, BRAKING);
        glide.aim(baseYaw + ArcGlide.normalize(yaw - baseYaw), MathHelper.clamp(pitch, -90.0F, 90.0F));

        wireYaw = baseYaw;
        wirePitch = basePitch;
        sentYaw = baseYaw;
        sentPitch = basePitch;
    }

    /**
     * Pins a silent aim at an angle and keeps it there until {@link #stopHold}, the cart explodes, or
     * five seconds pass.
     */
    public static void hold(float yaw, float pitch) {
        hold(yaw, pitch, false);
    }

    /**
     * Pins an aim at an angle and keeps it there until {@link #stopHold}, the cart explodes, or five
     * seconds pass. The held angle is followed even while you move your own mouse, which is the whole
     * point — a shot is never dragged off the cart by the camera. With {@code visibleAim} the camera
     * itself is steered there, easing in like a hand; without it the aim stays hidden on the movement
     * packets.
     */
    public static void hold(float yaw, float pitch, boolean visibleAim) {
        if (!visibleAim) {
            if (visible) {
                // A visible aim owns the camera; dropping its state must not hand the view back.
                visible = false;
                holdGlide = null;
                aimOnPlayer = false;
            }
            if (!holding) {
                holdTicks = 0;
            }
            holding = true;
            holdYaw = yaw;
            holdPitch = MathHelper.clamp(pitch, -90.0F, 90.0F);
            return;
        }

        boolean switched = !visible;
        boolean retarget = !holding || switched
                || Math.abs(MathHelper.wrapDegrees(yaw - holdYaw)) > 0.01F
                || Math.abs(pitch - holdPitch) > 0.01F;

        visible = true;
        holding = true;
        holdYaw = yaw;
        holdPitch = MathHelper.clamp(pitch, -90.0F, 90.0F);
        holdTicks = 0;

        ClientPlayerEntity player = MinecraftClient.getInstance().player;
        if (player == null) {
            return;
        }
        if (holdGlide == null) {
            // Start from the camera as it is now: the first visible step is a real turn from the
            // angle the player is actually looking at, not a snap from an old target.
            holdGlide = new ArcGlide(player.getYaw(), player.getPitch(),
                    ARRIVAL_ZONE, ACCELERATION, BRAKING);
            holdGlide.aim(holdYaw, holdPitch);
        } else if (retarget) {
            // A live cart moves a little: steer the same glide onto its new angle instead of
            // restarting the turn and losing the easing.
            holdGlide.aim(holdYaw, holdPitch);
        }
    }

    /** Releases a held aim. The next movement packet carries your own view again. */
    public static void stopHold() {
        holding = false;
        holdGlide = null;
        holdTicks = 0;
    }

    /**
     * Puts an angle on the player for {@code ticks} ticks, for the interaction that follows it. The
     * interaction packet carries this rotation, and the camera is handed back before anything is drawn
     * in silent mode; with {@code visibleAim} the camera really snaps onto the face and stays there.
     */
    public static void aimForClick(float yaw, float pitch, int ticks) {
        aimForClick(yaw, pitch, ticks, false);
    }

    /** Visible variant: the click angle is put on the camera and never taken back. */
    public static void aimForClick(float yaw, float pitch, int ticks, boolean visibleAim) {
        ClientPlayerEntity player = MinecraftClient.getInstance().player;
        if (player == null) {
            return;
        }
        if (visibleAim != visible) {
            // No hand-back across channels: a visible click leaves the camera on the face, a silent
            // one never moved it.
            aimOnPlayer = false;
            active = false;
            glide = null;
            holding = false;
            holdGlide = null;
            holdTicks = 0;
        }
        visible = visibleAim;
        clickYaw = yaw;
        clickPitch = MathHelper.clamp(pitch, -90.0F, 90.0F);
        // One extra tick: the end of this tick takes one back, so the window still covers the tick the
        // interaction is made in and the movement packet that follows it.
        clickTicks = Math.max(1, ticks) + 1;
        if (visible) {
            applyVisible(player, clickYaw, clickPitch);
        } else {
            applyAim(player, clickYaw, clickPitch);
        }
    }

    /**
     * Start of every client tick, before the player is ticked: takes the view exactly as it stands,
     * then writes the aim onto the player so the tick's own movement packet carries it. Silent mode
     * takes the aim back at {@link #onTickEnd}; a visible aim stays on the camera.
     */
    public static void onStartTick() {
        ClientPlayerEntity player = MinecraftClient.getInstance().player;
        if (player == null) {
            finish();
            return;
        }
        cameraYaw = player.getYaw();
        cameraPitch = player.getPitch();
        aimOnPlayer = false;

        if (visible) {
            tickVisible(player);
            return;
        }

        if (active && glide != null) {
            if (!glide.isArrived()) {
                glide.advance(maxStep);
                syncWire(!glide.isArrived());
            }
            applyAim(player, wireYaw, wirePitch);
        }

        if (holding && (glide == null || glide.isArrived())) {
            if (++holdTicks > HOLD_TICKS) {
                // The cart never went up: drop the aim rather than steer the server forever.
                holding = false;
            } else {
                applyAim(player, holdYaw, holdPitch);
            }
        }

        if (clickTicks > 0) {
            applyAim(player, clickYaw, clickPitch);
        }
    }

    /**
     * One tick of a visible aim. There is no hand-back: whichever claim owns the camera (a click
     * angle, a held cart, or a shot glide) is written to it and left on screen.
     */
    private static void tickVisible(ClientPlayerEntity player) {
        // Advance every claim that has not arrived, even while a click owns the camera: the shot
        // glide is on a clock, and it must not fall behind the build just because a placement is
        // holding the view for a couple of ticks.
        if (active && glide != null && !glide.isArrived()) {
            glide.advance(maxStep);
        }
        if (holding && holdGlide != null && !holdGlide.isArrived()) {
            holdGlide.advance(LEGIT_HOLD_SPEED);
        }

        // A click angle is exact and owns the camera for the ticks the interaction needs.
        if (clickTicks > 0) {
            applyVisible(player, clickYaw, clickPitch);
            return;
        }
        // A hold is a camera that stays on the cart: it eases back every tick, even if the mouse moved.
        if (holding && holdGlide != null) {
            applyVisible(player, holdGlide.yaw(), holdGlide.pitch());
            return;
        }
        // A pre-aim glide: the camera visibly sweeps onto the shot angle over the build.
        if (active && glide != null) {
            applyVisible(player, glide.yaw(), glide.pitch());
        }
    }

    /**
     * Called from the mixin at the head of the client's movement-packet builder, after the tick's
     * input and immediately before the packet is written. Re-applying the aim here keeps the
     * movement rotation identical to the rotation an interaction packet sent earlier in the tick
     * carried, even if the mouse moved in between. This is the pair Grim's BadPacketsJ compares.
     */
    public static void beforeMovementPacket() {
        ClientPlayerEntity player = MinecraftClient.getInstance().player;
        if (player == null) {
            return;
        }
        if (visible) {
            // The camera is real and the click that opened this window is real too. Re-applying the
            // exact click angle keeps the use and the movement packet on one rotation, as a hand
            // that clicked without moving the mouse would.
            if (clickTicks > 0) {
                applyVisible(player, clickYaw, clickPitch);
            }
            return;
        }
        if (clickTicks > 0) {
            applyAim(player, clickYaw, clickPitch);
        } else if (holding && (glide == null || glide.isArrived())) {
            applyAim(player, holdYaw, holdPitch);
        } else if (active && glide != null) {
            applyAim(player, wireYaw, wirePitch);
        }
    }

    /**
     * End of every client tick, after the player has been ticked and its movement packet sent: takes
     * the aim back off the player. Mouse movement made during the tick is kept — it was added on top
     * of the aim — so the view the game draws is the one you moved it to, never the aim.
     */
    public static void onTickEnd() {
        ClientPlayerEntity player = MinecraftClient.getInstance().player;
        if (player == null) {
            finish();
            return;
        }
        if (clickTicks > 0) {
            clickTicks--;
        }
        if (visible) {
            // Legit: the camera keeps the aim; there is nothing hidden to hand back.
            aimOnPlayer = false;
            return;
        }
        restoreView();
    }

    /**
     * Whether the current aim has reached the angle it was given. A shot waits on this so the last
     * rotation the server sees before the bolt is a normal mouse step, not the full turn.
     */
    public static boolean isGlideArrived() {
        if (visible) {
            return isAimSettled();
        }
        return active && glide != null && glide.isArrived();
    }

    /**
     * Whether the visible camera is on the angle the current aim is for. Silent aims are always
     * settled: their click packet carries the exact angle, so nothing has to wait for a camera.
     */
    public static boolean isAimSettled() {
        if (!visible) {
            return true;
        }
        ClientPlayerEntity player = MinecraftClient.getInstance().player;
        if (player == null) {
            return true;
        }
        float targetYaw;
        float targetPitch;
        if (clickTicks > 0) {
            targetYaw = clickYaw;
            targetPitch = clickPitch;
        } else if (holding) {
            targetYaw = holdYaw;
            targetPitch = holdPitch;
        } else if (active && glide != null) {
            targetYaw = glide.yaw();
            targetPitch = glide.pitch();
        } else {
            return true;
        }
        float deltaYaw = MathHelper.wrapDegrees(targetYaw - player.getYaw());
        float deltaPitch = targetPitch - player.getPitch();
        return Math.hypot(deltaYaw, deltaPitch) <= AIM_SETTLED_DEGREES;
    }

    /** Whether the camera is already on the given angle, within the settled tolerance. */
    public static boolean isAimSettled(float yaw, float pitch) {
        ClientPlayerEntity player = MinecraftClient.getInstance().player;
        if (player == null) {
            return true;
        }
        float deltaYaw = MathHelper.wrapDegrees(yaw - player.getYaw());
        float deltaPitch = pitch - player.getPitch();
        return Math.hypot(deltaYaw, deltaPitch) <= AIM_SETTLED_DEGREES;
    }

    /** Whether a glide is currently in flight, arrived or not. */
    public static boolean isGliding() {
        if (visible) {
            return active || holding;
        }
        return active && glide != null;
    }

    /** Closes an open aim window early. */
    public static void cancel() {
        if (active || holding || clickTicks > 0) {
            finish();
        }
    }

    /**
     * Puts an angle on the player for this tick only, remembering the view to hand back. The client's
     * own movement packet carries it: no rotation packet of this client's own ever goes out. The
     * last-angle tracker is deliberately left alone, or the movement packet would think the rotation
     * had already been sent and omit it, while a use-item packet (which carries its own yaw/pitch)
     * would still contain the aim — exactly the mismatch Grim's BadPacketsJ flags.
     */
    private static void applyAim(ClientPlayerEntity player, float yaw, float pitch) {
        // The angle goes out in the frame the view is already in, as the nearest equivalent yaw. A raw
        // -179 while the camera sits at +179 reads to the server as a 358 degree spin in one tick,
        // which is what the modulo-360 aim check is looking for.
        float sentYawValue = cameraYaw + MathHelper.wrapDegrees(yaw - cameraYaw);
        float sentPitchValue = MathHelper.clamp(pitch, -90.0F, 90.0F);
        player.setYaw(sentYawValue);
        player.setPitch(sentPitchValue);
        remember(sentYawValue, sentPitchValue);
        aimOnPlayer = true;
        aimYaw = sentYawValue;
        aimPitch = sentPitchValue;
    }

    /** Writes an aim onto the camera and leaves it there: the visible half of legit mode. */
    private static void applyVisible(ClientPlayerEntity player, float yaw, float pitch) {
        // Nearest equivalent yaw in the frame the camera is already in, so no wrap reads as a spin.
        player.setYaw(player.getYaw() + MathHelper.wrapDegrees(yaw - player.getYaw()));
        player.setPitch(MathHelper.clamp(pitch, -90.0F, 90.0F));
    }

    /** Hands the view back, keeping whatever the mouse did while the aim was on the player. */
    private static void restoreView() {
        ClientPlayerEntity player = MinecraftClient.getInstance().player;
        if (player == null || !aimOnPlayer) {
            return;
        }
        aimOnPlayer = false;
        float yaw = cameraYaw + MathHelper.wrapDegrees(player.getYaw() - aimYaw);
        float pitch = MathHelper.clamp(cameraPitch + (player.getPitch() - aimPitch), -90.0F, 90.0F);
        player.setYaw(yaw);
        player.setPitch(pitch);
        player.updateLastAngles();
    }

    private static void remember(float yaw, float pitch) {
        sentYaw = yaw;
        sentPitch = pitch;
    }

    /** Snaps the gliding aim onto the mouse grid, measured from the last angle the server received. */
    private static void syncWire(boolean widen) {
        float step = mouseStep();
        wireYaw = ArcGlide.lattice(sentYaw, glide.yaw(), step, widen);
        wirePitch = MathHelper.clamp(ArcGlide.lattice(sentPitch, glide.pitch(), step, widen), -90.0F, 90.0F);
    }

    /** The angle one raw mouse count turns the camera by, taken from the sensitivity slider. */
    public static float mouseStep() {
        MinecraftClient client = MinecraftClient.getInstance();
        double sensitivity = client.options == null ? 0.5 : client.options.getMouseSensitivity().getValue();
        double factor = sensitivity * 0.6 + 0.2;
        return (float) Math.max(MIN_MOUSE_STEP, factor * factor * factor * 8.0 * 0.15);
    }

    private static void finish() {
        if (visible) {
            // A legit aim is already on the camera: leaving it there is the hand-back.
            aimOnPlayer = false;
        } else {
            restoreView();
        }
        active = false;
        visible = false;
        glide = null;
        holding = false;
        holdGlide = null;
        holdTicks = 0;
        clickTicks = 0;
    }
}
