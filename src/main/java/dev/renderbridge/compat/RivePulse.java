package dev.renderbridge.compat;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.GpuDevice;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.textures.TextureFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.gl.GpuSampler;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gl.UniformType;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;
import java.util.ArrayDeque;
import java.util.Iterator;
import java.util.OptionalInt;

/**
 * Releon's kill effect's own scan, on the loader's side of the client.
 *
 * <p><b>What it draws.</b> A sphere of light around the point a kill happened at, expanding from one
 * block to the whole view distance over {@value #BASE_GROWTH_DURATION} ms of the source's own
 * {@code quintOut} ease, and a second, quicker flick over the same wave. The shell is only ever
 * drawn where it meets something the world already drew: the shader reads the scene's <b>depth</b>,
 * rebuilds the world position of that pixel through the inverse projection and view matrices, and
 * discards every pixel whose distance from the kill point is not inside the shell. That is why the
 * effect hugs terrain instead of floating as a ball, and it is the half a copy of it gets wrong -
 * an untextured sphere drawn in world space is a completely different look.
 *
 * <p><b>Why it lives in the loader jar.</b> The pass is raw blaze3d - a pipeline of its own, a
 * uniform buffer, a copy of the frame's depth texture and a fullscreen triangle pair - and the
 * place it has to run is inside the world's own frame graph, right after the translucent chunk
 * layer, which only a mixin can reach ({@code PineMixin}). The module that owns the
 * settings lives in {@code core.bin} and reaches this class directly, the way every other core
 * module reaches {@link CompatFacade}: the loader jar is visible from the core's classloader, and
 * the other direction is the one that would need reflection.
 *
 * <p><b>Everything here degrades instead of throwing.</b> A driver that refuses the pipeline, a
 * target whose attachments are missing, a frame that arrives mid-resize: the pass switches itself
 * off for the session ({@link #isDisabledAfterError()}) and the rest of the effect - the vignette,
 * the particles, the sounds - carries on. This is the source's own arrangement, and on this client
 * it is also the rule: a visual module may never take a frame down.
 */
public final class RivePulse {

    /** How many kills may have a wave in flight at once; the oldest goes first, the source's own. */
    private static final int MAX_ACTIVE_WAVES = 4;
    /** The uniform block's room: the block itself is 240 bytes and std140 pads to 16. */
    private static final int UNIFORM_SIZE = 256;
    /** A wave starts this many blocks out from its centre and grows to the view distance. */
    private static final float INITIAL_RADIUS = 1.0F;
    /** The source's own growth time, before the {@code Speed} row divides it. */
    private static final float BASE_GROWTH_DURATION = 6400.0F;
    /** The quick second shell runs over the first this many times faster. */
    private static final float FLICK_DURATION_MULTIPLIER = 0.5F;
    /** Below this the growth never shrinks, the source's own floor. */
    private static final float MIN_GROWTH_MS = 280.0F;

    private static final Identifier PIPELINE_ID = Identifier.of("renderbridge", "pipeline/effects/rive_scan");
    private static final Identifier VERTEX_SHADER = Identifier.of("renderbridge", "effects/rive_scan/rive_scan");
    private static final Identifier FRAGMENT_SHADER = Identifier.of("renderbridge", "effects/rive_scan/rive_scan");

    private static RenderPipeline pipeline;
    private static GpuBuffer uniformBuffer;
    private static GpuBuffer vertexBuffer;
    private static GpuTexture depthCopyTexture;
    private static GpuTextureView depthCopyTextureView;
    private static int depthCopyWidth = -1;
    private static int depthCopyHeight = -1;
    private static boolean disabledAfterError;

    private static final Matrix4f inverseProjectionScratch = new Matrix4f();
    private static final Matrix4f inverseViewScratch = new Matrix4f();

    private static final ArrayDeque<WavePulse> activeWaves = new ArrayDeque<>();

    /** The eight colours the module publishes; 0 for a slot the user switched off. */
    private static volatile int baseOuterColor;
    private static volatile int baseMidColor;
    private static volatile int baseInnerColor;
    private static volatile int baseScanlineColor;
    private static volatile int flickOuterColor;
    private static volatile int flickMidColor;
    private static volatile int flickInnerColor;
    private static volatile int flickScanlineColor;

    private RivePulse() {}

    /**
     * Starts a wave at a kill.
     *
     * <p>Four of them may be in flight; the fifth pushes the oldest out, which is what keeps a kill
     * streak from stacking up work the frame cannot pay for. The pace is carried on the wave itself
     * rather than read later, exactly as the source does it: a {@code Speed} row that is dragged
     * mid-effect changes the <i>next</i> wave, not the one already growing.
     */
    public static void ping(Vec3d position, float paceFactor) {
        if (position == null || disabledAfterError) {
            return;
        }
        while (activeWaves.size() >= MAX_ACTIVE_WAVES) {
            activeWaves.removeFirst();
        }
        activeWaves.addLast(new WavePulse(position, System.currentTimeMillis(), clampSpeed(paceFactor)));
    }

    /** The eight colours, as the module's own rows produce them. */
    public static void setStyle(int outer, int mid, int inner, int scanline,
                                int flickOuter, int flickMid, int flickInner, int flickScanline) {
        baseOuterColor = outer;
        baseMidColor = mid;
        baseInnerColor = inner;
        baseScanlineColor = scanline;
        flickOuterColor = flickOuter;
        flickMidColor = flickMid;
        flickInnerColor = flickInner;
        flickScanlineColor = flickScanline;
    }

    public static boolean isDisabledAfterError() {
        return disabledAfterError;
    }

    /** Every wave and the depth copy it was drawn against: the module's teardown. */
    public static void clear() {
        activeWaves.clear();
        closeDepthCopyTexture();
    }

    /**
     * One frame's worth of waves, drawn into the target the world was rendered into.
     *
     * <p>Called from {@code PineMixin} at the point the source draws it: after the
     * translucent chunk layer has been submitted, before the rest of the frame. The matrices are the
     * ones the world was built with (captured at the head of the world's own render), and the camera
     * position is the world's own, because the shader rebuilds world positions from the depth buffer.
     */
    public static void renderAfterTranslucent(Framebuffer renderTarget, Matrix4f projectionMatrix,
                                              Matrix4f positionMatrix, Vec3d cameraPos) {
        if (disabledAfterError || activeWaves.isEmpty()) {
            return;
        }
        if (!cleanupExpiredWaves()) {
            return;
        }
        if (renderTarget == null || renderTarget.getColorAttachmentView() == null
                || renderTarget.getDepthAttachment() == null || cameraPos == null) {
            return;
        }

        if (pipeline == null) {
            init();
        }
        if (pipeline == null || uniformBuffer == null || vertexBuffer == null) {
            return;
        }
        if (!ensureDepthCopyTexture(renderTarget.textureWidth, renderTarget.textureHeight)) {
            return;
        }

        try {
            Matrix4f inverseProjection = inverseProjectionScratch.set((Matrix4fc) projectionMatrix).invert();
            Matrix4f inverseView = inverseViewScratch.set((Matrix4fc) positionMatrix).invert();

            CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
            encoder.copyTextureToTexture(renderTarget.getDepthAttachment(), depthCopyTexture,
                    0, 0, 0, 0, 0, renderTarget.textureWidth, renderTarget.textureHeight);

            for (WavePulse wavePulse : activeWaves) {
                float growthDuration = scaleDuration(BASE_GROWTH_DURATION, wavePulse.paceFactor);
                float baseRadius = computeRadius(wavePulse.startedAt, growthDuration);
                float flickRadius = computeFlickRadius(wavePulse.startedAt, growthDuration,
                        FLICK_DURATION_MULTIPLIER);

                float baseProgress = timeProgress(wavePulse.startedAt, growthDuration);
                float baseAlphaProgress = 1.0F - baseProgress;
                float baseWave = Math.min(wave(baseAlphaProgress) * 1.75F, 1.0F);
                renderWave(encoder, renderTarget.getColorAttachmentView(), depthCopyTextureView,
                        inverseProjection, inverseView, cameraPos, wavePulse.center,
                        baseRadius, baseRadius, 30.0F, baseProgress, 0.0F,
                        scaleColor(baseOuterColor, baseWave),
                        scaleColor(baseMidColor, baseWave),
                        scaleColor(baseInnerColor, baseWave),
                        scaleColor(baseScanlineColor, baseWave));

                float flickProgress = timeProgress(wavePulse.startedAt, growthDuration * FLICK_DURATION_MULTIPLIER);
                float flickAlphaProgress = 1.0F - flickProgress;
                float flickWave = Math.min(wave(flickAlphaProgress) * 2.0F, 1.0F);
                renderWave(encoder, renderTarget.getColorAttachmentView(), depthCopyTextureView,
                        inverseProjection, inverseView, cameraPos, wavePulse.center,
                        flickRadius, flickRadius / 1.5F, 40.0F, flickProgress, 1.0F,
                        scaleColor(flickOuterColor, flickAlphaProgress),
                        scaleColor(flickMidColor, flickWave),
                        scaleColor(flickInnerColor, flickWave),
                        scaleColor(flickScanlineColor, flickWave));
            }
        } catch (Throwable error) {
            disabledAfterError = true;
            closeDepthCopyTexture();
        }
    }

    /* ── The pipeline ── */

    private static void init() {
        try {
            pipeline = RenderPipelines.register(RenderPipeline.builder()
                    .withLocation(PIPELINE_ID)
                    .withVertexShader(VERTEX_SHADER)
                    .withFragmentShader(FRAGMENT_SHADER)
                    .withVertexFormat(VertexFormats.EMPTY, VertexFormat.DrawMode.TRIANGLES)
                    .withUniform("Uniforms", UniformType.UNIFORM_BUFFER)
                    .withSampler("DepthSampler")
                    .withBlend(BlendFunction.ADDITIVE)
                    .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
                    .withCull(false)
                    .withDepthWrite(false)
                    .build());

            GpuDevice device = RenderSystem.getDevice();
            uniformBuffer = device.createBuffer(
                    () -> "renderbridge:rive_scan_uniforms",
                    GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST,
                    UNIFORM_SIZE);
            // An empty vertex format still needs a buffer bound at slot 0: the shader positions its
            // six vertices from gl_VertexID, and the draw call is the same six either way. The
            // client's own glass pass keeps the same four-byte dummy for the same reason.
            ByteBuffer dummy = MemoryUtil.memAlloc(4);
            try {
                dummy.putInt(0);
                dummy.flip();
                vertexBuffer = device.createBuffer(() -> "renderbridge:rive_scan_vertex",
                        GpuBuffer.USAGE_VERTEX, dummy);
            } finally {
                MemoryUtil.memFree(dummy);
            }
        } catch (Throwable error) {
            disabledAfterError = true;
            pipeline = null;
            uniformBuffer = null;
            vertexBuffer = null;
        }
    }

    /** One shell: the uniforms packed, the depth bound, the six vertices drawn. */
    private static void renderWave(CommandEncoder encoder, GpuTextureView colorTexture, GpuTextureView depthTexture,
                                   Matrix4f inverseProjection, Matrix4f inverseView, Vec3d cameraPos, Vec3d center,
                                   float radius, float width, float sharpness, float progress, float flick,
                                   int outerColor, int midColor, int innerColor, int scanlineColor) {
        if (colorTexture == null || depthTexture == null) {
            return;
        }

        ByteBuffer buffer = MemoryUtil.memAlloc(UNIFORM_SIZE);
        try {
            putMatrix(buffer, inverseProjection);
            putMatrix(buffer, inverseView);
            putVec4(buffer, (float) cameraPos.x, (float) cameraPos.y, (float) cameraPos.z, radius);
            putVec4(buffer, (float) center.x, (float) center.y, (float) center.z, Math.max(width, 0.0001F));
            putColor(buffer, outerColor);
            putColor(buffer, midColor);
            putColor(buffer, innerColor);
            putColor(buffer, scanlineColor);
            putVec4(buffer, sharpness, progress, flick, 0.0F);
            while (buffer.position() < UNIFORM_SIZE) {
                buffer.put((byte) 0);
            }
            buffer.flip();

            encoder.writeToBuffer(uniformBuffer.slice(), buffer);

            GpuSampler sampler = RenderSystem.getSamplerCache().get(FilterMode.NEAREST);
            try (RenderPass pass = encoder.createRenderPass(() -> "renderbridge:rive_scan", colorTexture,
                    OptionalInt.empty())) {
                pass.setPipeline(pipeline);
                pass.setVertexBuffer(0, vertexBuffer);
                pass.setUniform("Uniforms", uniformBuffer);
                pass.bindTexture("DepthSampler", depthTexture, sampler);
                pass.draw(0, 6);
            }
        } finally {
            MemoryUtil.memFree(buffer);
        }
    }

    /* ── The depth copy ── */

    private static boolean ensureDepthCopyTexture(int width, int height) {
        if (width <= 0 || height <= 0) {
            return false;
        }
        if (depthCopyTexture != null && depthCopyTextureView != null
                && depthCopyWidth == width && depthCopyHeight == height) {
            return true;
        }

        closeDepthCopyTexture();
        GpuDevice device = RenderSystem.tryGetDevice();
        if (device == null) {
            return false;
        }

        depthCopyTexture = device.createTexture(
                () -> "renderbridge:rive_scan_depth",
                GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING,
                TextureFormat.DEPTH32,
                width,
                height,
                1,
                1);
        depthCopyTextureView = device.createTextureView(depthCopyTexture);
        depthCopyWidth = width;
        depthCopyHeight = height;
        return true;
    }

    private static void closeDepthCopyTexture() {
        if (depthCopyTextureView != null) {
            depthCopyTextureView.close();
            depthCopyTextureView = null;
        }
        if (depthCopyTexture != null) {
            depthCopyTexture.close();
            depthCopyTexture = null;
        }
        depthCopyWidth = -1;
        depthCopyHeight = -1;
    }

    /* ── The waves ── */

    private static boolean cleanupExpiredWaves() {
        Iterator<WavePulse> iterator = activeWaves.iterator();
        long now = System.currentTimeMillis();
        while (iterator.hasNext()) {
            WavePulse wavePulse = iterator.next();
            float growthDuration = scaleDuration(BASE_GROWTH_DURATION, wavePulse.paceFactor);
            if ((float) (now - wavePulse.startedAt) >= growthDuration) {
                iterator.remove();
            }
        }
        return !activeWaves.isEmpty();
    }

    /** The source's own pace: the base time over the wave's own multiplier, never under 280 ms. */
    static float scaleDuration(float duration, float paceFactor) {
        return Math.max(MIN_GROWTH_MS, duration / clampSpeed(paceFactor));
    }

    /** The radius the main shell is at, walked out by the source's own quintic ease. */
    static float computeRadius(long start, float duration) {
        float progress = quintOut(timeProgress(start, duration));
        return INITIAL_RADIUS + (viewDistance() - INITIAL_RADIUS) * progress;
    }

    /** The quick shell's radius, at the source's own steeper ease and half the time. */
    static float computeFlickRadius(long start, float duration, float multiplier) {
        float progress = expoInOut(timeProgress(start, duration * multiplier));
        return INITIAL_RADIUS + (viewDistance() - INITIAL_RADIUS) * progress;
    }

    /** How far a wave runs: the source's own floor of 96 blocks, else the render distance. */
    static float viewDistance() {
        MinecraftClient client = MinecraftClient.getInstance();
        int chunks = client == null || client.options == null ? 6 : client.options.getClampedViewDistance();
        return Math.max(96.0F, (chunks + 1) * 16.0F);
    }

    static float timeProgress(long start, float duration) {
        return clamp((float) (System.currentTimeMillis() - start) / duration, 0.0F, 1.0F);
    }

    /** The source's own triangle wave, over the alpha that is left of the wave. */
    static float wave(float value) {
        float clamped = clamp(value, 0.0F, 1.0F);
        return clamped > 0.5F ? (1.0F - clamped) * 2.0F : clamped * 2.0F;
    }

    /** One colour scaled whole - rgb and alpha together - the source's own {@code scaleColor}. */
    static int scaleColor(int color, float factor) {
        float clamped = clamp(factor, 0.0F, 1.0F);
        return rgba(
                Math.round(red(color) * clamped),
                Math.round(green(color) * clamped),
                Math.round(blue(color) * clamped),
                Math.round(255.0F * clamped));
    }

    static float clampSpeed(float speed) {
        return clamp(speed, 0.25F, 2.0F);
    }

    static float quintOut(float value) {
        float t = 1.0F - clamp(value, 0.0F, 1.0F);
        return 1.0F - t * t * t * t * t;
    }

    static float expoInOut(float value) {
        float t = clamp(value, 0.0F, 1.0F);
        if (t <= 0.0F) {
            return 0.0F;
        }
        if (t >= 1.0F) {
            return 1.0F;
        }
        return t < 0.5F
                ? (float) Math.pow(2.0D, 20.0F * t - 10.0F) / 2.0F
                : (2.0F - (float) Math.pow(2.0D, -20.0F * t + 10.0F)) / 2.0F;
    }

    static float clamp(float value, float min, float max) {
        return value < min ? min : Math.min(value, max);
    }

    /* ── Byte packing ── */

    private static void putMatrix(ByteBuffer buffer, Matrix4f matrix) {
        buffer.putFloat(matrix.m00()).putFloat(matrix.m01()).putFloat(matrix.m02()).putFloat(matrix.m03());
        buffer.putFloat(matrix.m10()).putFloat(matrix.m11()).putFloat(matrix.m12()).putFloat(matrix.m13());
        buffer.putFloat(matrix.m20()).putFloat(matrix.m21()).putFloat(matrix.m22()).putFloat(matrix.m23());
        buffer.putFloat(matrix.m30()).putFloat(matrix.m31()).putFloat(matrix.m32()).putFloat(matrix.m33());
    }

    private static void putVec4(ByteBuffer buffer, float x, float y, float z, float w) {
        buffer.putFloat(x).putFloat(y).putFloat(z).putFloat(w);
    }

    private static void putColor(ByteBuffer buffer, int color) {
        buffer.putFloat(red(color) / 255.0F);
        buffer.putFloat(green(color) / 255.0F);
        buffer.putFloat(blue(color) / 255.0F);
        buffer.putFloat(alpha(color) / 255.0F);
    }

    static int red(int color) {
        return (color >> 16) & 0xFF;
    }

    static int green(int color) {
        return (color >> 8) & 0xFF;
    }

    static int blue(int color) {
        return color & 0xFF;
    }

    static int alpha(int color) {
        return (color >>> 24) & 0xFF;
    }

    static int rgba(int red, int green, int blue, int alpha) {
        return ((alpha & 0xFF) << 24) | ((red & 0xFF) << 16) | ((green & 0xFF) << 8) | (blue & 0xFF);
    }

    /** One kill's wave: where it is, when it started and the pace it was born with. */
    private record WavePulse(Vec3d center, long startedAt, float paceFactor) {
    }
}
