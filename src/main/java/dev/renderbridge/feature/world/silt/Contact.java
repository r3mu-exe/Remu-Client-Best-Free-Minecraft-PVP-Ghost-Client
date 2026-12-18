package dev.renderbridge.feature.world.silt;

import net.minecraft.client.MinecraftClient;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.Vec3d;

/**
 * The one way the modules click.
 *
 * <p>A click is a packet built by the module, never a synthetic mouse press: a placement names the
 * exact block and face the module computed, and a use names the hand. Every click first pins a short
 * aim window on the player, so the interaction packet and the movement packet of the same tick carry
 * exactly the same rotation — the pair Grim's BadPacketsJ compares.
 *
 * <p>Nothing is clicked in the end phase. An interaction sent after the tick's movement packet,
 * before the client's tick-end packet, is exactly the order Grim's PacketOrderO reports; the whole
 * tick's aim and every interaction therefore belong to the start phase, before the player moves.
 *
 * <p>In silent mode the aim lives on the movement packet only and the camera is handed back before
 * anything is drawn. In legit mode the camera itself is put on the face and left there.
 */
public final class Contact {
    /** Ticks the aim is pinned for the interaction and the movement packet that follows it. */
    private static final int CLICK_AIM_TICKS = 2;
    /** Placements made so far, so no two of them use the same rotation delta. */
    private static int placements;
    /** Client ticks counted here, so a click and a slot change can never share one. */
    private static int tick;
    private static int lastClickTick = -1;

    private Contact() {
    }

    /**
     * Places a block at {@code hit} with the camera visibly put on the face first. This is the legit
     * placement: the turn is on screen and stays there, so nothing about the click is hidden.
     */
    public static boolean placeVisible(BlockHitResult hit, Hand hand) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (hit == null || mc.player == null || mc.interactionManager == null || !canInteract()) {
            return false;
        }
        pointAt(mc, aimPoint(hit), true);
        return FaceResolver.interact(hit, hand);
    }

    /**
     * Places a block without the camera: the block goes exactly where the module computed it, and a
     * single aim window points the server at the face when your own view is somewhere else. The
     * camera is never moved and never read, so a sudden turn mid-run cannot stop a step.
     */
    public static boolean placeSilently(BlockHitResult hit, Hand hand) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (hit == null || mc.player == null || mc.interactionManager == null || !canInteract()) {
            return false;
        }
        pointAt(mc, aimPoint(hit), false);
        return FaceResolver.interact(hit, hand);
    }

    /**
     * Pins the interaction's angle for the tick and the movement packet that follows it. The angle
     * is nudged by a slightly different mouse-grid amount per placement: Grim's DuplicateRotPlace
     * compares the rotation DELTA of one placement with the last one and flags a pair that matches
     * to within 0.0001 degrees, and two clicks on the same face would otherwise repeat a delta.
     */
    private static void pointAt(MinecraftClient mc, Vec3d face, boolean visible) {
        Arc.Angles aim = Arc.look(mc.player.getEyePos(), face);
        placements++;
        float step = Arc.mouseStep();
        float wobble = step * (1 + placements % 3) * (placements % 2 == 0 ? -1.0F : 1.0F);
        Arc.aimForClick(aim.yaw() + wobble, aim.pitch() + wobble * 0.5F, CLICK_AIM_TICKS, visible);
        lastClickTick = tick;
    }

    /** One tick of this helper's own clock, called before the modules run. */
    public static void onTick() {
        tick++;
    }

    /**
     * Whether an interaction was already made this tick. Grim reads a held-item change that arrives
     * while a right click is in flight as a conflicting-action order (PacketOrderE), so once this
     * client has clicked in a tick no slot may change in that same tick.
     */
    public static boolean clickedThisTick() {
        return lastClickTick >= 0 && lastClickTick == tick;
    }

    /**
     * Whether an interaction may go out on this tick.
     *
     * <p>This client's tick runs at the head of the client tick, but the game's own input handling
     * runs later in that same tick and sends {@code RELEASE_USE_ITEM} for any item use that is
     * ending now. A placement or use sent at the head of such a tick reaches the server before the
     * release inside one tick window, which Grim's PacketOrderI reports as an invalid release order
     * (and its MultiActionsE as a swing while using an item). Nothing is clicked while an item use
     * is still active, so the first use always follows the release by a whole tick.
     */
    public static boolean canInteract() {
        MinecraftClient mc = MinecraftClient.getInstance();
        return mc.player != null && !mc.player.isUsingItem() && !clickedThisTick();
    }

    /** Uses what is in {@code hand} — a crossbow shot — with no camera movement. */
    public static boolean use(Hand hand, Arc.Angles aim) {
        return use(hand, aim, false);
    }

    /** Uses what is in {@code hand}; a visible aim puts the camera itself on the shot angle. */
    public static boolean use(Hand hand, Arc.Angles aim, boolean visible) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null || mc.interactionManager == null || !canInteract()) {
            return false;
        }
        // Even a use with no angle of its own is pinned to the rotation it is sent with. Without
        // this, mouse movement during the tick changes the movement packet's rotation while the
        // use packet keeps the old one — exactly the mismatch BadPacketsJ reports.
        Arc.Angles pinned = aim != null
                ? aim
                : new Arc.Angles(mc.player.getYaw(), mc.player.getPitch());
        Arc.aimForClick(pinned.yaw(), pinned.pitch(), CLICK_AIM_TICKS, visible);
        // Stamped like a placement: the action is an interaction, so no slot may change this tick.
        lastClickTick = tick;
        ActionResult result = mc.interactionManager.interactItem(mc.player, hand);
        if (result instanceof ActionResult.Success success
                && success.swingSource() == ActionResult.SwingSource.CLIENT) {
            mc.player.swingHand(hand);
        }
        return result.isAccepted();
    }

    /**
     * The point a click addresses: the exact spot on the block that was hit, so the aim and the
     * interaction vector agree with the surface the server will resolve.
     */
    public static Vec3d aimPoint(BlockHitResult hit) {
        return hit.getPos();
    }
}
