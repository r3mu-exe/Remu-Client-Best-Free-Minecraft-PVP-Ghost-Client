package dev.renderbridge.feature.visual.hud.list;

import dev.renderbridge.gui.kit.Colors;
import dev.renderbridge.gui.zxzx.api.utils.render.pipeline.ZxcvPipelines;
import dev.renderbridge.gui.zxzx.api.utils.render.pipeline.ZxcvRenderer;
import dev.renderbridge.gui.zxzx.api.utils.render.pipeline.ZxcvTextures;
import dev.renderbridge.gui.zxzx.api.utils.render.pipeline.ZxcvUniform;
import dev.renderbridge.util.ProtectedText;
import net.minecraft.client.texture.TextureSetup;

/** The Comfortaa metrics and glyph placement from Adin's text renderer. */
public final class Text {
    private static final Font FONT = Font.load("fonts/comfortaa-bold", '?');
    private static final Font.Bounds CAP_BOUNDS = FONT.glyph('H').planeBounds();
    private static final ZxcvUniform PARAMETERS = ZxcvUniform.of();

    @FunctionalInterface
    public interface ColorAt {
        int at(float x);
    }

    private Text() {}

    public static float width(CharSequence text, float size) {
        float advance = 0;
        int previous = -1;
        for (int i = 0; i < text.length(); i++) {
            int codepoint = ProtectedText.decodedCharAt(text, i);
            Font.Glyph glyph = FONT.glyph(codepoint);
            advance += FONT.kerning(previous, glyph.unicode()) + glyph.advance();
            previous = glyph.unicode();
        }
        return advance * size;
    }

    public static void drawCentered(ZxcvRenderer renderer, CharSequence text, float x, float centerY, float size,
                                    int color, float opacity) {
        drawCentered(renderer, text, x, centerY, size, ignored -> color, opacity);
    }

    public static void drawCentered(ZxcvRenderer renderer, CharSequence text, float x, float centerY, float size,
                                    ColorAt color, float opacity) {
        if (!Float.isFinite(size) || size <= 0) return;
        float baseline = centerY - (CAP_BOUNDS.top() + CAP_BOUNDS.bottom()) * size * 0.5f;
        var pipeline = ZxcvPipelines.LIST_TEXT;
        var texture = TextureSetup.of(ZxcvTextures.view(FONT.texture()), ZxcvTextures.sampler());
        var vertices = renderer.begin(pipeline);
        float cursor = x;
        int previous = -1;
        for (int i = 0; i < text.length(); i++) {
            int codepoint = ProtectedText.decodedCharAt(text, i);
            Font.Glyph glyph = FONT.glyph(codepoint);
            cursor += FONT.kerning(previous, glyph.unicode()) * size;
            Font.Bounds plane = glyph.planeBounds();
            if (plane != null && glyph.atlasBounds() != null) {
                Font.Bounds uv = FONT.uv(glyph);
                float left = cursor + plane.left() * size;
                float right = cursor + plane.right() * size;
                float top = baseline + plane.top() * size;
                float bottom = baseline + plane.bottom() * size;
                int leftColor = Colors.withAlpha(color.at(left), opacity);
                int rightColor = Colors.withAlpha(color.at(right), opacity);
                if (!Colors.transparent(leftColor) || !Colors.transparent(rightColor)) {
                    vertices.vertex(left, top, 0).texture(uv.left(), uv.top()).color(leftColor);
                    vertices.vertex(left, bottom, 0).texture(uv.left(), uv.bottom()).color(leftColor);
                    vertices.vertex(right, bottom, 0).texture(uv.right(), uv.bottom()).color(rightColor);
                    vertices.vertex(right, top, 0).texture(uv.right(), uv.top()).color(rightColor);
                }
            }
            cursor += glyph.advance() * size;
            previous = glyph.unicode();
        }
        renderer.submit(vertices, pipeline, texture, PARAMETERS);
    }
}
