package dev.renderbridge.compat;

import dev.renderbridge.event.EventDispatcher;
import org.joml.Matrix4f;
import net.minecraft.block.BlockState;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.BlockPos;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;

public final class CompatFacade {
    public static volatile java.util.function.BiFunction<Integer,Object[],Object> quellDispatch;
    public static volatile int quellPace;
    /** A movement binding's simulated state, or null to let the game read its normal state. */
    public static volatile Function<KeyBinding, Boolean> movementKeyState;
    public static Object quell(int phase,Object... values) {
        var dispatch=quellDispatch;
        return dispatch==null?null:dispatch.apply(phase,values);
    }
    public static float[] quellAngles(int context,float yaw,float pitch,float delta) {
        Object result=quell(10,context,yaw,pitch,delta);
        return result instanceof float[] angles?angles:new float[]{yaw,pitch};
    }

    public static Object coreInstance;
    /** The one core entry point (see {@link CoreBridge}); null until the core has booted. */
    public static volatile CoreBridge bridge;
    public static EventDispatcher eventBus;

    public static volatile BiConsumer<BlockPos, BlockState> onCellUpdate;
    public static volatile Consumer<PlayerEntity> beforeCellUse;
    public static volatile Consumer<PlayerEntity> afterCellUse;

    /**
     * Module state that a mixin reads on every frame, kept here instead of behind the
     * usual reflection bridge: this class lives in the loader jar, which the core's own
     * classloader can see, so a core module writes these directly (the reverse direction
     * — loader code reaching into core.bin — is the one that needs reflection).
     *
     * <p>{@code sightBoost} = Fullbright (lightmap night-vision + gamma override,
     * LightmapTextureManager mixin); {@code quaffStill} = FastGap (pins the eat/drink pose to
     * the mouth so the lift animation is skipped and the chew bob stays, HeldItemRenderer mixin);
     * {@code screenVeil} = No Overlay (the first-person screen effects pass and the HUD's misc
     * overlay pass are skipped, InGameOverlayRenderer + InGameHud mixins).
     */
    public static volatile boolean sightBoost;
    public static volatile boolean quaffStill;
    public static volatile boolean screenVeil;
    public static final int REMOVE_FIRE = 1;
    public static final int REMOVE_HURT = 1 << 1;
    public static final int REMOVE_WALL = 1 << 2;
    public static final int REMOVE_WATER = 1 << 3;
    public static final int REMOVE_SCOREBOARD = 1 << 4;
    public static final int REMOVE_GLOW = 1 << 5;
    public static final int REMOVE_EFFECTS = 1 << 6;
    public static final int REMOVE_BOSS = 1 << 7;
    public static volatile int visualRemovals;
    public static volatile long visualJumpSequence;
    public static volatile net.minecraft.util.math.Vec3d visualJumpOrigin;
    public static volatile long visualTime = -1;
    public static volatile boolean visualThunder;
    public static volatile boolean visualFogDistances;
    public static volatile float visualFogStart;
    public static volatile float visualFogLength;

    public static boolean removesVisual(int value) {
        return (visualRemovals & value) != 0;
    }

    /**
     * ClickGUI's own switch: whether the vanilla HUD (hotbar, hearts, XP bar) is dropped while
     * one of the client's screens is open. On is the shipped look, so the panels are never drawn
     * over vanilla furniture; off puts the whole HUD back behind them, hotbar included.
     */
    public static volatile boolean hideVanillaHud = true;
    public static volatile java.util.function.Predicate<net.minecraft.entity.Entity> customPlayerLabel = entity -> false;

    /**
     * Stream Proof's display-frame tail hook, on the same protocol as the flags above: the core
     * module publishes the one callable the loader is allowed to make, and {@code NookMixin} runs
     * it at the tail of {@code RenderSystem.flipFrame} - after the game window has swapped.
     *
     * <p>Windows excludes a capture by <b>window</b>, never by part of one, so the client's 2D
     * drawing is presented through a second, capture-excluded window ({@code StageSurface}). The
     * call belongs at the very end of the frame, and that mixin ships in the loader jar, which may
     * not name a core class - hence this field. {@code null} (module off, or core not loaded yet)
     * is "present nothing".
     */
    public static volatile Runnable stagePresent;

    /**
     * Item Physics' own switch, on the same protocol as the flags above: the core module writes it
     * while it is on and clears it on the way out, and the item renderer's two redirects read it.
     *
     * <p>A {@code false} here is "no opinion", not "draw items the vanilla way": the redirects
     * still lay down an item that its own ground memory is holding flat (see
     * {@link CradleHold#isResting}), which is what the source does - an item already resting does
     * not snap upright on the frame the module is switched off.
     */
    public static volatile boolean itemPhysics;

    /**
     * Ambience (world time / weather / light / fog) state, on the same protocol as the three above: a
     * core module writes it, a loader mixin reads it, and every value is <b>neutral</b> when nothing is
     * forcing anything.
     *
     * <p>The core module ({@code feature/world/AtmosLoomFeature}) owns the settings and publishes them
     * once a tick while it is on; switching off writes the neutral set back. Nothing on the reader side
     * ever asks whether the module is enabled - a brightness of {@link #LIGHT_NEUTRAL}, a saturation of
     * {@link #SATURATION_NEUTRAL}, no fog and {@link #SKY_NOT_FORCED} <i>are</i> "off".
     *
     * <ul>
     *   <li>{@code ambienceBrightness} — a gamma offset, read inside the lightmap rebuild.</li>
     *   <li>{@code ambienceSaturation} — a full-frame colour grade multiplier, read by the post pass.</li>
     *   <li>{@code ambienceFog} + {@code ambienceFogColor} — a {@code 0xRRGGBB} fog colour; the flag is
     *       separate because black fog is a colour a player may legitimately ask for.</li>
     *   <li>{@code ambiencePrecipitation} — one of the four {@code SKY_*} values below, read by the
     *       biome mixin (that is what decides whether the falling particles are rain or snow).</li>
     * </ul>
     */
    public static final float LIGHT_NEUTRAL = 0.0F;
    public static final float SATURATION_NEUTRAL = 1.0F;

    /** The sky is not being forced: every reader falls straight through to vanilla. */
    public static final int SKY_NOT_FORCED = -1;
    /** The sky is forced clear. A real answer, not "no opinion" - it is what stops snow in a snowy biome. */
    public static final int SKY_NONE = 0;
    public static final int SKY_RAIN = 1;
    public static final int SKY_SNOW = 2;

    public static volatile float ambienceBrightness = LIGHT_NEUTRAL;
    public static volatile float ambienceSaturation = SATURATION_NEUTRAL;
    public static volatile boolean ambienceFog;
    public static volatile int ambienceFogColor;
    public static volatile int ambiencePrecipitation = SKY_NOT_FORCED;

    /**
     * Releon's kill effect's own grade, on the same protocol as Ambience's above: the core module
     * writes the pulse its {@code Change Saturation} row asks for while the effect is running and the
     * neutral value when it is not, and the post pass multiplies the two.
     *
     * <p>The source multiplies them too (its own grade times Ambience's), so the two modules cannot
     * argue about the frame: a client running both gets the product, and one running neither gets
     * nothing at all - {@link #SATURATION_NEUTRAL} is "no opinion", and the pass is only ever asked
     * for while at least one of them is off neutral.
     */
    public static volatile float riveSaturation = SATURATION_NEUTRAL;

    /** No extra break progress is ever added: the vanilla break speed, exactly. */
    public static final float PACE_NEUTRAL = 0.0F;

    /**
     * Fast Break's multiplier, on the same protocol as the values above: the core module
     * ({@code feature/misc/HaliteLiltFeature}) publishes its slider here once a tick while it is on,
     * and the loader's block-breaking hooks read it.
     *
     * <p>{@link #PACE_NEUTRAL} is "no opinion", not "multiply by zero": the hooks return before
     * touching anything at or below 1.0, so the neutral value and a multiplier of exactly 1.0 are
     * the same thing - the vanilla break sequence, untouched.
     */
    public static volatile float strataTempo = PACE_NEUTRAL;

    /**
     * The break meter's next value for one hook call: the source's own
     * {@code min(1.0, progress + delta * (pace - 1.0))}.
     *
     * <p>Pure and public because it is the whole of the Fast Break port - the two hooks only
     * decide <i>when</i> to ask, and the number they hand the meter is this one. A pace at or below
     * 1.0 is the identity, so a neutral publish is the vanilla meter exactly; the sum is capped at
     * 1.0 because 1.0 is what makes vanilla break the block, and letting it run past would make the
     * next block of a held click start with progress already banked.
     *
     * @param progress the client's own break meter, 0.0-1.0
     * @param delta    the block's own breaking delta for this tick
     * @param pace     the multiplier ({@code 1.0} is vanilla)
     * @return the meter's value after the hook's own extra progress
     */
    public static float acceleratedProgress(float progress, float delta, float pace) {
        if (pace <= 1.0F) {
            return progress;
        }
        return Math.min(1.0F, progress + delta * (pace - 1.0F));
    }

    /**
     * The detached camera (Free Cam), on the same protocol as the flags above: the core module writes
     * it while it is on and clears it on the way out, and the two chunk-occlusion mixins read it.
     * While it is set, culling that is built around the player's own body would hide the very
     * sections a camera somewhere else is looking at, so the module asks for the simple pass.
     */
    public static volatile boolean detachedView;

    /**
     * Aspect Ratio's own projection scale, on the same protocol as the values above: the core module
     * writes the ratio the player picked while it is on, and the loader hook that builds the world's
     * projection matrix reads it.
     *
     * <p>{@link #ASPECT_NEUTRAL} (0) is "no opinion" - a screen whose module is off, or one whose
     * ratio happens to be its own aspect, keeps vanilla's matrix byte for byte. There is no "identity"
     * ratio to publish: the ratio a screen already has is the ratio the game draws with, and the row is
     * free to sit exactly there.
     */
    public static final float ASPECT_NEUTRAL = 0.0F;
    public static volatile float aspectRatio = ASPECT_NEUTRAL;

    /**
     * Aspect Ratio's own stretch, applied where the game builds the world's projection matrix.
     *
     * <p>The source's own arithmetic, and the reason it lives here rather than in the mixin: a mixin
     * class may only carry injection handlers and private members, and the transformer refuses to apply
     * a whole mixin that holds anything else - which is a client that does not start (see
     * {@link #offsetGamma}). It is static and pure, so the tests can pin it without a game window.
     *
     * <p>What it does is Releon's: the horizontal scale of the field of view is multiplied by the
     * screen's own aspect over the ratio the row asks for, so a ratio wider than the screen shows more
     * to the sides - and less of it is correct-looking, which is the whole point of the module. A screen
     * already sitting on that ratio is left alone, and so is a ratio the module is not asking for.
     *
     * @param projection       the matrix {@code GameRenderer.getBasicProjectionMatrix} just built
     * @param framebufferWidth  the width the game divides by, in framebuffer pixels
     * @param framebufferHeight and the height it divides by
     * @return the stretched matrix, or <b>null</b> when there is nothing to stretch - the caller then
     *         keeps the matrix it was handed, untouched
     */
    public static Matrix4f aspectRatioProjection(Matrix4f projection, int framebufferWidth, int framebufferHeight) {
        return aspectRatioProjection(projection, framebufferWidth, framebufferHeight, aspectRatio);
    }

    /**
     * The same arithmetic with the ratio handed in, which is the shape the tests can pin without
     * touching the bridge - the module publishes, this decides, and neither of them guesses.
     */
    public static Matrix4f aspectRatioProjection(Matrix4f projection, int framebufferWidth, int framebufferHeight,
                                                 float ratio) {
        if (projection == null || framebufferWidth <= 0 || framebufferHeight <= 0 || ratio <= ASPECT_NEUTRAL) {
            return null;
        }
        float targetWidth = framebufferHeight * ratio;
        if (Math.abs(targetWidth - framebufferWidth) <= 0.0001F) {
            return null;
        }
        // The game's own aspect over the row's: the same "currentAspect / targetAspect" the source
        // multiplies m00 by, with targetAspect already cancelled down to height * ratio / height.
        return new Matrix4f(projection).m00(projection.m00() * ((float) framebufferWidth / targetWidth));
    }

    /**
     * The name mask (Name Protect): what rendered text has replaced in it, and what with.
     *
     * <p>Every string the game renders passes through the text factory, and the hook that catches it
     * is loader-resident, so the module publishes the mask here and the mixin reads it. The active
     * flag is what a reader checks first, and it is only ever set while there is at least one real
     * target - a module with nothing to replace leaves every string alone, byte for byte.
     */
    private static volatile boolean nameMaskActive;
    private static volatile String[] nameMaskTargets = new String[0];
    private static volatile String nameMaskReplacement = "";

    /**
     * Ambience's {@code Brightness} curve: a gamma offset, turned into the gamma the lightmap is built
     * with.
     *
     * <p>It lives here rather than in the mixin that calls it because <b>a mixin class may not hold a
     * method that is not an injection handler and is not private</b> - the transformer refuses to apply
     * the whole mixin, which is a client that does not start. A helper the tests need to pin is therefore
     * not a helper a mixin can carry.
     *
     * <p>A positive offset lifts the gamma by ten times itself, which is far past the slider's own
     * ceiling and is what makes it read as bright; a negative one scales it down with a floor of 0.08, so
     * the world dims without ever going black. Zero is the identity - the player's own slider, untouched.
     */
    public static float offsetGamma(float gamma, float offset) {
        return offset >= 0.0F
                ? Math.max(gamma, offset * 10.0F)
                : Math.max(gamma * (1.0F + offset), 0.08F);
    }

    /**
     * Publishes the names to mask and what to mask them with.
     *
     * <p>The module owns the settings; this is only the loader's copy. Blank names are dropped (an
     * empty search string would match everywhere), and a name that is already a target is not added
     * twice - the local player's own name is allowed to be a friend's name as well.
     */
    public static void publishNameMask(String ownName, String[] friends, String replacement) {
        List<String> targets = new ArrayList<>(1 + (friends == null ? 0 : friends.length));
        addNameTarget(targets, ownName);
        if (friends != null) {
            for (String friend : friends) {
                addNameTarget(targets, friend);
            }
        }
        nameMaskTargets = targets.toArray(new String[0]);
        nameMaskReplacement = replacement == null ? "" : replacement;
        nameMaskActive = !targets.isEmpty();
    }

    /** Puts the reader back to "replace nothing", which is what a disabled module publishes. */
    public static void clearNameMask() {
        nameMaskActive = false;
        nameMaskTargets = new String[0];
        nameMaskReplacement = "";
    }

    /**
     * The text factory's own hook: every rendered run of characters comes through here.
     *
     * <p>The guard is a plain boolean read first, so a game with the module off pays one field load
     * per string and nothing else. There is no way around materialising the masked string - the
     * factory is handed one and must return one - but nothing is built until a target really occurs
     * in the text, which is the same shape the source's own hook has.
     */
    public static String remapNames(String text) {
        if (!nameMaskActive || text == null || text.isEmpty()) {
            return text;
        }
        String replacement = nameMaskReplacement;
        for (String target : nameMaskTargets) {
            if (text.contains(target)) {
                text = text.replace(target, replacement);
            }
        }
        return text;
    }

    private static void addNameTarget(List<String> targets, String name) {
        if (name == null || name.isEmpty() || targets.contains(name)) return;
        targets.add(name);
    }

    private CompatFacade() {}

    public static void saveProfile() {
        try {
            CoreBridge b = bridge;
            if (b != null) {
                b.zxSave();
            }
        } catch (Exception ignored) {}
    }

    public static void lockTarget(net.minecraft.entity.player.PlayerEntity target) {
        try {
            CoreBridge b = bridge;
            if (b != null && target != null) {
                b.zxLock(target);
            }
        } catch (Exception ignored) {}
    }

    /**
     * Reflection-free bridge to the core-only velocity module (DriftCompensator).
     * The mixin classes live in the loader jar (Knot classloader) while the core
     * classes are loaded from core.bin by the DynamicClassLoader, so a direct
     * bytecode reference would throw NoClassDefFoundError the first time a knockback
     * packet arrives. The call crosses the loader boundary through {@link CoreBridge}.
     */
    public static void handleMovement(net.minecraft.network.packet.s2c.play.EntityVelocityUpdateS2CPacket packet,
            org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        try {
            CoreBridge b = bridge;
            if (b != null) {
                b.zxDrift(packet, ci);
            }
        } catch (Exception ignored) {}
    }

    /** Bridge for explosion knockback (DriftCompensator.applyBoom). */
    public static void handleExplosion(net.minecraft.network.packet.s2c.play.ExplosionS2CPacket packet,
            org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        try {
            CoreBridge b = bridge;
            if (b != null) {
                b.zxBoom(packet, ci);
            }
        } catch (Exception ignored) {}
    }

    /**
     * Reflection bridge for settings-screen mouse keybind capture (ClientGuiScreen).
     * Screen classes live in core.bin (loaded by the core classloader), so a direct
     * instanceof/bytecode reference from a loader mixin throws NoClassDefFoundError
     * before core has been injected. Invoking the method on the live screen object
     * works in every classloader layout. Non-Remu screens simply lack the method.
     */
    public static boolean captureMouseKeybind(Object screen, int button) {
        if (screen == null) return false;
        try {
            return (boolean) screen.getClass().getMethod("captureMouseKeybind", int.class).invoke(screen, button);
        } catch (Exception e) {
            return false;
        }
    }

    /** Bridge to GlassLayerFeature.preRender() (core). */
    public static void glassHandPreRender() {
        CoreBridge b = bridge;
        if (b != null) {
            try {
                b.zxGlassPre();
            } catch (Exception ignored) {}
        }
    }

    /** Bridge to GlassLayerFeature.postRender() (core). */
    public static void glassHandPostRender() {
        CoreBridge b = bridge;
        if (b != null) {
            try {
                b.zxGlassPost();
            } catch (Exception ignored) {}
        }
    }

    /** Bridge to FirstPersonRenderFeature.apply(...) (core). */
    public static void applyViewModel(net.minecraft.client.util.math.MatrixStack matrices,
            net.minecraft.item.ItemStack stack, net.minecraft.util.Hand hand) {
        CoreBridge b = bridge;
        if (b != null) {
            try {
                b.zxView(matrices, stack, hand);
            } catch (Exception ignored) {}
        }
    }

    /** Bridge to HandMotionFeature.apply(...) (core); false = use vanilla swing. */
    public static boolean applySwing(net.minecraft.client.util.math.MatrixStack matrices,
            net.minecraft.util.Hand hand, float swingProgress) {
        CoreBridge b = bridge;
        if (b != null) {
            try {
                return b.zxSwing(matrices, hand, swingProgress);
            } catch (Exception ignored) {}
        }
        return false;
    }

    /** Bridge to HandMotionFeature.overridesDuration() (core). */
    public static boolean overridesSwingDuration() {
        CoreBridge b = bridge;
        if (b != null) {
            try {
                return b.zxSwingOverrides();
            } catch (Exception ignored) {}
        }
        return false;
    }

    /** Bridge to PulseGuard.shouldSuppressVanillaAction() (core). */
    public static boolean shouldSuppressVanillaAction() {
        CoreBridge b = bridge;
        if (b != null) {
            try {
                return b.zxSuppress();
            } catch (Exception ignored) {}
        }
        return false;
    }

    /**
     * Bridge to PulseGuard.isInjectingInput() (core). True while the
     * mouse event being dispatched was injected by one of our own pulses; screens
     * must drop those events instead of treating them as player input.
     */
    public static boolean isSyntheticMouseEvent() {
        CoreBridge b = bridge;
        if (b != null) {
            try {
                return b.zxInjecting();
            } catch (Exception ignored) {}
        }
        return false;
    }

    /** Bridge to HandMotionFeature.swingDurationTicks() (core); 6 = vanilla swing. */
    public static int swingDurationTicks() {
        CoreBridge b = bridge;
        if (b != null) {
            try {
                return b.zxSwingTicks();
            } catch (Exception ignored) {}
        }
        return 6;
    }
}
