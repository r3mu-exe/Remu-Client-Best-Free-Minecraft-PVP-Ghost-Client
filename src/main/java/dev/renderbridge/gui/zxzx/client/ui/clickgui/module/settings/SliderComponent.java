package dev.renderbridge.gui.zxzx.client.ui.clickgui.module.settings;

import org.joml.Vector4f;
import dev.renderbridge.gui.zxzx.api.module.setting.SliderSetting;
import dev.renderbridge.gui.zxzx.api.utils.animation.AnimationUtil;
import dev.renderbridge.gui.zxzx.api.utils.animation.Easing;
import dev.renderbridge.gui.zxzx.api.utils.color.ColorUtil;
import dev.renderbridge.gui.zxzx.api.utils.color.UIColors;
import dev.renderbridge.gui.zxzx.api.utils.math.MathUtil;
import dev.renderbridge.gui.zxzx.api.utils.math.MouseUtil;
import dev.renderbridge.gui.zxzx.api.utils.render.RenderUtil;
import dev.renderbridge.gui.zxzx.api.utils.render.fonts.Fonts;
import dev.renderbridge.gui.zxzx.client.ui.clickgui.module.SettingComponent;
import dev.renderbridge.gui.zxzx.client.ui.clickgui.ScreenClickGUI;
import dev.renderbridge.gui.kit.NumberEditor;
import dev.renderbridge.gui.kit.Slider;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.util.math.MatrixStack;
import java.awt.*;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.math.MathHelper;

public class SliderComponent extends SettingComponent {
    private final SliderSetting setting;
    private boolean dragging;
    private float currentWidth;
    private float previewValue;

    private final AnimationUtil dragAnimation = new AnimationUtil();

    public SliderComponent(SliderSetting setting) {
        super(setting);
        this.setting = setting;
        this.previewValue = setting.getValue();
        updateHeight(getDefaultHeight());
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        updateHeight(getDefaultHeight());

        dragAnimation.update();
        dragAnimation.run(dragging ? 1.0 : 0.0, 500, Easing.EXPO_OUT);

        MatrixStack matrixStack = RenderUtil.matrices();

        float value = dragging ? previewValue : setting.getValue();
        float fontSize = fontSize();
        NumberEditor editor = numberEditor();
        boolean editing = editor != null && editor.owns(this);
        String valueText = editing ? editor.text() : displayValue(value);
        float valueWidth = Fonts.PS_MEDIUM.getWidth(valueText, fontSize);
        float inset = scaled(0.5f);

        int fullAlpha = (int) (getAlpha() * 255f);

        float span = setting.getMax() - setting.getMin();
        float progress = span <= 0f ? 0f : Math.clamp((value - setting.getMin()) / span, 0f, 1f) * sliderWidth();
        currentWidth = MathUtil.interpolate(currentWidth, progress, 0.2f);

        Fonts.PS_MEDIUM.drawText(matrixStack, setting.getName(), getX() + inset, getY() + inset, fontSize, UIColors.textColor(fullAlpha));
        float valueX = Math.max(getX(), getX() - inset + getWidth() - valueWidth);
        if (editing) {
            Color fill = editor.invalid() ? UIColors.negativeColor(fullAlpha)
                : editor.selected() ? UIColors.primary(fullAlpha) : UIColors.widgetBlur(fullAlpha);
            RenderUtil.RECT.draw(matrixStack, valueX - 2f, getY(), Math.max(10f, valueWidth + 4f), fontSize + 2f, 2f, fill);
            if (editor.showCaret()) {
                float caret = valueX + Fonts.PS_MEDIUM.getWidth(editor.beforeCursor(), fontSize);
                RenderUtil.RECT.draw(matrixStack, caret, getY() + inset, 0.7f, fontSize, 0f, UIColors.textColor(fullAlpha));
            }
        }
        Fonts.PS_MEDIUM.drawText(matrixStack, valueText, valueX, getY() + inset, fontSize, UIColors.textColor(fullAlpha));

        float sliderRound = sliderHeight() * 0.3f;
        float knobX = MathHelper.clamp(sliderX() + currentWidth - knobSize() / 2f, sliderX(), sliderX() + sliderWidth() - knobSize());

        Color knobColor = ColorUtil.setAlpha(ColorUtil.interpolate(UIColors.knob(), UIColors.inactiveKnob(), dragAnimation.getValue()), fullAlpha);

        float knobInset = (knobSize() - sliderHeight()) / 2f;

        Color color1 = UIColors.gradient(0, fullAlpha);
        Color color2 = UIColors.gradient(90, fullAlpha);

        RenderUtil.BLUR_RECT.draw(matrixStack, sliderX(), sliderY(), sliderWidth(), sliderHeight(), sliderRound, UIColors.backgroundBlur(fullAlpha));
        RenderUtil.BLUR_RECT.draw(matrixStack, sliderX(), sliderY(), currentWidth, sliderHeight(), new Vector4f(sliderRound), color2, color1, color2, color1);
        RenderUtil.BLUR_RECT.draw(matrixStack, knobX, sliderY() - knobInset, knobSize(), knobSize(), knobSize() * 0.4f, knobColor);

        setHeight(sliderHeight() + (sliderY() - getY()) + knobSize() / 2f);

        if (dragging) {
            float newValue = (mouseX - getX()) / sliderWidth();
            newValue = setting.getMin() + newValue * (setting.getMax() - setting.getMin());
            newValue = Math.round(newValue / setting.getStep()) * setting.getStep();
            previewValue = MathUtil.round(Math.max(setting.getMin(), Math.min(setting.getMax(), newValue)), setting.getStep());
        }

        if (dragging && !MouseUtil.isHovered(mouseX, mouseY, getX(), getY(), getWidth(), getHeight())) {
            setting.setValue(previewValue);
            dragging = false;
        }
    }

    @Override
    public void mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0 && MouseUtil.isHovered(mouseX, mouseY, getX(), sliderY() - knobSize() / 2,
                getWidth(), knobSize() + sliderHeight())) {
            previewValue = setting.getValue();
            dragging = true;
        }
    }

    public boolean clickValue(double mouseX, double mouseY, int button, boolean doubled) {
        String value = displayValue(setting.getValue());
        float width = Math.max(12f, Fonts.PS_MEDIUM.getWidth(value, fontSize()) + 4f);
        if (button != 0 || !MouseUtil.isHovered(mouseX, mouseY, getX() + getWidth() - width,
                getY(), width, fontSize() + 2f)) return false;
        NumberEditor editor = numberEditor();
        if (doubled && editor != null) {
            dragging = false;
            editor.start(this, value, number -> setting.setValue((float) number));
        }
        return true;
    }

    private static NumberEditor numberEditor() {
        return MinecraftClient.getInstance().currentScreen instanceof ScreenClickGUI screen ? screen.getNumberEditor() : null;
    }

    private String displayValue(float value) {
        return Slider.format(value, setting.getStep());
    }

    @Override
    public void mouseReleased(double mouseX, double mouseY, int button) {
        if (dragging) {
            setting.setValue(previewValue);
        }
        dragging = false;
    }

    private float fontSize() { return scaled(15f) * 0.45f; }
    private float sliderWidth() { return getWidth(); }
    private float sliderHeight() { return scaled(3.5f); }
    private float knobSize() { return sliderHeight() * 1.5f; }
    private float sliderY() { return getY() + fontSize() + knobSize() / 2f; }
    private float sliderX() { return getX(); }
    private float getDefaultHeight() { return fontSize() + gap() + knobSize(); }

    @Override public void mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {}
    @Override public void keyPressed(int keyCode, int scanCode, int modifiers) {}
}
