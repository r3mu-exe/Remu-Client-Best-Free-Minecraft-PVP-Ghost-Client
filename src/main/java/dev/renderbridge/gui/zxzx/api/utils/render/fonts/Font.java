package dev.renderbridge.gui.zxzx.api.utils.render.fonts;

import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.render.VertexConsumer;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import java.awt.Color;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import dev.renderbridge.gui.zxzx.api.system.backend.Pair;
import lombok.Getter;
import net.minecraft.client.texture.TextureSetup;
import net.minecraft.client.texture.AbstractTexture;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.Identifier;
import net.minecraft.text.Text;
import org.joml.Matrix4f;

import dev.renderbridge.gui.zxzx.api.utils.animation.Easing;
import dev.renderbridge.gui.zxzx.api.utils.render.pipeline.ZxcvPipelines;
import dev.renderbridge.gui.zxzx.api.utils.render.pipeline.ZxcvRenderer;
import dev.renderbridge.gui.zxzx.api.utils.render.pipeline.ZxcvTextures;
import dev.renderbridge.gui.zxzx.api.utils.render.pipeline.ZxcvUniform;
import dev.renderbridge.gui.zxzx.api.utils.color.ColorUtil;


import dev.renderbridge.gui.zxzx.api.utils.render.ScissorUtil;
import dev.renderbridge.gui.zxzx.api.utils.render.fonts.FontData.AtlasData;
import dev.renderbridge.gui.zxzx.api.utils.render.fonts.FontData.GlyphData;
import dev.renderbridge.gui.zxzx.api.utils.render.fonts.FontData.MetricsData;
import dev.renderbridge.gui.zxzx.client.services.RenderService;
import dev.renderbridge.util.ProtectedText;

public final class Font {
    private final String name;
    private final Identifier texture;
    @Getter private final AtlasData atlas;
    @Getter private final MetricsData metrics;
    private final Map<Integer, MsdfGlyph> glyphs;
    private final Map<Integer, Map<Integer, Float>> kernings;

    public Font(String name, Identifier texture, AtlasData atlas, MetricsData metrics, Map<Integer, MsdfGlyph> glyphs, Map<Integer, Map<Integer, Float>> kernings) {
        this.name = name;
        this.texture = texture;
        this.atlas = atlas;
        this.metrics = metrics;
        this.glyphs = glyphs;
        this.kernings = kernings;
    }

    private Pair<Float, Float> offset(float x, float y) {
        float scale = RenderService.getInstance().getScale();

        float x1 = x;
        float y1 = y;

        boolean isPS = name.contains(Fonts.ps);
        boolean isSF = name.contains(Fonts.sf);

        if (isSF || isPS) {
            y1 -= scale;
            if (isPS) {
                x1 -= scale / 2f;
            }
        }

        return new Pair<>(x1, y1);
    }


    public void drawText(MatrixStack matrixStack, CharSequence text, float x, float y, float size, float thickness, int color, int colorSecond, float offset, float smoothness, float spacing, int outlineColor, float outlineThickness) {
        try {
            Matrix4f matrix = matrixStack.peek().getPositionMatrix();

            BufferBuilder builder = ZxcvRenderer.getInstance().begin(textPipeline());
            applyGlyphs(matrix, builder, text, size, (thickness + outlineThickness * 0.5f) * 0.5f * size, spacing, x, y + getMetrics().baselineHeight() * size, 0f, color, colorSecond, offset);

            submit(builder, outlineThickness, thickness, smoothness, outlineColor);
        } catch (Exception e) {
            //System.out.println("Font(String)#draw got error: " + e.getMessage());
        }
    }

    private void submit(BufferBuilder builder, float outlineThickness, float thickness, float smoothness, int outlineColor) {
        boolean outlineEnabled = outlineThickness > 0.0f;
        float[] outline = outlineEnabled ? ColorUtil.normalize(outlineColor) : new float[4];

        // Resource reloads replace AbstractTexture instances in 26.2. Resolve the
        // current atlas every draw instead of retaining a destroyed pre-reload view.
        AbstractTexture currentTexture = MinecraftClient.getInstance().getTextureManager().getTexture(this.texture);
        ZxcvRenderer.getInstance().submit(builder, textPipeline(), TextureSetup.of(currentTexture.getGlTextureView(), ZxcvTextures.sampler()), ZxcvUniform.of(
                0f, 0f, 0f, 0f,
                0f, 0f, smoothness, 0f,
                0f, 0f, 0f, 0f,
                0f, 0f, 0f, 0f,
                0f, 0f, 0f, 0f,
                0f, 0f, 0f, 0f,
                getAtlas().range(), thickness, outlineEnabled ? 1f : 0f, outlineThickness,
                outline[0], outline[1], outline[2], outline[3]
        ));
    }

    private RenderPipeline textPipeline() {
        float range = getAtlas().range();
        if (range <= 10.5f) return ZxcvPipelines.TEXT_10;
        if (range <= 12.5f) return ZxcvPipelines.TEXT_12;
        return ZxcvPipelines.TEXT_32;
    }


    // ************************************************************************************ //

    public void drawText(MatrixStack matrixStack, Text text, float x, float y, float size, float thickness) {
        Pair<Float, Float> coordinates = offset(x, y);

        drawText(matrixStack, text.getString(), coordinates.left(), coordinates.right(), size,
            thickness, -1, -1, -1f, 0.5f, 0f, -1, thickness);
    }

    public void drawText(MatrixStack matrixStack, CharSequence text, float x, float y, float size, Color color, float thickness) {
        Pair<Float, Float> coordinates = offset(x, y);

        drawText(matrixStack, text, coordinates.left(), coordinates.right(), size, thickness, color.getRGB(), -1, -1f, 0.5f, 0f, -1, thickness);
    }

    public void drawGradientText(MatrixStack matrixStack, CharSequence text, float x, float y, float size, Color colorFirst, Color colorSecond, float offset, float thickness) {
        Pair<Float, Float> coordinates = offset(x, y);

        drawText(matrixStack, text, coordinates.left(), coordinates.right(), size, thickness, colorFirst.getRGB(), colorSecond.getRGB(), offset, 0.5f, 0f, -1, thickness);
    }

    public void drawGradientText(MatrixStack matrixStack, CharSequence text, float x, float y, float size, Color color, Color colorSecond, float offset) {
        drawGradientText(matrixStack, text, x, y, size, color, colorSecond, offset, 0f);
    }

    public void drawText(MatrixStack matrixStack, Text text, float x, float y, float size) {
        drawText(matrixStack, text, x, y, size, 0f);
    }

    public void drawText(MatrixStack matrixStack, CharSequence text, float x, float y, float size, Color color) {
        drawText(matrixStack, text, x, y, size, color, 0f);
    }

    public void drawCenteredText(MatrixStack matrixStack, CharSequence text, float x, float y, float size, Color color, float thickness) {
        drawText(matrixStack, text, x - getWidth(text, size, thickness) / 2f, y, size, color, thickness);
    }

    public void drawCenteredText(MatrixStack matrixStack, CharSequence text, float x, float y, float size, Color color) {
        drawCenteredText(matrixStack, text, x, y, size, color, 0f);
    }

    public void drawCenteredGradientText(MatrixStack matrixStack, CharSequence text, float x, float y, float size, Color color, Color colorSecond, float offset, float thickness) {
        drawGradientText(matrixStack, text, x - getWidth(text, size, thickness) / 2f, y, size, color, colorSecond, offset, thickness);
    }

    public void drawCenteredGradientText(MatrixStack matrixStack, CharSequence text, float x, float y, float size, Color color, Color colorSecond, float offset) {
        drawCenteredGradientText(matrixStack, text, x, y, size, color, colorSecond, offset, 0f);
    }

    public void drawWrap(MatrixStack matrixStack, CharSequence text, float x, float y, float width, float size, Color color, float offset, Duration cycleDuration, Duration pauseDuration) {
        if (color.getAlpha() <= 0) return;

        float textWidth = getWidth(text, size);

        if (textWidth <= width) {
            drawText(matrixStack, text, x, y, size, color);
        } else {
            ScissorUtil.start(matrixStack, x, y - size / 4F, width, size * 1.5F);
            long cycleMillis = cycleDuration.toMillis();
            long pauseMillis = pauseDuration.toMillis();
            long totalCycleTime = cycleMillis + pauseMillis;

            long elapsed = System.currentTimeMillis() % totalCycleTime;

            float progress = (elapsed < cycleMillis)
                    ? (float) elapsed / cycleMillis
                    : 1.0F;

            float value = (Easing.SINE_BOTH.apply(progress) * (textWidth + offset));

            drawText(matrixStack, text, x - value, y, size, color);
            drawText(matrixStack, text, x - value + (textWidth + offset), y, size, color);
            ScissorUtil.stop(matrixStack);
        }
    }


    // ************************************************************************************ //

    public void applyGlyphs(Matrix4f matrix, VertexConsumer consumer, CharSequence text, float size, float thickness, float spacing, float x, float y, float z, int color, int colorSecond, float offset) {
        int prevChar = -1;
        float startX = x;
        float totalWidth = getWidth(text, size);
        float time = (System.currentTimeMillis() % 3000) / 3000.0f;

        for (int i = 0; i < text.length(); i++) {
            int _char = ProtectedText.decodedCharAt(text, i);
            MsdfGlyph glyph = this.glyphs.get(_char);

            if (glyph == null) continue;

            Map<Integer, Float> kerning = this.kernings.get(prevChar);
            if (kerning != null) {
                x += kerning.getOrDefault(_char, 0.0f) * size;
            }

            int currentColor = color;
            if (offset > 1.0f) {
                currentColor = ColorUtil.gradient(color, colorSecond, x - startX, totalWidth, time, offset);
            }

            x += glyph.apply(matrix, consumer, size, x, y, z, currentColor) + thickness + spacing;
            prevChar = _char;
        }
    }

    public void applyGlyphs(Matrix4f matrix, VertexConsumer consumer, List<MsdfGlyph.ColoredGlyph> glyphs, float size, float thickness, float spacing, float x, float y, float z) {
        int prevChar = -1;
        for (int i = 0; i < glyphs.size(); i++) {
            MsdfGlyph.ColoredGlyph glyphData = glyphs.get(i);
            int _char = glyphData.c();
            int color = glyphData.color();

            MsdfGlyph glyph = this.glyphs.get(_char);
            if (glyph == null) continue;

            Map<Integer, Float> kerning = this.kernings.get(prevChar);
            if (kerning != null) {
                x += kerning.getOrDefault(_char, 0.0f) * size;
            }

            x += glyph.apply(matrix, consumer, size, x, y, z, color) + thickness + spacing;
            prevChar = _char;
        }
    }

    public float getHeight(float size) {
        return size;
    }

    public float getWidth(Text text, float size) {
        return getWidth(text.getString(), size, 0f);
    }


    public float getWidth(CharSequence text, float size) {
        return getWidth(text, size, 0f);
    }

    public float getWidth(CharSequence text, float size, float thickness) {
        int prevChar = -1;
        float width = 0.0f;

        for (int i = 0; i < text.length(); i++) {
            int _char = ProtectedText.decodedCharAt(text, i);
            MsdfGlyph glyph = this.glyphs.get(_char);
            if (glyph == null) continue;

            Map<Integer, Float> kerning = this.kernings.get(prevChar);
            if (kerning != null) {
                width += kerning.getOrDefault(_char, 0.0f) * size * (1f + thickness);
            }
            width += glyph.getWidth(size) * (1f + thickness);
            prevChar = _char;
        }
        return width;
    }

    public static FontBuilder builder() {
        return new FontBuilder();
    }
}
