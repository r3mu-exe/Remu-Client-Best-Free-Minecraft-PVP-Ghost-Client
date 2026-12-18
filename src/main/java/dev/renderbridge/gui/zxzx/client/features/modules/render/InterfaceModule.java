package dev.renderbridge.gui.zxzx.client.features.modules.render;

import dev.renderbridge.feature.client.GlowOverlayFeature;

/** Default presentation parameters from the reference interface. */
public final class InterfaceModule {
    public static float getScale() { return GlowOverlayFeature.modernScale.getValueFloat(); }
    public static float getGlassy() { return 1f - GlowOverlayFeature.modernGlass.getValueFloat(); }
    public static int getPasses() { return GlowOverlayFeature.modernPasses.getValueInt(); }
    public static float getOffset() { return GlowOverlayFeature.modernOffset.getValueFloat(); }
    private InterfaceModule() {}
}
