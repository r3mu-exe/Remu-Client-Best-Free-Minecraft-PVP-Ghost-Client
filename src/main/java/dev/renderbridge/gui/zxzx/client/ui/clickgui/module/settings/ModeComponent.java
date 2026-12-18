package dev.renderbridge.gui.zxzx.client.ui.clickgui.module.settings;

import dev.renderbridge.gui.zxzx.api.module.setting.ModeSetting;
import dev.renderbridge.gui.zxzx.api.utils.color.UIColors;
import dev.renderbridge.gui.zxzx.api.utils.animation.AnimationUtil;
import dev.renderbridge.gui.zxzx.api.utils.animation.Easing;
import dev.renderbridge.gui.zxzx.api.utils.math.MouseUtil;
import dev.renderbridge.gui.zxzx.api.utils.color.ColorUtil;
import dev.renderbridge.gui.zxzx.api.utils.render.RenderUtil;
import dev.renderbridge.gui.zxzx.api.utils.render.ScissorUtil;
import dev.renderbridge.gui.zxzx.api.utils.render.fonts.Fonts;
import dev.renderbridge.gui.zxzx.client.ui.clickgui.module.ExpandableComponent;
import net.minecraft.client.util.math.MatrixStack;
import java.awt.*;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.gui.DrawContext;
import org.lwjgl.glfw.GLFW;

public class ModeComponent extends ExpandableComponent.ExpandableSettingComponent {
    private final ModeSetting setting;

    private final List<Bound> bounds = new ArrayList<>();
    private final Map<CharSequence, AnimationUtil> modeAnimations = new HashMap<>();

    public ModeComponent(ModeSetting setting) {
        super(setting);
        this.setting = setting;
        updateHeight(getDefaultHeight());

        for (CharSequence mode : setting.getModes()) {
            AnimationUtil animation = new AnimationUtil();
            animation.setValue(setting.is(mode) ? 1.0 : 0.0);
            modeAnimations.put(mode, animation);
        }
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        MatrixStack matrixStack = RenderUtil.matrices();

        updateOpen();

        float fontSize = getDefaultHeight() * scaled(0.45f);
        float scd = scaled(getDefaultHeight());
        float zavoz = offset();
        float anim = getValue();

        CharSequence valueText = setting.getValue();
        CharSequence name = setting.getName();
        float valueWidth = Fonts.PS_MEDIUM.getWidth(valueText, fontSize);
        float nameWidth = Fonts.PS_BOLD.getWidth(name, fontSize);

        float nameX = (getWidth() / 2f - nameWidth / 2f) * anim + zavoz * (1f - anim);
        int fullAlpha = (int) (getAlpha() * 255f);

        RenderUtil.BLUR_RECT.draw(matrixStack, getX(), getY(), getWidth(), getHeight(), getWidth() * 0.04f, UIColors.backgroundBlur(fullAlpha));
        Fonts.PS_BOLD.drawWrap(matrixStack, name, getX() + nameX, getY() + scd / 2f - fontSize / 2f, getWidth() - zavoz * 2f - valueWidth * (1f - anim), fontSize, UIColors.textColor(fullAlpha), scaled(16f), Duration.ofMillis(3000), Duration.ofMillis(500));


        ScissorUtil.start(matrixStack, getX(), getY(), getWidth(), getHeight());
        Fonts.PS_MEDIUM.drawText(matrixStack, valueText, getX() + getWidth() - zavoz - valueWidth * (1f - anim), getY() + scd / 2f - fontSize / 2f, fontSize, UIColors.primary((int) ((1f - anim) * getAlpha() * 255f)));

        if (anim > 0.0) {
            float bY = -scaled(2f) * (1f - anim);
            bounds.clear();
            float defX = getX() + zavoz;
            float currentX = defX;
            float currentY = getY() + scd + bY;
            float tileSize = fontSize * 0.9f;
            float tileHeight = tileSize * 1.8f;
            float tilePadding = gap();

            fullAlpha = (int) (getAlpha() * anim * 255f);

            for (CharSequence mode : setting.getModes()) {
                AnimationUtil modeAnim = modeAnimations.get(mode);

                modeAnim.update();
                modeAnim.run(setting.is(mode) ? 1.0 : 0.0, 170, Easing.QUINT_OUT);

                float textWidth = Fonts.PS_MEDIUM.getWidth(mode, tileSize);
                float tileWidth = Math.min(textWidth + tileSize, getWidth() - zavoz * 2f);

                if (currentX > defX && currentX + tileWidth > getX() + getWidth() - zavoz) {
                    currentX = defX;
                    currentY += tileHeight + tilePadding;
                }

                bounds.add(new Bound(currentX, currentY, tileWidth, tileHeight, mode));

                boolean hovered = MouseUtil.isHovered(mouseX, mouseY, currentX, currentY, tileWidth, tileHeight);
                Color idle = hovered ? UIColors.blur() : UIColors.widgetBlur();
                Color rectColor = ColorUtil.setAlpha(ColorUtil.interpolate(UIColors.primary(), idle, modeAnim.getValue()), fullAlpha);

                RenderUtil.RECT.draw(matrixStack, currentX, currentY, tileWidth, tileHeight, tileHeight * 0.24f, rectColor);
                Fonts.PS_MEDIUM.drawCenteredText(matrixStack, mode, currentX + tileWidth / 2f, currentY + tileHeight / 2f - tileSize / 2f, tileSize, UIColors.textColor(fullAlpha));

                currentX += tileWidth + tilePadding;
            }

            float total = (currentY - getY() + tileHeight) * anim;
            float impotentMan = Math.max(total, scd + tileHeight * anim);
            float jopa = gap() * (anim * 2f);
            setHeight(impotentMan + jopa);
        } else {
            updateHeight(getDefaultHeight());
        }

        ScissorUtil.stop(matrixStack);
    }

    @Override
    public void mouseClicked(double mouseX, double mouseY, int button) {
        if (button != GLFW.GLFW_MOUSE_BUTTON_LEFT || mouseY < getY() || mouseY >= getY() + getHeight()) return;
        if (MouseUtil.isHovered(mouseX, mouseY, getX(), getY(), getWidth(), scaled(getDefaultHeight()))) {
            toggleOpen();
            return;
        }

        if (!isOpen() || isNotOver()) return;
        for (Bound bound : bounds) {
            if (MouseUtil.isHovered(mouseX, mouseY, bound.x, bound.y, bound.width, bound.height)) {
                setting.setValue(bound.value);
                return;
            }
        }
    }

    private float getDefaultHeight() {
        return 15f;
    }

    private record Bound(float x, float y, float width, float height, CharSequence value) {}

    @Override public void keyPressed(int keyCode, int scanCode, int modifiers) {}
    @Override public void mouseReleased(double mouseX, double mouseY, int button) {}
    @Override public void mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {}
}
