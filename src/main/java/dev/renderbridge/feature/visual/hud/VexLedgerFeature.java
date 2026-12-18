package dev.renderbridge.feature.visual.hud;

import dev.renderbridge.compat.ModLogger;
import dev.renderbridge.config.BooleanSettingEntry;
import dev.renderbridge.config.FriendStore;
import dev.renderbridge.engine.DynamicLightingEngine;
import dev.renderbridge.event.events.AttackListener;
import dev.renderbridge.event.events.PostHudListener;
import dev.renderbridge.event.events.TickListener;
import dev.renderbridge.feature.Feature;
import dev.renderbridge.feature.FeatureCategory;
import dev.renderbridge.gui.kit.UiText;
import dev.renderbridge.render.nanovg.Context;
import dev.renderbridge.render.nanovg.FrameManager;
import dev.renderbridge.render.nanovg.Renderer;
import dev.renderbridge.util.ProjectionUtils;
import dev.renderbridge.util.ProtectedText;
import dev.renderbridge.util.RenderUtils;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

import java.awt.Color;

public final class VexLedgerFeature extends Feature implements PostHudListener, TickListener, AttackListener {

    private static final CharSequence YOU = ProtectedText.fromInts(new int[]{0x47,0x78,0x79});
    private static final CharSequence ENEMY = ProtectedText.fromInts(new int[]{0x5B,0x79,0x69,0x68,0x7B});

    private static final String SWORD_ICON = "assets/renderbridge/icons/sword.png";

    private static final long COMBAT_TIMEOUT_TICKS = 200L;
    private static final long TARGET_SWITCH_TICKS = 40L;
    private static final int HIT_CONFIRM_TICKS = 3;
    private static final int HURT_RESET = 9;
    private static final double NEARBY_RADIUS = 8.0D;

    private static final float TEXT_SIZE = 9.0F;
    private static final float ICON_SIZE = 14.0F;
    private static final float BOX_HEIGHT = 22.0F;
    private static final float PAD_X = 9.0F;
    private static final float GAP = 7.0F;
    private static final float SMALL_GAP = 3.0F;
    private static final float RADIUS = 4.0F;
    private static final float HOTBAR_LIFT = 60.0F;
    private static final float CREST_LIFT = 13.0F;

    private static final int YOU_BRIGHT = 0xFF5ADC82;
    private static final int YOU_DIM = 0x9B5ADC82;
    private static final int ENEMY_BRIGHT = 0xFFEB5A5A;
    private static final int ENEMY_DIM = 0x9BEB5A5A;
    private static final int PANEL = 0x96090A0E;
    private static final int BORDER = 0x1EFFFFFF;

    private final BooleanSettingEntry vexPlate = new BooleanSettingEntry(
            ProtectedText.fromInts(new int[]{0x5C,0x76,0x6F,0x6E,0x65,0x49,0x5F,0x5C,0x48,0x3B}), true)
            .setDescription(ProtectedText.fromInts(new int[]{0x5A,0x65,0x6D,0x72,0x71,0x1B,0x44,0x41,0x43,0x7F,
                    0x30,0x2C,0x38,0x28,0x58,0x01,0x02,0x06,0xE8,0xF0,0xB2,0xE9,0xE5,0xD1,0xDF,0xC1,0xC0,0xFD,
                    0xB8,0xBC,0xBC,0xA9,0xDE,0x9F,0x85,0x91,0xC2,0x78,0x7F,0x7C,0x68,0x4B,0x51,0x5F,0x59,0x0D}));

    private PlayerEntity opponent;
    private ClientWorld trackedWorld;
    private long markTick = Long.MIN_VALUE;
    private long lastClashTick = Long.MIN_VALUE;
    private int markHurt;
    private int lastHurt;
    private int ourHits;
    private int theirHits;
    private int swordImage = -1;

    public VexLedgerFeature() {
        super(
                ProtectedText.fromInts(new int[]{0x56,0x7E,0x78,0x25,0x41,0x54,0x45,0x47,0x52,0x3A,0x26}),
                ProtectedText.fromInts(new int[]{0x5D,0x78,0x79,0x6B,0x76,0x48,0x10,0x5D,0x4E,0x3A,0x74,0x25,
                        0x23,0x37,0x0B,0x51,0x0B,0x1F,0xFF,0xFD,0xF3,0xE5,0xE7,0xDC,0xD2,0x8F,0xCD,0xB3,0xFA,
                        0xB2,0xE8,0xA7,0x97,0x90,0x84,0x91,0xC2,0x7A,0x7E,0x6D,0x26,0x51,0x55,0x40,0x4F,0x50,
                        0x78,0x25,0x26,0x22,0x5C,0x02,0x1B,0x05,0x0E,0xFC,0xE4,0xAF,0xE5,0xDF,0xD5,0xC5,0xCD,
                        0x81,0xAA,0xBF,0xA9,0xE5,0xAA,0x94,0x84,0x8B,0x87,0x6D,0x3A}),
                -1,
                FeatureCategory.VISUAL
        );
        addSettings(vexPlate);
    }

    @Override
    public void onEnable() {
        eventBus.add(PostHudListener.class, this);
        eventBus.add(TickListener.class, this);
        eventBus.add(AttackListener.class, this);
        trackedWorld = mc.world;
        lastHurt = mc.player == null ? 0 : mc.player.hurtTime;
        vexReset();
        super.onEnable();
    }

    @Override
    public void onDisable() {
        eventBus.remove(PostHudListener.class, this);
        eventBus.remove(TickListener.class, this);
        eventBus.remove(AttackListener.class, this);
        vexReset();
        trackedWorld = null;
        swordImage = -1;
        super.onDisable();
    }

    @Override
    public void onAttack(AttackListener.AttackEvent event) {
        if (mc.player == null || mc.world == null) return;
        if (!(event.getTarget() instanceof PlayerEntity target) || !vexRead(target)) return;

        long now = mc.world.getTime();
        if (opponent != target) {
            if (opponent == null || lastClashTick == Long.MIN_VALUE
                    || now - lastClashTick > TARGET_SWITCH_TICKS) {
                vexReset();
            }
            opponent = target;
        }

        markTick = now;
        markHurt = target.hurtTime;
    }

    @Override
    public void onTick() {
        if (mc.player == null || mc.world == null) {
            vexReset();
            trackedWorld = null;
            return;
        }

        if (trackedWorld != mc.world) {
            vexReset();
            trackedWorld = mc.world;
            lastHurt = mc.player.hurtTime;
            return;
        }

        long now = mc.world.getTime();
        vexSealA(now);
        vexSealB(now);
        vexLapse(now);
        lastHurt = mc.player.hurtTime;
    }

    @Override
    public void onPostHud(PostHudListener.PostHudEvent event) {
        // A draw and nothing else. Stream Proof moves it to the capture surface while that surface
        // is up and leaves it here when it is not; the hit bookkeeping is on the tick and attack
        // listeners and keeps running either way.
        if (mc.player == null || mc.world == null || mc.options.hudHidden) return;
        if (mc.currentScreen != null) return;
        if (mc.getWindow() == null) return;

        long now = mc.world.getTime();
        if (ourHits + theirHits == 0 || lastClashTick == Long.MIN_VALUE
                || now - lastClashTick > COMBAT_TIMEOUT_TICKS) {
            return;
        }

        vexPaint();
    }

    private void vexSealA(long now) {
        if (opponent == null || markTick == Long.MIN_VALUE) return;
        if (!vexRead(opponent) || now - markTick > HIT_CONFIRM_TICKS) {
            markTick = Long.MIN_VALUE;
            return;
        }

        if (opponent.hurtTime >= HURT_RESET && opponent.hurtTime > markHurt) {
            ourHits++;
            markTick = Long.MIN_VALUE;
            lastClashTick = now;
        }
    }

    private void vexSealB(long now) {
        int hurt = mc.player.hurtTime;
        if (hurt < HURT_RESET || hurt <= lastHurt) return;

        PlayerEntity attacker = vexNear();
        if (attacker == null) return;

        if (opponent != attacker && opponent != null && lastClashTick != Long.MIN_VALUE
                && now - lastClashTick > TARGET_SWITCH_TICKS) {
            ourHits = 0;
            theirHits = 0;
            markTick = Long.MIN_VALUE;
        }

        opponent = attacker;
        theirHits++;
        lastClashTick = now;
    }

    private void vexLapse(long now) {
        if (lastClashTick == Long.MIN_VALUE) return;
        if (now - lastClashTick <= COMBAT_TIMEOUT_TICKS) return;
        vexReset();
    }

    private PlayerEntity vexNear() {
        if (mc.player == null || mc.world == null) return null;

        PlayerEntity nearest = null;
        double best = NEARBY_RADIUS * NEARBY_RADIUS;
        for (PlayerEntity player : mc.world.getPlayers()) {
            if (!vexRead(player)) continue;
            double distance = mc.player.squaredDistanceTo(player);
            if (distance <= best) {
                best = distance;
                nearest = player;
            }
        }
        return nearest;
    }

    private boolean vexRead(PlayerEntity player) {
        if (player == null || player == mc.player) return false;
        if (player.isRemoved() || !player.isAlive()) return false;
        if (mc.world == null || player.getEntityWorld() != mc.world) return false;

        FriendStore friends = DynamicLightingEngine.INSTANCE.getFriendManager();
        return friends == null || !friends.isFriend(player);
    }

    private void vexReset() {
        opponent = null;
        markTick = Long.MIN_VALUE;
        lastClashTick = Long.MIN_VALUE;
        markHurt = 0;
        lastHurt = mc.player == null ? 0 : mc.player.hurtTime;
        ourHits = 0;
        theirHits = 0;
    }

    private void vexPaint() {
        try {
            FrameManager.beginFrame();
            if (!FrameManager.isInFrame()) return;
            try {
                if (Context.getHandle() == 0L) return;

                float guiFactor = Math.max(1.0F, mc.getWindow().getScaleFactor());
                float frameScale = FrameManager.frameScale();
                if (frameScale <= 0.0F) return;

                Renderer.save();
                Renderer.scale(guiFactor / frameScale, guiFactor / frameScale);
                try {
                    int screenWidth = mc.getWindow().getScaledWidth();
                    int screenHeight = mc.getWindow().getScaledHeight();
                    vexBase(screenWidth, screenHeight);
                    vexCrest(screenWidth, screenHeight);
                } finally {
                    Renderer.restore();
                }
            } finally {
                FrameManager.endFrame();
            }
        } catch (Throwable throwable) {
            ModLogger.err("vexPaint error: " + throwable.getMessage(), throwable);
        }
    }

    private void vexBase(int screenWidth, int screenHeight) {
        String count = Integer.toString(ourHits);
        float labelWidth = UiText.width(YOU, TEXT_SIZE);
        float countWidth = UiText.widthBold(count, TEXT_SIZE);
        float contentWidth = labelWidth + SMALL_GAP + countWidth + GAP + ICON_SIZE;
        float boxWidth = contentWidth + PAD_X * 2.0F;
        float boxX = Math.max(4.0F, (screenWidth - boxWidth) * 0.5F);
        float centerY = Math.max(BOX_HEIGHT, screenHeight - HOTBAR_LIFT);
        float boxY = Math.max(4.0F, centerY - BOX_HEIGHT * 0.5F);

        vexChrome(boxX, boxY, boxWidth);

        int color = ourHits >= theirHits ? YOU_BRIGHT : YOU_DIM;
        float textY = centerY - UiText.capOffset(TEXT_SIZE);
        float x = boxX + PAD_X;
        UiText.draw(YOU, x, textY, TEXT_SIZE, color, false);
        x += labelWidth + SMALL_GAP;
        UiText.draw(count, x, textY, TEXT_SIZE, color, true);
        vexGlyph(boxX + PAD_X + labelWidth + SMALL_GAP + countWidth + GAP, centerY);
    }

    private void vexCrest(int screenWidth, int screenHeight) {
        if (opponent == null || opponent.isRemoved() || !opponent.isAlive()) return;

        float delta = RenderUtils.tickProgress();
        double x = MathHelper.lerp(delta, opponent.lastRenderX, opponent.getX());
        double y = MathHelper.lerp(delta, opponent.lastRenderY, opponent.getY())
                + opponent.getHeight() + 0.6D;
        double z = MathHelper.lerp(delta, opponent.lastRenderZ, opponent.getZ());
        ProjectionUtils.ProjectedPoint point = ProjectionUtils.project(new Vec3d(x, y, z));
        if (point == null) return;

        String count = Integer.toString(theirHits);
        float countWidth = UiText.widthBold(count, TEXT_SIZE);
        float labelWidth = UiText.width(ENEMY, TEXT_SIZE);
        float contentWidth = countWidth + SMALL_GAP + labelWidth;
        float boxWidth = contentWidth + PAD_X * 2.0F;
        float centerY = point.y() - CREST_LIFT;
        if (centerY < 4.0F || centerY > screenHeight - 4.0F) return;

        float boxX = Math.max(4.0F, Math.min(screenWidth - boxWidth - 4.0F, point.x() - boxWidth * 0.5F));
        float boxY = Math.max(4.0F, centerY - BOX_HEIGHT * 0.5F);
        vexChrome(boxX, boxY, boxWidth);

        int color = theirHits >= ourHits ? ENEMY_BRIGHT : ENEMY_DIM;
        float textY = centerY - UiText.capOffset(TEXT_SIZE);
        float textX = boxX + PAD_X;
        UiText.draw(count, textX, textY, TEXT_SIZE, color, true);
        textX += countWidth + SMALL_GAP;
        UiText.draw(ENEMY, textX, textY, TEXT_SIZE, color, false);
    }

    private void vexChrome(float x, float y, float width) {
        if (!vexPlate.getValue()) return;
        Renderer.drawRoundedRect(x, y, width, BOX_HEIGHT, RADIUS, new Color(PANEL, true));
        Renderer.drawRoundedRectOutline(x + 0.5F, y + 0.5F, width - 1.0F, BOX_HEIGHT - 1.0F,
                RADIUS, 1.0F, new Color(BORDER, true));
    }

    private void vexGlyph(float x, float centerY) {
        if (swordImage <= 0) {
            swordImage = Renderer.loadImage(SWORD_ICON);
        }
        if (swordImage > 0) {
            Renderer.drawImage(swordImage, x, centerY - ICON_SIZE * 0.5F, ICON_SIZE, ICON_SIZE, Color.WHITE);
        }
    }
}
