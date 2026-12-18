package dev.renderbridge.gui.zxzx.api.utils.render.display;

import net.minecraft.client.gl.GpuSampler;
import com.mojang.blaze3d.textures.GpuTextureView;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.util.math.MatrixStack;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import dev.renderbridge.gui.zxzx.api.system.interfaces.QuickImports;
import dev.renderbridge.gui.zxzx.api.utils.render.RenderUtil;
import dev.renderbridge.gui.zxzx.api.utils.render.pipeline.ZxcvPipelines;
import dev.renderbridge.gui.zxzx.api.utils.render.pipeline.ZxcvRenderer;
import dev.renderbridge.gui.zxzx.api.utils.render.pipeline.ZxcvTextures;
import dev.renderbridge.gui.zxzx.api.utils.render.pipeline.ZxcvUniform;

import java.awt.*;
import net.minecraft.client.texture.TextureSetup;

import net.minecraft.util.Identifier;


public class TextureRectRender implements QuickImports {
    private static final float SMOOTHNESS = 0.8f;

    public void draw(MatrixStack matrixStack, float x, float y, float width, float height, float radius, Color color, float u, float v, float texWidth, float texHeight, GpuTextureView texture) {
        draw(matrixStack, x, y, width, height, new Vector4f(radius, radius, radius, radius), color, u, v, texWidth, texHeight, texture);
    }

    public void draw(MatrixStack matrixStack, float x, float y, float width, float height, float radius, Color color, float u, float v, float texWidth, float texHeight, Identifier texture) {
        draw(matrixStack, x, y, width, height, new Vector4f(radius, radius, radius, radius), color, u, v, texWidth, texHeight, ZxcvTextures.view(texture));
    }

    public void draw(MatrixStack matrixStack, float x, float y, float width, float height, Vector4f radius, Color color, float u, float v, float texWidth, float texHeight, GpuTextureView texture) {
        boolean rounded = radius.x != 0f || radius.y != 0f || radius.z != 0f || radius.w != 0f;
        GpuSampler sampler = rounded ? ZxcvTextures.sampler() : ZxcvTextures.nearest();
        draw(matrixStack, x, y, width, height, radius, color, u, v, texWidth, texHeight, texture, sampler, false);
    }

    private void draw(MatrixStack matrixStack, float x, float y, float width, float height, Vector4f radius, Color color, float u, float v, float texWidth, float texHeight, GpuTextureView texture, GpuSampler sampler, boolean keepUvInsideRegion) {
        Matrix4f matrix = matrixStack.peek().getPositionMatrix();

        boolean rounded = radius.x != 0f || radius.y != 0f || radius.z != 0f || radius.w != 0f;
        float pad = rounded ? SMOOTHNESS : 0f;

        float horizontalPadding = -pad / 2.0F + pad * 2.0F;
        float verticalPadding = pad / 2.0F + pad;
        float adjustedX = x - horizontalPadding / 2.0F;
        float adjustedY = y - verticalPadding / 2.0F;
        float adjustedWidth = width + horizontalPadding;
        float adjustedHeight = height + verticalPadding;

        float uScale = width == 0f ? 0f : texWidth / width;
        float vScale = height == 0f ? 0f : texHeight / height;
        float uMin = keepUvInsideRegion ? u : u - horizontalPadding / 2.0F * uScale;
        float vMin = keepUvInsideRegion ? v : v - verticalPadding / 2.0F * vScale;
        float uMax = keepUvInsideRegion ? u + texWidth : uMin + adjustedWidth * uScale;
        float vMax = keepUvInsideRegion ? v + texHeight : vMin + adjustedHeight * vScale;

        ZxcvRenderer renderer = ZxcvRenderer.getInstance();
        BufferBuilder builder = renderer.begin(ZxcvPipelines.TEXTURE_RECT);
        int colorInt = color.getRGB();

        builder.vertex(matrix, adjustedX, adjustedY, 0f).texture(uMin, vMin).color(colorInt);
        builder.vertex(matrix, adjustedX, adjustedY + adjustedHeight, 0f).texture(uMin, vMax).color(colorInt);
        builder.vertex(matrix, adjustedX + adjustedWidth, adjustedY + adjustedHeight, 0f).texture(uMax, vMax).color(colorInt);
        builder.vertex(matrix, adjustedX + adjustedWidth, adjustedY, 0f).texture(uMax, vMin).color(colorInt);

        renderer.submit(builder, ZxcvPipelines.TEXTURE_RECT, TextureSetup.of(texture, sampler), ZxcvUniform.of(
                radius.x, radius.z, radius.w, radius.y,
                width, height, pad, 0f
        ));
    }
}
