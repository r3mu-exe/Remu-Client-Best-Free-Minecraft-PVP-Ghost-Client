package dev.renderbridge.gui.zxzx.client.ui.theme;

import dev.renderbridge.gui.zxzx.api.system.configs.ThemeManager;
import dev.renderbridge.gui.zxzx.api.system.interfaces.QuickImports;
import dev.renderbridge.gui.zxzx.api.utils.animation.AnimationUtil;
import dev.renderbridge.gui.zxzx.api.utils.animation.Easing;
import dev.renderbridge.gui.zxzx.api.utils.color.ColorUtil;
import dev.renderbridge.gui.zxzx.api.utils.color.UIColors;
import dev.renderbridge.gui.zxzx.api.utils.math.MouseUtil;
import dev.renderbridge.gui.zxzx.api.utils.render.RenderUtil;
import dev.renderbridge.gui.zxzx.api.utils.render.ScissorUtil;
import dev.renderbridge.gui.zxzx.api.utils.render.fonts.Fonts;
import dev.renderbridge.gui.zxzx.client.ui.UIComponent;
import dev.renderbridge.gui.zxzx.client.ui.theme.basic.CrimsonTheme;
import lombok.Getter;
import lombok.Setter;
import net.minecraft.client.gui.DrawContext;

import java.util.ArrayList;
import java.util.List;

public final class ThemeEditor extends UIComponent implements QuickImports {
    @Getter private static final ThemeEditor instance = new ThemeEditor();
    @Getter private Theme currentTheme = new CrimsonTheme().update();
    @Getter private boolean open;
    @Setter private float anim;

    private final AnimationUtil reveal = new AnimationUtil();
    private final List<Row> rows = new ArrayList<>();
    private Theme.ElementColor activeColor;
    private boolean loaded;
    private float scroll;
    private float scrollLimit;

    private record Row(Theme.ElementColor color, float y, float height) {}

    public void init() {
        if (!loaded) {
            currentTheme = ThemeManager.getInstance().load();
            loaded = true;
        }
    }

    public void save() {
        if (loaded) ThemeManager.getInstance().save(currentTheme);
    }

    public void setOpen(boolean value) {
        open = value;
        if (!value) {
            if (activeColor != null) {
                var picker = activeColor.getColorComponent();
                picker.mouseReleased(0, 0, 0);
                picker.setOpen(false);
                activeColor = null;
            }
            save();
        }
    }

    public void resizeEditor() {
        setWidth(Math.min(scaled(145f), mc.getWindow().getScaledWidth() - 8f));
        setHeight(Math.min(scaled(236f), mc.getWindow().getScaledHeight() - 12f));
    }

    public boolean contains(double x, double y) {
        return open && MouseUtil.isHovered(x, y, getX(), getY(), getWidth(), getHeight());
    }

    private float headerHeight() { return scaled(22f); }
    private float rowHeight() { return scaled(15f); }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        reveal.update();
        reveal.run(open ? 1 : 0, 140, Easing.SINE_OUT);
        int alpha = (int) (reveal.getValue() * anim * 255);
        if (alpha <= 1 || getWidth() <= 0 || getHeight() <= headerHeight()) return;

        var matrices = RenderUtil.matrices();
        float x = getX();
        float bodyY = getY() + headerHeight();
        float bodyHeight = getHeight() - headerHeight();
        float inset = scaled(6f);
        float rowWidth = getWidth() - 2 * inset;
        float font = scaled(8f);
        RenderUtil.BLUR_RECT.draw(matrices, x, getY(), getWidth(), getHeight(), scaled(5f), UIColors.blur(alpha));
        Fonts.PS_BOLD.drawText(matrices, "Crimson colors", x + inset, getY() + inset, font, UIColors.textColor(alpha));
        Fonts.PS_MEDIUM.drawText(matrices, "Reset", x + getWidth() - scaled(29f), getY() + inset, font, UIColors.inactiveTextColor(alpha));

        rows.clear();
        ScissorUtil.start(matrices, x, bodyY, getWidth(), bodyHeight);
        float y = bodyY - scroll;
        try {
            for (var color : currentTheme.getElementColors()) {
                float rowY = y;
                float swatch = scaled(9f);
                Fonts.PS_MEDIUM.drawText(matrices, color.getName(), x + inset, y + scaled(3f), font, UIColors.textColor(alpha));
                RenderUtil.RECT.draw(matrices, x + getWidth() - inset - swatch, y + scaled(2f),
                    swatch, swatch, scaled(2f), ColorUtil.setAlpha(color.getColor(), alpha));
                y += rowHeight();
                if (color == activeColor) {
                    var picker = color.getColorComponent();
                    picker.setX(x + inset);
                    picker.setY(y);
                    picker.setWidth(rowWidth);
                    picker.setAlpha(alpha / 255f);
                    picker.render(context, mouseX, mouseY, delta);
                    y += picker.getHeight() + scaled(3f);
                }
                rows.add(new Row(color, rowY, y - rowY));
            }
        } finally {
            ScissorUtil.stop(matrices);
        }
        scrollLimit = Math.max(0, y + scroll - bodyY - bodyHeight);
        scroll = Math.clamp(scroll, 0f, scrollLimit);
    }

    @Override
    public void mouseClicked(double mouseX, double mouseY, int button) {
        if (button != 0 || !contains(mouseX, mouseY)) return;
        if (mouseY < getY() + headerHeight()) {
            if (mouseX >= getX() + getWidth() - scaled(33f)) {
                currentTheme = new CrimsonTheme().update();
                activeColor = null;
                scroll = 0f;
                save();
            }
            return;
        }
        for (Row row : rows) {
            if (mouseY < row.y() || mouseY >= row.y() + row.height()) continue;
            if (mouseY < row.y() + rowHeight()) {
                var previous = activeColor;
                if (previous != null) previous.getColorComponent().setOpen(false);
                activeColor = previous == row.color() ? null : row.color();
                if (activeColor != null) activeColor.getColorComponent().setOpen(true);
            } else if (row.color() == activeColor) {
                row.color().getColorComponent().mouseClicked(mouseX, mouseY, button);
            }
            return;
        }
    }

    @Override
    public void mouseReleased(double mouseX, double mouseY, int button) {
        if (activeColor != null) activeColor.getColorComponent().mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public void mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
        if (contains(mouseX, mouseY)) scroll = Math.clamp(scroll - (float) vertical * rowHeight(), 0f, scrollLimit);
    }

    @Override
    public void keyPressed(int keyCode, int scanCode, int modifiers) {}
}
