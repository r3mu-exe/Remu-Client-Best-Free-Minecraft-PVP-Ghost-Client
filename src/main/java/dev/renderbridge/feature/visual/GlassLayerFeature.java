package dev.renderbridge.feature.visual;

import dev.renderbridge.gui.zxzx.client.ui.theme.basic.CrimsonTheme;

import dev.renderbridge.config.BooleanSettingEntry;
import dev.renderbridge.config.ColorSettingEntry;
import dev.renderbridge.config.NumberSettingEntry;
import dev.renderbridge.engine.DynamicLightingEngine;
import dev.renderbridge.feature.Feature;
import dev.renderbridge.feature.FeatureCategory;
import dev.renderbridge.feature.visual.glass.GlassLayerRenderer;
import dev.renderbridge.gui.GuiText;
import dev.renderbridge.util.ProtectedText;

public final class GlassLayerFeature extends Feature {
    private final NumberSettingEntry blur = number(ProtectedText.fromInts(new int[]{0x5c,0x7b,0x79,0x77,0x22,0x68,0x44,0x5b,0x43,0x31,0x33,0x39,0x22}), 1.0, 5.0, 2.5, 0.1);
    private final NumberSettingEntry quality = number(ProtectedText.fromInts(new int[]{0x4f,0x62,0x6d,0x69,0x6b,0x4f,0x49}), 1.0, 5.0, 3.0, 1.0);
    private final NumberSettingEntry saturation = number(ProtectedText.fromInts(new int[]{0x4d,0x76,0x78,0x70,0x70,0x5a,0x44,0x40,0x49,0x31}), 0.0, 2.0, 0.0, 0.05);
    private final BooleanSettingEntry tint = new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x4a,0x7e,0x62,0x71}), false);
    private final NumberSettingEntry tintStrength = number(ProtectedText.fromInts(new int[]{0x4a,0x7e,0x62,0x71,0x22,0x68,0x44,0x5b,0x43,0x31,0x33,0x39,0x22}), 0.0, 0.5, 0.2, 0.01).setVisible(tint::getValue);
    private final NumberSettingEntry tintRed = color(ProtectedText.fromInts(new int[]{0x4a,0x7e,0x62,0x71,0x22,0x69,0x55,0x4d}), CrimsonTheme.PRIMARY.getRed()).setVisible(ColorSettingEntry.channelsVisible(tint::getValue));
    private final NumberSettingEntry tintGreen = color(ProtectedText.fromInts(new int[]{0x4a,0x7e,0x62,0x71,0x22,0x7c,0x42,0x4c,0x43,0x31}), CrimsonTheme.PRIMARY.getGreen()).setVisible(ColorSettingEntry.channelsVisible(tint::getValue));
    private final NumberSettingEntry tintBlue = color(ProtectedText.fromInts(new int[]{0x4a,0x7e,0x62,0x71,0x22,0x79,0x5c,0x5c,0x43}), CrimsonTheme.PRIMARY.getBlue()).setVisible(ColorSettingEntry.channelsVisible(tint::getValue));

    /** The tint colour as one picker row, behind the same switch the three channels follow. */
    private final ColorSettingEntry tintColor = new ColorSettingEntry(GuiText.TINT_COLOR, tintRed, tintGreen, tintBlue)
            .visibleWhen(tint::getValue);
    private final BooleanSettingEntry edgeGlow = new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x5b,0x73,0x6b,0x60,0x22,0x7c,0x5c,0x46,0x51}), true);
    private final NumberSettingEntry glowStrength = number(ProtectedText.fromInts(new int[]{0x59,0x7b,0x63,0x72,0x22,0x68,0x44,0x5b,0x43,0x31,0x33,0x39,0x22}), 0.0, 1.0, 0.2, 0.01).setVisible(edgeGlow::getValue);

    public GlassLayerFeature() {
        super(ProtectedText.fromInts(new int[]{0x59,0x7b,0x6d,0x76,0x71,0x1b,0x78,0x48,0x48,0x3b}), ProtectedText.fromInts(new int[]{0x53,0x76,0x67,0x60,0x71,0x1b,0x56,0x40,0x54,0x2c,0x20,0x60,0x3a,0x26,0xa,0x2,0x1,0x9,0xbc,0xfd,0xf3,0xe5,0xe4,0xca,0x96,0xce,0xca,0xb9,0xfa,0xba,0xbc,0xa4,0x93,0x84,0xcc,0x82,0x8e,0x7a,0x63,0x7a,0x2b,0x53,0x5d,0x46,0x4f}), -1, FeatureCategory.VISUAL);
        blur.setDescription("Soften the scene behind your first-person hand and held items.");
        quality.setDescription("Set the number of blur passes for the hand effect.");
        saturation.setDescription("Change the strength of the colors in the hand effect.");
        tint.setDescription("Apply a custom tint to the hand effect.");
        tintStrength.setDescription("Set how strongly the tint affects the hand effect.");
        tintColor.setDescription("Choose the tint applied to the hand effect.");
        edgeGlow.setDescription("Add a glow around the silhouette of the hand and item.");
        glowStrength.setDescription("Set how bright the edge glow is.");
        addSettings(blur, quality, saturation, tint, tintStrength, tintRed, tintGreen, tintBlue, edgeGlow, glowStrength,
                tintColor);
    }

    @Override public void onEnable() {
        GlassLayerRenderer renderer = GlassLayerRenderer.getInstance();
        renderer.invalidate();
        renderer.setEnabled(true);
        update(renderer);
        super.onEnable();
    }

    @Override public void onDisable() {
        GlassLayerRenderer.getInstance().setEnabled(false);
        super.onDisable();
    }

    public static void preRender() {
        GlassLayerFeature feature = get();
        if (feature == null || !feature.isEnabled()) return;
        GlassLayerRenderer renderer = GlassLayerRenderer.getInstance();
        feature.update(renderer);
        renderer.captureSceneBeforeHands();
    }

    public static void postRender() {
        GlassLayerFeature feature = get();
        if (feature == null || !feature.isEnabled()) return;
        GlassLayerRenderer renderer = GlassLayerRenderer.getInstance();
        renderer.captureSceneAfterHands();
        renderer.renderGlassEffect();
    }

    private void update(GlassLayerRenderer renderer) {
        renderer.setBlurRadius(blur.getValueFloat());
        renderer.setBlurIterations(quality.getValueInt());
        renderer.setSaturation(saturation.getValueFloat());
        renderer.setReflect(true);
        if (tint.getValue()) {
            renderer.setTintColor(0xFF000000 | tintRed.getValueInt() << 16 | tintGreen.getValueInt() << 8 | tintBlue.getValueInt());
            renderer.setTintIntensity(tintStrength.getValueFloat());
        } else {
            renderer.setTintColor(0);
            renderer.setTintIntensity(0.0F);
        }
        renderer.setEdgeGlowIntensity(edgeGlow.getValue() ? glowStrength.getValueFloat() : 0.0F);
    }

    private static GlassLayerFeature get() {
        return DynamicLightingEngine.INSTANCE.getFeatureRegistry().getModule(GlassLayerFeature.class);
    }

    private static NumberSettingEntry number(ProtectedText name, double min, double max, double value, double step) {
        return new NumberSettingEntry(name, min, max, value, step);
    }

    private static NumberSettingEntry color(ProtectedText name, int value) {
        return number(name, 0, 255, value, 1);
    }
}
