package dev.renderbridge.feature.visual;

import dev.renderbridge.gui.zxzx.client.ui.theme.basic.CrimsonTheme;

import dev.renderbridge.config.BooleanSettingEntry;
import dev.renderbridge.config.ColorSettingEntry;
import dev.renderbridge.config.FriendStore;
import dev.renderbridge.config.ModeSettingEntry;
import dev.renderbridge.config.NumberSettingEntry;
import dev.renderbridge.engine.DynamicLightingEngine;
import dev.renderbridge.event.events.GameRenderListener;
import dev.renderbridge.event.events.TickListener;
import dev.renderbridge.feature.Feature;
import dev.renderbridge.feature.FeatureCategory;
import dev.renderbridge.feature.visual.particles.AuroraParticlePipelines;
import dev.renderbridge.gui.GuiText;
import dev.renderbridge.feature.visual.particles.AuroraWorldMatrices;
import dev.renderbridge.util.ProtectedText;
import dev.renderbridge.util.RenderUtils;
import dev.renderbridge.util.VeilHush;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.BufferAllocator;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;

import java.awt.Color;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/**
 * Dash Trail — a 1:1 port of Releon's module of the same name: Vega-style dash pieces shed behind a
 * fast-moving player, each one a spinning texture billboard that drifts, fades and is lit by a bloom
 * pass, with a cloud of sparks around it while it is young.
 *
 * <p><b>What came over 1:1 is the numbers, the motion and the sprites.</b> The trigger is the source's
 * own ({@value #MIN_DASH_SPEED} blocks of horizontal travel between two ticks, and nothing at all past
 * {@value #MAX_STEP_LENGTH_SQR} of squared distance, which is a teleport rather than a dash), the
 * pieces are spawned evenly along that step (one per {@value #MIN_DASH_SPEED}, capped at
 * {@value #MAX_PIECES_PER_TICK}) at the source's own scatter, they carry the source's own lifetime
 * ({@code 550 + 0..300 ms} times the {@code Dash Length} row), colour, scale and drift, and the
 * {@value #MAX_CUBICS}-piece ceiling is the source's. Each piece's motion is handed down from the piece
 * behind it when {@code Motion Smoothing} is on, decays by {@value #MOTION_DECAY} a tick, splits its y
 * by its own sign ({@value #SPAWN_UP_SPLIT} while it is not falling) and moves
 * {@value #MOTION_STEP} times itself - the source's own chain, and the thing a wrong port gets wrong.
 *
 * <p><b>It is drawn with its textures, and that is the half a copy of it gets wrong.</b> Every piece is
 * a camera-facing quad carrying its own sprite ({@code dashcubic*}, or one of the five animated groups,
 * which cycle through their frames over the piece's own lifetime), spun by the source's own rotation
 * (the motion's bearing less {@value #ROTATION_LEAD} degrees), through a depth-tested textured layer
 * ({@link AuroraParticlePipelines#GHOST}) - so a piece behind terrain is hidden by it, which is what the
 * source's own `GHOSTS_ESP` pipeline is for. The bloom passes ring it with
 * {@code dashbloomsample.png} and the sparks with {@code dashbloom.png}, both through the same glow
 * layer the client's other world billboards use, and the segments the {@code Dash Segments} row adds are
 * gradient lines that fade to nothing at their far end. Nothing here draws an untextured quad: a white
 * plate where a dash piece should be is the tell of a port that kept the geometry and lost the art.
 *
 * <p><b>The plumbing is this client's.</b> Releon's one colour row is four channels here (this client's
 * entries have no colour picker and nothing else could tune the alpha), each of its switches is one of
 * ours, and {@code Friends} is the friend list the friend key adds to
 * ({@link FriendStore}) - a row that is <i>read</i>, because a switch nothing consults is a switch that
 * lies. The pieces are batched one buffer per sprite, the source's own arrangement
 * (it ends its buffer source once per render type it used), so a frame with a dozen sprites still costs
 * a handful of draw calls and not one per piece.
 */
public final class SkeinCascadeFeature extends Feature implements GameRenderListener, TickListener {

    /** The sprite root, under this client's own namespace. */
    private static final String ROOT = "textures/features/dashtrail/";
    /** The bloom sprite (the soft ring) and the spark sprite (a dot), the source's own two. */
    private static final Identifier BLOOM_TEXTURE = texture("dashbloomsample.png");
    private static final Identifier DOT_TEXTURE = texture("dashbloom.png");

    /** A sprite's own pixels are worth this many blocks each, the source's own scale. */
    private static final float BASE_PIXEL_SCALE = 0.0033F;
    /** Below this much horizontal travel between two ticks nothing was dashed. */
    private static final double MIN_DASH_SPEED = 0.08D;
    /** A step past this is a teleport, not a dash, and is not drawn. */
    private static final double MAX_STEP_LENGTH_SQR = 36.0D;
    /** One piece is spawned per this much travel, never more than {@value #MAX_PIECES_PER_TICK}. */
    private static final int MAX_PIECES_PER_TICK = 16;
    /** The live piece ceiling, the source's own. */
    private static final int MAX_CUBICS = 420;

    /** {@code Client} mode's two ends: the Crimson theme colors. */
    private static final int CLIENT_COLOR_FIRST = CrimsonTheme.PRIMARY.getRGB();
    private static final int CLIENT_COLOR_SECOND = CrimsonTheme.SECONDARY.getRGB();
    /** The wave {@code Client} walks between them, and {@code Rainbow}'s own cycle. */
    private static final float CLIENT_WAVE_PERIOD_MS = 520.0F;
    private static final long RAINBOW_PERIOD_MS = 1600L;
    private static final float RAINBOW_SATURATION = 0.82F;
    private static final float PALETTE_SATURATION = 0.95F;

    /** A piece's scatter around the player, and the share of the step it inherits as motion. */
    private static final double SPAWN_SPREAD = 0.175D;
    private static final double SPAWN_JITTER = 0.0875D;
    private static final double SPAWN_HEIGHT_SPLIT = 3.0D;
    private static final double SPAWN_HEIGHT_RANGE = 4.0D;
    private static final double SPAWN_HEIGHT_SHARE = 0.7D;
    private static final double SPAWN_MOTION_SHARE = 0.04D;
    private static final float SPAWN_SCALE_FLOOR = 0.86F;
    private static final float SPAWN_SCALE_SPREAD = 0.34F;
    /** A piece's lifetime: {@code 550 + 0..300 ms}, times the {@code Dash Length} row. */
    private static final int LIFETIME_BASE_MS = 550;
    private static final int LIFETIME_SPREAD_MS = 300;

    /** The drift: the motion decays by this a tick and carries the piece five times itself. */
    private static final double MOTION_DECAY = 1.05D;
    private static final double MOTION_STEP = 5.0D;
    /** A falling piece keeps its own y; a rising one is split by this much, the source's own. */
    private static final double RISE_DIVIDER = 3.5D;
    /** Below this much horizontal motion a piece's bearing is meaningless and its spin is random. */
    private static final double ROTATION_FLAT_MOTION = 5.0E-4D;
    /** The spin's own lead angle: a piece trails the direction it is moving in. */
    private static final float ROTATION_LEAD = 60.0F;

    /** Sparks: how long one lives, how fast it leaves its centre and how thick its segment is. */
    private static final double SPARK_LIFE_MS = 1000.0D;
    private static final double SPARK_SPEED_DIVISOR = 50.0D;
    private static final float SPARK_SIZE_FLOOR = 0.052F;
    private static final float SPARK_SIZE_ALPHA = 0.07F;
    private static final float SPARK_SEGMENT_WIDTH = 2.0F;
    /** Sparks are shed only while a piece is this young, and only on 7 spawns in 12. */
    private static final float SPARK_YOUNG = 0.3F;
    private static final int SPARK_CHANCE = 12;
    private static final int SPARK_CHANCE_FLOOR = 5;

    /** The main quad's ink: the piece's colour carried this far toward white, at this much alpha. */
    private static final float MAIN_WHITE_MIX = 0.34F;
    private static final float MAIN_ALPHA = 0.92F;
    /** The bloom's two passes, and the spark's own mix. */
    private static final float BLOOM_WHITE_MIX = 0.18F;
    private static final float BLOOM_ALPHA = 0.13F;
    private static final float BLOOM_SPREAD = 0.58F;
    private static final float GLOW_WHITE_MIX = 0.10F;
    private static final float GLOW_ALPHA = 0.18F;
    private static final float GLOW_SCALE_FLOOR = 1.05F;
    private static final float GLOW_SCALE_SPREAD = 1.85F;
    private static final float SPARK_WHITE_MIX = 0.45F;
    private static final float SPARK_ALPHA = 0.72F;

    /** The alpha ramps a piece's life walks: in over the first, out over the last, of its progress. */
    private static final float FADE_IN = 0.08F;
    private static final float FADE_OUT = 0.72F;
    /** A piece dimmer than this is not drawn at all, and neither is a zero-sized quad. */
    private static final float MIN_ALPHA = 0.02F;
    private static final float MIN_SPARK_ALPHA = 0.01F;
    private static final float MIN_QUAD_SIZE = 0.001F;
    /** The quad batch's own room: a full list of pieces and their bloom rings fit in one. */
    private static final int BATCH_BYTES = 16384;

    private static final int OPAQUE_WHITE = 0xFFFFFFFF;

    /** The twenty-one still sprites, each with the size the source declares for it. */
    private static final TextureInfo[] STATIC_TEXTURES = new TextureInfo[]{
            cubic(1, 48, 48),
            cubic(2, 48, 48),
            cubic(3, 48, 48),
            cubic(4, 96, 48),
            cubic(5, 96, 48),
            cubic(6, 96, 48),
            cubic(7, 96, 48),
            cubic(8, 96, 48),
            cubic(9, 96, 48),
            cubic(10, 96, 48),
            cubic(11, 96, 48),
            cubic(12, 96, 48),
            cubic(13, 96, 96),
            cubic(14, 96, 96),
            cubic(15, 96, 96),
            cubic(16, 96, 96),
            cubic(17, 44, 48),
            cubic(18, 44, 48),
            cubic(19, 44, 48),
            cubic(20, 44, 48),
            cubic(21, 44, 48)
    };

    /** The five animated groups, each a frame strip the piece cycles through, the source's own. */
    private static final TextureInfo[][] ANIMATED_TEXTURES = new TextureInfo[][]{
            group(1, 11, 144, 48),
            group(2, 23, 48, 48),
            group(3, 32, 96, 48),
            group(4, 16, 48, 48),
            group(5, 32, 48, 48)
    };

    /** The rows, the source's own names and defaults (see the round note in {@code AGENTS.md}). */
    private final BooleanSettingEntry self = new BooleanSettingEntry(
            ProtectedText.fromInts(new int[]{0x4D, 0x72, 0x60, 0x63}), true);
    private final BooleanSettingEntry players = new BooleanSettingEntry(
            ProtectedText.fromInts(new int[]{0x4E, 0x7B, 0x6D, 0x7C, 0x67, 0x49, 0x43}), false);
    private final BooleanSettingEntry friends = new BooleanSettingEntry(
            ProtectedText.fromInts(new int[]{0x58, 0x65, 0x65, 0x60, 0x6C, 0x5F, 0x43}), true);

    /** The source's four colour modes, `Random Palette` first so a stored index never moves. */
    enum ColorMode {
        RandomPalette,
        Custom,
        Client,
        Rainbow
    }

    private final ModeSettingEntry<ColorMode> colorMode = new ModeSettingEntry<>(
            ProtectedText.fromInts(new int[]{0x5D, 0x78, 0x60, 0x6A, 0x70, 0x1B, 0x7D, 0x46, 0x42, 0x3A}),
            ColorMode.Client, ColorMode.class);

    /** The source's one `Pick Color` — `new Color(170, 40, 255, 255)` — in three channels. */
    private final NumberSettingEntry pickRed = new NumberSettingEntry(
            ProtectedText.fromInts(new int[]{0x5D, 0x78, 0x60, 0x6A, 0x70, 0x1B, 0x62}), 0, 255, CrimsonTheme.PRIMARY.getRed(), 1);
    private final NumberSettingEntry pickGreen = new NumberSettingEntry(
            ProtectedText.fromInts(new int[]{0x5D, 0x78, 0x60, 0x6A, 0x70, 0x1B, 0x77}), 0, 255, CrimsonTheme.PRIMARY.getGreen(), 1);
    private final NumberSettingEntry pickBlue = new NumberSettingEntry(
            ProtectedText.fromInts(new int[]{0x5D, 0x78, 0x60, 0x6A, 0x70, 0x1B, 0x72}), 0, 255, CrimsonTheme.PRIMARY.getBlue(), 1);

    /** The source's `Pick Color` as one picker row: the three channels above are its storage. */
    private final ColorSettingEntry pickColor = new ColorSettingEntry(
            GuiText.COLOR, pickRed, pickGreen, pickBlue).visibleWhen(this::customColourShown);

    private final NumberSettingEntry maxDistance = new NumberSettingEntry(
            ProtectedText.fromInts(new int[]{0x53, 0x76, 0x74, 0x25, 0x46, 0x52, 0x43, 0x5D, 0x47, 0x31, 0x37, 0x28}),
            15.0, 100.0, 25.0, 1.0);
    private final BooleanSettingEntry motionSmoothing = new BooleanSettingEntry(
            ProtectedText.fromInts(new int[]{0x53, 0x78, 0x78, 0x6C, 0x6D, 0x55, 0x10, 0x7A, 0x4B, 0x30, 0x3B, 0x39,
                    0x22, 0x2A, 0x16, 0x16}), false);
    private final BooleanSettingEntry dashSegments = new BooleanSettingEntry(
            ProtectedText.fromInts(new int[]{0x5A, 0x76, 0x7F, 0x6D, 0x22, 0x68, 0x55, 0x4E, 0x4B, 0x3A, 0x3A, 0x39,
                    0x39}), false);
    private final BooleanSettingEntry dashDots = new BooleanSettingEntry(
            ProtectedText.fromInts(new int[]{0x5A, 0x76, 0x7F, 0x6D, 0x22, 0x7F, 0x5F, 0x5D, 0x55}), true);
    private final BooleanSettingEntry lighting = new BooleanSettingEntry(
            ProtectedText.fromInts(new int[]{0x52, 0x7E, 0x6B, 0x6D, 0x76, 0x52, 0x5E, 0x4E}), true);
    private final NumberSettingEntry dashLength = new NumberSettingEntry(
            ProtectedText.fromInts(new int[]{0x5A, 0x76, 0x7F, 0x6D, 0x22, 0x77, 0x55, 0x47, 0x41, 0x2B, 0x3C}),
            0.5, 1.5, 0.75, 0.05);

    /** The generator the source seeds with its own constant, so the same dash looks the same. */
    private final Random random = new Random(1234567891L);
    private final List<DashCubic> dashCubics = new ArrayList<>();
    private final Map<Integer, Vec3d> lastPositions = new HashMap<>();
    private final Set<Integer> seenPlayerIds = new HashSet<>();
    /** The sprites this frame really drew, in first-use order: one flush each, the source's own. */
    private final Set<RenderLayer> usedLayers = new LinkedHashSet<>();
    private final FriendStore friendList;

    public SkeinCascadeFeature() {
        super(
                ProtectedText.fromInts(new int[]{0x5A, 0x76, 0x7F, 0x6D, 0x22, 0x6F, 0x42, 0x48, 0x4F, 0x33}),
                ProtectedText.fromInts(new int[]{0x5A, 0x65, 0x6D, 0x72, 0x71, 0x1B, 0x54, 0x48, 0x55, 0x37,
                        0x74, 0x39, 0x38, 0x22, 0x11, 0x1D, 0x4E, 0x17, 0xFD, 0xE7, 0xE6, 0xE2, 0xE3, 0xD5, 0xD3,
                        0xDC, 0x84, 0xBF, 0xBF, 0xBB, 0xA1, 0xAF, 0x9A, 0xD7, 0x81, 0x8A, 0x94, 0x72, 0x7E, 0x6E,
                        0x26, 0x4F, 0x58, 0x4C, 0x53, 0x46, 0x2A, 0x22, 0x60}),
                -1,
                FeatureCategory.VISUAL
        );
        // The source's own visibility: nothing about a target is worth showing while every target row
        // is off, the custom colour only matters under `Custom`, and the range only under a row that
        // looks at another player.
        colorMode.setVisible(this::hasAnyTargetEnabled);
        pickRed.setVisible(ColorSettingEntry.channelsVisible(this::customColourShown));
        pickGreen.setVisible(ColorSettingEntry.channelsVisible(this::customColourShown));
        pickBlue.setVisible(ColorSettingEntry.channelsVisible(this::customColourShown));
        maxDistance.setVisible(() -> players.getValue() || friends.getValue());
        motionSmoothing.setVisible(this::hasAnyTargetEnabled);
        dashSegments.setVisible(this::hasAnyTargetEnabled);
        dashDots.setVisible(this::hasAnyTargetEnabled);
        lighting.setVisible(this::hasAnyTargetEnabled);
        dashLength.setVisible(this::hasAnyTargetEnabled);
        addSettings(self, players, friends, colorMode, pickRed, pickGreen, pickBlue, maxDistance,
                motionSmoothing, dashSegments, dashDots, lighting, dashLength, pickColor);
        friendList = DynamicLightingEngine.INSTANCE.getFriendManager();
    }

    private boolean customColourShown() {
        return colorMode.isMode(ColorMode.Custom) && hasAnyTargetEnabled();
    }

    /* ── The hooks ── */

    @Override
    public void onEnable() {
        eventBus.add(GameRenderListener.class, this);
        eventBus.add(TickListener.class, this);
        super.onEnable();
    }

    /** Nothing is left between two dashes: a switched-off module holds no pieces and no memory. */
    @Override
    public void onDisable() {
        eventBus.remove(GameRenderListener.class, this);
        eventBus.remove(TickListener.class, this);
        dashCubics.clear();
        lastPositions.clear();
        usedLayers.clear();
        super.onDisable();
    }

    @Override
    public void onTick() {
        if (mc.world == null || mc.player == null) {
            dashCubics.clear();
            lastPositions.clear();
            return;
        }

        if (hasAnyTargetEnabled()) {
            seenPlayerIds.clear();
            for (PlayerEntity player : mc.world.getPlayers()) {
                if (!isTarget(player)) {
                    continue;
                }
                seenPlayerIds.add(player.getId());
                trackPlayer(player);
            }
            // A player who left (or stopped being a target) takes their last position with them, so the
            // next dash starts from where they are now and not from a step across the world.
            lastPositions.keySet().removeIf(id -> !seenPlayerIds.contains(id));
        } else {
            lastPositions.clear();
        }
        tickCubics();
    }

    @Override
    public void onGameRender(GameRenderListener.GameRenderEvent event) {
        if (VeilHush.mutesVista()) return;
        long now = System.currentTimeMillis();
        dashCubics.removeIf(cubic -> cubic.isDead(now));
        if (dashCubics.isEmpty() || mc.gameRenderer == null) {
            return;
        }

        float tickDelta = event.delta;
        boolean renderDots = dashDots.getValue();
        boolean renderSegments = dashSegments.getValue();
        boolean renderLighting = lighting.getValue();
        // The view the segment lines are drawn through, built only when that row is on: a spark's
        // segment is the one part of this module drawn with the client's own line path.
        Matrix4f view = renderSegments
                ? AuroraWorldMatrices.cameraView(
                        mc.gameRenderer.getCamera().getYaw(), mc.gameRenderer.getCamera().getPitch()
                ).peek().getPositionMatrix()
                : null;

        usedLayers.clear();
        try (BufferAllocator allocator = new BufferAllocator(BATCH_BYTES)) {
            VertexConsumerProvider.Immediate provider = VertexConsumerProvider.immediate(allocator);

            for (DashCubic cubic : dashCubics) {
                float progress = cubic.progress(now);
                float alpha = dashAlpha(progress);
                if (alpha <= MIN_ALPHA) {
                    continue;
                }

                Vec3d pos = cubic.renderPos(tickDelta);
                TextureInfo sprite = cubic.texture.get(now);
                float sizeAlpha = easeOutQuad(alpha);
                float width = sprite.width() * BASE_PIXEL_SCALE * cubic.scale * sizeAlpha;
                float height = sprite.height() * BASE_PIXEL_SCALE * cubic.scale * sizeAlpha;
                int mainColour = multAlpha(lerpColor(cubic.color, OPAQUE_WHITE, MAIN_WHITE_MIX), alpha * MAIN_ALPHA);
                billboard(provider, AuroraParticlePipelines.GHOST.apply(sprite.id()), pos, width, height,
                        cubic.rotation, mainColour);

                renderBloom(provider, pos, cubic.color, alpha, progress, width, height, renderLighting);
                if (renderDots || renderSegments) {
                    renderSparks(provider, view, cubic, pos, tickDelta, alpha, renderDots, renderSegments);
                }
            }

            // One flush per sprite, in first-use order: the source's own arrangement, and what keeps a
            // frame's cost a handful of draw calls instead of one per piece.
            for (RenderLayer layer : usedLayers) {
                provider.draw(layer);
            }
        }
    }

    /* ── Tracking ── */

    /**
     * One player's step since the last tick, and the pieces it is worth.
     *
     * <p>A player who did not dash is not drawn for: the step has to be horizontal and short. The
     * piece count is the source's own - one per {@value #MIN_DASH_SPEED} of travel, at least one and
     * never more than {@value #MAX_PIECES_PER_TICK} - and they are placed evenly along the step, so a
     * fast dash leaves an unbroken line instead of a single sprite at its end.
     */
    private void trackPlayer(PlayerEntity player) {
        Vec3d current = new Vec3d(player.getX(), player.getY(), player.getZ());
        Vec3d previous = lastPositions.put(player.getId(), current);
        if (previous == null) {
            return;
        }

        Vec3d delta = current.subtract(previous);
        if (!dashed(delta)) {
            return;
        }

        int count = pieceCount(delta);
        boolean addSparks = dashSegments.getValue() || dashDots.getValue();
        for (int i = 0; i < count; i++) {
            float offset = count == 1 ? 0.0F : (float) i / (float) count;
            spawnCubic(player, current, delta, offset, addSparks);
        }
        trimCubics();
    }

    /**
     * The source's own spawn: a piece is scattered around the player's own body, one third of their
     * height up with a little of its own jitter, and it leaves with a twentieth of the step's motion.
     *
     * <p>The order of the generator's calls is part of the port - the source seeds it with a constant,
     * so the same dash draws the same pieces - and so is the body height it is scattered around.
     */
    private void spawnCubic(PlayerEntity player, Vec3d current, Vec3d delta, float offset, boolean addSparks) {
        double height = player.getHeight();
        double x = current.x - delta.x * offset + randomRange(SPAWN_SPREAD) - SPAWN_JITTER;
        double y = current.y - delta.y * offset
                + height / SPAWN_HEIGHT_SPLIT
                + height / SPAWN_HEIGHT_RANGE * random.nextDouble() * SPAWN_HEIGHT_SHARE;
        double z = current.z - delta.z * offset + randomRange(SPAWN_SPREAD) - SPAWN_JITTER;
        Vec3d position = new Vec3d(x, y, z);
        Vec3d motion = delta.multiply(SPAWN_MOTION_SHARE);

        DashTexture texture = DashTexture.random(random, lifetimeFor(random.nextInt(LIFETIME_SPREAD_MS),
                dashLength.getValue()));
        int lifetime = lifetimeFor(random.nextInt(LIFETIME_SPREAD_MS), dashLength.getValue());
        int color = nextDashColor();
        float scale = SPAWN_SCALE_FLOOR + random.nextFloat() * SPAWN_SCALE_SPREAD;
        dashCubics.add(new DashCubic(player.getId(), position, motion, texture, lifetime, color, scale,
                addSparks));
    }

    /**
     * One tick of the whole list.
     *
     * <p>{@code Motion Smoothing} hands each piece the motion of the piece behind it, which is what
     * makes a chain move as one ribbon instead of a cloud of independent sprites; the source walks the
     * list in spawn order and looks exactly one place ahead, and so does this.
     */
    private void tickCubics() {
        long now = System.currentTimeMillis();
        boolean addSegments = dashSegments.getValue();
        boolean addDots = dashDots.getValue();
        boolean smoothing = motionSmoothing.getValue();
        for (int i = 0; i < dashCubics.size(); i++) {
            DashCubic current = dashCubics.get(i);
            DashCubic next = smoothing && i + 1 < dashCubics.size()
                    && dashCubics.get(i + 1).entityId == current.entityId
                    ? dashCubics.get(i + 1)
                    : null;
            current.tick(next, random, addSegments, addDots, now);
        }
        dashCubics.removeIf(cubic -> cubic.isDead(now));
        trimCubics();
    }

    /* ── The look ── */

    /**
     * The two rings around a piece: a soft one always, and the lighting pass over it while
     * {@code Lighting} is on.
     *
     * <p>The soft ring is the quad's own diagonal scaled by {@value #BLOOM_SPREAD}, so it reads as a
     * glow of the piece rather than of the sprite's box; the lighting one grows as the piece fades
     * ({@value #GLOW_SCALE_FLOOR} to {@value #GLOW_SCALE_FLOOR} +
     * {@value #GLOW_SCALE_SPREAD} of what is left of it), which is what makes a dying dash bloom outward
     * instead of shrinking away.
     */
    private void renderBloom(VertexConsumerProvider.Immediate provider, Vec3d pos, int colour, float alpha,
                             float progress, float width, float height, boolean renderLighting) {
        float diagonal = (float) Math.sqrt(width * width + height * height);
        int softColour = multAlpha(lerpColor(colour, OPAQUE_WHITE, BLOOM_WHITE_MIX), alpha * BLOOM_ALPHA);
        float softSize = diagonal * BLOOM_SPREAD;
        billboard(provider, AuroraParticlePipelines.GLOW.apply(BLOOM_TEXTURE), pos, softSize, softSize,
                0.0F, softColour);

        if (!renderLighting) {
            return;
        }
        float fadeOut = 1.0F - progress;
        float glowScale = GLOW_SCALE_FLOOR + GLOW_SCALE_SPREAD * fadeOut * alpha;
        int glowColour = multAlpha(lerpColor(colour, OPAQUE_WHITE, GLOW_WHITE_MIX), alpha * GLOW_ALPHA);
        float glowSize = diagonal * glowScale;
        billboard(provider, AuroraParticlePipelines.GLOW.apply(BLOOM_TEXTURE), pos, glowSize, glowSize,
                0.0F, glowColour);
    }

    /**
     * A piece's sparks: a dot on each side of it while {@code Dash Dots} is on, and a gradient line
     * between those two points while {@code Dash Segments} is on.
     *
     * <p>Each spark is drawn twice, mirrored about the piece's centre, and each of the pair carries the
     * spark's own alpha walked through the source's in-out wave - which is what makes the cloud pulse
     * rather than fade linearly. A segment fades to fully transparent at its far end, and is drawn with
     * no depth test, exactly as the source draws it.
     */
    private void renderSparks(VertexConsumerProvider.Immediate provider, Matrix4f view, DashCubic cubic,
                              Vec3d center, float tickDelta, float cubicAlpha, boolean renderDots,
                              boolean renderSegments) {
        long now = System.currentTimeMillis();
        Vec3d cameraPos = RenderUtils.getCameraPos();
        for (DashSpark spark : cubic.sparks) {
            float sparkAlpha = easeInOutWave((float) spark.alpha(now) * cubicAlpha);
            if (sparkAlpha <= MIN_SPARK_ALPHA) {
                continue;
            }
            Vec3d offset = spark.renderPos(tickDelta);
            Vec3d first = center.add(offset);
            Vec3d second = center.subtract(offset);
            int sparkColour = multAlpha(lerpColor(cubic.color, OPAQUE_WHITE, SPARK_WHITE_MIX),
                    sparkAlpha * SPARK_ALPHA);

            if (renderDots) {
                float size = SPARK_SIZE_FLOOR + SPARK_SIZE_ALPHA * sparkAlpha;
                RenderLayer layer = AuroraParticlePipelines.GLOW.apply(DOT_TEXTURE);
                billboard(provider, layer, first, size, size, 0.0F, sparkColour);
                billboard(provider, layer, second, size, size, 0.0F, sparkColour);
            }
            if (renderSegments) {
                RenderUtils.renderGradientPath(view,
                        List.of(first.subtract(cameraPos), second.subtract(cameraPos)),
                        new int[]{sparkColour, withAlpha(sparkColour, 0)},
                        SPARK_SEGMENT_WIDTH);
            }
        }
    }

    /**
     * One camera-facing quad, spun by the piece's own rotation and carrying its sprite.
     *
     * <p>The layer decides the facing; the pose is the client's own camera transform (the same one
     * every other world billboard here is drawn with) plus the piece's spin about its own axis, and the
     * four corners are the sprite's whole face. A quad too small or too faint to see is dropped before
     * its sprite's buffer is opened, so a fading dash cannot pay for sprites it cannot show.
     */
    private void billboard(VertexConsumerProvider.Immediate provider, RenderLayer layer, Vec3d pos,
                           float width, float height, float rotation, int colour) {
        if (width <= MIN_QUAD_SIZE || height <= MIN_QUAD_SIZE || alphaOf(colour) <= 0) {
            return;
        }

        usedLayers.add(layer);
        VertexConsumer buffer = provider.getBuffer(layer);

        MatrixStack matrices = RenderUtils.matrixFrom(pos.x, pos.y, pos.z);
        matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(rotation));
        Matrix4f matrix = matrices.peek().getPositionMatrix();

        float halfWidth = width / 2.0F;
        float halfHeight = height / 2.0F;
        float red = redOf(colour);
        float green = greenOf(colour);
        float blue = blueOf(colour);
        float alpha = alphaOf(colour);

        buffer.vertex(matrix, -halfWidth, -halfHeight, 0.0F).texture(0.0F, 0.0F).color(red, green, blue, alpha);
        buffer.vertex(matrix, halfWidth, -halfHeight, 0.0F).texture(1.0F, 0.0F).color(red, green, blue, alpha);
        buffer.vertex(matrix, halfWidth, halfHeight, 0.0F).texture(1.0F, 1.0F).color(red, green, blue, alpha);
        buffer.vertex(matrix, -halfWidth, halfHeight, 0.0F).texture(0.0F, 1.0F).color(red, green, blue, alpha);
    }

    /* ── Targeting ── */

    private boolean isTarget(PlayerEntity player) {
        if (player == null || !player.isAlive()) {
            return false;
        }
        boolean isSelf = player == mc.player;
        double distanceSqr = isSelf || mc.player == null ? 0.0D : mc.player.squaredDistanceTo(player);
        boolean friend = !isSelf && friendList != null && friendList.isFriend(player);
        return targetRow(self.getValue(), players.getValue(), friends.getValue(), isSelf, friend, distanceSqr,
                maxDistance.getValue());
    }

    private boolean hasAnyTargetEnabled() {
        return self.getValue() || players.getValue() || friends.getValue();
    }

    /* ── Colours ── */

    /**
     * A fresh piece's colour, one of the source's four modes.
     *
     * <p>{@code Client} is the client's own pair - the Crimson theme colors - walked by a sine wave of the
     * clock, so the trail breathes between them; {@code Rainbow} is the hue wheel walked once every
     * {@value #RAINBOW_PERIOD_MS} ms. Both are functions of the clock and nothing else, which is what
     * makes them reproducible rather than random.
     */
    private int nextDashColor() {
        return switch (colorMode.getMode()) {
            case RandomPalette -> Color.getHSBColor(random.nextFloat(), PALETTE_SATURATION, 1.0F).getRGB();
            case Custom -> rgba(pickRed.getValueInt(), pickGreen.getValueInt(), pickBlue.getValueInt(), 255);
            case Client -> lerpColor(CLIENT_COLOR_FIRST, CLIENT_COLOR_SECOND,
                    clientWave(System.currentTimeMillis()));
            case Rainbow -> Color.getHSBColor(rainbowHue(System.currentTimeMillis(), RAINBOW_PERIOD_MS),
                    RAINBOW_SATURATION, 1.0F).getRGB();
        };
    }

    private double randomRange(double range) {
        return random.nextDouble() * range;
    }

    /** The piece ceiling: the oldest pieces go, so a long dash cannot grow the list without end. */
    private void trimCubics() {
        int overflow = dashCubics.size() - MAX_CUBICS;
        if (overflow > 0) {
            dashCubics.subList(0, overflow).clear();
        }
    }

    /* ── Pure arithmetic (pinned by the tests) ── */

    /**
     * Whether a step is a dash at all: the source's own two tests, and both are needed.
     *
     * <p>The horizontal part is what a dash <i>is</i> - a player falling fast is not dashing, and a
     * piece spawned for them would streak straight down. The total length is the other end: a step
     * past six blocks is a teleport, a respawn or a lag spike, and drawing a trail across the world for
     * it is the one case the source refuses outright.
     */
    static boolean dashed(Vec3d delta) {
        double speedXZ = Math.sqrt(delta.x * delta.x + delta.z * delta.z);
        return speedXZ >= MIN_DASH_SPEED && delta.lengthSquared() <= MAX_STEP_LENGTH_SQR;
    }

    /** One piece per {@value #MIN_DASH_SPEED} of travel, at least one and never more than the cap. */
    static int pieceCount(Vec3d delta) {
        return MathHelper.clamp((int) (delta.length() / MIN_DASH_SPEED), 1, MAX_PIECES_PER_TICK);
    }

    /**
     * A piece's own lifetime from the {@code Dash Length} row: the source's own window times it.
     *
     * <p>Pure, because it is the one row a user tunes and the one a wrong port rounds differently - the
     * source multiplies <i>after</i> the 550-850 ms draw and rounds the product.
     */
    static int lifetimeFor(int randomOffset, double dashLength) {
        return Math.round((LIFETIME_BASE_MS + randomOffset) * (float) dashLength);
    }

    /**
     * One tick of a piece's drift, the source's own arithmetic.
     *
     * <p>The motion decays by {@value #MOTION_DECAY} and carries the piece
     * {@value #MOTION_STEP} times what is left of it; the y axis is the odd one - a piece that is
     * already falling keeps its own y, while a rising (or level) one is divided by
     * {@value #RISE_DIVIDER}, which is what stops a trail from climbing as fast as it travels.
     */
    static Step step(Vec3d position, Vec3d motion) {
        double motionX = motion.x / MOTION_DECAY;
        double motionY = motion.y / MOTION_DECAY;
        double motionZ = motion.z / MOTION_DECAY;
        double yDivider = motionY < 0.0D ? 1.0D : RISE_DIVIDER;
        return new Step(
                new Vec3d(position.x + motionX * MOTION_STEP,
                        position.y + motionY * MOTION_STEP / yDivider,
                        position.z + motionZ * MOTION_STEP),
                new Vec3d(motionX, motionY, motionZ));
    }

    /**
     * A piece's spin: it trails the direction it is moving in by {@value #ROTATION_LEAD} degrees.
     *
     * <p>Below {@value #ROTATION_FLAT_MOTION} of horizontal motion the bearing is noise (a piece moving
     * straight up has no direction to face), so the source spins it randomly instead - the random value
     * is handed in here so the rule can be pinned without a generator.
     */
    static float rotationFor(double motionX, double motionZ, float randomDegrees) {
        double horizontal = Math.sqrt(motionX * motionX + motionZ * motionZ);
        if (horizontal < ROTATION_FLAT_MOTION) {
            return randomDegrees;
        }
        float motionYaw = (float) Math.toDegrees(Math.atan2(motionZ, motionX) - Math.PI / 2.0D);
        if (motionYaw < 0.0F) {
            motionYaw += 360.0F;
        }
        return motionYaw - ROTATION_LEAD;
    }

    /**
     * Which sprite frame an animated piece is on, from the clock alone: the piece's own lifetime wraps
     * the frames evenly, so every frame is shown for the same share of the animation.
     */
    static int textureFrameIndex(long now, long startTime, long animationTime, int frames) {
        if (frames <= 1) {
            return 0;
        }
        long elapsed = Math.floorMod(now - startTime, Math.max(1L, animationTime));
        return MathHelper.clamp((int) ((elapsed / (float) animationTime) * frames), 0, frames - 1);
    }

    /**
     * A piece's alpha over its life: in over the first {@value #FADE_IN} of it, flat, then out over
     * everything past {@value #FADE_OUT}.
     */
    static float dashAlpha(float progress) {
        float clamped = MathHelper.clamp(progress, 0.0F, 1.0F);
        if (clamped < FADE_IN) {
            return clamped / FADE_IN;
        }
        if (clamped > FADE_OUT) {
            return 1.0F - (clamped - FADE_OUT) / (1.0F - FADE_OUT);
        }
        return 1.0F;
    }

    /** The main quad's own size ramp: its alpha eased out, so a piece grows into its full size. */
    static float easeOutQuad(float value) {
        float clamped = MathHelper.clamp(value, 0.0F, 1.0F);
        return 1.0F - (1.0F - clamped) * (1.0F - clamped);
    }

    /** A spark's pulse: a smoothstep in and out, the source's own two branches. */
    static float easeInOutWave(float value) {
        float clamped = MathHelper.clamp(value, 0.0F, 1.0F);
        return clamped <= 0.5F
                ? 2.0F * clamped * clamped
                : 1.0F - (float) Math.pow(-2.0F * clamped + 2.0F, 2.0F) / 2.0F;
    }

    /** A spark's own life: gone in {@value #SPARK_LIFE_MS} ms, linearly, the source's own. */
    static double sparkAlpha(long ageMs) {
        return 1.0D - MathHelper.clamp(ageMs / SPARK_LIFE_MS, 0.0D, 1.0D);
    }

    /** The wave {@code Client} walks: a sine of the clock over {@value #CLIENT_WAVE_PERIOD_MS}. */
    static float clientWave(long nowMs) {
        return (MathHelper.sin(nowMs / CLIENT_WAVE_PERIOD_MS) + 1.0F) / 2.0F;
    }

    /** The hue {@code Rainbow} is on: the clock wrapped over the period, a pure walk of the wheel. */
    static float rainbowHue(long nowMs, long periodMs) {
        // The period is guarded once and then used for both halves, so a zero cannot reach the divide.
        long period = Math.max(1L, periodMs);
        return (float) (Math.floorMod(nowMs, period) / (double) period);
    }

    /**
     * Which row a player is drawn under: their own, the friend list's, or the other-players one.
     *
     * <p>Pure over the three switches and the two facts, which is the point - the friends row is a real
     * decision here and not a switch nothing reads, and it only ever applies to somebody who is not the
     * player themself.
     */
    static boolean targetRow(boolean selfRow, boolean playersRow, boolean friendsRow, boolean isSelf,
                             boolean isFriend, double distanceSqr, double maxDistance) {
        if (isSelf) {
            return selfRow;
        }
        if (distanceSqr > maxDistance * maxDistance) {
            return false;
        }
        return isFriend ? friendsRow : playersRow;
    }

    /* ── Colour arithmetic, the source's own ── */

    static int rgba(int red, int green, int blue, int alpha) {
        return ((alpha & 0xFF) << 24) | ((red & 0xFF) << 16) | ((green & 0xFF) << 8) | (blue & 0xFF);
    }

    /** The source's own {@code multAlpha}: its alpha rounded, and a multiplier over one clamped. */
    static int multAlpha(int colour, float multiplier) {
        return withAlpha(colour, Math.round(alphaOf255(colour) * MathHelper.clamp(multiplier, 0.0F, 1.0F)));
    }

    static int withAlpha(int colour, int alpha) {
        return (colour & 0x00FFFFFF) | ((alpha & 0xFF) << 24);
    }

    /** The source's own {@code lerpColor}: every byte walked and rounded, the factor clamped. */
    static int lerpColor(int first, int second, float factor) {
        float t = MathHelper.clamp(factor, 0.0F, 1.0F);
        return rgba(
                Math.round(redOf255(first) + (redOf255(second) - redOf255(first)) * t),
                Math.round(greenOf255(first) + (greenOf255(second) - greenOf255(first)) * t),
                Math.round(blueOf255(first) + (blueOf255(second) - blueOf255(first)) * t),
                Math.round(alphaOf255(first) + (alphaOf255(second) - alphaOf255(first)) * t)
        );
    }

    private static int redOf255(int colour) {
        return (colour >> 16) & 0xFF;
    }

    private static int greenOf255(int colour) {
        return (colour >> 8) & 0xFF;
    }

    private static int blueOf255(int colour) {
        return colour & 0xFF;
    }

    private static int alphaOf255(int colour) {
        return (colour >>> 24) & 0xFF;
    }

    private static float redOf(int colour) {
        return redOf255(colour) / 255.0F;
    }

    private static float greenOf(int colour) {
        return greenOf255(colour) / 255.0F;
    }

    private static float blueOf(int colour) {
        return blueOf255(colour) / 255.0F;
    }

    private static float alphaOf(int colour) {
        return alphaOf255(colour) / 255.0F;
    }

    /* ── The sprite tables ── */

    private static Identifier texture(String path) {
        return Identifier.of("renderbridge", ROOT + path);
    }

    private static TextureInfo cubic(int number, int width, int height) {
        return new TextureInfo(texture("dashcubics/dashcubic" + number + ".png"), width, height);
    }

    private static TextureInfo[] group(int group, int count, int width, int height) {
        TextureInfo[] textures = new TextureInfo[count];
        for (int i = 0; i < count; i++) {
            textures[i] = new TextureInfo(
                    texture("dashcubics/group_dashs/group" + group + "/dashcubic" + (i + 1) + ".png"),
                    width, height);
        }
        return textures;
    }

    /** One sprite: what to draw, and how many pixels wide and tall it declares itself. */
    private record TextureInfo(Identifier id, int width, int height) {
    }

    /** One tick of a piece: where it went, and what its motion became. */
    record Step(Vec3d position, Vec3d motion) {
    }

    /* ── The pieces ── */

    /**
     * A piece's sprite: a still one, or one of the animated strips cycling through its frames.
     *
     * <p>The source draws a still sprite four times in ten and an animated group the rest of the time,
     * and the choice is made once, when the piece is born - so a piece animates through its own life
     * rather than changing its mind.
     */
    private static final class DashTexture {
        private final TextureInfo[] textures;
        private final long startTime = System.currentTimeMillis();
        private final long animationTime;

        private DashTexture(TextureInfo[] textures, long animationTime) {
            this.textures = textures;
            this.animationTime = Math.max(1L, animationTime);
        }

        private static DashTexture random(Random random, long animationTime) {
            if (random.nextInt(100) > 40) {
                return new DashTexture(ANIMATED_TEXTURES[random.nextInt(ANIMATED_TEXTURES.length)],
                        animationTime);
            }
            return new DashTexture(new TextureInfo[]{STATIC_TEXTURES[random.nextInt(STATIC_TEXTURES.length)]},
                    animationTime);
        }

        private TextureInfo get(long now) {
            return textures[textureFrameIndex(now, startTime, animationTime, textures.length)];
        }
    }

    /**
     * One dash piece: it drifts, it spins, it sheds sparks while it is young, and it is gone in a
     * lifetime of its own.
     */
    private static final class DashCubic {
        private final int entityId;
        private final DashTexture texture;
        private final long startTime = System.currentTimeMillis();
        private final int lifetime;
        private final int color;
        private final float scale;
        private final boolean addSparks;
        private final List<DashSpark> sparks = new ArrayList<>();
        private Vec3d pos;
        private Vec3d prevPos;
        private Vec3d motion;
        private float rotation;

        private DashCubic(int entityId, Vec3d pos, Vec3d motion, DashTexture texture, int lifetime,
                          int color, float scale, boolean addSparks) {
            this.entityId = entityId;
            this.pos = pos;
            this.prevPos = pos;
            this.motion = motion;
            this.texture = texture;
            this.lifetime = Math.max(1, lifetime);
            this.color = color;
            this.scale = scale;
            this.addSparks = addSparks;
        }

        private void tick(DashCubic next, Random random, boolean addSegments, boolean addDots, long now) {
            prevPos = pos;
            // The chain, when it is on: a piece takes the motion of the one behind it and carries it on,
            // which is what makes the whole dash move as one ribbon.
            Step step = SkeinCascadeFeature.step(pos, next != null ? next.motion : motion);
            pos = step.position();
            motion = step.motion();
            updateRotation(random);

            if (addSparks && (addSegments || addDots) && progress(now) < SPARK_YOUNG
                    && random.nextInt(SPARK_CHANCE) > SPARK_CHANCE_FLOOR) {
                // A segments-only dash sheds one spark and a dots dash two, the source's own split.
                int amount = addSegments ? 1 : 2;
                for (int i = 0; i < amount; i++) {
                    sparks.add(new DashSpark(random));
                }
            }
            if (addSparks && (addSegments || addDots)) {
                for (DashSpark spark : sparks) {
                    spark.tick();
                }
                sparks.removeIf(DashSpark::isDead);
            } else {
                sparks.clear();
            }
        }

        /** Where the piece is on screen this frame: its own motion, interpolated. */
        private Vec3d renderPos(float tickDelta) {
            return prevPos.lerp(pos, MathHelper.clamp(tickDelta, 0.0F, 1.0F));
        }

        private float progress(long now) {
            return MathHelper.clamp((now - startTime) / (float) lifetime, 0.0F, 1.0F);
        }

        /** The piece is dead when its life is over <b>and</b> its last spark has gone out. */
        private boolean isDead(long now) {
            if (progress(now) < 1.0F) {
                return false;
            }
            for (DashSpark spark : sparks) {
                if (!spark.isDead()) {
                    return false;
                }
            }
            return true;
        }

        /**
         * The bearing, and only the bearing's own case spends a random number: the generator is seeded,
         * so a number drawn where the source drew none would scatter every later piece differently.
         */
        private void updateRotation(Random random) {
            double horizontal = Math.sqrt(motion.x * motion.x + motion.z * motion.z);
            rotation = rotationFor(motion.x, motion.z,
                    horizontal < ROTATION_FLAT_MOTION ? random.nextFloat() * 360.0F : 0.0F);
        }
    }

    /**
     * One spark: it leaves its piece's centre in a random direction and fades out over a second.
     *
     * <p>Its own position is drawn mirrored about the piece (one at {@code +offset}, one at
     * {@code -offset}), which is the source's own arrangement and what makes a pair appear to burst
     * out of the piece rather than drift off it.
     */
    private static final class DashSpark {
        private final double speed;
        private final double yaw;
        private final double pitch;
        private final long startTime = System.currentTimeMillis();
        private Vec3d pos = Vec3d.ZERO;
        private Vec3d prevPos = Vec3d.ZERO;

        private DashSpark(Random random) {
            speed = random.nextDouble() / SPARK_SPEED_DIVISOR;
            yaw = Math.toRadians(random.nextDouble() * 360.0D);
            pitch = Math.toRadians(-180.0D + random.nextDouble() * 180.0D);
        }

        private void tick() {
            prevPos = pos;
            pos = pos.add(Math.sin(yaw) * speed, Math.cos(pitch) * speed, Math.cos(yaw) * speed);
        }

        private Vec3d renderPos(float tickDelta) {
            return prevPos.lerp(pos, MathHelper.clamp(tickDelta, 0.0F, 1.0F));
        }

        private double alpha(long now) {
            return sparkAlpha(now - startTime);
        }

        private boolean isDead() {
            return alpha(System.currentTimeMillis()) <= 0.0D;
        }
    }
}
