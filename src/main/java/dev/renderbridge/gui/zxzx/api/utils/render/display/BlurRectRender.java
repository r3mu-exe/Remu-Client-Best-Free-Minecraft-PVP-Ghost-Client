package dev.renderbridge.gui.zxzx.api.utils.render.display;

import org.joml.Matrix4f;
import org.joml.Vector4f;
import dev.renderbridge.gui.zxzx.api.system.interfaces.QuickImports;
import dev.renderbridge.gui.zxzx.api.utils.color.ColorUtil;
import dev.renderbridge.gui.zxzx.api.utils.render.KawaseBlurProgram;
import dev.renderbridge.gui.zxzx.api.utils.render.pipeline.ZxcvPipelines;
import dev.renderbridge.gui.zxzx.api.utils.render.pipeline.ZxcvRenderer;
import dev.renderbridge.gui.zxzx.api.utils.render.pipeline.ZxcvTextures;
import dev.renderbridge.gui.zxzx.api.utils.render.pipeline.ZxcvUniform;
import dev.renderbridge.gui.zxzx.client.features.modules.render.InterfaceModule;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.util.math.MatrixStack;
import java.awt.*;
import net.minecraft.client.texture.TextureSetup;

public class BlurRectRender implements QuickImports {
    private static final float SMOOTHNESS = 0.8f;

    public void draw(MatrixStack matrixStack, float x, float y, float width, float height, float radius, Color color, float mix) {
        draw(matrixStack, x, y, width, height, new Vector4f(radius, radius, radius, radius), color, color, color, color, mix);
    }

    public void draw(MatrixStack matrixStack, float x, float y, float width, float height, float radius, Color color) {
        draw(matrixStack, x, y, width, height, radius, color, InterfaceModule.getGlassy());
    }

    public void draw(MatrixStack matrixStack, float x, float y, float width, float height, Vector4f radius, Color color) {
        draw(matrixStack, x, y, width, height, radius, color, color, color, color, InterfaceModule.getGlassy());
    }

    public void draw(MatrixStack matrixStack, float x, float y, float width, float height, Vector4f radius, Color topLeft, Color topRight, Color bottomLeft, Color bottomRight) {
        draw(matrixStack, x, y, width, height, radius, topLeft, topRight, bottomLeft, bottomRight, InterfaceModule.getGlassy());
    }

    public void draw(MatrixStack matrixStack, float x, float y, float width, float height, Vector4f radius, Color topLeft, Color topRight, Color bottomLeft, Color bottomRight, float mix) {
        if (KawaseBlurProgram.fbos.isEmpty()) return;
        draw(matrixStack, x, y, width, height, radius, topLeft, topRight, bottomLeft, bottomRight,
            mix, KawaseBlurProgram.fbos.getFirst(), false);
    }

    public void drawJoined(MatrixStack matrices, float x, float y, float width, float height,
                           Vector4f radius, Color tint, float mix, Framebuffer source) {
        draw(matrices, x, y, width, height, radius, tint, tint, tint, tint, mix, source, true);
    }

    private void draw(MatrixStack matrixStack, float x, float y, float width, float height,
                      Vector4f radius, Color topLeft, Color topRight, Color bottomLeft, Color bottomRight,
                      float mix, Framebuffer fbo, boolean joined) {
        float[] tl = ColorUtil.normalize(topLeft);
        float[] bl = ColorUtil.normalize(bottomLeft);
        float[] br = ColorUtil.normalize(bottomRight);
        float[] tr = ColorUtil.normalize(topRight);
        float alpha = (tl[3] + bl[3] + br[3] + tr[3]) / 4f;

        Matrix4f matrix = matrixStack.peek().getPositionMatrix();

        float horizontalPadding = joined ? 0f : SMOOTHNESS * 1.5f;
        float verticalPadding = horizontalPadding;
        float adjustedX = x - horizontalPadding / 2.0F;
        float adjustedY = y - verticalPadding / 2.0F;
        float adjustedWidth = width + horizontalPadding;
        float adjustedHeight = height + verticalPadding;

        float uLeft, uRight, vTop, vBottom;

        if (mix != 1) {
            int texW = fbo.textureWidth;
            int texH = fbo.textureHeight;
            double scale = (double) texW / mc.getWindow().getScaledWidth();
            float fx = (float) (x * scale);
            float fy = (float) (y * scale);
            float fw = (float) (width * scale);
            float fh = (float) (height * scale);
            uLeft = fx / texW;
            uRight = (fx + fw) / texW;
            vTop = 1f - (fy / texH);
            vBottom = 1f - ((fy + fh) / texH);
        } else {
            uLeft = uRight = vTop = vBottom = 0f;
        }

        ZxcvRenderer renderer = ZxcvRenderer.getInstance();
        BufferBuilder builder = renderer.begin(ZxcvPipelines.BLURRED_RECT);

        builder.vertex(matrix, adjustedX, adjustedY, 0f).texture(uLeft, vTop).color(topLeft.getRGB());
        builder.vertex(matrix, adjustedX, adjustedY + adjustedHeight, 0f).texture(uLeft, vBottom).color(bottomLeft.getRGB());
        builder.vertex(matrix, adjustedX + adjustedWidth, adjustedY + adjustedHeight, 0f).texture(uRight, vBottom).color(bottomRight.getRGB());
        builder.vertex(matrix, adjustedX + adjustedWidth, adjustedY, 0f).texture(uRight, vTop).color(topRight.getRGB());

        renderer.submit(builder, ZxcvPipelines.BLURRED_RECT, TextureSetup.of(fbo.getColorAttachmentView(), ZxcvTextures.sampler()), ZxcvUniform.of(
                radius.x, radius.z, radius.w, radius.y,
                width, height, SMOOTHNESS, mix,
                tl[0], tl[1], tl[2], tl[3],
                bl[0], bl[1], bl[2], bl[3],
                br[0], br[1], br[2], br[3],
                tr[0], tr[1], tr[2], tr[3],
                alpha, mc.getFramebuffer().textureWidth, mc.getFramebuffer().textureHeight, joined ? 1f : 0f
        ));
    }
}
