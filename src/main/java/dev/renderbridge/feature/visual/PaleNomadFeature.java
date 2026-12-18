package dev.renderbridge.feature.visual;

import com.mojang.authlib.GameProfile;
import dev.renderbridge.compat.CompatFacade;
import dev.renderbridge.config.BooleanSettingEntry;
import dev.renderbridge.config.NumberSettingEntry;
import dev.renderbridge.event.events.CameraUpdateListener;
import dev.renderbridge.event.events.PacketReceiveListener;
import dev.renderbridge.event.events.PacketSendListener;
import dev.renderbridge.event.events.PlayerInputListener;
import dev.renderbridge.feature.Feature;
import dev.renderbridge.feature.FeatureCategory;
import dev.renderbridge.util.MoveUtils;
import dev.renderbridge.util.ProtectedText;
import net.minecraft.client.network.OtherClientPlayerEntity;
import net.minecraft.client.option.Perspective;
import net.minecraft.entity.Entity;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.network.packet.s2c.play.GameJoinS2CPacket;
import net.minecraft.network.packet.s2c.play.PlayerRespawnS2CPacket;
import net.minecraft.util.PlayerInput;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

import java.util.UUID;

/**
 * Free Cam — the camera leaves the body and travels on its own.
 *
 * <p>A 1:1 port of Releon's own module, with every part of it read against this client's APIs:
 *
 * <ul>
 *   <li>The trip starts where the camera already is (a camera that does not exist yet falls back to
 *       the eye position), and every tick the <b>player's own WASD</b> is spent on the camera: the
 *       keys are read from {@link PlayerInputListener}'s record, the travel itself from
 *       {@link MoveUtils#calculateDirection(float, float, double)} — the same maths the rest of the
 *       client moves with — and the body is handed {@link PlayerInput#DEFAULT} back, so the player
 *       stands exactly where they were while the camera flies.</li>
 *   <li>The frame draws the camera between the previous tick and this one
 *       ({@link #interpolate(Vec3d, Vec3d, float)}), which is what keeps the flight smooth at any
 *       frame rate instead of stepping twenty times a second, and it forces the first-person
 *       perspective so the hand and the world are seen <i>from</i> the detached camera.</li>
 *   <li>A stand-in body is left behind: a {@link OtherClientPlayerEntity} copying the player's
 *       profile name, rotation, pose, health and inventory is spawned at the player's position, so
 *       the world still shows someone standing there. It is its own entity id, and it is removed
 *       when the module goes off, on respawn and on a new join.</li>
 *   <li>{@code Freeze} stops every outgoing {@link PlayerMoveC2SPacket}, so the server keeps the
 *       player where they were; the position updates are otherwise untouched.</li>
 *   <li>While the camera is away {@link CompatFacade#detachedView} is set, which is what the
 *       chunk-occlusion mixins read: the advanced culling pass is built around the player's own
 *       body and would hide the very sections the camera is looking at.</li>
 * </ul>
 *
 * <p>The module turns itself off on a respawn or a new join — the port's own rule — because the
 * stand-in and the coordinates belong to the world they were created in.
 */
public final class PaleNomadFeature extends Feature
        implements CameraUpdateListener, PlayerInputListener, PacketSendListener, PacketReceiveListener {

    /** The stand-in's entity id: a fixed, impossible id, so stray copies are recognisable. */
    private static final int STAND_IN_ID = -81374659;

    private final NumberSettingEntry speed = new NumberSettingEntry(
            // "Speed"
            ProtectedText.fromInts(new int[]{0x4D, 0x67, 0x69, 0x60, 0x66}), 0.5D, 5.0D, 2.0D, 0.1D);
    private final BooleanSettingEntry freeze = new BooleanSettingEntry(
            // "Freeze"
            ProtectedText.fromInts(new int[]{0x58, 0x65, 0x69, 0x60, 0x78, 0x5E}), false);

    private Vec3d pos;
    private Vec3d prevPos;
    private OtherClientPlayerEntity standIn;

    public PaleNomadFeature() {
        super(
                // "Free Cam"
                ProtectedText.fromInts(new int[]{0x58, 0x65, 0x69, 0x60, 0x22, 0x78, 0x51, 0x44}),
                // "Detached free camera."
                ProtectedText.fromInts(new int[]{0x5A, 0x72, 0x78, 0x64, 0x61, 0x53, 0x55, 0x4D, 0x06, 0x39, 0x26, 0x28, 0x2F,
                        0x63, 0x1B, 0x10, 0x03, 0x02, 0xEE, 0xF4, 0xBC}),
                -1,
                FeatureCategory.VISUAL
        );
        speed.setDescription("Set how fast the free camera moves.");
        freeze.setDescription("Keep the player in place while moving the free camera.");
        addSettings(speed, freeze);
    }

    @Override
    public void onEnable() {
        seed();
        spawnStandIn();
        CompatFacade.detachedView = true;
        eventBus.add(CameraUpdateListener.class, this);
        eventBus.add(PlayerInputListener.class, this);
        eventBus.add(PacketSendListener.class, this);
        eventBus.add(PacketReceiveListener.class, this);
        super.onEnable();
    }

    @Override
    public void onDisable() {
        eventBus.remove(CameraUpdateListener.class, this);
        eventBus.remove(PlayerInputListener.class, this);
        eventBus.remove(PacketSendListener.class, this);
        eventBus.remove(PacketReceiveListener.class, this);
        CompatFacade.detachedView = false;
        removeStandIn();
        pos = null;
        prevPos = null;
        super.onDisable();
    }

    @Override
    public void onPlayerInput(PlayerInputEvent event) {
        if (pos == null) {
            seed();
        }
        PlayerInput input = event.getInput() == null ? PlayerInput.DEFAULT : event.getInput();
        float forward = (input.forward() ? 1.0F : 0.0F) - (input.backward() ? 1.0F : 0.0F);
        float sideways = (input.left() ? 1.0F : 0.0F) - (input.right() ? 1.0F : 0.0F);
        double movementSpeed = speed.getValue();
        double[] motion = MoveUtils.calculateDirection(forward, sideways, movementSpeed);

        prevPos = pos;
        pos = pos.add(motion[0], verticalStep(input.jump(), input.sneak(), movementSpeed), motion[1]);
        // The body is given nothing: the keys were spent on the camera.
        event.setInput(PlayerInput.DEFAULT);
    }

    @Override
    public void onCameraUpdate(CameraUpdateEvent event) {
        if (!isFinite(prevPos) || !isFinite(pos)) {
            Vec3d fallback = isFinite(event.getX(), event.getY(), event.getZ())
                    ? new Vec3d(event.getX(), event.getY(), event.getZ())
                    : mc.player != null ? mc.player.getEyePos() : Vec3d.ZERO;
            prevPos = fallback;
            pos = fallback;
        }
        if (isFinite(pos)) {
            float progress = mc.getRenderTickCounter() == null
                    ? 1.0F
                    : mc.getRenderTickCounter().getTickProgress(false);
            Vec3d drawn = interpolate(prevPos, pos, progress);
            event.setX(drawn.x);
            event.setY(drawn.y);
            event.setZ(drawn.z);
        }
        if (mc.options != null) {
            mc.options.setPerspective(Perspective.FIRST_PERSON);
        }
    }

    @Override
    public void onPacketSend(PacketSendEvent event) {
        if (freeze.getValue() && event.packet instanceof PlayerMoveC2SPacket) {
            event.cancel();
        }
    }

    @Override
    public void onPacketReceive(PacketReceiveEvent event) {
        if (event.packet instanceof PlayerRespawnS2CPacket || event.packet instanceof GameJoinS2CPacket) {
            setEnabled(false);
        }
    }

    /**
     * The camera's rise or sink for one tick.
     *
     * <p>Jump takes it up by one tick's travel, sneak takes it down by the same, and holding both is
     * treated as holding neither — a finger on two keys is not a request for a third action.
     */
    static double verticalStep(boolean up, boolean down, double speed) {
        return up == down ? 0.0D : up ? speed : -speed;
    }

    /**
     * Where a frame draws the camera: the previous tick's position eased into the current one by how
     * far through the tick the frame is. Clamped, so a paused or over-run frame cannot overshoot it.
     */
    static Vec3d interpolate(Vec3d previous, Vec3d current, float progress) {
        return previous.lerp(current, MathHelper.clamp(progress, 0.0F, 1.0F));
    }

    /** Starts the trip where the camera already is. */
    private void seed() {
        Vec3d camera = mc.gameRenderer != null && mc.gameRenderer.getCamera() != null
                ? mc.gameRenderer.getCamera().getCameraPos()
                : mc.player != null ? mc.player.getEyePos() : Vec3d.ZERO;
        prevPos = pos = isFinite(camera) ? camera : Vec3d.ZERO;
    }

    /**
     * Leaves a body behind, copying everything a viewer can see of the player.
     *
     * <p>The profile is deliberately <i>not</i> the player's own uuid: an entity added under a uuid
     * the world already holds is a duplicate, and the copy only needs the name to read as the person
     * who stood there.
     */
    private void spawnStandIn() {
        if (mc.player == null || mc.world == null) {
            return;
        }
        removeStandIn();
        GameProfile profile = new GameProfile(UUID.randomUUID(), mc.player.getGameProfile().name());
        OtherClientPlayerEntity body = new OtherClientPlayerEntity(mc.world, profile);
        body.setId(STAND_IN_ID);
        body.copyPositionAndRotation(mc.player);
        body.setHeadYaw(mc.player.getHeadYaw());
        body.setSprinting(mc.player.isSprinting());
        body.setSneaking(mc.player.isSneaking());
        body.setPose(mc.player.getPose());
        body.setHealth(mc.player.getHealth());
        body.setAbsorptionAmount(mc.player.getAbsorptionAmount());
        for (int slot = 0; slot < mc.player.getInventory().size(); slot++) {
            body.getInventory().setStack(slot, mc.player.getInventory().getStack(slot).copy());
        }
        body.getInventory().setSelectedSlot(mc.player.getInventory().getSelectedSlot());
        mc.world.addEntity(body);
        standIn = body;
    }

    private void removeStandIn() {
        if (mc.world != null) {
            mc.world.removeEntity(STAND_IN_ID, Entity.RemovalReason.DISCARDED);
            if (standIn != null && standIn.getId() != STAND_IN_ID) {
                mc.world.removeEntity(standIn.getId(), Entity.RemovalReason.DISCARDED);
            }
        }
        if (standIn != null) {
            standIn.discard();
        }
        standIn = null;
    }

    private static boolean isFinite(Vec3d vec) {
        return isFinite(vec.x, vec.y, vec.z);
    }

    private static boolean isFinite(double x, double y, double z) {
        return Double.isFinite(x) && Double.isFinite(y) && Double.isFinite(z);
    }
}
