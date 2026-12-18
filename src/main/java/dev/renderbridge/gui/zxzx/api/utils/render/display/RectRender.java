package dev.renderbridge.gui.zxzx.api.utils.render.display;

import org.joml.Matrix4f;
import org.joml.Vector4f;
import dev.renderbridge.gui.zxzx.api.utils.render.pipeline.ZxcvPipelines;
import dev.renderbridge.gui.zxzx.api.utils.render.pipeline.ZxcvRenderer;
import dev.renderbridge.gui.zxzx.api.utils.render.pipeline.ZxcvUniform;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.util.math.MatrixStack;
import java.awt.*;

public class RectRender {
    private static final float SMOOTHNESS = 0.8f;

    public void draw(MatrixStack matrixStack, float x, float y, float width, float height, float radius, Color color) {
        draw(matrixStack, x, y, width, height, new Vector4f(radius, radius, radius, radius), color);
    }

    public void draw(MatrixStack matrixStack, float x, float y, float width, float height, Vector4f radius, Color color) {
        draw(matrixStack, x, y, width, height, radius, color, false);
    }

    public void drawJoined(MatrixStack matrixStack, float x, float y, float width, float height,
                           Vector4f radius, Color color) {
        draw(matrixStack, x, y, width, height, radius, color, true);
    }

    private void draw(MatrixStack matrixStack, float x, float y, float width, float height,
                      Vector4f radius, Color color, boolean joined) {
        Matrix4f matrix = matrixStack.peek().getPositionMatrix();

        float horizontalPadding = joined ? 0f : SMOOTHNESS * 1.5f;
        float verticalPadding = horizontalPadding;
        float adjustedX = x - horizontalPadding / 2.0F;
        float adjustedY = y - verticalPadding / 2.0F;
        float adjustedWidth = width + horizontalPadding;
        float adjustedHeight = height + verticalPadding;

        ZxcvRenderer renderer = ZxcvRenderer.getInstance();
        BufferBuilder builder = renderer.begin(ZxcvPipelines.RECT);
        int colorInt = color.getRGB();

        builder.vertex(matrix, adjustedX, adjustedY, 0f).color(colorInt);
        builder.vertex(matrix, adjustedX, adjustedY + adjustedHeight, 0f).color(colorInt);
        builder.vertex(matrix, adjustedX + adjustedWidth, adjustedY + adjustedHeight, 0f).color(colorInt);
        builder.vertex(matrix, adjustedX + adjustedWidth, adjustedY, 0f).color(colorInt);

        renderer.submit(builder, ZxcvPipelines.RECT, ZxcvUniform.of(
                radius.x, radius.z, radius.w, radius.y,
                width, height, SMOOTHNESS, joined ? 1f : 0f
        ));
    }
}
