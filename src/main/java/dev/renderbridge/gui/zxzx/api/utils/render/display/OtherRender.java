package dev.renderbridge.gui.zxzx.api.utils.render.display;

import net.minecraft.client.util.math.MatrixStack;

public final class OtherRender {
    public void scaleStart(MatrixStack matrices, float x, float y, float scale) {
        matrices.push();
        matrices.translate(x, y, 0f);
        matrices.scale(scale, scale, 1f);
        matrices.translate(-x, -y, 0f);
    }

    public void scaleStop(MatrixStack matrices) {
        matrices.pop();
    }
}
