package dev.renderbridge.feature.visual;

import dev.renderbridge.gui.zxzx.client.ui.theme.basic.CrimsonTheme;

import dev.renderbridge.event.events.GameRenderListener;
import dev.renderbridge.event.events.HudListener;
import dev.renderbridge.event.events.TickListener;
import dev.renderbridge.feature.FeatureCategory;
import dev.renderbridge.feature.Feature;
import dev.renderbridge.gui.GuiText;
import dev.renderbridge.config.BooleanSettingEntry;
import dev.renderbridge.config.ColorSettingEntry;
import dev.renderbridge.config.NumberSettingEntry;
import dev.renderbridge.util.ProtectedText;
import dev.renderbridge.util.RenderUtils;
import dev.renderbridge.util.VeilHush;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

import java.awt.*;
import java.util.ArrayList;
import java.util.List;

public class PlayerGlowRenderer extends Feature implements GameRenderListener, HudListener, TickListener {

    public final BooleanSettingEntry box = new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x5C,0x78,0x74}), true);
    public final BooleanSettingEntry filledBox = new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x58,0x7E,0x60,0x69,0x67,0x5F}), true);
    public final BooleanSettingEntry rainbow = new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x4C,0x76,0x65,0x6B,0x60,0x54,0x47}), false);

    public final NumberSettingEntry r = new NumberSettingEntry(ProtectedText.fromInts(new int[]{0x4C,0x72,0x68}), 0, 255, CrimsonTheme.PRIMARY.getRed(), 1)
            .setVisible(ColorSettingEntry.channelsVisible());
    public final NumberSettingEntry g = new NumberSettingEntry(ProtectedText.fromInts(new int[]{0x59,0x65,0x69,0x60,0x6C}), 0, 255, CrimsonTheme.PRIMARY.getGreen(), 1)
            .setVisible(ColorSettingEntry.channelsVisible());
    public final NumberSettingEntry b = new NumberSettingEntry(ProtectedText.fromInts(new int[]{0x5C,0x7B,0x79,0x60}), 0, 255, CrimsonTheme.PRIMARY.getBlue(), 1)
            .setVisible(ColorSettingEntry.channelsVisible());

    /** The glow colour as one picker row: the three channels above are its storage. */
    public final ColorSettingEntry color = new ColorSettingEntry(GuiText.COLOR, r, g, b);
    public final NumberSettingEntry fillAlpha = new NumberSettingEntry(ProtectedText.fromInts(new int[]{0x58,0x7E,0x60,0x69,0x22,0x7A,0x5C,0x59,0x4E,0x3E}), 0, 255, 40, 1);
    public final NumberSettingEntry outlineAlpha = new NumberSettingEntry(ProtectedText.fromInts(new int[]{0x51,0x62,0x78,0x69,0x6B,0x55,0x55,0x09,0x67,0x33,0x24,0x25,0x2B}), 0, 255, 200, 1);

    private final List<PlayerEntity> cachedPlayers = new ArrayList<>();

    public PlayerGlowRenderer() {
        super(ProtectedText.fromInts(new int[]{0x4E,0x7B,0x6D,0x7C,0x67,0x49,0x10,0x6C,0x75,0x0F}),
                ProtectedText.fromInts(new int[]{0x4D,0x7F,0x63,0x72,0x71,0x1B,0x40,0x45,0x47,0x26,0x31,0x3F,0x39,0x63,0x0C,0x19,0x1C,0x08,0xE9,0xF2,0xFA,0xAB,0xF7,0xD8,0xDA,0xC3,0xD7}),
                -1,
                FeatureCategory.ARCHIVE);
        box.setDescription("Draw an outline box around players.");
        filledBox.setDescription("Fill the inside of the player box.");
        rainbow.setDescription("Cycle player box colors through a rainbow.");
        color.setDescription("Choose the fixed player box color.");
        fillAlpha.setDescription("Set the opacity of the player box fill.");
        outlineAlpha.setDescription("Set the opacity of the player box outline.");
        addSettings(box, filledBox, rainbow, r, g, b, fillAlpha, outlineAlpha, color);
    }

    @Override
    public void onEnable() {
        eventBus.add(GameRenderListener.class, this);
        eventBus.add(HudListener.class, this);
        eventBus.add(TickListener.class, this);
        super.onEnable();
    }

    @Override
    public void onDisable() {
        eventBus.remove(GameRenderListener.class, this);
        eventBus.remove(HudListener.class, this);
        eventBus.remove(TickListener.class, this);
        cachedPlayers.clear();
        super.onDisable();
    }

    @Override
    public void onTick() {
        if (mc.player == null || mc.world == null) return;
        cachedPlayers.clear();
        for (PlayerEntity p : mc.world.getPlayers()) {
            if (p != mc.player && p.isAlive()) cachedPlayers.add(p);
        }
    }

    private Color getColor(int index) {
        if (rainbow.getValue()) {
            float hue = (float) ((System.currentTimeMillis() + index * 300L) % 3000) / 3000f;
            return Color.getHSBColor(hue, 1f, 1f);
        }
        return new Color(r.getValueInt(), g.getValueInt(), b.getValueInt(), 255);
    }

    @Override
    public void onGameRender(GameRenderListener.GameRenderEvent event) {
        if (VeilHush.mutesVista()) return;
        if (mc.player == null || mc.world == null) return;
        if (cachedPlayers.isEmpty()) return;

        float delta = event.delta;

        for (int i = 0; i < cachedPlayers.size(); i++) {
            PlayerEntity player = cachedPlayers.get(i);
            if (!player.isAlive()) continue;

            Color color = getColor(i);
            Color fillColor = new Color(color.getRed(), color.getGreen(), color.getBlue(), fillAlpha.getValueInt());
            Color outColor = new Color(color.getRed(), color.getGreen(), color.getBlue(), outlineAlpha.getValueInt());

            double x = MathHelper.lerp(delta, player.lastRenderX, player.getX());
            double y = MathHelper.lerp(delta, player.lastRenderY, player.getY());
            double z = MathHelper.lerp(delta, player.lastRenderZ, player.getZ());

            MatrixStack matrices = RenderUtils.matrixFrom(x, y, z);
            double hw = player.getWidth() / 2.0;
            double h = player.getHeight();

            if (box.getValue()) {
                if (filledBox.getValue()) {
                    RenderUtils.renderFilledBox(matrices,
                            (float) -hw, 0f, (float) -hw,
                            (float) hw, (float) h, (float) hw,
                            fillColor);
                }
                renderBoxOutline(matrices, hw, h, outColor);
            }
        }
    }

    private void renderBoxOutline(MatrixStack matrices, double hw, double h, Color color) {
        RenderUtils.renderLine(matrices, color, new Vec3d(-hw, 0, -hw), new Vec3d(hw, 0, -hw));
        RenderUtils.renderLine(matrices, color, new Vec3d(hw, 0, -hw), new Vec3d(hw, 0, hw));
        RenderUtils.renderLine(matrices, color, new Vec3d(hw, 0, hw), new Vec3d(-hw, 0, hw));
        RenderUtils.renderLine(matrices, color, new Vec3d(-hw, 0, hw), new Vec3d(-hw, 0, -hw));
        RenderUtils.renderLine(matrices, color, new Vec3d(-hw, h, -hw), new Vec3d(hw, h, -hw));
        RenderUtils.renderLine(matrices, color, new Vec3d(hw, h, -hw), new Vec3d(hw, h, hw));
        RenderUtils.renderLine(matrices, color, new Vec3d(hw, h, hw), new Vec3d(-hw, h, hw));
        RenderUtils.renderLine(matrices, color, new Vec3d(-hw, h, hw), new Vec3d(-hw, h, -hw));
        RenderUtils.renderLine(matrices, color, new Vec3d(-hw, 0, -hw), new Vec3d(-hw, h, -hw));
        RenderUtils.renderLine(matrices, color, new Vec3d(hw, 0, -hw), new Vec3d(hw, h, -hw));
        RenderUtils.renderLine(matrices, color, new Vec3d(hw, 0, hw), new Vec3d(hw, h, hw));
        RenderUtils.renderLine(matrices, color, new Vec3d(-hw, 0, hw), new Vec3d(-hw, h, hw));
    }

    @Override
    public void onRenderHud(HudListener.HudEvent event) {}
}

