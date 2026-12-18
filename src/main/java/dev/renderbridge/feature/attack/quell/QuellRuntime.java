package dev.renderbridge.feature.attack.quell;

import dev.renderbridge.compat.CompatFacade;
import dev.renderbridge.feature.attack.quell.event.EventBus;
import dev.renderbridge.feature.attack.quell.event.input.*;
import dev.renderbridge.feature.attack.quell.event.interaction.*;
import dev.renderbridge.feature.attack.quell.event.lifecycle.ClientTickEvent;
import dev.renderbridge.feature.attack.quell.event.movement.*;
import dev.renderbridge.feature.attack.quell.event.network.*;
import dev.renderbridge.feature.attack.quell.handlers.*;
import dev.renderbridge.feature.attack.quell.handlers.rotation.RotationManager;
import dev.renderbridge.feature.attack.quell.keyboard.KeybindingEvents;
import net.minecraft.entity.*;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.network.packet.Packet;

/**
 * The ported family's runtime: one event bus, the shared handlers, and the phase protocol a host
 * calls into.
 *
 * <p>The source client ships its own event bus and its own mixins; this client keeps Remu's
 * dispatcher and mixin set, so the ported modules are fed by {@link QuellBridge} - a core class
 * that listens to Remu's events and translates them into the phases below. A phase number is the
 * only thing that crosses that line, so the two halves cannot drift apart through a shared type.
 *
 * <p>Every phase is a call the source makes from a specific point in the game's own frame:
 *
 * <pre>
 *  0  client tick                    (before the game reads any input)
 *  1  input pre                      (handleInputEvents HEAD)
 *  2  input cycle begin
 *  3  hotbar key                     (once per slot, 0-8)
 *  4  attack key
 *  5  use key
 *  6  input post                     (handleInputEvents RETURN)
 *  7  mouse movement pre             (per frame, before the camera turns)
 *  8  mouse movement post            (per frame, after the camera turned)
 *  9  entity attack post
 * 10  rotation                       (render-time head/body angle)
 * 11  movement packet pre
 * 12  movement packet post
 * 13  packet send
 * 14  packet receive
 * 15  item usage tick
 * </pre>
 */
public final class QuellRuntime implements MinecraftAccess {
    public static final RotationManager rotations = new RotationManager();

    public static final int TICK = 0;
    public static final int INPUT_PRE = 1;
    public static final int INPUT_CYCLE = 2;
    public static final int HOTBAR = 3;
    public static final int ATTACK_KEY = 4;
    public static final int USE_KEY = 5;
    public static final int INPUT_POST = 6;
    public static final int MOUSE_PRE = 7;
    public static final int MOUSE_POST = 8;
    public static final int ATTACK_POST = 9;
    public static final int ROTATION = 10;
    public static final int MOVE_PRE = 11;
    public static final int MOVE_POST = 12;
    public static final int PACKET_SEND = 13;
    public static final int PACKET_RECEIVE = 14;
    public static final int ITEM_USE = 15;
    public static final int CROSSHAIR = 16;
    public static final int ATTEMPT = 17;
    public static final int HAND_USE = 18;
    public static final int ATTACK_PRE = 19;
    /** Echo's doItemUse return phase; required to confirm Classic Anchor placement. */
    public static final int HAND_USE_POST = 20;

    private static boolean installed;

    private QuellRuntime() {
    }

    public static synchronized void ensure() {
        if (installed) return;
        dev.renderbridge.feature.attack.quell.modules.internals.QuietTrack.install();
        EventBus.subscribe(rotations);
        EventBus.subscribe(new DeferredActionQueue());
        EventBus.subscribe(new AttackCooldownTracker());
        EventBus.subscribe(new LatencyTracker());
        EventBus.subscribe(new ServerFallDistanceTracker());
        CompatFacade.quellDispatch = (phase, values) -> dispatch(phase, values);
        QuellBridge.install();
        installed = true;
    }

    /** The one entry point a host uses: a phase number and the values that phase reads. */
    public static Object fire(int phase, Object... values) {
        return dispatch(phase, values);
    }

    private static Object dispatch(Integer phase, Object[] a) {
        switch (phase) {
            case CROSSHAIR -> {
                var event = new CrosshairTargetEvent((net.minecraft.util.hit.HitResult) a[0]);
                event.post();
                return event.target;
            }
            case ATTEMPT -> {
                var event = new AttackAttemptEvent();
                event.post();
                return event.isCancelled();
            }
            case HAND_USE -> {
                var event = new HandInteractEvent.Pre((PlayerEntity) a[0], (net.minecraft.util.Hand) a[1]);
                event.post();
                return event.isCancelled();
            }
            case TICK -> new ClientTickEvent().post();
            case INPUT_PRE -> new HandleInputEvent.Pre().post();
            case INPUT_CYCLE -> KeybindingEvents.beginInputCycle();
            case HOTBAR -> KeybindingEvents.onHotbarSlot();
            case ATTACK_KEY -> KeybindingEvents.onAttack();
            case USE_KEY -> KeybindingEvents.onUse();
            case INPUT_POST -> new HandleInputEvent.Post().post();
            case MOUSE_PRE -> {
                var e = new MouseMovementEvent.Pre((double) a[0], (double) a[1]);
                e.post();
                return new double[]{e.deltaX, e.deltaY};
            }
            case MOUSE_POST -> new MouseMovementEvent.Post((double) a[0], (double) a[1]).post();
            case ATTACK_POST -> new EntityAttackEvent.Post((PlayerEntity) a[0], (Entity) a[1]).post();
            case ATTACK_PRE -> new EntityAttackEvent.Pre((PlayerEntity) a[0], (Entity) a[1]).post();
            case HAND_USE_POST -> {
                if (CLIENT.player != null) {
                    new dev.renderbridge.feature.attack.quell.event.interaction.ItemUseEvent.Post(
                            CLIENT.player, net.minecraft.util.Hand.MAIN_HAND,
                            CLIENT.player.getMainHandStack(), CLIENT.crosshairTarget).post();
                }
            }
            case ROTATION -> {
                var e = RotationEvent.dispatch(RotationContext.values()[(int) a[0]], (float) a[1], (float) a[2], (float) a[3]);
                return new float[]{e.getYaw(), e.getPitch()};
            }
            case MOVE_PRE -> {
                var e = new MovementPacketEvent.Pre(CLIENT.player.getX(), CLIENT.player.getY(), CLIENT.player.getZ(),
                        CLIENT.player.isOnGround(), (float) a[0], (float) a[1]);
                e.post();
                return new float[]{(float) e.getYaw(), (float) e.getPitch()};
            }
            case MOVE_POST -> new MovementPacketEvent.Post(CLIENT.player.getX(), CLIENT.player.getY(), CLIENT.player.getZ(),
                    CLIENT.player.isOnGround(), CLIENT.player.getYaw(), CLIENT.player.getPitch()).post();
            case PACKET_SEND -> new PacketSendEvent((Packet<?>) a[0]).post();
            case PACKET_RECEIVE -> {
                var event = new PacketReceiveEvent((Packet<?>) a[0]);
                event.post();
                return event.isCancelled();
            }
            case ITEM_USE -> {
                var user = (LivingEntity) a[0];
                var stack = (ItemStack) a[1];
                int ticks = (int) a[2];
                new ItemUsageTickEvent(user, stack, ticks,
                        dev.renderbridge.feature.attack.quell.utils.targeting.AttackQueries
                                .findKineticWeaponTargets(user, stack, ticks)).post();
            }
            default -> {
                return null;
            }
        }
        return null;
    }
}
