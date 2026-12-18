package dev.renderbridge.feature.visual;

import dev.renderbridge.config.BooleanSettingEntry;
import dev.renderbridge.config.ModeSettingEntry;
import dev.renderbridge.config.NumberSettingEntry;
import dev.renderbridge.event.events.GameRenderListener;
import dev.renderbridge.event.events.TickListener;
import dev.renderbridge.feature.Feature;
import dev.renderbridge.feature.FeatureCategory;
import dev.renderbridge.util.ProtectedText;
import dev.renderbridge.feature.visual.particles.AuroraParticlePipelines;
import dev.renderbridge.gui.zxzx.api.utils.animation.AnimationUtil;
import dev.renderbridge.gui.zxzx.api.utils.animation.Easing;
import dev.renderbridge.gui.zxzx.api.utils.color.UIColors;
import dev.renderbridge.util.RenderUtils;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayDeque;

public final class CrimsonTargetFeature extends Feature implements TickListener, GameRenderListener {
    private enum Mode { Marker, Diamond, Comets }
    private enum Animation { In, Out, None }
    private final ModeSettingEntry<Mode> mode = new ModeSettingEntry<>("Mode", Mode.Marker, Mode.class);
    private final ModeSettingEntry<Animation> animation = new ModeSettingEntry<>("Animation", Animation.In, Animation.class);
    private final NumberSettingEntry duration = new NumberSettingEntry("Duration", 1, 20, 3, 1);
    private final NumberSettingEntry size = new NumberSettingEntry("Size", 0.1, 2, 1, 0.1);
    private final NumberSettingEntry inSize = new NumberSettingEntry("In size", 0, 1, 0, 0.1)
        .setVisible(() -> animation.isMode(Animation.In));
    private final NumberSettingEntry outSize = new NumberSettingEntry("Out size", 1, 2, 2, 0.1)
        .setVisible(() -> animation.isMode(Animation.Out));
    private final BooleanSettingEntry lastPosition = new BooleanSettingEntry("Last position", true);
    private final AnimationUtil opacity = new AnimationUtil();
    private final AnimationUtil extent = new AnimationUtil();
    private static final long TRAIL_SAMPLE_NS = 12_000_000L;
    private static final long TRAIL_LIFE_NS = 240_000_000L;
    private final ArrayDeque<TrailSample> trail = new ArrayDeque<>();
    private LivingEntity target;
    private ClientWorld world;
    private Vec3d center;
    private boolean pointed;
    private boolean reverse;
    private float spin, previousSpin, speed = 1f, orbit, previousOrbit;

    public CrimsonTargetFeature() {
        super(
                // "Target ESP"
                ProtectedText.fromInts(new int[]{0x4A,0x76,0x7E,0x62,0x67,0x4F,0x10,0x6C,0x75,0x0F}),
                "Marks the living entity under your crosshair.", -1, FeatureCategory.VISUAL);
        mode.setDescription("Draw a round marker, a diamond, or orbiting comets.");
        animation.setDescription("Choose how the marker changes size when it appears or disappears.");
        duration.setDescription("Set how many ticks the marker animation takes.");
        size.setDescription("Scale the marker around the target.");
        inSize.setDescription("Set the marker's starting size when it appears.");
        outSize.setDescription("Set the marker's final size as it disappears.");
        lastPosition.setDescription("Let the marker fade at the last known position after losing the target.");
        addSettings(mode, animation, duration, size, inSize, outSize, lastPosition);
    }

    @Override public void onEnable() {
        eventBus.add(TickListener.class, this);
        eventBus.add(GameRenderListener.class, this);
        super.onEnable();
    }

    @Override public void onDisable() {
        eventBus.remove(TickListener.class, this);
        eventBus.remove(GameRenderListener.class, this);
        clear();
        world = null;
        super.onDisable();
    }

    private void clear() {
        target = null;
        center = null;
        trail.clear();
        opacity.setValue(0);
        extent.setValue(0);
    }

    @Override public void onTick() {
        if (world != mc.world) {
            clear();
            world = mc.world;
        }
        LivingEntity selected = mc.crosshairTarget instanceof EntityHitResult hit
                && hit.getEntity() instanceof LivingEntity entity && entity.isAlive()
                && entity.getEntityWorld() == world ? entity : null;
        pointed = selected != null;
        if (pointed && selected != target) {
            target = selected;
            center = null;
            trail.clear();
            if (opacity.getValue() <= 0.001) extent.setValue(restingSize());
        }
        previousSpin = spin;
        previousOrbit = orbit;
        orbit = (orbit + 15f) % 360f;
        if (opacity.getValue() > 0.8) {
            spin += speed;
            if (speed > 25) reverse = true;
            if (speed < -25) reverse = false;
        }
        speed = (float) ((speed + (reverse ? -0.5 : 0.5)) * opacity.getValue());
    }

    private float restingSize() {
        return switch (animation.getMode()) {
            case In -> inSize.getValueFloat();
            case Out -> outSize.getValueFloat();
            case None -> size.getValueFloat();
        };
    }

    @Override public void onGameRender(GameRenderEvent event) {
        if (target == null || world != mc.world) return;
        opacity.update();
        extent.update();
        long millis = duration.getValueLong() * 50;
        opacity.run(pointed ? 1 : 0, millis, Easing.SINE_OUT);
        extent.run(pointed ? size.getValueFloat() : restingSize(), millis, Easing.SINE_OUT);
        float alpha = (float) opacity.getValue();
        if (!pointed && alpha <= 0.001f) {
            clear();
            return;
        }
        if (pointed || !lastPosition.getValue() || center == null) {
            center = target.getLerpedPos(event.delta).add(0, target.getHeight() / 2.0, 0);
        }
        var camera = mc.gameRenderer.getCamera();
        Vec3d forward = Vec3d.fromPolar(camera.getPitch(), camera.getYaw());
        var plane = FrontPlane.forBounds(camera.getCameraPos(), forward, center,
            target.getWidth() * .5, target.getHeight() * .5);
        float markerSize = (float) extent.getValue();
        if (mode.isMode(Mode.Comets)) {
            drawComets(markerSize, alpha, MathHelper.lerpAngleDegrees(event.delta, previousOrbit, orbit), plane);
            return;
        }
        trail.clear();
        var marker = plane.place(center);
        if (marker == null) return;
        var matrices = CrimsonQuads.facing(marker.position());
        matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(MathHelper.lerp(event.delta, previousSpin, spin)));
        int opacityByte = Math.round(alpha * 255);
        int primary = UIColors.primary(opacityByte).getRGB();
        int secondary = UIColors.secondary(opacityByte).getRGB();
        var atlas = CrimsonQuads.texture(mode.isMode(Mode.Diamond) ? "target/square_target_esp" : "target/rounded_target_esp");
        CrimsonQuads.draw(matrices, atlas, markerSize * 0.5f * marker.scale(), primary, secondary, primary, secondary);
    }

    private void drawComets(float markerSize, float alpha, float angle, FrontPlane plane) {
        double radius = target.getWidth() * markerSize * 1.15;
        double height = target.getHeight() * markerSize * 0.4;
        Comet[] heads = new Comet[3];
        for (int i = 0; i < heads.length; i++) {
            float phase = angle + i * 180;
            double radians = Math.toRadians(phase);
            double x = Math.cos(radians) * radius * (i == 2 ? -1 : 1);
            double y = switch (i) {
                case 0 -> Math.sin(Math.toRadians(angle)) * height;
                case 2 -> -Math.sin(Math.toRadians(angle)) * height;
                default -> Math.cos(radians) * radius / 3;
            };
            heads[i] = new Comet(center.add(x, y, Math.sin(radians) * radius), (int) phase);
        }
        long now = System.nanoTime();
        while (!trail.isEmpty() && now - trail.getFirst().time() >= TRAIL_LIFE_NS) trail.removeFirst();
        RenderUtils.drawLayer(AuroraParticlePipelines.WORLD_PARTICLES_GLOW.apply(CrimsonQuads.texture("particles/glow")),
            vertices -> {
                for (TrailSample sample : trail) {
                    float fade = 1f - (now - sample.time()) / (float) TRAIL_LIFE_NS;
                    for (Comet comet : sample.comets()) {
                        emitComet(vertices, comet, alpha * fade, Math.max(.10f, .25f * fade), plane);
                    }
                }
                for (Comet head : heads) emitComet(vertices, head, alpha, .25f, plane);
            });
        if (trail.isEmpty() || now - trail.getLast().time() >= TRAIL_SAMPLE_NS) {
            trail.addLast(new TrailSample(now, heads));
        }
    }

    private static void emitComet(VertexConsumer vertices, Comet comet, float alpha, float size, FrontPlane plane) {
        var marker = plane.place(comet.position);
        if (marker == null) return;
        int tint = UIColors.gradient(comet.phase, Math.round(alpha * 255)).getRGB();
        CrimsonQuads.emit(vertices, CrimsonQuads.facing(marker.position()), size * marker.scale(), tint, tint, tint, tint);
    }

    // Keep the same screen position and apparent size while moving each sprite in front of
    // the target's bounds. The layer still uses the world's depth buffer for foreground blocks.
    record FrontPlane(Vec3d origin, Vec3d forward, double depth) {
        private static final double NEAR = .08;

        static FrontPlane forBounds(Vec3d origin, Vec3d forward, Vec3d center, double halfWidth, double halfHeight) {
            double nearExtent = (Math.abs(forward.x) + Math.abs(forward.z)) * halfWidth
                + Math.abs(forward.y) * halfHeight;
            return new FrontPlane(origin, forward,
                Math.max(NEAR, center.subtract(origin).dotProduct(forward) - nearExtent - .04));
        }

        Marker place(Vec3d position) {
            Vec3d ray = position.subtract(origin);
            double viewDepth = ray.dotProduct(forward);
            if (viewDepth <= NEAR) return null;
            double scale = Math.min(1, depth / viewDepth);
            return new Marker(scale == 1 ? position : origin.add(ray.multiply(scale)), (float) scale);
        }
    }

    record Marker(Vec3d position, float scale) {}
    private record TrailSample(long time, Comet[] comets) {}
    private record Comet(Vec3d position, int phase) {}
}
