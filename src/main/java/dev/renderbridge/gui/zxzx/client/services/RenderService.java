package dev.renderbridge.gui.zxzx.client.services;

import lombok.Getter;
import dev.renderbridge.gui.zxzx.api.system.interfaces.QuickImports;
import dev.renderbridge.gui.zxzx.api.utils.math.MathUtil;
import dev.renderbridge.gui.zxzx.client.features.modules.render.InterfaceModule;

public final class RenderService implements QuickImports {
    @Getter private static final RenderService instance = new RenderService();
    @Getter private float scale = 1f;

    public float scaled(float value) {
        return value * scale;
    }

    public void updateScale() {
        var window = mc.getWindow();
        float requested = Math.max(window.getScaledWidth() / 683f, window.getScaledHeight() / 384f)
            * InterfaceModule.getScale();
        int columns = dev.renderbridge.gui.zxzx.api.module.Category.values().length;
        float target = Math.min(requested, (window.getScaledWidth() - 8f) / (columns * 99f + (columns - 1) * 6f));
        target = Math.max(0.01f, target);
        scale = Math.abs(target - scale) < 0.001f ? target : MathUtil.interpolate(scale, target, 0.15f);
    }
}
