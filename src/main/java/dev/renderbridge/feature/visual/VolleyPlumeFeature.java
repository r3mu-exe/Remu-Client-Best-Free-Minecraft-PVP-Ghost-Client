package dev.renderbridge.feature.visual;

import dev.renderbridge.gui.zxzx.client.ui.theme.basic.CrimsonTheme;

import dev.renderbridge.config.BooleanSettingEntry;
import dev.renderbridge.config.ColorSettingEntry;
import dev.renderbridge.config.ModeSettingEntry;
import dev.renderbridge.config.NumberSettingEntry;
import dev.renderbridge.event.events.GameRenderListener;
import dev.renderbridge.feature.Feature;
import dev.renderbridge.feature.FeatureCategory;
import dev.renderbridge.gui.GuiText;
import dev.renderbridge.feature.visual.particles.AuroraParticlePipelines;
import dev.renderbridge.feature.visual.particles.AuroraWorldMatrices;
import dev.renderbridge.util.ProtectedText;
import dev.renderbridge.util.RenderUtils;
import dev.renderbridge.util.VeilHush;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.PersistentProjectileEntity;
import net.minecraft.entity.projectile.TridentEntity;
import net.minecraft.entity.projectile.thrown.EnderPearlEntity;
import net.minecraft.item.BowItem;
import net.minecraft.item.CrossbowItem;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.item.TridentItem;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import org.joml.Matrix4f;

import java.awt.Color;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Predictions — a 1:1 port of Releon's module of the same name: every projectile an arrow, a pearl,
 * a trident or a thrown item will fly along, drawn as a fading line, plus a flat marker where a
 * simulated path lands and a trail of spinning texture billboards behind anything that is already
 * moving. The held item is predicted too, from the middle of the screen, so a bow, a crossbow, a
 * trident or an ender pearl shows its arc before it is thrown.
 *
 * <p><b>What came over 1:1 is the numbers, the shapes and the motion.</b> The simulation is the
 * source's own: {@value #SIMULATION_TICKS} ticks, a collider raycast between each step, then
 * {@code motion = motion * drag + (0, -gravity, 0)} <i>after</i> the step — the source's tick order,
 * which is deliberately not the game's own (vanilla adds gravity <i>before</i> it moves; see
 * {@code feature/world/PearlSim}, which is the pearl macro's game-accurate simulator and a separate,
 * deliberately different thing). Do not "fix" the order here: this module draws the line the source
 * draws, and its profile constants are the source's own (pearls {@value #PEARL_DRAG}/{@value
 * #PEARL_GRAVITY}, items {@value #ITEM_DRAG}/{@value #ITEM_GRAVITY}, arrows and tridents {@value
 * #ARROW_DRAG}/{@value #ARROW_GRAVITY}).
 *
 * <p>The look is the source's too: a line that fades to {@value #PATH_FADE} of its alpha at the far
 * end, drawn with no depth test so it is never hidden by the terrain it is going to hit, a landing
 * plate {@value #LANDING_SIZE} wide on a {@value #LANDING_HALF_HEIGHT}-tall slab that is filled and
 * outlined once and outlined again brighter, and billboards that fade in over the first
 * {@value #PARTICLE_FADE_IN} of their life, hold, and ease out over the last
 * {@value #PARTICLE_FADE_OUT}, scattering at {@code speed / 18} with a light downward pull. Every
 * default is the source's own value, down to the two colours (line {@code #7FF2FF} at alpha 230,
 * trail {@code #B97DFF} at alpha 215).
 *
 * <p><b>The plumbing is this client's.</b> Releon's {@code Targets} and {@code Render} rows are
 * multi-selects; this client's config entries are booleans, pickers, sliders, keybinds and text, so
 * each option became a switch of its own (the same shape {@code AtmosLoomFeature} took for its
 * colour), while the two source colours became four channels each — this client has no colour
 * picker, and an alpha that only the source could change is an alpha this look cannot be tuned
 * with. The render itself goes through {@code RenderUtils} and the world particle kit the other
 * visual modules already draw their billboards with, from the same game-render hook they use.
 * Nothing here touches packets, input or the player's angles: it is a drawing module.
 */
public final class VolleyPlumeFeature extends Feature implements GameRenderListener {

    /** Live particle cap, the source's own. */
    private static final int MAX_PARTICLES = 650;
    /** A moving projectile sheds particles at most this often, the source's own pulse. */
    private static final long PARTICLE_SPAWN_INTERVAL_MS = 42L;
    /** How long a spent spawn slot is remembered before it is dropped. */
    private static final long SPAWN_MEMORY_MS = 2000L;
    /** Ticks a trajectory is simulated for. */
    private static final int SIMULATION_TICKS = 180;
    /** A path that dives below this is over. */
    private static final double VOID_Y = -128.0D;
    /** A projectile the world has already stopped (or nearly stopped) is not predicted. */
    private static final double LIVE_MOTION_SQR = 1.0E-5D;

    /** Drag and gravity of the three projectile families, the source's own values. */
    private static final double PEARL_DRAG = 0.99D;
    private static final double PEARL_GRAVITY = 0.03D;
    private static final double ITEM_DRAG = 0.98D;
    private static final double ITEM_GRAVITY = 0.04D;
    private static final double ARROW_DRAG = 0.99D;
    private static final double ARROW_GRAVITY = 0.05D;

    /** Throw speeds: a pearl is thrown at 1.5, a charged crossbow sends 3.15, a full bow pull 3.0. */
    private static final double HELD_PEARL_SPEED = 1.5D;
    private static final double HELD_CROSSBOW_SPEED = 3.15D;
    private static final double HELD_BOW_MAX_SPEED = 3.0D;
    private static final double HELD_TRIDENT_MAX_SPEED = 2.5D;
    /** A trident is fully drawn after {@value #TRIDENT_DRAW_TICKS} ticks (vanilla's minimum draw). */
    private static final float TRIDENT_DRAW_TICKS = 10.0F;
    /** Under this much charge neither a bow nor a trident is predicted at all. */
    private static final float HELD_MIN_CHARGE = 0.1F;
    /** The ray starts a hair in front of the eye, so its first step is not inside the player. */
    private static final double RAY_START_OFFSET = 0.05D;

    /** The line fades to this much of its colour's alpha at the landing. */
    private static final float PATH_FADE = 0.55F;
    /** The landing plate: {@value #LANDING_SIZE} wide, {@value #LANDING_HALF_HEIGHT} tall. */
    private static final double LANDING_SIZE = 0.11D;
    private static final double LANDING_HALF_HEIGHT = 0.015D;
    /** Its fill and outline strength, and the brighter outline drawn over them (no depth). */
    private static final float LANDING_FILL = 0.65F;
    private static final float LANDING_PLATE_FILL = 0.3F;
    private static final float LANDING_OVERLAY = 0.85F;
    private static final float LANDING_PLATE_WIDTH = 1.0F;
    private static final float LANDING_OVERLAY_WIDTH = 1.25F;

    /** The particle's own motion: it drags, it sinks a little, and it is capped. */
    private static final double PARTICLE_DRAG = 0.985D;
    private static final double PARTICLE_SINK = 0.0018D;
    /** The drift a projectile's own velocity adds to a fresh particle. */
    private static final double PARTICLE_DRIFT = 0.018D;
    /** Scatter is the {@code Particle Speed} row over this. */
    private static final double PARTICLE_SPEED_DIVISOR = 18.0D;
    /** A particle is drawn at {@code size * scale * (0.55 + alpha * 0.45)}. */
    private static final float PARTICLE_SIZE_FLOOR = 0.55F;
    private static final float PARTICLE_SIZE_ALPHA = 0.45F;
    /** The white centre inside a particle, as a share of its size and of the source's 230 alpha. */
    private static final float PARTICLE_CORE_SCALE = 0.42F;
    private static final float PARTICLE_CORE_ALPHA = 230.0F;
    /** A particle's alpha: in over the first {@value #PARTICLE_FADE_IN}, out over the last 38 %. */
    private static final float PARTICLE_FADE_IN = 0.18F;
    private static final float PARTICLE_FADE_OUT = 0.62F;
    /** Nothing smaller than this is drawn, and nothing at or below this alpha. */
    private static final float MIN_BILLBOARD_SIZE = 0.001F;
    private static final float MIN_BILLBOARD_ALPHA = 0.01F;
    /** The spin a switched-off `Particle Spin` freezes on (the source's own 3.15). */
    private static final float SPIN_FLAT = 3.15F;
    /** Frame delta is the source's clamp: 1-50 ms of real time, 0.25-3.0 of a 60 fps frame. */
    private static final float FRAME_MS = 16.6667F;
    private static final float FRAME_MIN = 0.25F;
    private static final float FRAME_MAX = 3.0F;

    /** The particle sprites, in the source's own order (`Random` picks among all but itself). */
    private static final Identifier PARTICLE_GLOW = Identifier.of("rich", "textures/volley/glow.png");
    private static final Identifier PARTICLE_STAR = Identifier.of("rich", "textures/volley/star.png");
    private static final Identifier PARTICLE_HEART = Identifier.of("rich", "textures/volley/heart.png");
    private static final Identifier PARTICLE_LIGHTNING = Identifier.of("rich", "textures/volley/lightning.png");
    private static final Identifier PARTICLE_TRIANGLE = Identifier.of("rich", "textures/volley/triangle.png");
    private static final Identifier PARTICLE_CROSS = Identifier.of("rich", "textures/volley/cross.png");
    private static final Identifier PARTICLE_CROWN = Identifier.of("rich", "textures/volley/crown.png");
    private static final Identifier PARTICLE_DOLLAR = Identifier.of("rich", "textures/volley/dollar.png");
    private static final Identifier PARTICLE_SQUARE = Identifier.of("rich", "textures/volley/square.png");
    private static final Identifier PARTICLE_SNOWFLAKE = Identifier.of("rich", "textures/volley/snowflake.png");
    private static final Identifier PARTICLE_SKULL = Identifier.of("rich", "textures/volley/skull.png");
    private static final Identifier PARTICLE_CUBE = Identifier.of("rich", "textures/volley/cube.png");

    private static final ProtectedText TARGET_HELP = ProtectedText.fromInts(
        new int[]{0x51, 0x75, 0x66, 0x60, 0x61, 0x4F, 0x43, 0x09, 0x54, 0x3A, 0x3A, 0x29, 0x2F, 0x31, 0x1D, 0x15,
            0x4E, 0x05, 0xE5, 0xB5, 0xE2, 0xF9, 0xE5, 0xDD, 0xDF, 0xCC, 0xD0, 0xB4, 0xB5, 0xBD, 0xBB, 0xEF});
    private static final ProtectedText VISUAL_HELP = ProtectedText.fromInts(
        new int[]{0x4E, 0x65, 0x69, 0x61, 0x6B, 0x58, 0x44, 0x40, 0x49, 0x31, 0x74, 0x3B, 0x23, 0x30, 0x0D, 0x10,
            0x02, 0x14, 0xB2});
    private static final ProtectedText LINE_HELP = ProtectedText.fromInts(
        new int[]{0x4E, 0x65, 0x69, 0x61, 0x6B, 0x58, 0x44, 0x40, 0x49, 0x31, 0x74, 0x21, 0x23, 0x2D, 0x1D, 0x51,
            0x0D, 0x08, 0xF0, 0xFA, 0xE0, 0xA5});
    private static final ProtectedText TRAIL_HELP = ProtectedText.fromInts(
        new int[]{0x4A, 0x7F, 0x7E, 0x6A, 0x75, 0x55, 0x10, 0x46, 0x44, 0x35, 0x31, 0x2E, 0x3E, 0x63, 0x0C, 0x03,
            0x0F, 0x0E, 0xF0, 0xB5, 0xF1, 0xE4, 0xEC, 0xD6, 0xC4, 0x81});

    /** Every sprite a particle can use, `Random` last so a stored index never moves. */
    public enum Texture {
        Glow, Star, Heart, Lightning, Triangle, Cross, Crown, Dollar, Rhombus, Snowflake, Skull, Cube, Square, Random;

        /** `Random` chooses among the real sprites - all but itself, the source's own pool. */
        static final Texture[] POOL = {Glow, Star, Heart, Lightning, Triangle, Cross, Crown, Dollar,
            Rhombus, Snowflake, Skull, Cube, Square};
    }

    /** What a live entity is, and which row has to be on for it. */
    private enum Target {
        PEARLS,
        ARROWS,
        TRIDENTS,
        ITEMS
    }

    private final BooleanSettingEntry held = new BooleanSettingEntry(
        ProtectedText.fromInts(new int[]{0x56, 0x72, 0x60, 0x61}), true).setDescription(TARGET_HELP);
    private final BooleanSettingEntry pearls = new BooleanSettingEntry(
        ProtectedText.fromInts(new int[]{0x4E, 0x72, 0x6D, 0x77, 0x6E, 0x48}), true).setDescription(TARGET_HELP);
    private final BooleanSettingEntry arrows = new BooleanSettingEntry(
        ProtectedText.fromInts(new int[]{0x5F, 0x65, 0x7E, 0x6A, 0x75, 0x48}), true).setDescription(TARGET_HELP);
    private final BooleanSettingEntry tridents = new BooleanSettingEntry(
        ProtectedText.fromInts(new int[]{0x4A, 0x65, 0x65, 0x61, 0x67, 0x55, 0x44, 0x5A}), true).setDescription(TARGET_HELP);
    private final BooleanSettingEntry items = new BooleanSettingEntry(
        ProtectedText.fromInts(new int[]{0x57, 0x63, 0x69, 0x68, 0x71}), true).setDescription(TARGET_HELP);

    private final BooleanSettingEntry trajectory = new BooleanSettingEntry(
        ProtectedText.fromInts(new int[]{0x4A, 0x65, 0x6D, 0x6F, 0x67, 0x58, 0x44, 0x46, 0x54, 0x26}), true)
        .setDescription(VISUAL_HELP);
    private final BooleanSettingEntry landing = new BooleanSettingEntry(
        ProtectedText.fromInts(new int[]{0x52, 0x76, 0x62, 0x61, 0x6B, 0x55, 0x57}), true).setDescription(VISUAL_HELP);
    private final BooleanSettingEntry particles = new BooleanSettingEntry(
        ProtectedText.fromInts(new int[]{0x4E, 0x76, 0x7E, 0x71, 0x6B, 0x58, 0x5C, 0x4C, 0x55}), true)
        .setDescription(VISUAL_HELP);

    private final NumberSettingEntry range = new NumberSettingEntry(
        ProtectedText.fromInts(new int[]{0x4C, 0x76, 0x62, 0x62, 0x67}), 16.0, 256.0, 128.0, 1.0)
        .setDescription(ProtectedText.fromInts(new int[]{0x53, 0x76, 0x74, 0x6C, 0x6F, 0x4E, 0x5D, 0x09, 0x56, 0x2D,
            0x31, 0x29, 0x23, 0x20, 0x0C, 0x18, 0x01, 0x09, 0xBC, 0xE7, 0xF7, 0xE5, 0xE4, 0xDC, 0xC4, 0x8F, 0xC0,
            0xB4, 0xA9, 0xA7, 0xA9, 0xAF, 0x9D, 0x92, 0xC2}));
    private final NumberSettingEntry lineWidth = new NumberSettingEntry(
        ProtectedText.fromInts(new int[]{0x52, 0x7E, 0x62, 0x60, 0x22, 0x6C, 0x59, 0x4D, 0x52, 0x37}), 1.0, 2.5, 2.0, 0.1)
        .setDescription(ProtectedText.fromInts(new int[]{0x4A, 0x65, 0x6D, 0x6F, 0x67, 0x58, 0x44, 0x46, 0x54, 0x26,
            0x74, 0x21, 0x23, 0x2D, 0x1D, 0x51, 0x19, 0x0E, 0xF8, 0xE1, 0xFA, 0xA5}));

    private final ModeSettingEntry<Texture> particleTexture = new ModeSettingEntry<>(
        ProtectedText.fromInts(new int[]{0x4E, 0x76, 0x7E, 0x71, 0x6B, 0x58, 0x5C, 0x4C, 0x06, 0x0B, 0x31, 0x35, 0x3E,
            0x36, 0x0A, 0x14}), Texture.Glow, Texture.class)
        .setDescription(ProtectedText.fromInts(new int[]{0x4A, 0x72, 0x74, 0x71, 0x77, 0x49, 0x55, 0x09, 0x53, 0x2C,
            0x31, 0x29, 0x6A, 0x25, 0x17, 0x03, 0x4E, 0x17, 0xEE, 0xFA, 0xF8, 0xEE, 0xE3, 0xCD, 0xDF, 0xC3, 0xC1,
            0xFD, 0xAA, 0xB2, 0xBA, 0xB5, 0x97, 0x94, 0x80, 0x80, 0x91, 0x35}));
    private final NumberSettingEntry particleCount = new NumberSettingEntry(
        ProtectedText.fromInts(new int[]{0x4E, 0x76, 0x7E, 0x71, 0x6B, 0x58, 0x5C, 0x4C, 0x06, 0x1C, 0x3B, 0x38, 0x24,
            0x37}), 1.0, 10.0, 4.0, 1.0)
        .setDescription(ProtectedText.fromInts(new int[]{0x4E, 0x76, 0x7E, 0x71, 0x6B, 0x58, 0x5C, 0x4C, 0x55, 0x7F,
            0x27, 0x3D, 0x2B, 0x34, 0x16, 0x14, 0x0A, 0x47, 0xEC, 0xF0, 0xE0, 0xAB, 0xED, 0xD6, 0xC0, 0xC6, 0xCA,
            0xBA, 0xFA, 0xA3, 0xBA, 0xAE, 0x94, 0x92, 0x8F, 0x91, 0x8B, 0x77, 0x75, 0x29, 0x76, 0x4A, 0x58, 0x5E,
            0x4F, 0x0D}));
    private final NumberSettingEntry particleSize = new NumberSettingEntry(
        ProtectedText.fromInts(new int[]{0x4E, 0x76, 0x7E, 0x71, 0x6B, 0x58, 0x5C, 0x4C, 0x06, 0x0C, 0x3D, 0x37, 0x2F}),
        0.05, 0.75, 0.23, 0.01)
        .setDescription(ProtectedText.fromInts(new int[]{0x4E, 0x65, 0x63, 0x6F, 0x67, 0x58, 0x44, 0x40, 0x4A, 0x3A,
            0x74, 0x3D, 0x2B, 0x31, 0x0C, 0x18, 0x0D, 0x0B, 0xF9, 0xB5, 0xE3, 0xFE, 0xE1, 0xDD, 0x96, 0xDC, 0xCD,
            0xA7, 0xBF, 0xFD}));
    private final NumberSettingEntry particleSpeed = new NumberSettingEntry(
        ProtectedText.fromInts(new int[]{0x4E, 0x76, 0x7E, 0x71, 0x6B, 0x58, 0x5C, 0x4C, 0x06, 0x0C, 0x24, 0x28, 0x2F,
            0x27}), 0.05, 1.5, 0.30, 0.01)
        .setDescription(ProtectedText.fromInts(new int[]{0x4E, 0x65, 0x63, 0x6F, 0x67, 0x58, 0x44, 0x40, 0x4A, 0x3A,
            0x74, 0x3D, 0x2B, 0x31, 0x0C, 0x18, 0x0D, 0x0B, 0xF9, 0xB5, 0xE1, 0xE8, 0xE1, 0xCD, 0xC2, 0xCA, 0xD6,
            0xFD, 0xA9, 0xA3, 0xAD, 0xA4, 0x9A, 0xD9}));
    private final NumberSettingEntry particleLifetime = new NumberSettingEntry(
        ProtectedText.fromInts(new int[]{0x4E, 0x76, 0x7E, 0x71, 0x6B, 0x58, 0x5C, 0x4C, 0x06, 0x13, 0x3D, 0x2B, 0x2F,
            0x37, 0x11, 0x1C, 0x0B}), 250.0, 2500.0, 900.0, 50.0)
        .setDescription(ProtectedText.fromInts(new int[]{0x4E, 0x65, 0x63, 0x6F, 0x67, 0x58, 0x44, 0x40, 0x4A, 0x3A,
            0x74, 0x3D, 0x2B, 0x31, 0x0C, 0x18, 0x0D, 0x0B, 0xF9, 0xB5, 0xFE, 0xE2, 0xE6, 0xDC, 0xC2, 0xC6, 0xC9,
            0xB8, 0xFA, 0xBA, 0xA6, 0xE1, 0x93, 0x9E, 0x80, 0x89, 0x8B, 0x68, 0x75, 0x6A, 0x69, 0x51, 0x50, 0x5E,
            0x04}));
    private final BooleanSettingEntry randomParticleColor = new BooleanSettingEntry(
        ProtectedText.fromInts(new int[]{0x4C, 0x76, 0x62, 0x61, 0x6D, 0x56, 0x10, 0x79, 0x47, 0x2D, 0x20, 0x24, 0x29,
            0x2F, 0x1D, 0x51, 0x2D, 0x08, 0xF0, 0xFA, 0xE0}), false)
        .setDescription(ProtectedText.fromInts(new int[]{0x4B, 0x64, 0x69, 0x76, 0x22, 0x49, 0x51, 0x47, 0x42, 0x30,
            0x39, 0x6D, 0x3A, 0x22, 0x0A, 0x05, 0x07, 0x04, 0xF0, 0xF0, 0xB2, 0xE8, 0xEF, 0xD5, 0xD9, 0xDD, 0xD7,
            0xF3}));
    private final BooleanSettingEntry whiteCenter = new BooleanSettingEntry(
        ProtectedText.fromInts(new int[]{0x49, 0x7F, 0x65, 0x71, 0x67, 0x1B, 0x73, 0x4C, 0x48, 0x2B, 0x31, 0x3F}), true)
        .setDescription(ProtectedText.fromInts(new int[]{0x5A, 0x65, 0x6D, 0x72, 0x71, 0x1B, 0x51, 0x09, 0x44, 0x2D,
            0x3D, 0x2A, 0x22, 0x37, 0x58, 0x12, 0x0B, 0x09, 0xE8, 0xF0, 0xE0, 0xAB, 0xE9, 0xD7, 0xC5, 0xC6, 0xC0,
            0xB8, 0xFA, 0xA3, 0xBA, 0xAE, 0x94, 0x92, 0x8F, 0x91, 0x8B, 0x77, 0x75, 0x29, 0x76, 0x5E, 0x46, 0x59,
            0x43, 0x40, 0x34, 0x34, 0x3D, 0x69}));
    private final BooleanSettingEntry particleSpin = new BooleanSettingEntry(
        ProtectedText.fromInts(new int[]{0x4E, 0x76, 0x7E, 0x71, 0x6B, 0x58, 0x5C, 0x4C, 0x06, 0x0C, 0x24, 0x24, 0x24}),
        true).setDescription(ProtectedText.fromInts(new int[]{0x4C, 0x78, 0x78, 0x64, 0x76, 0x5E, 0x43, 0x09, 0x56,
            0x2D, 0x3B, 0x27, 0x2F, 0x20, 0x0C, 0x18, 0x02, 0x02, 0xBC, 0xE5, 0xF3, 0xF9, 0xF4, 0xD0, 0xD5, 0xC3,
            0xC1, 0xAE, 0xF4}));

    private final NumberSettingEntry lineRed = colorChannel(
        ProtectedText.fromInts(new int[]{0x52, 0x7E, 0x62, 0x60, 0x22, 0x69, 0x55, 0x4D}), CrimsonTheme.PRIMARY.getRed(), LINE_HELP);
    private final NumberSettingEntry lineGreen = colorChannel(
        ProtectedText.fromInts(new int[]{0x52, 0x7E, 0x62, 0x60, 0x22, 0x7C, 0x42, 0x4C, 0x43, 0x31}), CrimsonTheme.PRIMARY.getGreen(), LINE_HELP);
    private final NumberSettingEntry lineBlue = colorChannel(
        ProtectedText.fromInts(new int[]{0x52, 0x7E, 0x62, 0x60, 0x22, 0x79, 0x5C, 0x5C, 0x43}), CrimsonTheme.PRIMARY.getBlue(), LINE_HELP);
    private final NumberSettingEntry lineAlpha = colorChannel(
        ProtectedText.fromInts(new int[]{0x52, 0x7E, 0x62, 0x60, 0x22, 0x7A, 0x5C, 0x59, 0x4E, 0x3E}), 230, LINE_HELP);
    private final NumberSettingEntry particleRed = colorChannel(
        ProtectedText.fromInts(new int[]{0x4E, 0x76, 0x7E, 0x71, 0x6B, 0x58, 0x5C, 0x4C, 0x06, 0x0D, 0x31, 0x29}), CrimsonTheme.SECONDARY.getRed(),
        TRAIL_HELP);
    private final NumberSettingEntry particleGreen = colorChannel(
        ProtectedText.fromInts(new int[]{0x4E, 0x76, 0x7E, 0x71, 0x6B, 0x58, 0x5C, 0x4C, 0x06, 0x18, 0x26, 0x28, 0x2F,
            0x2D}), CrimsonTheme.SECONDARY.getGreen(), TRAIL_HELP);
    private final NumberSettingEntry particleBlue = colorChannel(
        ProtectedText.fromInts(new int[]{0x4E, 0x76, 0x7E, 0x71, 0x6B, 0x58, 0x5C, 0x4C, 0x06, 0x1D, 0x38, 0x38, 0x2F}),
        CrimsonTheme.SECONDARY.getBlue(), TRAIL_HELP);
    private final NumberSettingEntry particleAlpha = colorChannel(
        ProtectedText.fromInts(new int[]{0x4E, 0x76, 0x7E, 0x71, 0x6B, 0x58, 0x5C, 0x4C, 0x06, 0x1E, 0x38, 0x3D, 0x22,
            0x22}), 215, TRAIL_HELP);

    /**
     * The trail's two colours, each as one picker row over its three channels: the source's own
     * {@code new Color(127, 242, 255, 230)} for the line and {@code new Color(185, 125, 255, 215)} for
     * the particles. Their alphas stay sliders - a picker does not carry one.
     */
    private final ColorSettingEntry lineColor = new ColorSettingEntry(
        GuiText.LINE_COLOR, lineRed, lineGreen, lineBlue);
    private final ColorSettingEntry particleColor = new ColorSettingEntry(
        GuiText.PARTICLE_COLOR, particleRed, particleGreen, particleBlue)
        .visibleWhen(this::trailColourShown);

    private final Random random = new Random();
    private final List<ProjectileParticle> liveParticles = new ArrayList<>();
    private final List<Vec3d> simulationPoints = new ArrayList<>(SIMULATION_TICKS + 1);
    private final Map<Integer, Long> lastParticleSpawnMs = new HashMap<>();
    private final EnumSet<Texture> usedTextures = EnumSet.noneOf(Texture.class);
    private long lastParticleUpdateMs;

    public VolleyPlumeFeature() {
        super(
            ProtectedText.fromInts(new int[]{0x4E, 0x65, 0x69, 0x61, 0x6B, 0x58, 0x44, 0x40, 0x49, 0x31, 0x27}),
            ProtectedText.fromInts(new int[]{0x5A, 0x65, 0x6D, 0x72, 0x71, 0x1B, 0x40, 0x5B, 0x49, 0x35, 0x31, 0x2E,
                0x3E, 0x2A, 0x14, 0x14, 0x4E, 0x06, 0xF2, 0xF1, 0xB2, 0xFF, 0xE8, 0xCB, 0xD9, 0xD8, 0xCA, 0xFD,
                0xB3, 0xA7, 0xAD, 0xAC, 0xDE, 0x83, 0x9E, 0x84, 0x88, 0x7E, 0x73, 0x7D, 0x69, 0x4D, 0x5D, 0x48,
                0x59, 0x0D}),
            -1,
            FeatureCategory.VISUAL
        );

        // The particle rows exist only while `Particles` is on, and a colour the random mode is
        // about to overwrite is not a control worth showing - the source does both the same way.
        particleTexture.setVisible(particles::getValue);
        particleCount.setVisible(particles::getValue);
        particleSize.setVisible(particles::getValue);
        particleSpeed.setVisible(particles::getValue);
        particleLifetime.setVisible(particles::getValue);
        randomParticleColor.setVisible(particles::getValue);
        whiteCenter.setVisible(particles::getValue);
        particleSpin.setVisible(particles::getValue);
        // The line's own colour is always editable, and the particle colour follows the same two
        // switches it always did. Both RGB trios are the pickers' storage, so they hide while a picker
        // edits them and stay the rows the panels layout keeps - see `ColorSettingEntry`.
        lineRed.setVisible(ColorSettingEntry.channelsVisible());
        lineGreen.setVisible(ColorSettingEntry.channelsVisible());
        lineBlue.setVisible(ColorSettingEntry.channelsVisible());
        particleRed.setVisible(ColorSettingEntry.channelsVisible(this::trailColourShown));
        particleGreen.setVisible(ColorSettingEntry.channelsVisible(this::trailColourShown));
        particleBlue.setVisible(ColorSettingEntry.channelsVisible(this::trailColourShown));
        particleAlpha.setVisible(this::trailColourShown);

        lineColor.setDescription("Choose the color of the predicted flight path.");
        particleColor.setDescription("Choose the color of the particles along the flight path.");
        lineAlpha.setDescription("Set the opacity of the predicted flight path.");
        particleAlpha.setDescription("Set the opacity of the trail particles.");
        addSettings(
            held, pearls, arrows, tridents, items,
            trajectory, landing, particles,
            range, lineWidth,
            particleTexture, particleCount, particleSize, particleSpeed, particleLifetime,
            randomParticleColor, whiteCenter, particleSpin,
            lineRed, lineGreen, lineBlue, lineAlpha,
            particleRed, particleGreen, particleBlue, particleAlpha,
            lineColor, particleColor
        );
    }

    private static NumberSettingEntry colorChannel(ProtectedText name, int value, ProtectedText help) {
        return new NumberSettingEntry(name, 0.0, 255.0, value, 1.0).setDescription(help);
    }

    private boolean trailColourShown() {
        return particles.getValue() && !randomParticleColor.getValue();
    }

    @Override
    public void onEnable() {
        eventBus.add(GameRenderListener.class, this);
        clear();
        super.onEnable();
    }

    @Override
    public void onDisable() {
        eventBus.remove(GameRenderListener.class, this);
        clear();
        super.onDisable();
    }

    /** Nothing lives between two draws: a disabled module holds no particles and no spawn memory. */
    private void clear() {
        liveParticles.clear();
        lastParticleSpawnMs.clear();
        lastParticleUpdateMs = 0L;
    }

    @Override
    public void onGameRender(GameRenderListener.GameRenderEvent event) {
        if (VeilHush.mutesVista()) return;
        if (mc.player == null || mc.world == null) {
            clear();
            return;
        }

        boolean trajectoryOn = trajectory.getValue();
        boolean particlesOn = particles.getValue();
        if (!trajectoryOn && !particlesOn) {
            // `Landing` alone has nothing to land: it decorates a trajectory, the source's own rule.
            clear();
            return;
        }

        long now = System.currentTimeMillis();
        float frameDelta = frameDelta(now);
        double limitSqr = simulationLimitSqr();
        float width = lineWidth.getValueFloat();

        if (trajectoryOn) {
            drawHeldPrediction(limitSqr, width);
        }

        for (Entity entity : mc.world.getEntities()) {
            Target target = targetFor(entity);
            if (target == null || !targetEnabled(target) || !inRange(entity)) {
                continue;
            }

            Vec3d velocity = entity.getVelocity();
            if (!shouldRenderLive(entity, velocity)) {
                continue;
            }

            Vec3d start = entity.getLerpedPos(event.delta);
            if (trajectoryOn) {
                boolean hit = simulate(start, velocity, profileFor(target), entity, limitSqr);
                drawPath(simulationPoints, hit, lineColour(), width);
            }
            if (particlesOn) {
                spawnParticles(entity, start, velocity, now);
            }
        }

        if (particlesOn) {
            updateParticles(frameDelta, now);
            drawParticles(now);
            lastParticleSpawnMs.entrySet().removeIf(entry -> now - entry.getValue() > SPAWN_MEMORY_MS);
        } else {
            clear();
        }
    }

    // =================================================================================
    // The held item's own arc
    // =================================================================================

    /**
     * Predicts the item in the player's hands, from the middle of the screen out.
     *
     * <p>The ray is the camera's own forward direction. Releon prefers to unproject the centre of
     * the screen through the frame's captured view and projection matrices and falls back to
     * exactly this when it cannot; this client captures no matrices to unproject, so the fallback -
     * which is the source's own second route, and the same one its direction helper is written
     * for - is what runs.
     */
    private void drawHeldPrediction(double limitSqr, float width) {
        if (!held.getValue() || mc.player == null) {
            return;
        }

        PlayerEntity player = mc.player;
        HeldProjectile heldProjectile = heldProjectile(player, player.getMainHandStack());
        if (heldProjectile == null) {
            heldProjectile = heldProjectile(player, player.getOffHandStack());
        }
        if (heldProjectile == null || !targetEnabled(heldProjectile.target())) {
            return;
        }

        AimRay ray = centerScreenRay();
        if (ray == null || ray.direction().lengthSquared() < 1.0E-6D) {
            return;
        }

        Vec3d start = ray.origin().add(ray.direction().multiply(RAY_START_OFFSET));
        Vec3d velocity = ray.direction().multiply(heldProjectile.speed());
        boolean hit = simulate(start, velocity, profileFor(heldProjectile.target()), player, limitSqr);
        drawPath(simulationPoints, hit, lineColour(), width);
    }

    private AimRay centerScreenRay() {
        Vec3d origin = mc.gameRenderer.getCamera().getCameraPos();
        if (origin == null || !origin.isFinite()) {
            return null;
        }

        Vec3d direction = directionFromRotation(
            mc.gameRenderer.getCamera().getPitch(),
            mc.gameRenderer.getCamera().getYaw()
        );
        return direction.isFinite() && direction.lengthSquared() > 1.0E-6D ? new AimRay(origin, direction) : null;
    }

    /** The source's own forward vector: yaw 0 faces +Z, and a positive pitch looks down. */
    private static Vec3d directionFromRotation(float pitch, float yaw) {
        float pitchRad = pitch * MathHelper.RADIANS_PER_DEGREE;
        float yawRad = -yaw * MathHelper.RADIANS_PER_DEGREE;
        float cosPitch = MathHelper.cos(pitchRad);
        return new Vec3d(
            MathHelper.sin(yawRad) * cosPitch,
            -MathHelper.sin(pitchRad),
            MathHelper.cos(yawRad) * cosPitch
        ).normalize();
    }

    /** What the stack in hand would be thrown as, with the speed the source gives it. */
    private HeldProjectile heldProjectile(PlayerEntity player, ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return null;
        }
        if (stack.getItem() == Items.ENDER_PEARL) {
            return new HeldProjectile(Target.PEARLS, HELD_PEARL_SPEED);
        }
        if (stack.getItem() instanceof BowItem) {
            if (!isUsing(player, stack)) {
                return null;
            }
            float power = BowItem.getPullProgress(player.getItemUseTime());
            return power > HELD_MIN_CHARGE ? new HeldProjectile(Target.ARROWS, power * HELD_BOW_MAX_SPEED) : null;
        }
        if (stack.getItem() instanceof CrossbowItem) {
            if (CrossbowItem.isCharged(stack)) {
                return new HeldProjectile(Target.ARROWS, HELD_CROSSBOW_SPEED);
            }
            if (!isUsing(player, stack)) {
                return null;
            }
            float charge = (float) player.getItemUseTime() / (float) CrossbowItem.getPullTime(stack, player);
            return charge > HELD_MIN_CHARGE
                ? new HeldProjectile(Target.ARROWS, HELD_CROSSBOW_SPEED * MathHelper.clamp(charge, 0.0F, 1.0F))
                : null;
        }
        if (stack.getItem() instanceof TridentItem) {
            if (!isUsing(player, stack)) {
                return null;
            }
            float charge = MathHelper.clamp(player.getItemUseTime() / TRIDENT_DRAW_TICKS, 0.0F, 1.0F);
            return charge > HELD_MIN_CHARGE
                ? new HeldProjectile(Target.TRIDENTS, HELD_TRIDENT_MAX_SPEED * charge)
                : null;
        }
        return null;
    }

    private static boolean isUsing(PlayerEntity player, ItemStack stack) {
        return player.isUsingItem() && !player.getActiveItem().isEmpty()
            && player.getActiveItem().getItem() == stack.getItem();
    }

    // =================================================================================
    // The simulation
    // =================================================================================

    /**
     * Walks a projectile forward, one tick at a time, and writes every point it passes through.
     *
     * <p>A step is: move by the current motion, raycast that segment against the world's colliders,
     * stop on a hit - otherwise remember the point and apply the next tick's drag and gravity. That
     * is the source's own order (<i>after</i> the step), so the line this draws is the line Releon
     * draws; the tick order the game itself uses is a different one, on purpose (see the class
     * note). Returns whether the path ended on a block.
     */
    private boolean simulate(Vec3d start, Vec3d velocity, ProjectileProfile profile, Entity collider, double limitSqr) {
        simulationPoints.clear();
        simulationPoints.add(start);

        Vec3d position = start;
        Vec3d motion = velocity;
        boolean hit = false;
        for (int i = 0; i < SIMULATION_TICKS; i++) {
            Vec3d next = position.add(motion);
            BlockHitResult blockHit = mc.world.raycast(new RaycastContext(
                position, next, RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, collider));
            if (blockHit != null && blockHit.getType() != HitResult.Type.MISS) {
                simulationPoints.add(blockHit.getPos());
                hit = true;
                break;
            }

            simulationPoints.add(next);
            position = next;
            motion = nextMotion(motion, profile.drag(), profile.gravity());
            if (position.y < VOID_Y || position.squaredDistanceTo(start) > limitSqr) {
                break;
            }
        }
        return hit;
    }

    /**
     * One tick of motion: drag first, then gravity, in the source's own order.
     *
     * <p>A pure function on purpose - the trajectory's whole feel is this one line, and a wrong
     * port gets the order or the constants wrong, so it is testable without a world.
     */
    static Vec3d nextMotion(Vec3d motion, double drag, double gravity) {
        return motion.multiply(drag).add(0.0D, -gravity, 0.0D);
    }

    private double simulationLimitSqr() {
        double value = range.getValue();
        return value * value * 4.0D;
    }

    // =================================================================================
    // Drawing
    // =================================================================================

    /**
     * Draws one simulated path: the fading line, then - if the path landed on a block and
     * {@code Landing} is on - the flat marker Releon draws there.
     *
     * <p>Every segment is its own line pair, because the alpha walks down the path: point {@code i}
     * carries {@code 1 - i / count * }{@value #PATH_FADE} of the line's alpha, so the far end is
     * dimmer than the launch. The whole path is one draw call; the marker is the client's own
     * no-depth plate and outline, at the source's three strengths.
     */
    private void drawPath(List<Vec3d> points, boolean hit, int colour, float width) {
        if (points.size() < 2) {
            return;
        }

        Vec3d cameraPos = RenderUtils.getCameraPos();
        Matrix4f view = AuroraWorldMatrices.cameraView(
            mc.gameRenderer.getCamera().getYaw(),
            mc.gameRenderer.getCamera().getPitch()
        ).peek().getPositionMatrix();

        int count = points.size() - 1;
        List<Vec3d> relative = new ArrayList<>(points.size());
        int[] colours = new int[points.size()];
        for (int i = 0; i < points.size(); i++) {
            relative.add(points.get(i).subtract(cameraPos));
            colours[i] = tint(colour, 1.0F - ((float) i / (float) count) * PATH_FADE);
        }
        RenderUtils.renderGradientPath(view, relative, colours, width);

        if (!landing.getValue() || !hit) {
            return;
        }

        Vec3d end = points.get(points.size() - 1);
        MatrixStack marker = RenderUtils.matrixFrom(end.x, end.y, end.z);
        float half = (float) LANDING_SIZE;
        float halfHeight = (float) LANDING_HALF_HEIGHT;
        float size = (float) LANDING_SIZE;

        RenderUtils.renderFilledBox(marker, -half, -halfHeight, -size, half, halfHeight, size,
            plate(colour, LANDING_FILL * LANDING_PLATE_FILL));
        RenderUtils.renderBoxOutline(marker, new Box(-half, -halfHeight, -size, half, halfHeight, size),
            plate(colour, LANDING_FILL), LANDING_PLATE_WIDTH);
        RenderUtils.renderBoxOutline(marker, new Box(-half, -halfHeight, -size, half, halfHeight, size),
            plate(colour, LANDING_OVERLAY), LANDING_OVERLAY_WIDTH);
    }

    // =================================================================================
    // Particles
    // =================================================================================

    private void spawnParticles(Entity entity, Vec3d position, Vec3d velocity, long now) {
        long last = lastParticleSpawnMs.getOrDefault(entity.getId(), 0L);
        if (now - last < PARTICLE_SPAWN_INTERVAL_MS) {
            return;
        }
        lastParticleSpawnMs.put(entity.getId(), now);

        int count = Math.max(1, (int) Math.round(particleCount.getValue()));
        double spread = Math.max(0.12D, entity.getWidth() * 0.8D);
        double height = Math.max(0.12D, entity.getHeight());
        double motionRange = particleSpeed.getValueFloat() / PARTICLE_SPEED_DIVISOR;
        for (int i = 0; i < count; i++) {
            Vec3d spawn = position.add(
                randomRange(-spread, spread),
                random.nextDouble() * height,
                randomRange(-spread, spread)
            );
            Vec3d motion = new Vec3d(
                randomRange(-motionRange, motionRange),
                randomRange(-motionRange, motionRange),
                randomRange(-motionRange, motionRange)
            ).add(velocity.multiply(-PARTICLE_DRIFT));
            liveParticles.add(new ProjectileParticle(
                resolveTexture(particleTexture.getMode(), random),
                spawn,
                motion,
                now,
                Math.round(particleLifetime.getValue()),
                particleBaseColour(),
                random.nextFloat() * 360.0F,
                randomRange(-5.0D, 5.0D),
                0.78F + random.nextFloat() * 0.5F
            ));
        }

        int overflow = liveParticles.size() - MAX_PARTICLES;
        if (overflow > 0) {
            liveParticles.subList(0, overflow).clear();
        }
    }

    private void updateParticles(float frameDelta, long now) {
        if (liveParticles.isEmpty()) {
            return;
        }
        liveParticles.removeIf(particle -> particle.dead(now));
        for (ProjectileParticle particle : liveParticles) {
            particle.update(frameDelta);
        }
    }

    /**
     * Draws the trail, one batch per sprite that is really on screen.
     *
     * <p>Batching by texture is the source's own arrangement (it ends its buffer source once per
     * render type it used), and only the used ones: a frame whose particles are all `Glow` must not
     * open twelve empty batches, and a single draw call per particle would be up to
     * {@value #MAX_PARTICLES} of them. The batches are still walked in the picker's own order, so the
     * order the sprites overlap in cannot depend on the set's iteration order.
     */
    private void drawParticles(long now) {
        if (liveParticles.isEmpty()) {
            return;
        }

        usedTextures.clear();
        for (ProjectileParticle particle : liveParticles) {
            usedTextures.add(particle.texture);
        }
        for (Texture texture : Texture.POOL) {
            if (!usedTextures.contains(texture)) {
                continue;
            }
            RenderUtils.drawLayer(
                AuroraParticlePipelines.WORLD_PARTICLES_GLOW.apply(identifierOf(texture)),
                buffer -> drawTextureBatch(buffer, texture, now)
            );
        }
    }

    private void drawTextureBatch(VertexConsumer buffer, Texture texture, long now) {
        for (ProjectileParticle particle : liveParticles) {
            if (particle.texture != texture) {
                continue;
            }
            float alpha = particle.alpha(now);
            if (alpha <= MIN_BILLBOARD_ALPHA) {
                continue;
            }
            float size = particleSizeFor(particleSize.getValueFloat(), particle.scale, alpha);
            int colour = tint(particle.color, alpha);
            float rotation = particleSpin.getValue() ? particle.rotation : SPIN_FLAT;

            billboard(buffer, particle.position, size, rotation, colour);
            if (whiteCenter.getValue()) {
                billboard(buffer, particle.position, size * PARTICLE_CORE_SCALE, rotation,
                    rgba(255, 255, 255, Math.round(PARTICLE_CORE_ALPHA * alpha)));
            }
        }
    }

    /** One camera-facing quad, spun by the particle's own rotation. */
    private static void billboard(VertexConsumer buffer, Vec3d position, float size, float rotation, int colour) {
        if (size <= MIN_BILLBOARD_SIZE || ((colour >>> 24) & 0xFF) <= 0) {
            return;
        }

        MatrixStack matrices = RenderUtils.matrixFrom(position.x, position.y, position.z);
        matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(rotation));
        Matrix4f matrix = matrices.peek().getPositionMatrix();

        float half = size * 0.5F;
        float r = ((colour >> 16) & 0xFF) / 255.0F;
        float g = ((colour >> 8) & 0xFF) / 255.0F;
        float b = (colour & 0xFF) / 255.0F;
        float a = ((colour >>> 24) & 0xFF) / 255.0F;

        buffer.vertex(matrix, -half, -half, 0.0F).texture(0.0F, 0.0F).color(r, g, b, a);
        buffer.vertex(matrix, half, -half, 0.0F).texture(1.0F, 0.0F).color(r, g, b, a);
        buffer.vertex(matrix, half, half, 0.0F).texture(1.0F, 1.0F).color(r, g, b, a);
        buffer.vertex(matrix, -half, half, 0.0F).texture(0.0F, 1.0F).color(r, g, b, a);
    }

    /**
     * The sprite a particle is born with.
     *
     * <p>`Random` picks among the real sprites only - the source's own pool excludes the mode
     * itself, so a random trail can never draw the picker's own placeholder. Pure over the pool and
     * the generator, so the rule is testable without a frame.
     */
    static Texture resolveTexture(Texture mode, Random random) {
        return mode == Texture.Random ? Texture.POOL[random.nextInt(Texture.POOL.length)] : mode;
    }

    static Identifier identifierOf(Texture texture) {
        return switch (texture) {
            case Star -> PARTICLE_STAR;
            case Heart -> PARTICLE_HEART;
            case Lightning -> PARTICLE_LIGHTNING;
            case Triangle -> PARTICLE_TRIANGLE;
            case Cross -> PARTICLE_CROSS;
            case Crown -> PARTICLE_CROWN;
            case Dollar -> PARTICLE_DOLLAR;
            case Rhombus, Square -> PARTICLE_SQUARE;
            case Snowflake -> PARTICLE_SNOWFLAKE;
            case Skull -> PARTICLE_SKULL;
            case Cube -> PARTICLE_CUBE;
            default -> PARTICLE_GLOW;
        };
    }

    private int particleBaseColour() {
        if (randomParticleColor.getValue()) {
            return Color.HSBtoRGB(random.nextFloat(), 0.78F, 1.0F) | 0xFF000000;
        }
        return rgba(particleRed.getValueInt(), particleGreen.getValueInt(), particleBlue.getValueInt(),
            particleAlpha.getValueInt());
    }

    // =================================================================================
    // Targets
    // =================================================================================

    private boolean targetEnabled(Target target) {
        return switch (target) {
            case PEARLS -> pearls.getValue();
            case ARROWS -> arrows.getValue();
            case TRIDENTS -> tridents.getValue();
            case ITEMS -> items.getValue();
        };
    }

    private static Target targetFor(Entity entity) {
        if (entity instanceof EnderPearlEntity) {
            return Target.PEARLS;
        }
        if (entity instanceof TridentEntity) {
            return Target.TRIDENTS;
        }
        // Every persistent projectile is an arrow here - the trident's own check above has already
        // taken the one that is not, and the source tests its `AbstractArrow` the same way.
        if (entity instanceof PersistentProjectileEntity) {
            return Target.ARROWS;
        }
        if (entity instanceof ItemEntity item && !item.getStack().isEmpty()) {
            return Target.ITEMS;
        }
        return null;
    }

    private static ProjectileProfile profileFor(Target target) {
        return switch (target) {
            case PEARLS -> new ProjectileProfile(PEARL_DRAG, PEARL_GRAVITY);
            case ITEMS -> new ProjectileProfile(ITEM_DRAG, ITEM_GRAVITY);
            case ARROWS, TRIDENTS -> new ProjectileProfile(ARROW_DRAG, ARROW_GRAVITY);
        };
    }

    private boolean inRange(Entity entity) {
        float max = range.getValueFloat();
        return max <= 0.0F || mc.player == null || mc.player.squaredDistanceTo(entity) <= max * max;
    }

    /** A projectile that is not moving is not predicted; a resting item is not either. */
    private boolean shouldRenderLive(Entity entity, Vec3d velocity) {
        if (entity instanceof ItemEntity item) {
            return !isGroundedItem(item, velocity) && velocity.lengthSquared() > LIVE_MOTION_SQR;
        }
        return velocity.lengthSquared() > LIVE_MOTION_SQR;
    }

    private boolean isGroundedItem(ItemEntity item, Vec3d velocity) {
        if (item.isOnGround()) {
            return true;
        }
        if (mc.world == null) {
            return false;
        }

        Box box = item.getBoundingBox();
        Vec3d from = new Vec3d(item.getX(), box.minY + 0.08D, item.getZ());
        Vec3d to = new Vec3d(item.getX(), box.minY - 0.16D, item.getZ());
        BlockHitResult hit = mc.world.raycast(new RaycastContext(
            from, to, RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, item));
        boolean blockUnderItem = hit != null && hit.getType() != HitResult.Type.MISS;
        return blockUnderItem && velocity.y > -0.08D;
    }

    // =================================================================================
    // Small helpers
    // =================================================================================

    /**
     * The frame's own delta, in 60 fps frames.
     *
     * <p>The source's clamp, and its first frame: a delta clamped into 0.25-3.0 keeps a particle's
     * motion honest across a stall instead of teleporting it, and a first frame of exactly 1.0 is
     * what a particle spawned on the first drawn frame integrates with.
     */
    private float frameDelta(long now) {
        if (lastParticleUpdateMs == 0L) {
            lastParticleUpdateMs = now;
            return 1.0F;
        }
        long elapsed = now - lastParticleUpdateMs;
        lastParticleUpdateMs = now;
        return frameDeltaFor(elapsed);
    }

    /**
     * A stalled frame is worth 3 frames of motion and a 1000 fps one a quarter, never more: the
     * source's own 1-50 ms window over a 60 fps frame, so the clamp can be checked as arithmetic
     * instead of grepped for.
     */
    static float frameDeltaFor(long elapsedMs) {
        return MathHelper.clamp(Math.max(1L, Math.min(50L, elapsedMs)) / FRAME_MS, FRAME_MIN, FRAME_MAX);
    }

    private int lineColour() {
        return rgba(lineRed.getValueInt(), lineGreen.getValueInt(), lineBlue.getValueInt(), lineAlpha.getValueInt());
    }

    private double randomRange(double min, double max) {
        return min + (max - min) * random.nextDouble();
    }

    static int rgba(int red, int green, int blue, int alpha) {
        return ((alpha & 0xFF) << 24) | ((red & 0xFF) << 16) | ((green & 0xFF) << 8) | (blue & 0xFF);
    }

    /** One of the landing marker's three plates, at the source's own strength. */
    private static Color plate(int colour, float strength) {
        return new Color(tint(colour, strength), true);
    }

    /** The colour with its alpha scaled - the source's own {@code multAlpha}. */
    static int tint(int colour, float multiplier) {
        int alpha = Math.round(((colour >>> 24) & 0xFF) * MathHelper.clamp(multiplier, 0.0F, 1.0F));
        return ((alpha & 0xFF) << 24) | (colour & 0x00FFFFFF);
    }

    /**
     * A billboard's size: the {@code Particle Size} row, the particle's own 0.78-1.28 scale, and
     * the {@value #PARTICLE_SIZE_FLOOR}-{@value #PARTICLE_SIZE_ALPHA} walk with its alpha.
     */
    static float particleSizeFor(float base, float scale, float alpha) {
        return base * scale * (PARTICLE_SIZE_FLOOR + alpha * PARTICLE_SIZE_ALPHA);
    }

    /**
     * A particle's alpha: in over the first {@value #PARTICLE_FADE_IN} of its life, out over the
     * last 38 % of it on a smoothstep, flat in between.
     *
     * <p>Pure over its age and lifetime, which is the whole ramp - the source's own three branches,
     * and the part a wrong port still runs every frame.
     */
    static float particleAlpha(long elapsedMs, long lifetimeMs) {
        float progress = MathHelper.clamp((float) elapsedMs / (float) Math.max(1L, lifetimeMs), 0.0F, 1.0F);
        if (progress < PARTICLE_FADE_IN) {
            return progress / PARTICLE_FADE_IN;
        }
        if (progress > PARTICLE_FADE_OUT) {
            float out = (progress - PARTICLE_FADE_OUT) / (1.0F - PARTICLE_FADE_OUT);
            return 1.0F - out * out * (3.0F - 2.0F * out);
        }
        return 1.0F;
    }

    private record HeldProjectile(Target target, double speed) {
    }

    private record ProjectileProfile(double drag, double gravity) {
    }

    private record AimRay(Vec3d origin, Vec3d direction) {
    }

    /** One live billboard: it drifts, it sinks, it spins, and it fades in and out. */
    private static final class ProjectileParticle {
        private final Texture texture;
        private Vec3d position;
        private Vec3d motion;
        private final long spawnMs;
        private final long lifetimeMs;
        private final int color;
        private float rotation;
        private final float rotationSpeed;
        private final float scale;

        private ProjectileParticle(Texture texture, Vec3d position, Vec3d motion, long spawnMs, long lifetimeMs,
                                   int color, float rotation, double rotationSpeed, float scale) {
            this.texture = texture;
            this.position = position;
            this.motion = motion;
            this.spawnMs = spawnMs;
            this.lifetimeMs = Math.max(1L, lifetimeMs);
            this.color = color;
            this.rotation = rotation;
            this.rotationSpeed = (float) rotationSpeed;
            this.scale = scale;
        }

        private void update(float frameDelta) {
            position = position.add(motion.multiply(frameDelta));
            motion = motion.multiply(Math.pow(PARTICLE_DRAG, frameDelta))
                .add(0.0D, -PARTICLE_SINK * frameDelta, 0.0D);
            rotation += rotationSpeed * frameDelta;
        }

        private boolean dead(long now) {
            return now - spawnMs >= lifetimeMs;
        }

        /** In over the first {@value #PARTICLE_FADE_IN}, out over the last 38 %, smoothstepped. */
        private float alpha(long now) {
            return particleAlpha(now - spawnMs, lifetimeMs);
        }
    }
}
