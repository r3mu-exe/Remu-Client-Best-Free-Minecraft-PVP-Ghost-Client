package dev.renderbridge.gui.zxzx.client.ui.clickgui.module;

import lombok.Getter;
import dev.renderbridge.gui.zxzx.client.ui.clickgui.HoverTooltip;
import lombok.Setter;
import net.minecraft.client.gui.DrawContext;
import org.joml.Vector4f;
import org.lwjgl.glfw.GLFW;
import dev.renderbridge.gui.zxzx.api.module.Module;
import dev.renderbridge.gui.zxzx.api.module.setting.*;
import dev.renderbridge.gui.zxzx.api.system.backend.KeyStorage;
import dev.renderbridge.gui.zxzx.api.utils.color.UIColors;
import dev.renderbridge.gui.zxzx.api.utils.animation.AnimationUtil;
import dev.renderbridge.gui.zxzx.api.utils.animation.Easing;
import dev.renderbridge.gui.zxzx.api.utils.math.MouseUtil;
import dev.renderbridge.gui.zxzx.api.utils.color.ColorUtil;
import dev.renderbridge.gui.zxzx.api.utils.math.TimerUtil;
import dev.renderbridge.gui.zxzx.api.utils.render.RenderUtil;
import dev.renderbridge.gui.zxzx.api.utils.render.ScissorUtil;
import dev.renderbridge.gui.zxzx.api.utils.render.fonts.Fonts;
import dev.renderbridge.gui.zxzx.client.ui.clickgui.module.settings.*;
import net.minecraft.client.util.math.MatrixStack;
import java.awt.*;
import java.util.ArrayList;
import java.util.List;

@Getter
public class ModuleComponent extends ExpandableComponent {
    private final List<SettingComponent> settings = new ArrayList<>();
    private final Module module;
    @Setter private float round;
    @Setter private boolean last;
    @Setter private int index;

    private boolean bind;

    private final TimerUtil shakeTimer = new TimerUtil();

    private final AnimationUtil enableAnimation = new AnimationUtil();
    private final AnimationUtil bindAnimation = new AnimationUtil();
    private final AnimationUtil hoverAnimation = new AnimationUtil();

    public ModuleComponent(Module module) {
        this.module = module;

        for (Setting<?> setting : module.getSettings()) {
            if (setting instanceof BooleanSetting bool) {
                settings.add(new BooleanComponent(bool));
            }

            if (setting instanceof MultiBooleanSetting multi) {
                settings.add(new MultiBooleanComponent(multi));
            }

            if (setting instanceof ModeSetting mode) {
                settings.add(new ModeComponent(mode));
            }

            if (setting instanceof SliderSetting slider) {
                settings.add(new SliderComponent(slider));
            }

            if (setting instanceof ColorSetting color) {
                settings.add(new ColorComponent(color));
            }

            if (setting instanceof RunSetting DoniKuni) {
                settings.add(new ButtonComponent(DoniKuni));
            }

            if (setting instanceof BindSetting sex) {
                settings.add(new BindComponent(sex));
            }
        }

        enableAnimation.setValue(module.isEnabled() ? 1.0 : 0.0);
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        MatrixStack matrixStack = RenderUtil.matrices();

        updateOpen();
        hoverAnimation.update();
        enableAnimation.update();
        bindAnimation.update();
        bindAnimation.run(bind ? 1.0 : 0.0, 400, Easing.EXPO_OUT);
        hoverAnimation.run(MouseUtil.isHovered(mouseX, mouseY, getX(), getY(), getWidth(), getDefaultHeight()) ? 1.0 : 0.0, 300, Easing.QUINT_OUT);
        enableAnimation.run(module.isEnabled() ? 1.0 : 0.0, 200, Easing.EXPO_OUT);

        int fullAlpha = (int) (getAlpha() * 255f);

        Color rectColor1 = ColorUtil.setAlpha(ColorUtil.interpolate(UIColors.moduleEnabledLeft(), UIColors.blur(), enableAnimation.getValue()), fullAlpha);
        Color rectColor2 = ColorUtil.setAlpha(ColorUtil.interpolate(UIColors.moduleEnabledRight(), UIColors.blur(), enableAnimation.getValue()), fullAlpha);

        String bindText = (bind ? "Binding: " : "Bind: ") + KeyStorage.getBind(module.getBind());
        CharSequence defaultText = module.getName();

        float fontSize = getDefaultHeight() * 0.47f + scaled((float) hoverAnimation.getValue());

        float openAnim = getAnim();
        float finalRound = isLast() ? (getRound() * 2f) * (1f - openAnim) : 0f;
        Vector4f round = new Vector4f(0f, 0f, finalRound, finalRound);


        float nameAnim = 1f - (float) bindAnimation.getValue();
        float bindAnim = (float) bindAnimation.getValue();

        int bindAlpha1 = (int) (nameAnim * getAlpha() * 255f);
        int bindAlpha2 = (int) (bindAnim * getAlpha() * 255f);

        Color textColor1 = ColorUtil.interpolate(UIColors.textColor(bindAlpha1), UIColors.inactiveTextColor(bindAlpha1), enableAnimation.getValue());
        Color textColor2 = ColorUtil.interpolate(UIColors.textColor(bindAlpha2), UIColors.inactiveTextColor(bindAlpha2), enableAnimation.getValue());

        boolean huesos = bindAnim > 0;

        if (openAnim > 0.0) moduleSetting(context, mouseX, mouseY, delta);
        RenderUtil.BLUR_RECT.draw(matrixStack, getX(), getY(), getWidth(), getDefaultHeight(), round, rectColor1, rectColor2, rectColor1, rectColor2);

        if (huesos) ScissorUtil.start(matrixStack, getX(), getY(), getWidth(), getDefaultHeight());
        if (nameAnim > 0) Fonts.PS_BOLD.drawCenteredText(matrixStack, defaultText, getX() + (getWidth() / 2f - offset() * openAnim) * nameAnim, getY() + getDefaultHeight() / 2f - fontSize / 2f, fontSize, textColor1);
        if (bindAnim > 0) Fonts.PS_BOLD.drawCenteredText(matrixStack, bindText, getX() + (getWidth() / 2f) + getWidth() * nameAnim, getY() + getDefaultHeight() / 2f - fontSize / 2f, fontSize, textColor2);
        if (huesos) ScissorUtil.stop(matrixStack);
    }

    @Override
    public void keyPressed(int keyCode, int scanCode, int modifiers) {
        if (bind) {
            boolean deleteButton = keyCode == GLFW.GLFW_KEY_ESCAPE || keyCode == GLFW.GLFW_KEY_DELETE;
            module.setBind(deleteButton ? -999 : keyCode);
            bind = false;
        }

        if (isNotOver()) return;

        for (SettingComponent setting : settings) {
            if (setting.getAlpha() < 0.9) continue;
            setting.keyPressed(keyCode, scanCode, modifiers);
        }
    }

    @Override
    public void mouseClicked(double mouseX, double mouseY, int button) {
        mouseClicked(mouseX, mouseY, button, false);
    }

    public void mouseClicked(double mouseX, double mouseY, int button, boolean doubled) {
        boolean hoveredToDefault = MouseUtil.isHovered(mouseX, mouseY, getX(), getY(), getWidth(), getDefaultHeight());

        if (bind && button != 1 && button != 2 && button != 0) {
            module.setBind(-100 + button);
            bind = false;
            return;
        }

        if (hoveredToDefault) {
            switch (button) {
                case 0 -> module.toggle();
                case 1 -> {
                    if (!settings.isEmpty()) {
                        toggleOpen();
                    }

                    if (!isOpen()) {
                        for (SettingComponent setting : settings) {
                            if (setting instanceof ExpandableSettingComponent e) {
                                e.setOpen(false);
                            }
                        }
                    }
                }

                case 2 -> bind = !bind;
            }

            return;
        }

        if (isNotOver()) return;

        for (SettingComponent setting : settings) {
            if (setting.getAlpha() < 0.9) continue;
            if (setting instanceof SliderComponent slider && slider.clickValue(mouseX, mouseY, button, doubled)) return;
            setting.mouseClicked(mouseX, mouseY, button);
        }
    }

    public HoverTooltip.Content tooltipAt(double mouseX, double mouseY) {
        if (bind || getAlpha() < .85f) return null;
        if (MouseUtil.isHovered(mouseX, mouseY, getX(), getY(), getWidth(), getDefaultHeight())) {
            CharSequence description = module.getDescription();
            return new HoverTooltip.Content(module, description);
        }
        if (!isOpen() || isNotOver()) return null;
        for (SettingComponent widget : settings) {
            var setting = widget.getSetting();
            if (widget.getAlpha() < .85f || !setting.isVisible()) continue;
            if (MouseUtil.isHovered(mouseX, mouseY, widget.getX(), widget.getY(), widget.getWidth(), widget.getHeight())) {
                return new HoverTooltip.Content(setting, setting.getDescription());
            }
        }
        return null;
    }

    @Override
    public void mouseReleased(double mouseX, double mouseY, int button) {
        if (isNotOver()) return;

        for (SettingComponent setting : settings) {
            if (setting.getAlpha() < 0.9) continue;
            setting.mouseReleased(mouseX, mouseY, button);
        }
    }

    @Override
    public void mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
    }

    private void moduleSetting(DrawContext context, int mouseX, int mouseY, float delta) {
        MatrixStack matrixStack = RenderUtil.matrices();

        float openAnim = getAnim();
        float reverseAnim = 1f - openAnim;
        float animPad = gap() * reverseAnim;

        float finalRound = isLast() ? (getRound() * 2f) * openAnim : 0f;
        Vector4f round = new Vector4f(0f, 0f, finalRound, finalRound);

        RenderUtil.BLUR_RECT.draw(matrixStack, getX(), getY() + getDefaultHeight(), getWidth(), getHeight() - getDefaultHeight(), round, UIColors.widgetBlur((int) (getAlpha() * openAnim * 255f)));

        float sideInset = offset() * (1f + 0.7f * reverseAnim);

        float componentY = getY() + getDefaultHeight() + gap() - animPad;

        for (SettingComponent setting : settings) {
            setting.getVisibleAnimation().update();
            setting.getVisibleAnimation().run(setting.getSetting().isVisible() ? 1.0 : 0.0, 120, Easing.SINE_OUT);
            float visibleAnim = (float) setting.getVisibleAnimation().getValue();
            if (setting.getVisibleAnimation().getValue() > 0.0) {
                setting.setX(getX() + sideInset);
                setting.setY(componentY);
                setting.setWidth(getWidth() - sideInset * 2f);
                setting.setAlpha(visibleAnim * openAnim * getAlpha());

                setting.render(context, mouseX, mouseY, delta);
                componentY += ((setting.getHeight() + gap()) * visibleAnim) * openAnim;
            }
        }
    }

    public float getDefaultHeight() {
        return scaled(17f);
    }
}
