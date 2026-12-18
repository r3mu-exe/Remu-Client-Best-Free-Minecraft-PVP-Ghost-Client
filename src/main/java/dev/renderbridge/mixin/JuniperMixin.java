package dev.renderbridge.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.renderbridge.compat.CompatFacade;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.SimpleOption;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Fullbright: the whole lightmap is pushed to its maximum, without touching the options.
 *
 * <p>1.21.11 builds the lightmap colour on the GPU. {@code update(float)} uploads the
 * uniforms and {@code lightmap.fsh} picks the colour off the light level, then:
 *
 * <pre>
 *   if (NightVisionFactor &gt; 0)  colour = mix(colour, colour / max(colour), NightVisionFactor);
 *   if (AmbientLightFactor == 0) colour = colour - DarknessScale;
 *   colour = clamp(colour, 0, 1);
 *   colour = mix(colour, notGamma(colour), BrightnessFactor);
 * </pre>
 *
 * <p>Two things have to happen for every texel to end up white:
 *
 * <ol>
 *   <li><b>The night-vision normalisation.</b> Dividing by the largest channel makes the
 *       brightest channel exactly 1.0 — the same maths the vanilla night-vision effect
 *       relies on, so it is guaranteed bright and needs no extrapolation. It only runs
 *       when the player has the Night Vision effect, so both the effect check and the
 *       factor it feeds are forced here. This is the part that actually lights caves up.</li>
 *   <li><b>BrightnessFactor.</b> {@code max(0, gamma - darknessScale)}; feeding it a value
 *       far above the slider range drives the final {@code mix} past its end point, and the
 *       RGBA8 lightmap target saturates. This is also what keeps the Warden's Darkness
 *       effect from dimming the picture, since the subtraction happens before it. It is
 *       kept as a second layer: if a driver clamps the mix weight to 1.0 the night-vision
 *       normalisation above is already doing the work.</li>
 * </ol>
 *
 * <p>Both of those live inside {@code update(float)}, and that method starts with
 * {@code if (!this.dirty) return;}. The dirty flag is only raised by {@code tick()} — and
 * lightmap-caching mods (BadOptimizations, {@code enable_lightmap_caching}) cancel
 * {@code tick()} whenever their own cache probe says nothing changed. That probe can only
 * see things we deliberately do not change — the gamma *option* and a real Night Vision
 * *effect* — so with such a mod installed the whole method, and with it every override
 * below, was skipped and fullbright silently did nothing. {@link #renderbridge$forceLightmapRebuild}
 * therefore raises the flag itself while the module is on, and once more on the tick it is
 * switched off so the vanilla lightmap comes back.
 *
 * <p>Only the lightmap is affected, and only while the module is on: the options themselves
 * are never written ({@code options.txt} and the settings slider keep the player's own gamma)
 * and every handler falls straight through to vanilla code when {@code sightBoost} is false.
 *
 * <p>Note for anyone touching this: do <b>not</b> key anything off a call-site ordinal.
 * An earlier version wrapped {@code SimpleOption.getValue()} at {@code ordinal = 1} assuming
 * that was gamma; it is actually the darkness-effect scale (hide-lightning-flashes is read
 * first), so the lightmap was fed {@code max(0, gamma - 15) = 0} and fullbright made the
 * world darker instead of brighter. Every hook below is anchored on a method or on the
 * effect being checked.
 */
@Mixin(LightmapTextureManager.class)
public abstract class JuniperMixin {
    /** Above anything the slider allows, so the lightmap saturates whatever the ambient light is. */
    private static final double renderbridge$BOOSTED_GAMMA = 15.0D;

    /** Night vision at full strength — the factor the shader wants for a fully lit lightmap. */
    private static final float renderbridge$FULL_NIGHT_VISION = 1.0F;

    /** {@code update(float)} bails out on the first instruction unless this is set. */
    @Shadow private boolean dirty;

    /** Last seen module state, so the rebuild can also be forced on the tick it turns off. */
    @Unique private static boolean renderbridge$wasBoosted;

    /**
     * Part 3: keep the lightmap being rebuilt while something is overriding it.
     *
     * <p>Vanilla raises {@code dirty} in {@code tick()} so the lightmap is redrawn every tick
     * (the lightning flicker needs it). Lightmap-caching mods cancel that {@code tick()} — and
     * since our overrides are invisible to their cache probe, nothing would ever refresh. A
     * HEAD inject still runs even when another mod cancels the body, so the flag is raised
     * here instead. One extra rebuild is forced on the first tick after switching off, so the
     * stale lightmap cannot survive either module being disabled.
     *
     * <p>{@link CompatFacade#ambienceBrightness} counts as an override here for the same reason: a
     * brightness that changed while the lightmap was cached would otherwise never reach the screen.
     */
    @Inject(method = "tick()V", at = @At("HEAD"))
    private void renderbridge$forceLightmapRebuild(CallbackInfo ci) {
        boolean boosted = CompatFacade.sightBoost
                || CompatFacade.ambienceBrightness != CompatFacade.LIGHT_NEUTRAL;
        if (boosted || boosted != renderbridge$wasBoosted) {
            this.dirty = true;
        }
        renderbridge$wasBoosted = boosted;
    }

    /**
     * Part 1: the gamma value the lightmap reads. Checked by option instance, never by call
     * order, so the darkness scale and every other option read inside {@code update} stay
     * vanilla no matter how the reads get reordered.
     *
     * <p><b>Two modules meet here.</b> Fullbright overrides the value outright — it is a switch, and
     * "as bright as this lightmap goes" is its whole meaning. Ambience's {@code Brightness} is an
     * <i>offset</i>, so it is applied to whatever the slider already holds with the port's own curve:
     * a positive offset pulls the gamma up by ten times itself (far past the slider's ceiling, which is
     * what makes it read as bright), and a negative one scales it down with a floor of 0.08 so the
     * world dims without ever going black. When both are on the absolute one wins — a player who turned
     * on Fullbright asked for the maximum, and no offset can mean more than that.
     */
    @WrapOperation(
        method = "update(F)V",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/option/SimpleOption;getValue()Ljava/lang/Object;"
        )
    )
    private Object renderbridge$brightness(SimpleOption<?> option, Operation<Object> original) {
        Object value = original.call(option);
        if (!renderbridge$isGammaOption(option) || !(value instanceof Double gamma)) return value;
        if (CompatFacade.sightBoost) return renderbridge$BOOSTED_GAMMA;
        float offset = CompatFacade.ambienceBrightness;
        if (offset == CompatFacade.LIGHT_NEUTRAL) return value;
        // The curve itself lives in CompatFacade: a mixin may only carry injection handlers and private
        // members, and a helper the tests pin is neither.
        return (double) CompatFacade.offsetGamma(gamma.floatValue(), offset);
    }

    /** True only for the live gamma option, so the darkness scale and every other read stay vanilla. */
    private static boolean renderbridge$isGammaOption(SimpleOption<?> option) {
        MinecraftClient client = MinecraftClient.getInstance();
        return client != null && option == client.options.getGamma();
    }

    /**
     * Part 2a: make {@code update} take the normalisation branch even though the player has
     * no Night Vision effect.
     *
     * <p>The effect check is invoked on the player, so the owner below has to be
     * {@code ClientPlayerEntity} — the class the call site was compiled against — and not the
     * {@code LivingEntity} that actually declares the method: mixin matches the invocation
     * owner literally, and getting it wrong is a hard crash at startup
     * ({@code failed injection check, (0/1) succeeded. Scanned 0 target(s)}), not a no-op.
     *
     * <p>Both effect checks in this method are matched, which is harmless: the Night Vision
     * check runs first and jumps straight past the conduit-power one.
     */
    @ModifyExpressionValue(
        method = "update(F)V",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/network/ClientPlayerEntity;hasStatusEffect(Lnet/minecraft/registry/entry/RegistryEntry;)Z"
        )
    )
    private boolean renderbridge$forceNightVisionBranch(boolean original) {
        return original || CompatFacade.sightBoost;
    }

    /**
     * Part 2b: the strength that goes with it. The client never really has the effect, so the
     * vanilla lookup would hand back 0 and the normalisation would do nothing.
     */
    @WrapOperation(
        method = "update(F)V",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/render/GameRenderer;getNightVisionStrength(Lnet/minecraft/entity/LivingEntity;F)F"
        )
    )
    private static float renderbridge$fullNightVision(LivingEntity entity, float tickProgress, Operation<Float> original) {
        if (CompatFacade.sightBoost) return renderbridge$FULL_NIGHT_VISION;
        return original.call(entity, tickProgress);
    }
}
