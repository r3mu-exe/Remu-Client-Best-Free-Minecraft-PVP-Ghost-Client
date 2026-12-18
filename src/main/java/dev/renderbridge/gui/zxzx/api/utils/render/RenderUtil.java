package dev.renderbridge.gui.zxzx.api.utils.render;

import net.minecraft.client.util.math.MatrixStack;
import lombok.experimental.UtilityClass;
import dev.renderbridge.gui.zxzx.api.utils.render.display.*;
import dev.renderbridge.gui.zxzx.api.utils.render.pipeline.ZxcvRenderer;

@UtilityClass
public class RenderUtil {
    public RectRender RECT = new RectRender();
    public BlurRectRender BLUR_RECT = new BlurRectRender();
    public GradientRectRender GRADIENT_RECT = new GradientRectRender();
    public TextureRectRender TEXTURE_RECT = new TextureRectRender();
    public OtherRender OTHER = new OtherRender();





    public MatrixStack matrices() {
        return ZxcvRenderer.getInstance().matrices();
    }
}
