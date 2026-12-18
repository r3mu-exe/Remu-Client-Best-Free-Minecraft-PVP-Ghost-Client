package dev.renderbridge.gui.zxzx.client.ui.clickgui;

import dev.renderbridge.gui.zxzx.api.utils.animation.AnimationUtil;
import dev.renderbridge.gui.zxzx.api.utils.animation.Easing;
import dev.renderbridge.gui.zxzx.api.utils.color.UIColors;
import dev.renderbridge.gui.zxzx.api.utils.render.RenderUtil;
import dev.renderbridge.gui.zxzx.api.utils.render.ScissorUtil;
import dev.renderbridge.gui.zxzx.api.utils.render.fonts.Fonts;
import org.lwjgl.glfw.GLFW;
import net.minecraft.util.math.RotationAxis;

import java.awt.Color;

final class ModuleSearch {
    static final float BOTTOM = 28f;
    private static final float TOP = 5f;
    private static final float HEIGHT = 18f;
    private final AnimationUtil reveal = new AnimationUtil();
    private String query = "";
    private boolean open;
    private float right, left;

    boolean isOpen() { return open; }
    String query() { return query; }

    void render(float screenWidth, int mx, int my, float alpha, boolean empty) {
        right = screenWidth - 6f;
        reveal.update();
        float target = open ? 1f : 0f;
        if (reveal.getToValue() != target) reveal.run(target, 200, Easing.QUINT_OUT);
        float progress = (float) reveal.getValue();
        left = right - HEIGHT - Math.min(148f, screenWidth * 0.40f) * progress;
        int opacity = Math.round(255 * alpha);
        var matrices = RenderUtil.matrices();
        Color base = new Color(23, 25, 33, Math.round(opacity * .95f));
        RenderUtil.RECT.draw(matrices, left, TOP, right - left, HEIGHT, 6f, base);
        boolean hover = inside(mx, my, right - HEIGHT, right);
        Color icon = open || hover ? UIColors.textColor(opacity) : UIColors.inactiveTextColor(opacity);
        float cx = right - 10f;
        float cy = TOP + 8f;
        matrices.push();
        matrices.translate(cx + 2.3f, cy + 2.3f, 0);
        matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(45f));
        RenderUtil.RECT.draw(matrices, 0, -.55f, 3.2f, 1.1f, .55f, icon);
        matrices.pop();
        RenderUtil.RECT.draw(matrices, cx - 3.5f, cy - 3.5f, 7, 7, 3.5f, icon);
        RenderUtil.RECT.draw(matrices, cx - 2.25f, cy - 2.25f, 4.5f, 4.5f, 2.25f, base);

        if (progress > 0.05f) {
            ScissorUtil.start(matrices, left + 6, TOP, Math.max(0f, right - left - HEIGHT - 9), HEIGHT);
            try {
                String text = query.isEmpty() ? "Search modules..." : query;
                float available = right - left - HEIGHT - 11;
                while (!query.isEmpty() && text.length() > 1 && Fonts.SF_MEDIUM.getWidth(text, 8f) > available) {
                    text = text.substring(text.offsetByCodePoints(0, 1));
                }
                Fonts.SF_MEDIUM.drawText(matrices, text, left + 7, TOP + 5, 8f,
                    query.isEmpty() ? UIColors.inactiveTextColor(opacity) : UIColors.textColor(opacity));
            } finally {
                ScissorUtil.stop(matrices);
            }
        }
        if (open && empty) {
            Fonts.PS_MEDIUM.drawCenteredText(matrices, "No matching modules", screenWidth / 2,
                BOTTOM + 12, 9f, UIColors.textColor(opacity));
        }
    }

    boolean click(double x, double y, int button) {
        if (button != GLFW.GLFW_MOUSE_BUTTON_LEFT) return false;
        if (inside(x, y, right - HEIGHT, right)) {
            if (open) close();
            else open = true;
            return true;
        }
        return open && inside(x, y, left, right);
    }

    void key(int code) {
        if (code == GLFW.GLFW_KEY_ESCAPE) close();
        if (code == GLFW.GLFW_KEY_BACKSPACE && !query.isEmpty()) {
            query = query.substring(0, query.offsetByCodePoints(query.length(), -1));
        }
    }

    void type(int codePoint) {
        if (query.length() < 48 && !Character.isISOControl(codePoint)) {
            query += Character.toString(codePoint);
        }
    }

    private void close() {
        open = false;
        query = "";
    }

    private boolean inside(double x, double y, float start, float end) {
        return x >= start && x < end && y >= TOP && y < TOP + HEIGHT;
    }
}
