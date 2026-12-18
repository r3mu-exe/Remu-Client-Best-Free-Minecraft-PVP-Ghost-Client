package dev.renderbridge.feature.attack.quell;

import dev.renderbridge.engine.DynamicLightingEngine;
import dev.renderbridge.event.events.AttackListener;
import dev.renderbridge.event.events.MouseUpdateListener;
import dev.renderbridge.event.events.MovementPacketListener;
import dev.renderbridge.event.events.PacketReceiveListener;
import dev.renderbridge.event.events.PacketSendListener;
import dev.renderbridge.event.events.PlayerTickListener;
import dev.renderbridge.event.events.TickListener;
import dev.renderbridge.event.events.HudListener;
import dev.renderbridge.event.events.PlayerInputListener;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.Entity;

/**
 * Feeds the ported family from this client's own events.
 *
 * <p>The source client dispatches from its mixins; this one already has the hooks, so the bridge is
 * the whole difference. Each method below is one call site of the source, and {@link QuellRuntime}
 * owns what the call means - this class only decides <i>when</i>, never <i>what</i>.
 *
 * <p>The two angle writes need a word. Visible aim is applied by adding the manager's own pixel
 * delta to the frame's look, exactly as the source's mouse hook does, and a movement packet's angle
 * is written at the head of {@code sendMovementPackets} and put back at its return, so a silent
 * rotation reaches the server and never the camera. Both are the shape this client's own rotation
 * modules already use.
 */
public final class QuellBridge implements TickListener, PlayerTickListener, AttackListener,
        MouseUpdateListener, PacketSendListener, PacketReceiveListener, MovementPacketListener,
        HudListener, PlayerInputListener, dev.renderbridge.event.events.ItemUseListener {

    /** One hotbar key per slot; the input phase walks them the way the game's own loop does. */
    private static final int HOTBAR_KEYS = 9;

    private static QuellBridge installed;
    private static float parkedYaw;
    private static float parkedPitch;
    private static boolean anglesParked;
    private Object trackedWorld;

    private QuellBridge() {
    }

    public static void install() {
        if (installed != null) return;
        QuellBridge bridge = new QuellBridge();
        var bus = DynamicLightingEngine.INSTANCE.eventBus;
        bus.add(TickListener.class, bridge);
        bus.add(PlayerTickListener.class, bridge);
        bus.add(AttackListener.class, bridge);
        bus.add(MouseUpdateListener.class, bridge);
        bus.add(PacketSendListener.class, bridge);
        bus.add(PacketReceiveListener.class, bridge);
        bus.add(MovementPacketListener.class, bridge);
        bus.add(HudListener.class, bridge);
        bus.add(PlayerInputListener.class, bridge);
        bus.add(dev.renderbridge.event.events.ItemUseListener.class, bridge);
        installed = bridge;
    }

    /**
     * The head of the game's tick, which is the one point ahead of {@code handleInputEvents}: the
     * key phases are answered here so a module's extra click is queued before the game reads the
     * key it belongs to.
     */
    @Override
    public void onTick() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || client.world == null) return;
        if (trackedWorld != client.world) {
            trackedWorld = client.world;
            new dev.renderbridge.feature.attack.quell.event.lifecycle.WorldTickContextEvent().post();
        }
        QuellRuntime.fire(QuellRuntime.TICK);
        QuellRuntime.fire(QuellRuntime.INPUT_PRE);
        QuellRuntime.fire(QuellRuntime.INPUT_CYCLE);
        for (int slot = 0; slot < HOTBAR_KEYS; slot++) {
            QuellRuntime.fire(QuellRuntime.HOTBAR);
        }
        QuellRuntime.fire(QuellRuntime.ATTACK_KEY);
        QuellRuntime.fire(QuellRuntime.USE_KEY);
        dev.renderbridge.feature.attack.quell.keyboard.KeybindingEvents.onSwapHands();
    }

    @Override
    public void onRenderHud(HudListener.HudEvent event) {
        new dev.renderbridge.feature.attack.quell.event.render.HudRenderEvent().post();
    }

    @Override
    public void onPlayerInput(PlayerInputListener.PlayerInputEvent event) {
        if (event.getInput() == null) return;
        var input = new dev.renderbridge.feature.attack.quell.event.input.PlayerInputEvent(event.getInput());
        input.post();
        event.setInput(input.toInput());
    }

    @Override
    public void onItemUse(dev.renderbridge.event.events.ItemUseListener.ItemUseEvent event) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null) return;
        var use = new dev.renderbridge.feature.attack.quell.event.interaction.ItemUseEvent.Pre(
                client.player, net.minecraft.util.Hand.MAIN_HAND, client.player.getMainHandStack(), client.crosshairTarget);
        use.post();
        if (use.isCancelled()) event.cancel();
    }

    /**
     * The player's own tick, which the game runs after the input pass and before the movement
     * packet: the input post phase belongs here, because a slot restored after the interaction it
     * served must still travel in the same tick's packet.
     */
    @Override
    public void onPlayerTick() {
        MinecraftClient client = MinecraftClient.getInstance();
        ClientPlayerEntity player = client.player;
        if (player == null || client.world == null) return;
        QuellRuntime.fire(QuellRuntime.INPUT_POST);
        if (player.isUsingItem()) {
            QuellRuntime.fire(QuellRuntime.ITEM_USE, player, player.getActiveItem(), player.getItemUseTimeLeft());
        }
    }

    /** A hit that names its target is the only one the family has anything to say about. */
    @Override
    public void onAttack(AttackListener.AttackEvent event) {
        Entity target = event.getTarget();
        if (target == null) return;
        ClientPlayerEntity player = MinecraftClient.getInstance().player;
        if (player == null) return;
        QuellRuntime.fire(QuellRuntime.ATTACK_PRE, player, target);
        QuellRuntime.fire(QuellRuntime.ATTACK_POST, player, target);
    }

    /**
     * The mouse's own tick, which the game runs once per frame before the world is drawn. The look
     * delta the manager hands back is added to the frame here, so a visible aim lands in the same
     * frame the player's hand moved in.
     */
    @Override
    public void onMouseUpdate() {
        MinecraftClient client = MinecraftClient.getInstance();
        ClientPlayerEntity player = client.player;
        if (player == null || client.world == null) return;
        Object moved = QuellRuntime.fire(QuellRuntime.MOUSE_PRE, 0.0D, 0.0D);
        if (client.currentScreen == null && moved instanceof double[] delta
                && (delta[0] != 0.0D || delta[1] != 0.0D)) {
            double scale = lookScale(client);
            player.changeLookDirection(delta[0] * scale, delta[1] * scale);
        }
        QuellRuntime.fire(QuellRuntime.MOUSE_POST, 0.0D, 0.0D);
    }

    /** The game's own pixel-to-angle factor, read where the mouse reads it. */
    private static double lookScale(MinecraftClient client) {
        double sensitivity = client.options.getMouseSensitivity().getValue() * 0.6D + 0.2D;
        return sensitivity * sensitivity * sensitivity * 8.0D;
    }

    @Override
    public void onPacketSend(PacketSendListener.PacketSendEvent event) {
        if (event.isCancelled() || event.packet == null) return;
        QuellRuntime.fire(QuellRuntime.PACKET_SEND, event.packet);
    }

    @Override
    public void onPacketReceive(PacketReceiveListener.PacketReceiveEvent event) {
        if (event.isCancelled() || event.packet == null) return;
        if (Boolean.TRUE.equals(QuellRuntime.fire(QuellRuntime.PACKET_RECEIVE, event.packet))) {
            event.cancel();
        }
    }

    /** Writes a packet-only rotation just before the packet is built from the player's angles. */
    @Override
    public void onSendMovementPackets() {
        ClientPlayerEntity player = MinecraftClient.getInstance().player;
        if (player == null) return;
        float yaw = player.getYaw();
        float pitch = player.getPitch();
        Object result = QuellRuntime.fire(QuellRuntime.MOVE_PRE, yaw, pitch);
        float[] angles = result instanceof float[] eventAngles
                ? eventAngles : new float[]{yaw, pitch};
        angles = QuellRuntime.rotations.packetRotation(angles[0], angles[1]);
        if (angles[0] == yaw && angles[1] == pitch) return;
        parkedYaw = yaw;
        parkedPitch = pitch;
        anglesParked = true;
        player.setYaw(angles[0]);
        player.setPitch(angles[1]);
    }

    /** Puts the camera's own angle back, after the packet that carried the rotation is gone. */
    @Override
    public void onSendMovementPacketsEnd() {
        ClientPlayerEntity player = MinecraftClient.getInstance().player;
        if (player == null) return;
        QuellRuntime.fire(QuellRuntime.MOVE_POST);
        if (!anglesParked) return;
        anglesParked = false;
        player.setYaw(parkedYaw);
        player.setPitch(parkedPitch);
    }
}
