package dev.renderbridge.feature.visual.rive;

import dev.renderbridge.feature.visual.particles.AuroraParticlePipelines;
import dev.renderbridge.util.RenderUtils;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.BufferAllocator;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;

import java.awt.Color;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/**
 * The kill effect's sparks, ported 1:1 from the source's {@code FragEffectParticleSystem}.
 *
 * <p><b>What a burst is.</b> Twenty-two sparks thrown from the point of the kill, each with a life
 * of its own ({@value #LIFETIME_MIN_MS}-{@value #LIFETIME_MAX_MS} ms), a random velocity, a drag of
 * {@value #DRAG} a tick and the source's own gravity ({@value #GRAVITY} a tick), and each drawn
 * twice - a soft glow and a small bright core - so a spark reads as a spark and not as a dot. Their
 * colour is <b>grey</b>: the source builds every particle's colour from {@code HSBtoRGB(0, 0, v)},
 * a white walked through {@link RiveEasing#expoInOut} of a random draw, which is why most of a burst
 * is dim and a few sparks are almost white. The module's own {@code Color} row drives the wave and
 * the vignette, not this - that is the source's arrangement too.
 *
 * <p><b>The one thing that is this client's is the quad.</b> The source draws each spark through a
 * glow shader of its own that evaluates {@code (exp(-d² * 4) * 0.7 + exp(-d² * 0.8) * 0.3)} of the
 * quad's own coordinates; this client draws its world billboards through
 * {@link AuroraParticlePipelines#GLOW} instead, so the identical falloff is carried by
 * {@code rive_glow.png}, generated from the source's own formula. Same shape, same sizes, same
 * alphas - the sprite is literally that shader's output, sampled instead of evaluated - and the
 * layer is the one every other trail and glow in this client already uses.
 */
public final class RiveBurst {

    /** The burst the source spawns a kill with. */
    public static final int BURST_COUNT = 22;
    /** The window a spark's own life is drawn from, in milliseconds. */
    public static final int LIFETIME_MIN_MS = 480;
    public static final int LIFETIME_MAX_MS = 900;
    /** How far the source lets a spark fly in its whole life, in blocks. */
    public static final float MAX_FLIGHT = 1.9F;
    /** The pull the source applies per tick. */
    public static final float GRAVITY = 0.012F;
    /** The source's own spread of a spark's speed: the flight over the life of the <i>first</i> spark. */
    static final float SPARK_TICKS = LIFETIME_MIN_MS / 50.0F;
    static final float XZ_MOTION = MAX_FLIGHT / SPARK_TICKS * 1.12F;
    static final float Y_MOTION = MAX_FLIGHT / SPARK_TICKS * 0.31F;
    /** Per tick: the horizontal drag, and the y drag after gravity has been applied. */
    static final double DRAG = 0.99D;
    static final double Y_DRAG = 0.994D;
    /** A spark's size, and the two shapes it is drawn as. */
    static final float SIZE_MIN = 0.035F;
    static final float SIZE_MAX = 0.08F;
    static final float GLOW_ALPHA = 0.38F;
    static final float GLOW_INTENSITY = 0.92F;
    static final float CORE_SCALE = 0.22F;
    static final float CORE_LIFT = 1.8F;
    static final float CORE_ALPHA = 0.9F;
    static final float CORE_ALPHA_GAIN = 1.5F;
    /** Below this a spark's pass is skipped outright. */
    static final float MIN_ALPHA = 0.005F;
    /** The quad batch's own room: a full burst and its cores fit in one. */
    private static final int BATCH_BYTES = 8192;

    private static final Identifier GLOW_TEXTURE = Identifier.of("renderbridge",
            "textures/features/rive/rive_glow.png");

    private final List<Spark> sparks = new ArrayList<>();

    /**
     * The code side of a burst: the source's own arithmetic, so a spark's reach does not depend on
     * how long it happens to live.
     */
    public void spawnBurst(Vec3d center, int lifetimeMin, int lifetimeMax, float maxFlight, int count,
                           float gravity) {
        if (center == null) {
            return;
        }
        int safeLifetimeMin = Math.max(1, lifetimeMin);
        float lifetimeTicks = safeLifetimeMin / 50.0F;
        float maxXzMotion = maxFlight / lifetimeTicks * 1.12F;
        float maxYMotion = maxFlight / lifetimeTicks * 0.31F;

        for (int i = 0; i < count; i++) {
            int lifetime = Math.max(1, randomInt(lifetimeMin, lifetimeMax));
            this.sparks.add(new Spark(center, lifetime, maxXzMotion, maxYMotion, gravity));
        }
    }

    /** One tick of every spark, and the ones whose time is up are dropped. */
    public void tick() {
        if (this.sparks.isEmpty()) {
            return;
        }
        Iterator<Spark> iterator = this.sparks.iterator();
        while (iterator.hasNext()) {
            if (iterator.next().update()) {
                iterator.remove();
            }
        }
    }

    /**
     * A frame of the burst: one glow quad and one core quad per live spark, in one batch.
     *
     * <p>The alphas are the source's own product - a glow at {@value #GLOW_ALPHA} of the spark's
     * alpha times the source's {@value #GLOW_INTENSITY}, and a core at {@value #CORE_ALPHA} of it,
     * lifted by the source's own {@value #CORE_ALPHA_GAIN} and capped at the sprite's own maximum.
     */
    public void render(float partialTicks) {
        if (this.sparks.isEmpty()) {
            return;
        }
        RenderLayer layer = AuroraParticlePipelines.GLOW.apply(GLOW_TEXTURE);
        try (BufferAllocator allocator = new BufferAllocator(BATCH_BYTES)) {
            VertexConsumerProvider.Immediate provider = VertexConsumerProvider.immediate(allocator);
            for (Spark spark : this.sparks) {
                float alpha = spark.alpha();
                if (alpha <= MIN_ALPHA) {
                    continue;
                }
                Vec3d position = spark.renderPos(partialTicks);
                int color = spark.color();

                float glowWidth = spark.size() * 2.0F;
                int glowColor = rgba(red(color), green(color), blue(color),
                        Math.round(255.0F * Math.min(1.0F, alpha * GLOW_ALPHA * GLOW_INTENSITY)));
                billboard(provider, layer, position, glowWidth, glowWidth, glowColor);

                float coreWidth = spark.size() * CORE_SCALE * CORE_LIFT * 2.0F;
                int coreColor = rgba(red(color), green(color), blue(color),
                        Math.round(255.0F * Math.min(1.0F, alpha * CORE_ALPHA * CORE_ALPHA_GAIN)));
                billboard(provider, layer, position, coreWidth, coreWidth, coreColor);
            }
            provider.draw(layer);
        }
    }

    public void clear() {
        this.sparks.clear();
    }

    /** How many sparks are alive; the module's own bookkeeping and the tests'. */
    public int size() {
        return this.sparks.size();
    }

    /** One camera-facing quad carrying the sprite, inside the batch's own provider. */
    private static void billboard(VertexConsumerProvider.Immediate provider, RenderLayer layer, Vec3d position,
                                  float width, float height, int color) {
        if (width <= 0.0F || height <= 0.0F || alpha(color) <= 0) {
            return;
        }
        VertexConsumer buffer = provider.getBuffer(layer);

        MatrixStack matrices = RenderUtils.matrixFrom(position.x, position.y, position.z);
        Matrix4f matrix = matrices.peek().getPositionMatrix();

        float halfWidth = width / 2.0F;
        float halfHeight = height / 2.0F;
        float red = red(color) / 255.0F;
        float green = green(color) / 255.0F;
        float blue = blue(color) / 255.0F;
        float alpha = alpha(color) / 255.0F;

        buffer.vertex(matrix, -halfWidth, -halfHeight, 0.0F).texture(0.0F, 0.0F)
                .color(red, green, blue, alpha);
        buffer.vertex(matrix, halfWidth, -halfHeight, 0.0F).texture(1.0F, 0.0F)
                .color(red, green, blue, alpha);
        buffer.vertex(matrix, halfWidth, halfHeight, 0.0F).texture(1.0F, 1.0F)
                .color(red, green, blue, alpha);
        buffer.vertex(matrix, -halfWidth, halfHeight, 0.0F).texture(0.0F, 1.0F)
                .color(red, green, blue, alpha);
    }

    private static int randomInt(int min, int max) {
        return min >= max ? min : ThreadLocalRandom.current().nextInt(min, max);
    }

    private static float randomFloat(float min, float max) {
        return min >= max ? min : (float) ThreadLocalRandom.current().nextDouble(min, max);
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

    /** One spark: where it is, where it was, how it moves and how long it has left. */
    private static final class Spark {
        private double prevX;
        private double prevY;
        private double prevZ;
        private double posX;
        private double posY;
        private double posZ;
        private double motionX;
        private double motionY;
        private double motionZ;
        private final int maxTime;
        private final float gravity;
        private final int baseColor;
        private final float baseSize;
        private final long createdMillis = System.currentTimeMillis();

        private Spark(Vec3d spawnPos, int maxTime, float motionXzSpeedMax, float motionYSpeedMax, float gravity) {
            this.posX = spawnPos.x;
            this.posY = spawnPos.y;
            this.posZ = spawnPos.z;
            this.prevX = spawnPos.x;
            this.prevY = spawnPos.y;
            this.prevZ = spawnPos.z;
            this.motionX = randomFloat(-motionXzSpeedMax, motionXzSpeedMax);
            this.motionY = randomFloat(-motionYSpeedMax / 4.0F, motionYSpeedMax);
            this.motionZ = randomFloat(-motionXzSpeedMax, motionXzSpeedMax);
            this.maxTime = maxTime;
            this.gravity = gravity;
            this.baseColor = Color.HSBtoRGB(0.0F, 0.0F,
                    RiveEasing.expoInOut(ThreadLocalRandom.current().nextFloat()));
            this.baseSize = randomFloat(SIZE_MIN, SIZE_MAX);
        }

        /** One tick of flight; true when the spark's time is up. */
        private boolean update() {
            this.prevX = this.posX;
            this.prevY = this.posY;
            this.prevZ = this.posZ;
            this.posX += this.motionX;
            this.posY += this.motionY;
            this.posZ += this.motionZ;
            this.motionX *= DRAG;
            this.motionY = (this.motionY - this.gravity) * Y_DRAG;
            this.motionZ *= DRAG;
            return System.currentTimeMillis() - this.createdMillis >= this.maxTime;
        }

        private Vec3d renderPos(float partialTicks) {
            float delta = MathHelper.clamp(partialTicks, 0.0F, 1.0F);
            return new Vec3d(
                    MathHelper.lerp(delta, this.prevX, this.posX),
                    MathHelper.lerp(delta, this.prevY, this.posY),
                    MathHelper.lerp(delta, this.prevZ, this.posZ));
        }

        private float alpha() {
            return 1.0F - Math.min(
                    (float) (System.currentTimeMillis() - this.createdMillis) / (float) this.maxTime, 1.0F);
        }

        /** The spark's ink: its own grey dimmed by how much of its life is left. */
        private int color() {
            float factor = alpha();
            return rgba(
                    Math.round(red(this.baseColor) * factor),
                    Math.round(green(this.baseColor) * factor),
                    Math.round(blue(this.baseColor) * factor),
                    Math.round(255.0F * factor));
        }

        private float size() {
            return this.baseSize;
        }
    }
}
