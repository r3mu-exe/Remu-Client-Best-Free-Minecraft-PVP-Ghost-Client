package dev.renderbridge.feature.visual;

import dev.renderbridge.gui.zxzx.client.ui.theme.basic.CrimsonTheme;

import dev.renderbridge.config.ColorSettingEntry;
import dev.renderbridge.config.NumberSettingEntry;
import dev.renderbridge.event.events.GameRenderListener;
import dev.renderbridge.feature.Feature;
import dev.renderbridge.feature.FeatureCategory;
import dev.renderbridge.gui.GuiText;
import dev.renderbridge.util.ProtectedText;
import dev.renderbridge.util.RenderUtils;
import dev.renderbridge.util.VeilHush;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;

public final class HaloCosmeticFeature extends Feature implements GameRenderListener {
    private final NumberSettingEntry red1 = color(ProtectedText.fromInts(new int[]{0x5d,0x78,0x60,0x6a,0x70,0x1b,0x1,0x9,0x74,0x3a,0x30}), CrimsonTheme.PRIMARY.getRed()).setVisible(ColorSettingEntry.channelsVisible());
    private final NumberSettingEntry green1 = color(ProtectedText.fromInts(new int[]{0x5d,0x78,0x60,0x6a,0x70,0x1b,0x1,0x9,0x61,0x2d,0x31,0x28,0x24}), CrimsonTheme.PRIMARY.getGreen()).setVisible(ColorSettingEntry.channelsVisible());
    private final NumberSettingEntry blue1 = color(ProtectedText.fromInts(new int[]{0x5d,0x78,0x60,0x6a,0x70,0x1b,0x1,0x9,0x64,0x33,0x21,0x28}), CrimsonTheme.PRIMARY.getBlue()).setVisible(ColorSettingEntry.channelsVisible());
    private final NumberSettingEntry red2 = color(ProtectedText.fromInts(new int[]{0x5d,0x78,0x60,0x6a,0x70,0x1b,0x2,0x9,0x74,0x3a,0x30}), CrimsonTheme.SECONDARY.getRed()).setVisible(ColorSettingEntry.channelsVisible());
    private final NumberSettingEntry green2 = color(ProtectedText.fromInts(new int[]{0x5d,0x78,0x60,0x6a,0x70,0x1b,0x2,0x9,0x61,0x2d,0x31,0x28,0x24}), CrimsonTheme.SECONDARY.getGreen()).setVisible(ColorSettingEntry.channelsVisible());
    private final NumberSettingEntry blue2 = color(ProtectedText.fromInts(new int[]{0x5d,0x78,0x60,0x6a,0x70,0x1b,0x2,0x9,0x64,0x33,0x21,0x28}), CrimsonTheme.SECONDARY.getBlue()).setVisible(ColorSettingEntry.channelsVisible());

    /** The halo's two colours as picker rows: the six channels above are their storage. */
    private final ColorSettingEntry color1 = new ColorSettingEntry(GuiText.COLOR_1, red1, green1, blue1);
    private final ColorSettingEntry color2 = new ColorSettingEntry(GuiText.COLOR_2, red2, green2, blue2);

    public HaloCosmeticFeature() {
        super(ProtectedText.fromInts(new int[]{0x5d,0x7f,0x65,0x6b,0x63,0x1b,0x78,0x48,0x52}), ProtectedText.fromInts(new int[]{0x5f,0x79,0x65,0x68,0x63,0x4f,0x55,0x4d,0x6,0x38,0x26,0x2c,0x2e,0x2a,0x1d,0x1f,0x1a,0x47,0xf4,0xf4,0xe6}), -1, FeatureCategory.VISUAL);
        color1.setDescription("Choose the first color of the hat gradient.");
        color2.setDescription("Choose the second color of the hat gradient.");
        addSettings(red1, green1, blue1, red2, green2, blue2, color1, color2);
    }
    @Override public void onEnable() { eventBus.add(GameRenderListener.class, this); super.onEnable(); }
    @Override public void onDisable() { eventBus.remove(GameRenderListener.class, this); super.onDisable(); }

    @Override public void onGameRender(GameRenderEvent event) {
        if (VeilHush.mutesVista()) return;
        if (mc.player == null || mc.options.getPerspective().isFirstPerson()) return;
        Vec3d pos = mc.player.getLerpedPos(event.delta).add(0, mc.player.getHeight() + 0.23, 0);
        MatrixStack matrices = RenderUtils.matrixFrom(pos.x, pos.y, pos.z);
        Matrix4f matrix = matrices.peek().getPositionMatrix();
        int first = AuroraRenderUtil.rgba(red1.getValueInt(), green1.getValueInt(), blue1.getValueInt(), 185);
        int second = AuroraRenderUtil.rgba(red2.getValueInt(), green2.getValueInt(), blue2.getValueInt(), 185);
        int segments = 120;
        float radius = 0.55f;
        float phase = (System.currentTimeMillis() % 6000L) / 6000.0f;
        RenderUtils.drawLayer(RenderLayers.debugTriangleFan(), consumer -> {
            consumer.vertex(matrix, 0, 0.31f, 0).color(first);
            for (int i = 0; i <= segments; i++) {
                float angle = (float) (Math.PI * 2.0 * i / segments);
                float wave = ((i / (float) segments) + phase) % 1.0f;
                int color = AuroraRenderUtil.lerp(first, second, wave < 0.5f ? wave * 2.0f : (1.0f - wave) * 2.0f);
                consumer.vertex(matrix, (float) -Math.sin(angle) * radius, 0, (float) Math.cos(angle) * radius).color(color);
            }
        });
    }
    private static NumberSettingEntry color(ProtectedText name, int value) { return new NumberSettingEntry(name, 0, 255, value, 1); }
}
