package dev.renderbridge.gui.zxzx.client.ui.clickgui;

import dev.renderbridge.feature.client.GlowOverlayFeature;
import dev.renderbridge.gui.kit.UiText;
import dev.renderbridge.gui.zxzx.api.utils.color.UIColors;
import dev.renderbridge.gui.zxzx.api.utils.render.KawaseBlurProgram;
import dev.renderbridge.gui.zxzx.api.utils.render.RenderUtil;
import dev.renderbridge.gui.zxzx.api.utils.render.fonts.Fonts;
import dev.renderbridge.util.CharSequences;
import dev.renderbridge.util.ProtectedText;

import java.util.ArrayList;
import java.util.List;

public final class HoverTooltip {
    private static final long DELAY_NS = 350_000_000L;
    private static final float FONT = 8f;
    private static final float PADDING = 6f;
    private static final float LINE_HEIGHT = 11f;
    private Content current;
    private long since;

    public record Content(Object key, CharSequence description) {}

    void render(Content hovered, int mouseX, int mouseY, float width, float height) {
        long now = System.nanoTime();
        if (hovered == null || current == null || current.key() != hovered.key()) since = now;
        current = hovered;
        if (current == null || blank(current.description())
                || now - since < DELAY_NS || width < 64f || height < 34f) return;

        int alpha = Math.round(255 * Math.clamp((now - since - DELAY_NS) / 115_000_000f, 0, 1));
        float scale = GlowOverlayFeature.hoverDescriptionScale();
        float font = FONT * scale;
        float padding = PADDING * scale;
        float lineHeight = LINE_HEIGHT * scale;
        float maxText = Math.min(187f * scale, width - 2 * padding - 10f);
        List<CharSequence> body = wrap(current.description(), maxText, font);
        int lineLimit = Math.min(4, (int) ((height - 2 * padding - 10f) / lineHeight));
        int count = Math.min(body.size(), lineLimit);
        if (count <= 0) return;
        if (body.size() > count) {
            CharSequence last = body.get(count - 1);
            int end = last.length();
            while (end > 0 && Fonts.PS_MEDIUM.getWidth(CharSequences.ellipsized(last, end), font) > maxText) {
                end--;
            }
            body.set(count - 1, CharSequences.ellipsized(last, end));
        }
        float contentWidth = 0f;
        for (int i = 0; i < count; i++) {
            contentWidth = Math.max(contentWidth, Fonts.PS_MEDIUM.getWidth(body.get(i), font));
        }
        float boxWidth = contentWidth + 2 * padding;
        float boxHeight = 2 * padding + lineHeight * count;

        float x = mouseX + 13f;
        float y = mouseY + 14f;
        if (x + boxWidth > width - 5f) x = mouseX - boxWidth - 8f;
        if (y + boxHeight > height - 5f) y = mouseY - boxHeight - 8f;
        x = Math.clamp(x, 5f, Math.max(5f, width - boxWidth - 5f));
        y = Math.clamp(y, 5f, Math.max(5f, height - boxHeight - 5f));

        var matrices = RenderUtil.matrices();
        if (KawaseBlurProgram.fbos.isEmpty()) {
            RenderUtil.RECT.draw(matrices, x, y, boxWidth, boxHeight, 4f * scale, UIColors.blur(alpha));
        } else {
            RenderUtil.BLUR_RECT.draw(matrices, x, y, boxWidth, boxHeight, 4f * scale, UIColors.blur(alpha));
        }
        for (int i = 0; i < count; i++) {
            Fonts.PS_MEDIUM.drawText(matrices, body.get(i), x + padding,
                y + padding + scale + lineHeight * i, font, UIColors.textColor(alpha));
        }
    }

    private static boolean blank(CharSequence text) {
        if (text == null) return true;
        for (int i = 0; i < text.length(); i++) {
            if (!Character.isWhitespace(ProtectedText.decodedCharAt(text, i))) return false;
        }
        return true;
    }

    private static List<CharSequence> wrap(CharSequence text, float maxWidth, float font) {
        var lines = new ArrayList<CharSequence>();
        int length = text.length();
        int pos = 0;
        while (pos < length && Character.isWhitespace(ProtectedText.decodedCharAt(text, pos))) pos++;
        CharSequence line = null;
        while (pos < length) {
            int start = pos;
            while (pos < length && !Character.isWhitespace(ProtectedText.decodedCharAt(text, pos))) pos++;
            CharSequence word = UiText.slice(text, start, pos);
            while (pos < length && Character.isWhitespace(ProtectedText.decodedCharAt(text, pos))) pos++;
            CharSequence candidate = line == null ? word : CharSequences.concat(line, " ", word);
            if (Fonts.PS_MEDIUM.getWidth(candidate, font) <= maxWidth) {
                line = candidate;
            } else {
                if (line != null) lines.add(line);
                while (Fonts.PS_MEDIUM.getWidth(word, font) > maxWidth) {
                    int end = 1;
                    while (end < word.length()
                            && Fonts.PS_MEDIUM.getWidth(UiText.slice(word, 0, end + 1), font) <= maxWidth) {
                        end++;
                    }
                    lines.add(UiText.slice(word, 0, end));
                    word = UiText.slice(word, end, word.length());
                }
                line = word;
            }
        }
        if (line != null && line.length() > 0) lines.add(line);
        return lines;
    }
}
