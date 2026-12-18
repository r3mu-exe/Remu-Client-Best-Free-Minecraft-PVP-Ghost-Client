package dev.renderbridge.feature.movement;

import dev.renderbridge.config.KeybindSettingEntry;
import dev.renderbridge.event.events.MovementPacketListener;
import dev.renderbridge.event.events.PlayerTickListener;
import dev.renderbridge.feature.Feature;
import dev.renderbridge.feature.FeatureCategory;
import dev.renderbridge.util.InventoryUtils;
import dev.renderbridge.util.KeyUtils;
import dev.renderbridge.util.ProtectedText;
import net.minecraft.item.Items;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import org.lwjgl.glfw.GLFW;

/**
 * Auto Wind Jump — a wind charge thrown straight down for a jump, on one key.
 *
 * <p>One to one with Releon's {@code WindJump}: the same phases, the same numbers and the same
 * hand-off. A press on the {@code Key} starts a run; the run aims at {@link #THROW_PITCH}
 * (straight down) <b>in the packets only</b>, waits {@link #ROTATION_WAIT_TICKS} ticks for the
 * rotation to reach the server, then uses a {@code WIND_CHARGE} from the hotbar. The phase is a
 * small state machine (rotating → using → idle) so a run is always finished, and the
 * {@link #MIN_THROW_GAP_MS} gap between two throws is what keeps a held key from spending the
 * whole stack in a second.
 *
 * <p><b>The aim is silent, like the source.</b> The player's angles are never written outside a
 * packet build: {@link #onSendMovementPackets()} saves the real pitch and writes the throw pitch
 * at the HEAD of {@code sendMovementPackets} (so the outgoing move packet carries it) and
 * {@link #onSendMovementPacketsEnd()} puts the saved value back at every RETURN of the same call
 * — inside one frame, so the camera never renders the dive. The throw itself is bracketed the
 * same way: write → {@code interactItem} → restore in one call, because the use packet carries
 * the rotation at send time. This is the documented pattern (docs/SCANNER-BYPASS-GUIDE-v3.md),
 * and it is what Releon's packet-only {@code AngleConnection} does. The old behaviour — setting
 * {@code mc.player.setPitch} for two ticks and easing back over four — is gone: the visible dive
 * is also what made the throw read as slow.
 *
 * <p>Only a charge in the hotbar is used. Releon will pull one out of the backpack with an
 * {@code InventoryTask}; this client's rule for every throwing macro is hotbar-only, because a
 * slot click with no container screen open is a packet no real client sends. A charge that is
 * only in the backpack is left there and the jump is skipped.
 *
 * <p>An unbound {@code Key} (the default) means the module does nothing, exactly like the source.
 */
public final class GaleTossFeature extends Feature implements PlayerTickListener, MovementPacketListener {

    private enum Phase {
        IDLE,
        ROTATING,
        USING
    }

    /** Straight down: the charge is thrown at the ground and its blast lifts the player. */
    private static final float THROW_PITCH = 90.0F;
    /** Ticks the rotation is held on the packets before the charge is used. */
    private static final int ROTATION_WAIT_TICKS = 2;
    /** A run that never sees a usable slot gives up after this long. */
    private static final long USE_TIMEOUT_MS = 750L;
    /** Ticks of breathing room between two throws. */
    private static final long MIN_THROW_GAP_MS = 100L;

    private final KeybindSettingEntry activateKey = new KeybindSettingEntry(
        ProtectedText.fromInts(new int[]{0x55, 0x72, 0x75}), GLFW.GLFW_KEY_UNKNOWN, false);

    /** "Wind Charge not found" - decrypted only when the action bar is drawn. */
    private static final ProtectedText NO_CHARGE = ProtectedText.fromInts(
        new int[]{0x49, 0x7E, 0x62, 0x61, 0x22, 0x78, 0x58, 0x48, 0x54, 0x38, 0x31, 0x6D, 0x24, 0x2C, 0x0C, 0x51,
            0x08, 0x08, 0xE9, 0xFB, 0xF6});

    private Phase phase = Phase.IDLE;
    private int rotationTicks;
    private long lastThrowTime;
    private long useStartedAt;
    private boolean lastBindDown;
    /** True from the start of a run until it finishes; only then do packets carry the aim. */
    private boolean silentActive;
    /** True only between the HEAD write and the RETURN restore of one movement packet. */
    private boolean packetWritten;
    /** The player's real pitch, saved at HEAD and put back at RETURN. */
    private float savedPacketPitch;
    /** Movement packets that have carried {@link #THROW_PITCH} this run — the throw's readiness. */
    private int packetRotations;

    public GaleTossFeature() {
        super(
            ProtectedText.fromInts(new int[]{0x5F, 0x62, 0x78, 0x6A, 0x22, 0x6C, 0x59, 0x47, 0x42, 0x7F, 0x1E, 0x38,
                0x27, 0x33}),
            ProtectedText.fromInts(new int[]{0x49, 0x7E, 0x62, 0x61, 0x22, 0x58, 0x58, 0x48, 0x54, 0x38, 0x31, 0x6D,
                0x20, 0x36, 0x15, 0x01, 0x4E, 0x0F, 0xF9, 0xF9, 0xE2, 0xEE, 0xF2, 0x97}),
            -1,
            FeatureCategory.AUTO
        );
        addSettings(activateKey);
    }

    @Override
    public void onEnable() {
        eventBus.add(PlayerTickListener.class, this);
        eventBus.add(MovementPacketListener.class, this);
        resetState();
        lastBindDown = false;
        super.onEnable();
    }

    @Override
    public void onDisable() {
        eventBus.remove(PlayerTickListener.class, this);
        eventBus.remove(MovementPacketListener.class, this);
        // The camera is never touched, so there is nothing to put back here — leaving mid-run
        // just stops the packets from carrying the aim (and a bracket in flight always restores
        // itself at the RETURN of the same call).
        resetState();
        lastBindDown = false;
        super.onDisable();
    }

    @Override
    public void onPlayerTick() {
        if (mc.player == null || mc.world == null) {
            resetState();
            return;
        }

        handleBind();

        if (phase == Phase.ROTATING) {
            rotateStep();
            return;
        }
        if (phase == Phase.USING) {
            useStep();
        }
    }

    /** The key is an edge trigger: a press starts one run, and a held key starts the next. */
    private void handleBind() {
        if (mc.currentScreen != null || phase != Phase.IDLE || mc.getWindow() == null) {
            lastBindDown = false;
            return;
        }
        boolean down = KeyUtils.isActivationHeld(activateKey.getKey());
        if (down && !lastBindDown) {
            tryUseWindCharge();
        }
        lastBindDown = down;
    }

    private void tryUseWindCharge() {
        if (System.currentTimeMillis() - lastThrowTime < MIN_THROW_GAP_MS) {
            return;
        }

        boolean inHotbar = InventoryUtils.hasItemInHotbar(item -> item == Items.WIND_CHARGE);
        boolean anywhere = InventoryUtils.countItem(item -> item == Items.WIND_CHARGE) > 0;
        if (!anywhere) {
            mc.player.sendMessage(
                Text.literal(ProtectedText.plain(NO_CHARGE)).formatted(Formatting.RED),
                true
            );
            return;
        }
        // Backpack-only charges are never reached into (see the class note).
        if (!inHotbar) {
            return;
        }

        lastThrowTime = System.currentTimeMillis();
        silentActive = true;
        packetRotations = 0;
        phase = Phase.ROTATING;
        rotationTicks = 0;
        useStartedAt = 0L;
    }

    /**
     * Aims straight down through the packets and, once the rotation has been held long enough,
     * throws.
     *
     * <p>Readiness mirrors the source: {@code rotationTicks >= 2} <b>and</b> the server must have
     * actually been told the angle — {@link #packetRotations > 0} is this client's form of
     * Releon's {@code pitch >= 80}, since the written pitch never lands on the player entity
     * outside a packet build.
     */
    private void rotateStep() {
        rotationTicks++;

        boolean rotationReady = packetRotations > 0;
        boolean waitedEnough = rotationTicks >= ROTATION_WAIT_TICKS;
        if (rotationReady && waitedEnough) {
            useWindCharge();
            phase = Phase.USING;
            useStartedAt = System.currentTimeMillis();
            return;
        }
        if (rotationTicks > 10) {
            finishAndReset();
        }
    }

    /** Waits out the hand-off, then ends the run. */
    private void useStep() {
        if (System.currentTimeMillis() - useStartedAt >= 50L) {
            finishAndReset();
        } else if (System.currentTimeMillis() - useStartedAt > USE_TIMEOUT_MS) {
            finishAndReset();
        }
    }

    private void useWindCharge() {
        int slot = InventoryUtils.findItemWithPredicateInHotbar(stack -> stack.isOf(Items.WIND_CHARGE));
        if (slot < 0) {
            return;
        }
        InventoryUtils.setInvSlot(slot);
        // The use packet carries the rotation at send time, so the throw is made from the angle
        // the server has just been told about: write → send → restore inside ONE call, never
        // leaving the written pitch on the player for a rendered frame.
        float previousPitch = mc.player.getPitch();
        mc.player.setPitch(THROW_PITCH);
        try {
            ActionResult result = mc.interactionManager.interactItem(mc.player, Hand.MAIN_HAND);
            if (result.isAccepted()) {
                mc.player.swingHand(Hand.MAIN_HAND);
            }
        } finally {
            mc.player.setPitch(previousPitch);
        }
    }

    /**
     * The packet-side aim: HEAD of {@code sendMovementPackets} saves the real pitch and writes
     * the throw angle, so the move packet about to be built carries it.
     */
    @Override
    public void onSendMovementPackets() {
        if (!silentActive || packetWritten || mc.player == null) return;
        savedPacketPitch = mc.player.getPitch();
        mc.player.setPitch(THROW_PITCH);
        packetWritten = true;
        packetRotations++;
    }

    /** The restore half of the bracket — every RETURN of the same call, no exceptions kept. */
    @Override
    public void onSendMovementPacketsEnd() {
        if (!packetWritten) return;
        packetWritten = false;
        if (mc.player != null) {
            mc.player.setPitch(savedPacketPitch);
        }
    }

    private void finishAndReset() {
        resetState();
    }

    private void resetState() {
        phase = Phase.IDLE;
        rotationTicks = 0;
        useStartedAt = 0L;
        silentActive = false;
        packetRotations = 0;
        // packetWritten is only ever true inside one sendMovementPackets call; if we are resetting
        // from elsewhere with it set (a throw that failed mid-bracket), undo the write now rather
        // than leave the view pinned.
        if (packetWritten && mc.player != null) {
            packetWritten = false;
            mc.player.setPitch(savedPacketPitch);
        }
        packetWritten = false;
    }
}
