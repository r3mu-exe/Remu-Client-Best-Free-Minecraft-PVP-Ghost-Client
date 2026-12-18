package dev.renderbridge.feature.visual;

import dev.renderbridge.gui.zxzx.client.ui.theme.basic.CrimsonTheme;

import dev.renderbridge.compat.CompatFacade;
import dev.renderbridge.compat.RivePulse;
import dev.renderbridge.config.BooleanSettingEntry;
import dev.renderbridge.config.ColorSettingEntry;
import dev.renderbridge.config.FriendStore;
import dev.renderbridge.config.NumberSettingEntry;
import dev.renderbridge.engine.DynamicLightingEngine;
import dev.renderbridge.engine.hit.HitTracker;
import dev.renderbridge.event.events.AttackListener;
import dev.renderbridge.event.events.GameRenderListener;
import dev.renderbridge.event.events.HudListener;
import dev.renderbridge.event.events.TickListener;
import dev.renderbridge.feature.Feature;
import dev.renderbridge.feature.FeatureCategory;
import dev.renderbridge.feature.visual.rive.RiveBurst;
import dev.renderbridge.feature.visual.rive.RiveCues;
import dev.renderbridge.feature.visual.rive.RiveEasing;
import dev.renderbridge.feature.visual.rive.RiveLedger;
import dev.renderbridge.gui.GuiText;
import dev.renderbridge.gui.ModSounds;
import dev.renderbridge.util.ProtectedText;
import dev.renderbridge.util.VeilHush;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.passive.AnimalEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

/**
 * Kill Effect — a 1:1 port of Releon's module of the same name: a kill starts one effect made of
 * four parts, and all four are the source's.
 *
 * <p><b>The wave.</b> A sphere of light leaves the killed entity's eyes and expands to the view
 * distance over {@value #BASE_EFFECT_DURATION_MS} ms, twice - a slow shell and a quick flick over
 * it, with a scan-line stripe inside and a cell pattern on the surface it passes through. It is a
 * depth-reconstructed shell, not a ball of geometry, and it is drawn by {@link RivePulse} on the
 * loader's side of the client because that is where the world's frame can be reached.
 *
 * <p><b>The sparks.</b> {@value RiveBurst#BURST_COUNT} of them, thrown from the same point with the
 * source's own velocities and gravity, each drawn as a soft glow with a bright core - see
 * {@link RiveBurst}, whose every number is the source's.
 *
 * <p><b>The vignette.</b> The source's own texture, grown from twice the screen's size down onto it
 * as the effect scales in, tinted with the accent walked toward white and faded on the source's own
 * envelope ({@value #VIGNETTE_ATTACK_MS} ms of attack, {@value #VIGNETTE_RELEASE_MS} ms of release).
 *
 * <p><b>The sounds.</b> Four cues at three multiples of the same scaled step - a pulse with the
 * kill, then a knock, a scatter of sparks and an echo - through {@link RiveCues}.
 *
 * <p><b>What triggers it is the source's own target rule.</b> A kill counts when the entity is not
 * the player, is under a live health, and falls under the {@code Targets} rows: players, the friend
 * list, mobs and animals, all four on as the source ships them. The effect is armed by our own
 * attacks ({@code AttackEvent}, which is what every attack in this client goes through) <i>and</i>
 * by the fight target the client is already tracking ({@link HitTracker#target} - this client's
 * equivalent of the source's own aura target, and the reason a kill by a module that attacks for
 * you still fires it). The source keeps its own memory of who it hit
 * ({@link RiveLedger}), because the death is the client's to observe and not a packet's to report.
 *
 * <p><b>And the grade.</b> {@code Change Saturation} drops the world's saturation for the first
 * {@value #SATURATION_TOTAL_MS} ms of the effect, which this client applies through the same
 * post-effect slot Ambience's own {@code Saturation} uses - the two multiply, exactly as the source
 * multiplies them.
 */
public final class RiveBloomFeature extends Feature
        implements AttackListener, TickListener, GameRenderListener, HudListener {

    /** The source's own base duration, before the {@code Speed} row divides it. */
    public static final long BASE_EFFECT_DURATION_MS = 5200L;
    /** The pause between two scheduled cues, before the same division. */
    public static final long CUE_STEP_MS = 150L;
    /** The vignette's fade-in and fade-out, and the source's own attack/release pair. */
    public static final long VIGNETTE_ATTACK_MS = 380L;
    public static final long VIGNETTE_RELEASE_MS = 1100L;
    /** How long the saturation pulse is measured over, and its own attack and release. */
    public static final long SATURATION_TOTAL_MS = 1950L;
    public static final long SATURATION_ATTACK_MS = 260L;
    public static final long SATURATION_RELEASE_MS = 760L;
    /** The vignette's own peak alpha, and how far its tint is walked toward white. */
    public static final float VIGNETTE_ALPHA = 80.0F;
    public static final float VIGNETTE_WHITE_MIX = 0.22F;
    /** The scale curve: the source's own walk from twice the screen onto it. */
    public static final float SCALE_TRAVEL = 4.25F;

    /** The one texture the source ships for the overlay, and its own size. */
    private static final Identifier VIGNETTE_TEXTURE = Identifier.of("renderbridge",
            "textures/features/rive/vignette.png");
    private static final int VIGNETTE_WIDTH = 1280;
    private static final int VIGNETTE_HEIGHT = 720;

    /** The source's own default colour, {@code new Color(-50116, true)} = {@code #FF3C3C}. */
    private static final int DEFAULT_RED = CrimsonTheme.PRIMARY.getRed();
    private static final int DEFAULT_GREEN = CrimsonTheme.PRIMARY.getGreen();
    private static final int DEFAULT_BLUE = CrimsonTheme.PRIMARY.getBlue();

    /* ── The rows, the source's own names and defaults ── */

    private final NumberSettingEntry speed = new NumberSettingEntry(
            ProtectedText.fromInts(new int[]{0x4D,0x67,0x69,0x60,0x66}), 25.0, 200.0, 100.0, 1.0)
            .setDescription(ProtectedText.fromInts(new int[]{0x5D,0x78,0x62,0x71,0x70,0x54,0x5C,0x5A,0x06,0x3A,
                    0x32,0x2B,0x2F,0x20,0x0C,0x51,0x1E,0x0B,0xFD,0xEC,0xF0,0xEA,0xE3,0xD2,0x96,0xDC,0xD4,0xB8,
                    0xBF,0xB7,0xE6}));

    /** The source's one colour picker, as three channels - the row below presents them as one. */
    private final NumberSettingEntry colorRed = new NumberSettingEntry(
            ProtectedText.fromInts(new int[]{0x5D,0x78,0x60,0x6A,0x70,0x1B,0x62}), 0, 255, DEFAULT_RED, 1)
            .setDescription(ProtectedText.fromInts(new int[]{0x4E,0x65,0x65,0x68,0x63,0x49,0x49,0x09,0x4D,0x36,
                    0x38,0x21,0x6A,0x26,0x1E,0x17,0x0B,0x04,0xE8,0xB5,0xF1,0xE4,0xEC,0xD6,0xC4,0x81}))
            .setVisible(ColorSettingEntry.channelsVisible());
    private final NumberSettingEntry colorGreen = new NumberSettingEntry(
            ProtectedText.fromInts(new int[]{0x5D,0x78,0x60,0x6A,0x70,0x1B,0x77}), 0, 255, DEFAULT_GREEN, 1)
            .setVisible(ColorSettingEntry.channelsVisible());
    private final NumberSettingEntry colorBlue = new NumberSettingEntry(
            ProtectedText.fromInts(new int[]{0x5D,0x78,0x60,0x6A,0x70,0x1B,0x72}), 0, 255, DEFAULT_BLUE, 1)
            .setVisible(ColorSettingEntry.channelsVisible());

    /** The source's colour as one picker row. */
    private final ColorSettingEntry color = new ColorSettingEntry(GuiText.COLOR, colorRed, colorGreen, colorBlue);

    /** The source's four target options, all four selected as it ships them. */
    private final BooleanSettingEntry players = new BooleanSettingEntry(
            ProtectedText.fromInts(new int[]{0x4E,0x7B,0x6D,0x7C,0x67,0x49,0x43}), true)
            .setDescription(ProtectedText.fromInts(new int[]{0x5B,0x79,0x78,0x6C,0x76,0x52,0x55,0x5A,0x06,0x2B,
                    0x3C,0x2C,0x3E,0x63,0x1B,0x10,0x00,0x47,0xE8,0xE7,0xFB,0xEC,0xE7,0xDC,0xC4,0x8F,0xD0,0xB5,
                    0xBF,0xF3,0xA3,0xA8,0x92,0x9B,0xCC,0x80,0x84,0x7D,0x75,0x6A,0x72,0x11}));
    private final BooleanSettingEntry friends = new BooleanSettingEntry(
            ProtectedText.fromInts(new int[]{0x58,0x65,0x65,0x60,0x6C,0x5F,0x43}), true);
    private final BooleanSettingEntry mobs = new BooleanSettingEntry(
            ProtectedText.fromInts(new int[]{0x53,0x78,0x6E,0x76}), true);
    private final BooleanSettingEntry animals = new BooleanSettingEntry(
            ProtectedText.fromInts(new int[]{0x5F,0x79,0x65,0x68,0x63,0x57,0x43}), true);

    private final BooleanSettingEntry screenOverlay = new BooleanSettingEntry(
            ProtectedText.fromInts(new int[]{0x4D,0x74,0x7E,0x60,0x67,0x55,0x10,0x66,0x50,0x3A,0x26,0x21,0x2B,
                    0x3A}), true)
            .setDescription(ProtectedText.fromInts(new int[]{0x4D,0x7F,0x63,0x72,0x71,0x1B,0x44,0x41,0x43,0x7F,
                    0x27,0x2E,0x38,0x26,0x1D,0x1F,0x4E,0x11,0xF5,0xF2,0xFC,0xEE,0xF4,0xCD,0xD3,0x8F,0xC0,0xA8,
                    0xA8,0xBA,0xA6,0xA6,0xDE,0x83,0x84,0x80,0xC2,0x70,0x79,0x65,0x6A,0x1F,0x51,0x4B,0x4C,0x46,
                    0x3B,0x25,0x60}));
    private final BooleanSettingEntry scanlines = new BooleanSettingEntry(
            ProtectedText.fromInts(new int[]{0x4D,0x74,0x6D,0x6B,0x6E,0x52,0x5E,0x4C,0x55}), true)
            .setDescription(ProtectedText.fromInts(new int[]{0x4D,0x7F,0x63,0x72,0x71,0x1B,0x43,0x4A,0x47,0x31,
                    0x74,0x3E,0x3E,0x31,0x11,0x01,0x0B,0x14,0xBC,0xFC,0xFC,0xF8,0xE9,0xDD,0xD3,0x8F,0xD0,0xB5,
                    0xBF,0xF3,0xBF,0xA0,0x88,0x92,0xC2}));
    private final BooleanSettingEntry changeSaturation = new BooleanSettingEntry(
            ProtectedText.fromInts(new int[]{0x5D,0x7F,0x6D,0x6B,0x65,0x5E,0x10,0x7A,0x47,0x2B,0x21,0x3F,0x2B,
                    0x37,0x11,0x1E,0x00}), false)
            .setDescription(ProtectedText.fromInts(new int[]{0x4A,0x72,0x61,0x75,0x6D,0x49,0x51,0x5B,0x4F,0x33,
                    0x2D,0x6D,0x26,0x2C,0x0F,0x14,0x1C,0x14,0xBC,0xE2,0xFD,0xF9,0xEC,0xDD,0x96,0xDC,0xC5,0xA9,
                    0xAF,0xA1,0xA9,0xB5,0x97,0x98,0x82,0xC5,0x86,0x6E,0x62,0x60,0x68,0x58,0x14,0x59,0x42,0x46,
                    0x78,0x34,0x28,0x21,0x19,0x16,0x06,0x45}));

    /* ── The effect ── */

    private final RiveCues cues = new RiveCues();
    private final RiveLedger ledger = new RiveLedger();
    private final RiveBurst burst = new RiveBurst();
    private final FriendStore friendList;

    private boolean animate;
    private long effectStartMillis = System.currentTimeMillis();
    private float activePaceFactor = 1.0F;

    public RiveBloomFeature() {
        super(
            ProtectedText.fromInts(new int[]{0x55,0x7E,0x60,0x69,0x22,0x7E,0x56,0x4F,0x43,0x3C,0x20}),
            ProtectedText.fromInts(new int[]{0x55,0x7E,0x60,0x69,0x22,0x5E,0x56,0x4F,0x43,0x3C,0x20,0x6D,0x3D,
                0x2A,0x0C,0x19,0x4E,0x11,0xF5,0xF2,0xFC,0xEE,0xF4,0xCD,0xD3,0x83,0x84,0xAE,0xB9,0xB2,0xA6,0xE1,
                0x89,0x96,0x9A,0x80,0xCE,0x3B,0x60,0x68,0x74,0x4B,0x5D,0x4E,0x46,0x46,0x2B,0x71,0x2F,0x29,0x18,
                0x55,0x01,0x04,0x15,0xF7,0xF2,0xFC,0xAA}),
            -1,
            FeatureCategory.VISUAL
        );
        addSettings(speed, colorRed, colorGreen, colorBlue, players, friends, mobs, animals,
                screenOverlay, scanlines, changeSaturation, color);
        friendList = DynamicLightingEngine.INSTANCE.getFriendManager();
    }

    /* ── The hooks ── */

    @Override
    public void onEnable() {
        eventBus.add(AttackListener.class, this);
        eventBus.add(TickListener.class, this);
        eventBus.add(GameRenderListener.class, this);
        eventBus.add(HudListener.class, this);
        publishStyle();
        super.onEnable();
    }

    @Override
    public void onDisable() {
        eventBus.remove(AttackListener.class, this);
        eventBus.remove(TickListener.class, this);
        eventBus.remove(GameRenderListener.class, this);
        eventBus.remove(HudListener.class, this);
        resetState();
        super.onDisable();
    }

    /** An attack of ours arms the ledger: the effect is waiting for that entity's death now. */
    @Override
    public void onAttack(AttackListener.AttackEvent event) {
        if (!(event.getTarget() instanceof LivingEntity target)) {
            return;
        }
        if (!target.isAlive() || target.getHealth() <= 0.0F || !shouldTriggerFor(target)) {
            return;
        }
        this.ledger.remember(target, true);
    }

    /**
     * One client tick: the fight target is armed as well, then the ledger, the sparks and the cues
     * move on, and the style and grade are published.
     *
     * <p>The fight target is the half of the source's own tick that asks its aura what it is hitting:
     * a module that attacks for the player does it through the same swing, and a kill it lands has to
     * fire this effect even when the last attack was a tick ago. {@link HitTracker#target} is this
     * client's own answer to "who is the player fighting", so it is read the same way.
     */
    @Override
    public void onTick() {
        if (mc.player == null || mc.world == null) {
            resetState();
            return;
        }

        LivingEntity fightTarget = HitTracker.target;
        if (fightTarget != null && fightTarget.isAlive() && fightTarget.getHealth() > 0.0F
                && shouldTriggerFor(fightTarget)) {
            this.ledger.remember(fightTarget, true);
        }

        this.ledger.tick(this::onTrackedKill);
        this.burst.tick();
        this.cues.tick();
        publishStyle();
        publishSaturation();
    }

    /** The sparks are a world pass: they are drawn with the world's own frame. */
    @Override
    public void onGameRender(GameRenderListener.GameRenderEvent event) {
        if (mc.player == null || mc.world == null) {
            return;
        }
        if (VeilHush.mutesVista()) {
            // The grade rides the same post-effect slot as Ambience's saturation, so it has to be
            // returned to neutral while the effect is hidden - an unpublished value would stay at
            // whatever strength it last had.
            CompatFacade.riveSaturation = 1.0F;
            return;
        }
        this.burst.render(event.delta);
        publishSaturation();
    }

    /** The vignette is a screen pass, and the source draws it on the HUD's own layer. */
    @Override
    public void onRenderHud(HudListener.HudEvent event) {
        if (VeilHush.mutesVista()) {
            return;
        }
        if (mc.player == null || mc.world == null) {
            return;
        }
        drawVignette(event.context);
    }

    /* ── The kill ── */

    private void onTrackedKill(LivingEntity entity) {
        if (!matchesEffectTarget(entity)) {
            return;
        }

        Vec3d killPosition = entity.getEyePos();
        float effectSpeed = paceFactor();
        restartEffect(effectSpeed);
        RivePulse.ping(killPosition, effectSpeed);
        this.burst.spawnBurst(killPosition, RiveBurst.LIFETIME_MIN_MS, RiveBurst.LIFETIME_MAX_MS,
                RiveBurst.MAX_FLIGHT, RiveBurst.BURST_COUNT, RiveBurst.GRAVITY);
        scheduleCharmSounds();
    }

    /** The source's own four cues, at its own three steps of the scaled pause. */
    private void scheduleCharmSounds() {
        long offset = scaleDuration(CUE_STEP_MS);
        this.cues.schedule(ModSounds.RIVE_PULSE, 0L, 1.0F);
        this.cues.schedule(ModSounds.RIVE_KNOCK, offset, 1.0F);
        this.cues.schedule(ModSounds.RIVE_SPARKS, offset * 2L, 0.2F);
        this.cues.schedule(ModSounds.RIVE_ECHO, offset * 3L, 0.6F);
    }

    private void restartEffect(float effectPaceFactor) {
        this.animate = true;
        this.activePaceFactor = MathHelper.clamp(effectPaceFactor, 0.25F, 2.0F);
        this.effectStartMillis = System.currentTimeMillis();
    }

    /** Nothing is left between two kills: no wave, no sparks, no cues and no grade. */
    private void resetState() {
        this.animate = false;
        this.activePaceFactor = paceFactor();
        this.cues.clear();
        this.ledger.clear();
        this.burst.clear();
        RivePulse.clear();
        CompatFacade.riveSaturation = CompatFacade.SATURATION_NEUTRAL;
    }

    /* ── The bridge ── */

    /**
     * The eight colours of the wave, and the {@code Scanlines} row's effect on two of them.
     *
     * <p>Published every tick rather than on every change: the rows are read here, so a slider being
     * dragged reaches the pass within a tick, and a stored config reaches it on the first tick after
     * the module is switched on. A scan-line colour of zero is the source's own way of switching the
     * stripes off - the shader adds nothing for a zeroed colour.
     */
    private void publishStyle() {
        int accent = accent();
        boolean stripes = this.scanlines.getValue();
        RivePulse.setStyle(
                lighten(accent, 0.45F),
                lighten(accent, 0.18F),
                darken(accent, 0.18F),
                stripes ? lighten(accent, 0.6F) : 0,
                lighten(accent, 0.7F),
                interpolate(accent, 0xFFFFFFFF, 0.28F),
                darken(accent, 0.08F),
                stripes ? darken(accent, 0.35F) : 0);
    }

    /** The grade the effect is asking for right now, on the post-effect bridge. */
    private void publishSaturation() {
        CompatFacade.riveSaturation = saturationMultiplier();
    }

    /* ── The look ── */

    /**
     * The vignette: the source's own texture, scaled from twice the screen down onto it.
     *
     * <p>{@code scaleProgress} walks the texture's own zoom: the source scales the quad in from half
     * a screen wider than the frame on each axis and lands it exactly on the frame, which is the
     * "punch" the effect opens with, and it fades on an envelope of its own so the overlay is never
     * there for only one frame.
     */
    private void drawVignette(DrawContext context) {
        if (context == null || !this.screenOverlay.getValue()) {
            return;
        }

        float effectProgress = effectProgress();
        if (effectProgress <= 0.0F) {
            return;
        }
        float alphaProgress = effectEnvelope(VIGNETTE_ATTACK_MS, VIGNETTE_RELEASE_MS);
        if (alphaProgress <= 0.0F) {
            return;
        }

        float scaleAnimation = RiveEasing.quintOut(effectProgress);
        float scaleProgress = Math.min(
                (scaleAnimation > 0.5F ? 1.0F - scaleAnimation : scaleAnimation) * SCALE_TRAVEL, 1.0F);
        float width = mc.getWindow().getScaledWidth();
        float height = mc.getWindow().getScaledHeight();
        float extendX = width * 0.5F * (1.0F - scaleProgress);
        float extendY = height * 0.5F * (1.0F - scaleProgress);
        int color = withAlpha(
                interpolate(lighten(accent(), VIGNETTE_WHITE_MIX), 0xFFFFFFFF, effectProgress),
                Math.round(VIGNETTE_ALPHA * alphaProgress));

        try {
            context.drawTexture(RenderPipelines.GUI_TEXTURED, VIGNETTE_TEXTURE,
                    Math.round(-extendX), Math.round(-extendY), 0.0F, 0.0F,
                    Math.round(width + extendX * 2.0F), Math.round(height + extendY * 2.0F),
                    VIGNETTE_WIDTH, VIGNETTE_HEIGHT, VIGNETTE_WIDTH, VIGNETTE_HEIGHT, color);
        } catch (Throwable ignored) {
            // An overlay is the least important thing on this path; it may never take a frame down.
        }
    }

    /* ── Targets ── */

    private boolean shouldTriggerFor(LivingEntity entity) {
        return entity != null && entity != mc.player && entity.isAlive()
                && entity.getHealth() > 0.0F && matchesEffectTarget(entity);
    }

    private boolean matchesEffectTarget(LivingEntity entity) {
        return matchesEffectTarget(entity, mc.player, this.friendList,
                this.players.getValue(), this.friends.getValue(), this.mobs.getValue(),
                this.animals.getValue());
    }

    /** What an entity is, as far as the four rows are concerned. */
    public enum TargetKind {
        SELF,
        PLAYER,
        FRIEND,
        ANIMAL,
        MOB,
        OTHER
    }

    /**
     * The source's own target rule, over the four rows: a player is either a friend (the friend list
     * decides, and only then the {@code Friends} row) or anybody else ({@code Players}); an animal and
     * a mob each have their own row; nothing else can trigger it.
     *
     * <p>Pure over the four switches and the two facts, so the rule can be pinned without a game - and
     * so the friend list is a real decision rather than a switch nothing reads.
     */
    static boolean matchesEffectTarget(Entity entity, Entity self, FriendStore friends,
                                       boolean playersRow, boolean friendsRow, boolean mobsRow,
                                       boolean animalsRow) {
        return targetRow(classify(entity, self, friends), playersRow, friendsRow, mobsRow, animalsRow);
    }

    /**
     * Which row an entity answers to - the source's own order, and it matters: an animal is a mob too,
     * so it has to be told apart before a mob is asked.
     *
     * <p>Kept apart from the row rule so the rule can be pinned in a test without a world: a class
     * check needs a live entity, a kind does not.
     */
    static TargetKind classify(Entity entity, Entity self, FriendStore friends) {
        if (entity == null || entity == self) {
            return TargetKind.SELF;
        }
        if (entity instanceof PlayerEntity player) {
            return friends != null && friends.isFriend(player) ? TargetKind.FRIEND : TargetKind.PLAYER;
        }
        if (entity instanceof AnimalEntity) {
            return TargetKind.ANIMAL;
        }
        if (entity instanceof MobEntity) {
            return TargetKind.MOB;
        }
        return TargetKind.OTHER;
    }

    /** The four rows, applied to a kind: the player, the friend list, the animals and the mobs. */
    static boolean targetRow(TargetKind kind, boolean playersRow, boolean friendsRow, boolean mobsRow,
                             boolean animalsRow) {
        return switch (kind) {
            case PLAYER -> playersRow;
            case FRIEND -> friendsRow;
            case ANIMAL -> animalsRow;
            case MOB -> mobsRow;
            case SELF, OTHER -> false;
        };
    }

    /* ── The clock ── */

    /** How far into the effect this frame is, `1.0` being the end of it. */
    float effectProgress() {
        long duration = effectDurationMs();
        float progress = this.animate
                ? Math.min((float) elapsedMillis() / (float) duration, 1.0F)
                : 0.0F;
        if (progress >= 1.0F) {
            this.animate = false;
        }
        return progress;
    }

    /**
     * The source's own attack/release envelope: a sine ramp in, a plateau, and a sine in-out release
     * over the last stretch of the effect.
     */
    float effectEnvelope(long attackMs, long releaseMs) {
        if (!this.animate) {
            return 0.0F;
        }
        long duration = effectDurationMs();
        long elapsed = Math.min(elapsedMillis(), duration);
        if (elapsed <= 0L) {
            return 0.0F;
        }

        long attack = MathHelper.clamp(scaleDuration(attackMs), 1L, duration);
        long release = MathHelper.clamp(scaleDuration(releaseMs), 1L, duration);
        long releaseStart = Math.max(duration - release, attack);
        if (elapsed < attack) {
            return RiveEasing.sineOut((float) elapsed / (float) attack);
        }
        if (elapsed >= releaseStart) {
            float releaseProgress = MathHelper.clamp(
                    (float) (elapsed - releaseStart) / (float) release, 0.0F, 1.0F);
            return 1.0F - RiveEasing.sineInOut(releaseProgress);
        }
        return 1.0F;
    }

    /**
     * The same shape over a shorter window of its own: the saturation pulse is measured over
     * {@value #SATURATION_TOTAL_MS} ms rather than over the whole effect, so the grade is over before
     * the wave is.
     */
    float transientEnvelope(long totalMs, long attackMs, long releaseMs) {
        if (!this.animate) {
            return 0.0F;
        }
        long duration = effectDurationMs();
        long total = MathHelper.clamp(scaleDuration(totalMs), 1L, duration);
        long elapsed = Math.min(elapsedMillis(), total);
        if (elapsed <= 0L) {
            return 0.0F;
        }

        long attack = MathHelper.clamp(scaleDuration(attackMs), 1L, total);
        long release = MathHelper.clamp(scaleDuration(releaseMs), 1L, total);
        long releaseStart = Math.max(total - release, attack);
        if (elapsed < attack) {
            return RiveEasing.sineOut((float) elapsed / (float) attack);
        }
        if (elapsed >= releaseStart) {
            float releaseProgress = MathHelper.clamp(
                    (float) (elapsed - releaseStart) / (float) release, 0.0F, 1.0F);
            return 1.0F - RiveEasing.sineInOut(releaseProgress);
        }
        return 1.0F;
    }

    private long elapsedMillis() {
        return System.currentTimeMillis() - this.effectStartMillis;
    }

    /* ── The numbers, all pure and pinned by the tests ── */

    /** The world's grade: one, or one less the pulse the effect is asking for. */
    float saturationMultiplier() {
        if (!this.changeSaturation.getValue()) {
            return CompatFacade.SATURATION_NEUTRAL;
        }
        float pulse = transientEnvelope(SATURATION_TOTAL_MS, SATURATION_ATTACK_MS, SATURATION_RELEASE_MS);
        if (pulse <= 0.0F) {
            return CompatFacade.SATURATION_NEUTRAL;
        }
        return MathHelper.clamp(1.0F - pulse, 0.0F, 1.0F);
    }

    /** The {@code Speed} row as a multiplier, the source's own hundredth and its own clamps. */
    float paceFactor() {
        return MathHelper.clamp((float) this.speed.getValue() / 100.0F, 0.25F, 2.0F);
    }

    /** The effect's own length: the source's base over the pace it was started at. */
    long effectDurationMs() {
        return scaleDuration(BASE_EFFECT_DURATION_MS);
    }

    long scaleDuration(long durationMs) {
        return scaleDuration(durationMs, this.activePaceFactor);
    }

    /**
     * A duration over a pace, the source's own rounding: at least one millisecond, and never a
     * division by something outside the clamps.
     */
    static long scaleDuration(long durationMs, float paceFactor) {
        if (durationMs <= 0L) {
            return 0L;
        }
        return Math.max(1L, Math.round(durationMs / MathHelper.clamp(paceFactor, 0.25F, 2.0F)));
    }

    private int accent() {
        return rgba(this.colorRed.getValueInt(), this.colorGreen.getValueInt(),
                this.colorBlue.getValueInt(), 255);
    }

    /* ── Colour arithmetic, the source's own ── */

    /** The source's own {@code lighten}: every channel walked toward white, alpha kept. */
    static int lighten(int color, float amount) {
        float clamped = MathHelper.clamp(amount, 0.0F, 1.0F);
        int red = red(color);
        int green = green(color);
        int blue = blue(color);
        int alpha = alpha(color);
        return rgba(
                MathHelper.clamp(Math.round(red + (255 - red) * clamped), 0, 255),
                MathHelper.clamp(Math.round(green + (255 - green) * clamped), 0, 255),
                MathHelper.clamp(Math.round(blue + (255 - blue) * clamped), 0, 255),
                alpha);
    }

    /** The source's own {@code darken}: every channel scaled down, alpha kept. */
    static int darken(int color, float amount) {
        float factor = 1.0F - MathHelper.clamp(amount, 0.0F, 1.0F);
        return rgba(
                MathHelper.clamp(Math.round(red(color) * factor), 0, 255),
                MathHelper.clamp(Math.round(green(color) * factor), 0, 255),
                MathHelper.clamp(Math.round(blue(color) * factor), 0, 255),
                alpha(color));
    }

    /** The source's own {@code interpolateColor}: every byte walked and rounded. */
    static int interpolate(int first, int second, float factor) {
        float t = MathHelper.clamp(factor, 0.0F, 1.0F);
        return rgba(
                Math.round(red(first) + (red(second) - red(first)) * t),
                Math.round(green(first) + (green(second) - green(first)) * t),
                Math.round(blue(first) + (blue(second) - blue(first)) * t),
                Math.round(alpha(first) + (alpha(second) - alpha(first)) * t));
    }

    static int withAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | ((alpha & 0xFF) << 24);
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
}
