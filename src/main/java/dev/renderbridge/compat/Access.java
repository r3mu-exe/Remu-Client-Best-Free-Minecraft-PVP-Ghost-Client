package dev.renderbridge.compat;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.Mouse;
import net.minecraft.client.gl.ShaderLoader;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.input.MouseInput;
import net.minecraft.client.input.Input;
import net.minecraft.util.math.Vec2f;
import net.minecraft.client.network.ClientPlayerInteractionManager;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.ProjectionMatrix2;
import net.minecraft.client.util.InputUtil;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.projectile.PersistentProjectileEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.screen.slot.Slot;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

/**
 * The client's own way into a game member that has no public door.
 *
 * <p>It replaces the {@code @Accessor} / {@code @Invoker} mixin interfaces at every call site. A mixin
 * can add an interface to a game class at launch, but a class that is <em>retransformed</em> cannot gain
 * one - so a cast like {@code (SomeAccessor) entity} works under Fabric's mixin and throws
 * {@code ClassCastException} under an injected engine. A method handle needs no interface: it is
 * resolved once per member, lazily, through a private lookup on the game class itself.
 *
 * <p><b>Why the member name comes from {@link AccessTable} and not a literal.</b> The jar ships
 * intermediary names - {@code field_1655}, not {@code boundKey} - and the build remaps
 * <em>annotation values</em> and <em>member references</em>, never {@code String} constants. A literal
 * {@code "boundKey"} would therefore resolve in a dev run and fail in every shipped build, which is
 * the one failure mode this class exists to avoid. The two namespaces are frozen into
 * {@link AccessTable} at build time ({@code tools/GenAccessTable.java}); the target class's own name
 * picks the column, so one table is correct in both a dev run and the shipped jar.
 *
 * <p>Every handle is resolved on first use, never in a static initialiser: this class is reachable
 * from a mixin that runs while the game is still starting, and resolving a member must not force its
 * owner to load earlier than the game would have loaded it. A failed resolution is an
 * {@link IllegalStateException} naming the member, which is the same information the accessor mixin
 * gave when it could not find it.
 */
public final class Access {

    private static final MethodHandles.Lookup LOOKUP = MethodHandles.lookup();

    private static volatile MethodHandle hurtSound;
    private static volatile MethodHandle jumpingCooldown;
    private static volatile MethodHandle attackTicker;
    private static volatile MethodHandle swapTicker;
    private static volatile MethodHandle postProcessor;
    private static volatile MethodHandle pointedSlot;
    private static volatile MethodHandle clickSlot;
    private static volatile MethodHandle syncSlot;
    private static volatile MethodHandle readSentSlot;
    private static volatile MethodHandle writeSentSlot;
    private static volatile MethodHandle focusSlot;
    private static volatile MethodHandle inputVector;
    private static volatile MethodHandle boundKey;
    private static volatile MethodHandle timesPressed;
    private static volatile MethodHandle readTimesPressed;
    private static volatile MethodHandle mouse;
    private static volatile MethodHandle useItem;
    private static volatile MethodHandle attack;
    private static volatile MethodHandle handPace;
    private static volatile MethodHandle pressMouse;
    private static volatile MethodHandle projectionMatrix;
    private static volatile MethodHandle inGround;

    private Access() {
    }

    // ------------------------------------------------------------------ LivingEntity

    public static SoundEvent hurtSound(LivingEntity entity, DamageSource source) {
        MethodHandle handle = hurtSound;
        if (handle == null) {
            hurtSound = handle = call(AccessTable.HURT_SOUND,
                    LivingEntity.class, SoundEvent.class, DamageSource.class);
        }
        try {
            return (SoundEvent) handle.invokeExact(entity, source);
        } catch (Throwable failure) {
            throw rethrow(failure);
        }
    }

    public static void jumpingCooldown(LivingEntity entity, int ticks) {
        MethodHandle handle = jumpingCooldown;
        if (handle == null) {
            jumpingCooldown = handle = write(AccessTable.JUMPING_COOLDOWN,
                    LivingEntity.class, int.class);
        }
        try {
            handle.invokeExact(entity, ticks);
        } catch (Throwable failure) {
            throw rethrow(failure);
        }
    }

    public static int attackTicker(LivingEntity entity) {
        MethodHandle handle = attackTicker;
        if (handle == null) {
            attackTicker = handle = read(AccessTable.ATTACK_TICKER,
                    LivingEntity.class, int.class);
        }
        try {
            return (int) handle.invokeExact(entity);
        } catch (Throwable failure) {
            throw rethrow(failure);
        }
    }

    public static int swapTicker(LivingEntity entity) {
        MethodHandle handle = swapTicker;
        if (handle == null) {
            swapTicker = handle = read(AccessTable.SWAP_TICKER,
                    LivingEntity.class, int.class);
        }
        try {
            return (int) handle.invokeExact(entity);
        } catch (Throwable failure) {
            throw rethrow(failure);
        }
    }

    // ------------------------------------------------------------------ GameRenderer

    public static void setPostProcessor(GameRenderer renderer, Identifier id) {
        MethodHandle handle = postProcessor;
        if (handle == null) {
            postProcessor = handle = call(AccessTable.POST_PROCESSOR,
                    GameRenderer.class, void.class, Identifier.class);
        }
        try {
            handle.invokeExact(renderer, id);
        } catch (Throwable failure) {
            throw rethrow(failure);
        }
    }

    // ------------------------------------------------------------------ HandledScreen

    public static Slot pointedSlot(HandledScreen<?> screen, double x, double y) {
        MethodHandle handle = pointedSlot;
        if (handle == null) {
            pointedSlot = handle = call(AccessTable.POINTED_SLOT,
                    HandledScreen.class, Slot.class, double.class, double.class);
        }
        try {
            return (Slot) handle.invokeExact(screen, x, y);
        } catch (Throwable failure) {
            throw rethrow(failure);
        }
    }

    public static Slot focusedSlot(HandledScreen<?> screen) {
        MethodHandle handle = focusSlot;
        if (handle == null) {
            focusSlot = handle = read(AccessTable.FOCUS_SLOT, HandledScreen.class, Slot.class);
        }
        try {
            return (Slot) handle.invokeExact(screen);
        } catch (Throwable failure) {
            throw rethrow(failure);
        }
    }

    public static void inputVector(Input input, Vec2f movement) {
        MethodHandle handle = inputVector;
        if (handle == null) {
            inputVector = handle = write(AccessTable.INPUT_VECTOR, Input.class, Vec2f.class);
        }
        try {
            handle.invokeExact(input, movement);
        } catch (Throwable failure) {
            throw rethrow(failure);
        }
    }

    public static void clickSlot(HandledScreen<?> screen, Slot slot, int button, int action,
                                 SlotActionType type) {
        MethodHandle handle = clickSlot;
        if (handle == null) {
            clickSlot = handle = call(AccessTable.CLICK_SLOT,
                    HandledScreen.class, void.class,
                    Slot.class, int.class, int.class, SlotActionType.class);
        }
        try {
            handle.invokeExact(screen, slot, button, action, type);
        } catch (Throwable failure) {
            throw rethrow(failure);
        }
    }

    // ------------------------------------------------------------------ interaction manager

    public static void syncSelectedSlot(ClientPlayerInteractionManager manager) {
        MethodHandle handle = syncSlot;
        if (handle == null) {
            syncSlot = handle = call(AccessTable.SYNC_SLOT,
                    ClientPlayerInteractionManager.class, void.class);
        }
        try {
            handle.invokeExact(manager);
        } catch (Throwable failure) {
            throw rethrow(failure);
        }
    }

    /** The slot last transmitted by the interaction manager. */
    public static int sentSlot(ClientPlayerInteractionManager manager) {
        MethodHandle handle = readSentSlot;
        if (handle == null) {
            readSentSlot = handle = read(AccessTable.SENT_SLOT, ClientPlayerInteractionManager.class, int.class);
        }
        try {
            return (int) handle.invokeExact(manager);
        } catch (Throwable failure) {
            throw rethrow(failure);
        }
    }

    public static void sentSlot(ClientPlayerInteractionManager manager, int slot) {
        MethodHandle handle = writeSentSlot;
        if (handle == null) {
            writeSentSlot = handle = write(AccessTable.SENT_SLOT, ClientPlayerInteractionManager.class, int.class);
        }
        try {
            handle.invokeExact(manager, slot);
        } catch (Throwable failure) {
            throw rethrow(failure);
        }
    }

    // ------------------------------------------------------------------ KeyBinding

    public static InputUtil.Key boundKey(KeyBinding binding) {
        MethodHandle handle = boundKey;
        if (handle == null) {
            boundKey = handle = read(AccessTable.BOUND_KEY,
                    KeyBinding.class, InputUtil.Key.class);
        }
        try {
            return (InputUtil.Key) handle.invokeExact(binding);
        } catch (Throwable failure) {
            throw rethrow(failure);
        }
    }

    public static int getTimesPressed(KeyBinding binding) {
        MethodHandle handle = readTimesPressed;
        if (handle == null) readTimesPressed = handle = read(AccessTable.TIMES_PRESSED, KeyBinding.class, int.class);
        try { return (int) handle.invokeExact(binding); } catch (Throwable failure) { throw rethrow(failure); }
    }

    public static void setTimesPressed(KeyBinding binding, int times) {
        MethodHandle handle = timesPressed;
        if (handle == null) {
            timesPressed = handle = write(AccessTable.TIMES_PRESSED,
                    KeyBinding.class, int.class);
        }
        try {
            handle.invokeExact(binding, times);
        } catch (Throwable failure) {
            throw rethrow(failure);
        }
    }

    /**
     * The key's real, physical state - not the state a module or the game wrote into it.
     *
     * <p>This is the old {@code KeyBindingBridge.isActuallyPressed()}, moved out of the mixin: a
     * retransform cannot add that interface to {@code KeyBinding}, so a cast would be a
     * {@code ClassCastException} under the injector. The bound key is read through
     * {@link #boundKey(KeyBinding)}, the same field the bridge shadowed.
     */
    public static boolean isActuallyPressed(KeyBinding binding) {
        MinecraftClient client = MinecraftClient.getInstance();
        int code = boundKey(binding).getCode();
        if (code >= GLFW.GLFW_MOUSE_BUTTON_1 && code <= GLFW.GLFW_MOUSE_BUTTON_LAST) {
            return GLFW.glfwGetMouseButton(client.getWindow().getHandle(), code) == GLFW.GLFW_PRESS;
        }
        return InputUtil.isKeyPressed(client.getWindow(), code);
    }

    /** Puts the key back on the state the player's own finger is in. */
    public static void resetPressed(KeyBinding binding) {
        binding.setPressed(isActuallyPressed(binding));
    }

    // ------------------------------------------------------------------ MinecraftClient

    public static Mouse mouse(MinecraftClient client) {
        MethodHandle handle = mouse;
        if (handle == null) {
            mouse = handle = read(AccessTable.MOUSE,
                    MinecraftClient.class, Mouse.class);
        }
        try {
            return (Mouse) handle.invokeExact(client);
        } catch (Throwable failure) {
            throw rethrow(failure);
        }
    }

    public static void useItem(MinecraftClient client) {
        MethodHandle handle = useItem;
        if (handle == null) {
            useItem = handle = call(AccessTable.USE_ITEM,
                    MinecraftClient.class, void.class);
        }
        try {
            handle.invokeExact(client);
        } catch (Throwable failure) {
            throw rethrow(failure);
        }
    }

    public static boolean attack(MinecraftClient client) {
        MethodHandle handle = attack;
        if (handle == null) {
            attack = handle = call(AccessTable.ATTACK,
                    MinecraftClient.class, boolean.class);
        }
        try {
            return (boolean) handle.invokeExact(client);
        } catch (Throwable failure) {
            throw rethrow(failure);
        }
    }

    public static void setHandPace(MinecraftClient client, int pace) {
        MethodHandle handle = handPace;
        if (handle == null) {
            handPace = handle = write(AccessTable.HAND_PACE,
                    MinecraftClient.class, int.class);
        }
        try {
            handle.invokeExact(client, pace);
        } catch (Throwable failure) {
            throw rethrow(failure);
        }
    }

    // ------------------------------------------------------------------ Mouse

    public static void pressMouse(Mouse mouse, long window, MouseInput input, int action) {
        MethodHandle handle = pressMouse;
        if (handle == null) {
            pressMouse = handle = call(AccessTable.PRESS_MOUSE,
                    Mouse.class, void.class, long.class, MouseInput.class, int.class);
        }
        try {
            handle.invokeExact(mouse, window, input, action);
        } catch (Throwable failure) {
            throw rethrow(failure);
        }
    }

    // ------------------------------------------------------------------ ShaderLoader

    public static ProjectionMatrix2 projectionMatrix(ShaderLoader loader) {
        MethodHandle handle = projectionMatrix;
        if (handle == null) {
            projectionMatrix = handle = read(AccessTable.PROJECTION_MATRIX,
                    ShaderLoader.class, ProjectionMatrix2.class);
        }
        try {
            return (ProjectionMatrix2) handle.invokeExact(loader);
        } catch (Throwable failure) {
            throw rethrow(failure);
        }
    }

    /** Reads the projectile's embedded-in-ground state without an accessor-interface cast. */
    public static boolean isInGround(PersistentProjectileEntity projectile) {
        MethodHandle handle = inGround;
        if (handle == null) {
            inGround = handle = call(AccessTable.IN_GROUND,
                    PersistentProjectileEntity.class, boolean.class);
        }
        try {
            return (boolean) handle.invokeExact(projectile);
        } catch (Throwable failure) {
            throw rethrow(failure);
        }
    }

    // ------------------------------------------------------------------ resolution

    private static MethodHandle read(int member, Class<?> owner, Class<?> type) {
        String memberName = name(member, owner);
        try {
            return MethodHandles.privateLookupIn(owner, LOOKUP).findGetter(owner, memberName, type);
        } catch (ReflectiveOperationException failure) {
            throw missing(owner, memberName, failure);
        }
    }

    private static MethodHandle write(int member, Class<?> owner, Class<?> type) {
        String memberName = name(member, owner);
        try {
            return MethodHandles.privateLookupIn(owner, LOOKUP).findSetter(owner, memberName, type);
        } catch (ReflectiveOperationException failure) {
            throw missing(owner, memberName, failure);
        }
    }

    private static MethodHandle call(int member, Class<?> owner, Class<?> returns,
                                     Class<?>... arguments) {
        String memberName = name(member, owner);
        try {
            return MethodHandles.privateLookupIn(owner, LOOKUP)
                    .findVirtual(owner, memberName, MethodType.methodType(returns, arguments));
        } catch (ReflectiveOperationException failure) {
            throw missing(owner, memberName, failure);
        }
    }

    /**
     * The member's name on the classpath this code is running on.
     *
     * <p>The two namespaces are frozen into {@link AccessTable} at build time, because the build
     * remaps annotation values and member references, never a {@code String} constant. A shipped
     * class is intermediary ({@code net.minecraft.class_...}); a dev run is yarn, and every owner
     * here is a game class, so its own name says which column applies.
     */
    private static String name(int member, Class<?> owner) {
        return AccessTable.name(member, owner.getName().startsWith("net.minecraft.class_"));
    }

    private static IllegalStateException missing(Class<?> owner, String name, Throwable cause) {
        return new IllegalStateException("cannot reach " + owner.getSimpleName() + "." + name, cause);
    }

    private static RuntimeException rethrow(Throwable failure) {
        if (failure instanceof RuntimeException runtime) {
            return runtime;
        }
        if (failure instanceof Error error) {
            throw error;
        }
        return new IllegalStateException(failure);
    }
}
