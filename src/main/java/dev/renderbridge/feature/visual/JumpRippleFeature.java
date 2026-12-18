package dev.renderbridge.feature.visual;

import dev.renderbridge.config.BooleanSettingEntry;
import dev.renderbridge.config.ColorSettingEntry;
import dev.renderbridge.config.NumberSettingEntry;
import dev.renderbridge.event.events.GameRenderListener;
import dev.renderbridge.event.events.TickListener;
import dev.renderbridge.feature.Feature;
import dev.renderbridge.feature.FeatureCategory;
import dev.renderbridge.gui.GuiText;
import dev.renderbridge.util.ProtectedText;
import dev.renderbridge.util.VeilHush;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.List;

public final class JumpRippleFeature extends Feature implements TickListener, GameRenderListener {
    private final NumberSettingEntry maxSize = number(ProtectedText.fromInts(new int[]{0x53,0x76,0x74,0x25,0x51,0x52,0x4a,0x4c}), 1, 2, 2, 0.1);
    private final NumberSettingEntry speed = number(ProtectedText.fromInts(new int[]{0x4d,0x67,0x69,0x60,0x66}), 1000, 2000, 2000, 50);
    private final BooleanSettingEntry glow = new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x59,0x7b,0x63,0x72}), true);
    private final NumberSettingEntry red1 = number(ProtectedText.fromInts(new int[]{0x5d,0x78,0x60,0x6a,0x70,0x1b,0x1,0x9,0x74,0x3a,0x30}), 0, 255, 137, 1).setVisible(ColorSettingEntry.channelsVisible());
    private final NumberSettingEntry green1 = number(ProtectedText.fromInts(new int[]{0x5d,0x78,0x60,0x6a,0x70,0x1b,0x1,0x9,0x61,0x2d,0x31,0x28,0x24}), 0, 255, 97, 1).setVisible(ColorSettingEntry.channelsVisible());
    private final NumberSettingEntry blue1 = number(ProtectedText.fromInts(new int[]{0x5d,0x78,0x60,0x6a,0x70,0x1b,0x1,0x9,0x64,0x33,0x21,0x28}), 0, 255, 72, 1).setVisible(ColorSettingEntry.channelsVisible());
    private final NumberSettingEntry red2 = number(ProtectedText.fromInts(new int[]{0x5d,0x78,0x60,0x6a,0x70,0x1b,0x2,0x9,0x74,0x3a,0x30}), 0, 255, 255, 1).setVisible(ColorSettingEntry.channelsVisible());
    private final NumberSettingEntry green2 = number(ProtectedText.fromInts(new int[]{0x5d,0x78,0x60,0x6a,0x70,0x1b,0x2,0x9,0x61,0x2d,0x31,0x28,0x24}), 0, 255, 255, 1).setVisible(ColorSettingEntry.channelsVisible());
    private final NumberSettingEntry blue2 = number(ProtectedText.fromInts(new int[]{0x5d,0x78,0x60,0x6a,0x70,0x1b,0x2,0x9,0x64,0x33,0x21,0x28}), 0, 255, 255, 1).setVisible(ColorSettingEntry.channelsVisible());

    /** The ring's two colours as picker rows: the six channels above are their storage. */
    private final ColorSettingEntry color1 = new ColorSettingEntry(GuiText.COLOR_1, red1, green1, blue1);
    private final ColorSettingEntry color2 = new ColorSettingEntry(GuiText.COLOR_2, red2, green2, blue2);
    private final List<Circle> circles = new ArrayList<>();
    private boolean wasOnGround = true;

    public JumpRippleFeature() {
        super(ProtectedText.fromInts(new int[]{0x54,0x62,0x61,0x75,0x22,0x78,0x59,0x5b,0x45,0x33,0x31,0x3e}), ProtectedText.fromInts(new int[]{0x5b,0x6f,0x7c,0x64,0x6c,0x5f,0x59,0x47,0x41,0x7f,0x37,0x24,0x38,0x20,0x14,0x14,0x1d,0x47,0xeb,0xfd,0xf7,0xe5,0xa0,0xd3,0xc3,0xc2,0xd4,0xb4,0xb4,0xb4}), -1, FeatureCategory.VISUAL);
        addSettings(maxSize, speed, glow, red1, green1, blue1, red2, green2, blue2, color1, color2);
    }
    @Override public void onEnable() { eventBus.add(TickListener.class, this); eventBus.add(GameRenderListener.class, this); super.onEnable(); }
    @Override public void onDisable() { eventBus.remove(TickListener.class, this); eventBus.remove(GameRenderListener.class, this); circles.clear(); super.onDisable(); }
    @Override public void onTick() {
        if (mc.player == null) { circles.clear(); wasOnGround = true; return; }
        boolean ground = mc.player.isOnGround();
        if (wasOnGround && !ground && mc.player.getVelocity().y > 0) circles.add(new Circle(mc.player.getEntityPos().add(0, 0.01, 0), System.currentTimeMillis()));
        wasOnGround = ground;
    }
    @Override public void onGameRender(GameRenderEvent event) {
        if (VeilHush.mutesVista()) return;
        long now = System.currentTimeMillis(); long duration = speed.getValueLong();
        circles.removeIf(circle -> now - circle.started > duration);
        int first = AuroraRenderUtil.rgba(red1.getValueInt(), green1.getValueInt(), blue1.getValueInt(), 255);
        int second = AuroraRenderUtil.rgba(red2.getValueInt(), green2.getValueInt(), blue2.getValueInt(), 255);
        for (Circle circle : circles) {
            float p = (now - circle.started) / (float) duration;
            float eased = 1.0f - (1.0f - p) * (1.0f - p);
            int color = AuroraRenderUtil.alpha(AuroraRenderUtil.lerp(first, second, (float) ((Math.sin(p * Math.PI * 2) + 1) * 0.5)), 1.0f - p);
            double radius = eased * maxSize.getValue() * 0.5;
            if (glow.getValue()) AuroraRenderUtil.ring(circle.position, radius * 1.08, 64, AuroraRenderUtil.alpha(color, 0.2f), 2);
            AuroraRenderUtil.ring(circle.position, radius, 64, color, 1);
        }
    }
    private static NumberSettingEntry number(ProtectedText name, double min, double max, double value, double step) { return new NumberSettingEntry(name, min, max, value, step); }
    private record Circle(Vec3d position, long started) {}
}
