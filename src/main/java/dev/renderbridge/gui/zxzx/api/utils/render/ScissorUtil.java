package dev.renderbridge.gui.zxzx.api.utils.render;

import net.minecraft.client.util.math.MatrixStack;
import lombok.experimental.UtilityClass;
import dev.renderbridge.gui.zxzx.api.utils.render.pipeline.ZxcvRenderer;

@UtilityClass
public class ScissorUtil {
    public void start(MatrixStack matrixStack, float x, float y, float width, float height) {
        matrixStack.push();
        ZxcvRenderer.getInstance().pushScissor(x, y, width, height);
    }

    public void stop(MatrixStack matrixStack) {
        ZxcvRenderer.getInstance().popScissor();
        matrixStack.pop();
    }
}
