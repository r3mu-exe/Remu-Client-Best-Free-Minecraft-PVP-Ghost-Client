package dev.renderbridge.compat;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.PostEffectPipeline;
import net.minecraft.client.gl.PostEffectProcessor;
import net.minecraft.client.gl.ShaderLoader;
import net.minecraft.client.gl.UniformValue;
import net.minecraft.util.Identifier;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Ambience's {@code Saturation}, as a pass on the game's own post-effect pipeline.
 *
 * <p><b>Why not a pass of our own.</b> The source applies its grade with a shader it compiles itself.
 * This client already learned that lesson the hard way (see {@code AGENTS.md}, the arraylist's withdrawn
 * raw-GL look), and 1.21.11 ships the machinery anyway: a {@code post_effect} pipeline is a list of
 * passes over the frame, and the game itself runs one for the creeper flash and the spider overlay. So
 * this hands the game an effect of ours through the slot the game already renders - its id, its targets,
 * its place in the frame - and the only thing it does for itself is <b>patch the amount</b>.
 *
 * <p><b>Why the pipeline is rebuilt instead of a uniform being written.</b> A parsed pass owns its
 * uniforms as an immutable GPU buffer built at parse time; there is no setter, and the buffer cannot be
 * written without an encoder and a submit. So the grade is rebuilt when its <b>value</b> changes and
 * handed back unchanged otherwise, which at a slider whose step is 0.05 means a handful of rebuilds per
 * drag and none at all while the world is moving. The old one is closed at the moment it is replaced -
 * the game asks for the effect once per frame and holds no reference past the frame it drew.
 *
 * <p>The pass itself is ours: {@code assets/renderbridge/shaders/post/saturate.fsh} next to a pipeline
 * that mirrors the game's own {@code invert} effect (a grade into an internal target, then the game's
 * {@code blit} back into {@code minecraft:main}). Nothing here is drawn by hand.
 *
 * <p><b>Two modules share it.</b> Ambience's {@code Saturation} row and the kill effect's
 * {@code Change Saturation} both grade the frame, and the amount that reaches the shader is their
 * <b>product</b> - the source multiplies its own pulse into Ambience's factor in the same way, so a
 * client running both cannot end up with one of them silently winning the frame.
 */
public final class SaturatePass {

    /** The id this pass is registered under in the game's post-effect slot. */
    public static final Identifier ID = Identifier.of("renderbridge", "saturate");

    /** The saturated amount is a uniform name, so it must be exactly what the shader declares. */
    private static final String CONFIG = "SaturateConfig";

    private static final String PIPELINE_PATH = "/assets/renderbridge/post_effect/saturate.json";

    /** The parsed pipeline, read once: everything below it is the amount, and only the amount. */
    private static PostEffectPipeline base;

    private static PostEffectProcessor processor;
    private static float built = Float.NaN;

    private SaturatePass() {}

    /**
     * The loader's answer to {@code ShaderLoader.loadPostEffect}: ours when the id is ours, the game's
     * own otherwise.
     *
     * <p>Called from {@code FrostMixin}, which is why the shape of this method is the
     * wrapped call's - instance first, the call's arguments, the original last.
     */
    public static PostEffectProcessor insteadOf(ShaderLoader loader, Identifier id, Set<Identifier> targets,
                                                Operation<PostEffectProcessor> original) {
        if (!ID.equals(id)) return original.call(loader, id, targets);

        // Two modules ask for a grade on this one pass, and both live: Releon's kill effect multiplies
        // its own pulse into Ambience's own, exactly as the source multiplies the two.
        float amount = Math.min(2.0F, Math.max(0.0F,
                CompatFacade.ambienceSaturation * CompatFacade.riveSaturation));
        if (processor != null && built == amount) return processor;

        PostEffectProcessor next = build(loader, targets, amount);
        if (next == null) {
            // No pass at all is better than a half-built one: the game draws the ungraded frame.
            return original.call(loader, id, targets);
        }
        if (processor != null) processor.close();
        processor = next;
        built = amount;
        return next;
    }

    /** The same pipeline with this amount baked into its grade. */
    private static PostEffectProcessor build(ShaderLoader loader, Set<Identifier> targets, float amount) {
        try {
            PostEffectPipeline pipeline = pipeline();
            if (pipeline == null || pipeline.passes().isEmpty()) return null;

            List<PostEffectPipeline.Pass> passes = new ArrayList<>(pipeline.passes());
            PostEffectPipeline.Pass grade = passes.get(0);
            passes.set(0, new PostEffectPipeline.Pass(
                    grade.vertexShaderId(),
                    grade.fragmentShaderId(),
                    grade.inputs(),
                    grade.outputTarget(),
                    Map.of(CONFIG, List.of(new UniformValue.FloatValue(amount)))));

            MinecraftClient client = MinecraftClient.getInstance();
            if (client == null) return null;

            return PostEffectProcessor.parseEffect(
                    new PostEffectPipeline(pipeline.internalTargets(), passes),
                    client.getTextureManager(),
                    targets,
                    ID,
                    Access.projectionMatrix(loader));
        } catch (Throwable error) {
            ModLogger.err("Saturation pass unavailable: " + error.getMessage(), error);
            return null;
        }
    }

    /** The shipped pipeline, read off the jar once. */
    private static PostEffectPipeline pipeline() {
        if (base != null) return base;
        try (InputStream in = SaturatePass.class.getResourceAsStream(PIPELINE_PATH)) {
            if (in == null) return null;
            JsonElement json = JsonParser.parseString(new String(in.readAllBytes(), StandardCharsets.UTF_8));
            base = PostEffectPipeline.CODEC.parse(JsonOps.INSTANCE, json)
                    .result()
                    .orElseThrow(() -> new IllegalStateException("malformed pipeline"));
            return base;
        } catch (Throwable error) {
            ModLogger.err("Saturation pipeline unavailable: " + error.getMessage(), error);
            return null;
        }
    }
}
