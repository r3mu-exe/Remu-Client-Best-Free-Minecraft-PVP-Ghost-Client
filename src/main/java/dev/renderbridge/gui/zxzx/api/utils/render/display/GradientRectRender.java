package dev.renderbridge.gui.zxzx.api.utils.render.display;

import org.joml.Matrix4f;
import org.joml.Vector4f;
import dev.renderbridge.gui.zxzx.api.utils.color.ColorUtil;
import dev.renderbridge.gui.zxzx.api.utils.render.pipeline.ZxcvPipelines;
import dev.renderbridge.gui.zxzx.api.utils.render.pipeline.ZxcvRenderer;
import dev.renderbridge.gui.zxzx.api.utils.render.pipeline.ZxcvUniform;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.util.math.MatrixStack;
import java.awt.*;

public class GradientRectRender {
    private static final float SMOOTHNESS = 1f;

    public void draw(MatrixStack matrixStack, float x, float y, float width, float height, float radius, Color topLeft, Color topRight, Color bottomLeft, Color bottomRight) {
        draw(matrixStack, x, y, width, height, new Vector4f(radius), topLeft, topRight, bottomLeft, bottomRight);
    }

    public void draw(MatrixStack matrixStack, float x, float y, float width, float height, Vector4f radius, Color topLeft, Color topRight, Color bottomLeft, Color bottomRight) {
        Matrix4f matrix = matrixStack.peek().getPositionMatrix();

        float horizontalPadding = -SMOOTHNESS / 2.0F + SMOOTHNESS * 2.0F;
        float verticalPadding = SMOOTHNESS / 2.0F + SMOOTHNESS;
        float adjustedX = x - horizontalPadding / 2.0F;
        float adjustedY = y - verticalPadding / 2.0F;
        float adjustedWidth = width + horizontalPadding;
        float adjustedHeight = height + verticalPadding;

        float[] tl = ColorUtil.normalize(topLeft);
        float[] bl = ColorUtil.normalize(bottomLeft);
        float[] br = ColorUtil.normalize(bottomRight);
        float[] tr = ColorUtil.normalize(topRight);

        ZxcvRenderer renderer = ZxcvRenderer.getInstance();
        BufferBuilder builder = renderer.begin(ZxcvPipelines.GRADIENT_RECT);

        builder.vertex(matrix, adjustedX, adjustedY, 0f).color(topLeft.getRGB());
        builder.vertex(matrix, adjustedX, adjustedY + adjustedHeight, 0f).color(bottomLeft.getRGB());
        builder.vertex(matrix, adjustedX + adjustedWidth, adjustedY + adjustedHeight, 0f).color(bottomRight.getRGB());
        builder.vertex(matrix, adjustedX + adjustedWidth, adjustedY, 0f).color(topRight.getRGB());

        renderer.submit(builder, ZxcvPipelines.GRADIENT_RECT, ZxcvUniform.of(
                radius.x, radius.z, radius.w, radius.y,
                width, height, SMOOTHNESS, 0f,
                tl[0], tl[1], tl[2], tl[3],
                bl[0], bl[1], bl[2], bl[3],
                br[0], br[1], br[2], br[3],
                tr[0], tr[1], tr[2], tr[3]
        ));
    }
}
