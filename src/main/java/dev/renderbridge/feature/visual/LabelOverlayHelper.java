package dev.renderbridge.feature.visual;

import dev.renderbridge.event.events.HudListener;
import dev.renderbridge.compat.CompatFacade;
import dev.renderbridge.compat.PanelCompat;
import dev.renderbridge.event.events.TickListener;
import dev.renderbridge.feature.FeatureCategory;
import dev.renderbridge.feature.Feature;
import dev.renderbridge.config.BooleanSettingEntry;
import dev.renderbridge.config.NumberSettingEntry;
import dev.renderbridge.util.ProjectionUtils;
import dev.renderbridge.util.ProtectedText;
import dev.renderbridge.util.VeilHush;
import dev.renderbridge.compat.ModLogger;
import dev.renderbridge.gui.zxzx.api.utils.render.KawaseBlurProgram;
import dev.renderbridge.gui.zxzx.api.utils.render.RenderUtil;
import dev.renderbridge.gui.zxzx.api.utils.render.fonts.Fonts;
import dev.renderbridge.gui.zxzx.api.utils.render.pipeline.ZxcvRenderer;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

import java.awt.Color;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Set;
import dev.renderbridge.gui.zxzx.api.utils.color.UIColors;
import org.joml.Vector4f;

public class LabelOverlayHelper extends Feature implements HudListener, TickListener {

    /* ── Settings ── */
    private final BooleanSettingEntry showHealth = new BooleanSettingEntry(
            ProtectedText.fromInts(new int[]{0x4D,0x7F,0x63,0x72,0x22,0x73,0x55,0x48,0x4A,0x2B,0x3C}), true);
    private final BooleanSettingEntry showArmor = new BooleanSettingEntry(
            ProtectedText.fromInts(new int[]{0x4D,0x7F,0x63,0x72,0x22,0x7A,0x42,0x44,0x49,0x2D}), true);
    private final BooleanSettingEntry showDistance = new BooleanSettingEntry(
            ProtectedText.fromInts(new int[]{0x4D,0x7F,0x63,0x72,0x22,0x7F,0x59,0x5A,0x52,0x3E,0x3A,0x2E,0x2F}), true);
    private final NumberSettingEntry maxDist = new NumberSettingEntry(
            ProtectedText.fromInts(new int[]{0x53,0x76,0x74,0x25,0x46,0x52,0x43,0x5D,0x47,0x31,0x37,0x28}), 10.0, 100.0, 30.0, 5.0);
    private final BooleanSettingEntry healthColor = new BooleanSettingEntry(
            ProtectedText.fromInts(new int[]{0x56,0x72,0x6D,0x69,0x76,0x53,0x10,0x6A,0x49,0x33,0x3B,0x3F}), true);

    /* ── State ── */
    private final Set<PlayerEntity> cachedPlayers = new HashSet<>();

    public LabelOverlayHelper() {
        super(
                ProtectedText.fromInts(new int[]{0x50,0x76,0x61,0x60,0x76,0x5A,0x57,0x5A}),
                ProtectedText.fromInts(new int[]{0x50,0x76,0x61,0x60,0x76,0x5A,0x57,0x5A,0x06,0x2C,0x3C,0x22,0x3D,0x63,0x08,0x1D,0x0F,0x1E,0xF9,0xE7,0xB2,0xE5,0xE1,0xD4,0xD3,0xDC,0x84,0xBC,0xB8,0xBC,0xBE,0xA4,0xDE,0x83,0x84,0x80,0x8B,0x69,0x30,0x61,0x63,0x5E,0x50,0x5E}),
                -1,
                FeatureCategory.VISUAL
        );
        showHealth.setDescription(ProtectedText.fromInts(new int[]{0x4D,0x7F,0x63,0x72,0x22,0x5A,0x10,0x41,0x43,0x3E,0x38,0x39,0x22,0x63,0x1A,0x10,0x1C,0x47,0xF3,0xFB,0xB2,0xFB,0xEC,0xD8,0xCF,0xCA,0xD6,0xFD,0xB4,0xB2,0xA5,0xA4,0x8A,0x96,0x8B,0x96,0xCC}));
        showArmor.setDescription("Show each player's armor points beside their name.");
        showDistance.setDescription("Show how many blocks away each player is.");
        maxDist.setDescription(ProtectedText.fromInts(new int[]{0x56,0x7E,0x68,0x60,0x22,0x55,0x51,0x44,0x43,0x2B,0x35,0x2A,0x39,0x63,0x1A,0x14,0x17,0x08,0xF2,0xF1,0xB2,0xFF,0xE8,0xD0,0xC5,0x8F,0xC0,0xB4,0xA9,0xA7,0xA9,0xAF,0x9D,0x92,0xCC,0x8C,0x8C,0x3B,0x72,0x65,0x69,0x5C,0x5F,0x5E,0x04}));
        healthColor.setDescription("Change the health bar from green to yellow or red as health falls.");
        addSettings(showHealth, showArmor, showDistance, maxDist, healthColor);
    }

    @Override
    public void onEnable() {
        eventBus.add(HudListener.class, this);
        eventBus.add(TickListener.class, this);
        cachedPlayers.clear();
        CompatFacade.customPlayerLabel = entity -> cachedPlayers.contains(entity)
            && mc.player != null && mc.world != null && entity.getEntityWorld() == mc.world
            && entity.isAlive() && !mc.options.hudHidden && !VeilHush.mutesNativeHud()
            && (mc.currentScreen == null || !PanelCompat.isSettingsScreen(mc.currentScreen));
        super.onEnable();
    }

    @Override
    public void onDisable() {
        CompatFacade.customPlayerLabel = entity -> false;
        eventBus.remove(HudListener.class, this);
        eventBus.remove(TickListener.class, this);
        cachedPlayers.clear();
        super.onDisable();
    }

    @Override
    public void onTick() {
        if (mc.player == null || mc.world == null) {
            cachedPlayers.clear();
            return;
        }
        cachedPlayers.clear();
        double maxDistSq = maxDist.getValue() * maxDist.getValue();
        for (PlayerEntity p : mc.world.getPlayers()) {
            if (p == mc.player || !p.isAlive()) continue;
            if (mc.player.squaredDistanceTo(p) > maxDistSq) continue;
            cachedPlayers.add(p);
        }
    }

    @Override
    public void onRenderHud(HudEvent event) {
        if (mc.player == null || mc.world == null || mc.options.hudHidden || VeilHush.mutesNativeHud()
                || cachedPlayers.isEmpty() || (mc.currentScreen != null && PanelCompat.isSettingsScreen(mc.currentScreen))) {
            return;
        }

        var tags = new ArrayList<Tag>();
        float tickDelta = event.delta;
        for (PlayerEntity player : cachedPlayers) {
            if (!player.isAlive() || player.getEntityWorld() != mc.world) continue;
            double x = MathHelper.lerp(tickDelta, player.lastRenderX, player.getX());
            double y = MathHelper.lerp(tickDelta, player.lastRenderY, player.getY()) + player.getHeight() + 0.5;
            double z = MathHelper.lerp(tickDelta, player.lastRenderZ, player.getZ());
            var screen = ProjectionUtils.project(new Vec3d(x, y, z));
            if (screen == null || Math.abs(screen.depth()) > 1) continue;
            tags.add(new Tag(player, screen, mc.player.squaredDistanceTo(player)));
        }
        if (tags.isEmpty()) return;
        tags.sort(Comparator.comparingDouble(Tag::distanceSquared).reversed());

        var renderer = ZxcvRenderer.getInstance();
        try {
            Framebuffer blur = KawaseBlurProgram.captureHud(event);
            for (Tag tag : tags) drawTag(tag, blur);
            renderer.flush();
        } catch (RuntimeException failure) {
            renderer.finishFrame();
            ModLogger.err("Player labels render error: " + failure.getMessage(), failure);
        }
    }

    private void drawTag(Tag tag, Framebuffer blur) {
        var player = tag.player();
        var matrices = RenderUtil.matrices();
        float nameSize = 8.5f;
        float detailSize = 7.25f;
        float padding = 6f;
        String name = player.getName().getString();
        String distance = showDistance.getValue() ? (int) Math.sqrt(tag.distanceSquared()) + " m" : "";
        String armor = showArmor.getValue() ? player.getArmor() + " armor" : "";
        String detail = distance.isEmpty() || armor.isEmpty() ? distance + armor : distance + "  /  " + armor;
        float nameWidth = Fonts.SF_SEMIBOLD.getWidth(name, nameSize);
        float badgeWidth = detail.isEmpty() ? 0f : Fonts.SF_MEDIUM.getWidth(detail, detailSize) + 8f;
        float width = 2 * padding + nameWidth + (badgeWidth > 0f ? badgeWidth + 5f : 0f);
        float height = showHealth.getValue() ? 24f : 18f;
        float scale = mc.getWindow().getScaleFactor();
        float x = Math.round((tag.screen().x() - width * .5f) * scale) / scale;
        float y = Math.round((tag.screen().y() - height) * scale) / scale;
        if (x + width <= 0 || x >= mc.getWindow().getScaledWidth()
                || y + height <= 0 || y >= mc.getWindow().getScaledHeight()) return;

        RenderUtil.RECT.draw(matrices, x, y + 1f, width, height, 5f, new Color(0, 0, 0, 82));
        if (blur == null) {
            RenderUtil.RECT.draw(matrices, x, y, width, height, 5f, UIColors.blur(230));
        } else {
            RenderUtil.BLUR_RECT.drawJoined(matrices, x, y, width, height, new Vector4f(5f),
                UIColors.blur(236), .70f, blur);
        }

        Fonts.SF_SEMIBOLD.drawText(matrices, name, x + padding, y + 5.5f, nameSize, UIColors.textColor());
        if (badgeWidth > 0f) {
            float badgeX = x + padding + nameWidth + 5f;
            RenderUtil.RECT.draw(matrices, badgeX, y + 3.5f, badgeWidth, 11f, 3f, UIColors.widgetBlur(215));
            Fonts.SF_MEDIUM.drawText(matrices, detail, badgeX + 4f, y + 6f, detailSize, UIColors.textColor(220));
        }
        if (showHealth.getValue()) {
            float health = MathHelper.clamp(player.getHealth() / Math.max(1f, player.getMaxHealth()), 0f, 1f);
            Color fill = healthColor.getValue()
                ? (health > .6f ? UIColors.positiveColor() : health > .3f ? UIColors.middleColor() : UIColors.negativeColor())
                : UIColors.primary();
            float track = width - 2 * padding;
            RenderUtil.RECT.draw(matrices, x + padding, y + 18f, track, 2f, 1f, UIColors.widgetBlur());
            if (health > 0f) {
                RenderUtil.RECT.draw(matrices, x + padding, y + 18f, track * health, 2f, 1f, fill);
            }
        }
    }

    private record Tag(PlayerEntity player, ProjectionUtils.ProjectedPoint screen, double distanceSquared) {}
}
