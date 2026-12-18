package dev.renderbridge.gui.zxzx.client.ui.clickgui;

import lombok.Getter;
import lombok.Setter;
import net.minecraft.client.gui.DrawContext;
import org.joml.Vector4f;


import dev.renderbridge.gui.zxzx.api.module.Category;
import dev.renderbridge.gui.zxzx.api.module.Module;
import dev.renderbridge.gui.zxzx.api.module.ModuleManager;
import dev.renderbridge.gui.zxzx.api.utils.color.UIColors;
import dev.renderbridge.gui.zxzx.api.utils.animation.AnimationUtil;
import dev.renderbridge.gui.zxzx.api.utils.animation.Easing;
import dev.renderbridge.gui.zxzx.api.utils.math.MouseUtil;
import dev.renderbridge.gui.zxzx.api.utils.render.RenderUtil;
import dev.renderbridge.gui.zxzx.api.utils.render.ScissorUtil;
import dev.renderbridge.gui.zxzx.api.utils.render.fonts.Fonts;
import dev.renderbridge.gui.zxzx.client.ui.UIComponent;
import dev.renderbridge.gui.zxzx.client.ui.clickgui.module.ModuleComponent;
import dev.renderbridge.gui.zxzx.client.ui.clickgui.module.SettingComponent;
import dev.renderbridge.util.ProtectedText;
import net.minecraft.client.util.math.MatrixStack;
import java.util.ArrayList;
import java.util.List;
import java.util.IdentityHashMap;
import java.util.Map;

@Getter
public class Panel extends UIComponent {
    private final Category category;
    private final List<ModuleComponent> moduleComponents = new ArrayList<>();
    private List<ModuleComponent> visibleModules = List.of();
    private final Map<ModuleComponent, Float> resultReveals = new IdentityHashMap<>();

    @Setter private int categoryIndex;

    private double scroll = 0f;
    private final AnimationUtil scrollAnimation = new AnimationUtil();

    public Panel(Category category) {
        this.category = category;

        for (Module module : ModuleManager.getInstance().getModules(category)) {
                ModuleComponent moduleComponent = new ModuleComponent(module);
                moduleComponent.setRound(getRound() * 2f);
                moduleComponents.add(moduleComponent);
        }

        if (!moduleComponents.isEmpty()) {
            moduleComponents.getLast().setLast(true);
        }

        int index = categoryIndex;
        for (ModuleComponent module : moduleComponents) {
            module.setIndex(index);
            index += 45;
        }

        visibleModules = moduleComponents;
        moduleComponents.forEach(module -> resultReveals.put(module, 1f));
    }

    public void filter(String query) {
        visibleModules = query.isEmpty() ? moduleComponents : moduleComponents.stream()
            .filter(module -> ProtectedText.containsIgnoreCase(module.getModule().getName(), query))
            .toList();
        visibleModules.forEach(module -> module.setLast(module == visibleModules.getLast()));
    }

    public boolean hasResults() { return !visibleModules.isEmpty(); }

    HoverTooltip.Content tooltipAt(double mouseX, double mouseY) {
        if (!inPanel(mouseX, mouseY)) return null;
        for (ModuleComponent module : visibleModules) {
            if (!MouseUtil.isHovered(mouseX, mouseY, module.getX(), module.getY(),
                    module.getWidth(), visibleHeight(module))) continue;
            return module.tooltipAt(mouseX, mouseY);
        }
        return null;
    }

    void animateResults(float blend) {
        resultReveals.replaceAll((module, current) -> {
            float target = visibleModules.contains(module) ? 1f : 0f;
            float next = current + (target - current) * blend;
            return Math.abs(next - target) < .004f ? target : next;
        });
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        updateThings();
        renderThings(context, mouseX, mouseY, delta);
    }

    @Override
    public void keyPressed(int keyCode, int scanCode, int modifiers) {
        visibleModules.forEach(moduleComponents -> {
            moduleComponents.keyPressed(keyCode, scanCode, modifiers);
        });
    }

    @Override
    public void mouseClicked(double mouseX, double mouseY, int button) {
        mouseClicked(mouseX, mouseY, button, false);
    }

    public void mouseClicked(double mouseX, double mouseY, int button, boolean doubled) {
        if (inPanel(mouseX, mouseY)) {
            for (ModuleComponent module : visibleModules) {
                if (mouseY >= module.getY() + visibleHeight(module)) continue;
                if (!MouseUtil.isHovered(mouseX, mouseY, module.getX(), module.getY(), module.getWidth(), module.getHeight())) continue;

                module.mouseClicked(mouseX, mouseY, button, doubled);
            }
        }
    }

    @Override
    public void mouseReleased(double mouseX, double mouseY, int button) {
        for (ModuleComponent module : moduleComponents) {
            module.mouseReleased(mouseX, mouseY, button);
        }
    }

    @Override
    public void mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        if (MouseUtil.isHovered(mouseX, mouseY, getX(), getY(), getWidth(), getHeight())) {
            scroll += verticalAmount * 20.0;
        }

    }

    public void initializeSize() {
        setWidth(scaled(99f));
    }

    private void updateThings() {
        scrollAnimation.update();
        scrollAnimation.run(scroll, 600, Easing.EXPO_OUT);

        moduleComponents.forEach(m -> m.setRound(getRound() * 2f));
    }

    private void renderThings(DrawContext context, int mouseX, int mouseY, float delta) {
        MatrixStack matrixStack = RenderUtil.matrices();

        float fontSize = getHeaderHeight() * 0.475f;
        float moduleY = 0f;

        int fullAlpha = (int) (getAlpha() * 255f);

        calcModules(moduleY);

        RenderUtil.BLUR_RECT.draw(matrixStack, getX(), getY(), getWidth(), getHeaderHeight(), new Vector4f(getRound(), getRound(), 0f, 0f), UIColors.blur(fullAlpha));

        Fonts.PS_BOLD.drawCenteredText(matrixStack, category.getLabel(), getX() + getWidth() / 2f, getY() + getHeaderHeight() / 2f - fontSize / 2f, fontSize, UIColors.textColor(fullAlpha));

        for (ModuleComponent module : moduleComponents) {
            float reveal = resultReveals.get(module);
            if (reveal == 0f) continue;
            module.setAlpha(getAlpha() * reveal);
            if (reveal < 1f) {
                ScissorUtil.start(matrixStack, module.getX(), module.getY(), module.getWidth(), visibleHeight(module));
            }
            try {
                module.render(context, mouseX, mouseY, delta);
            } finally {
                if (reveal < 1f) ScissorUtil.stop(matrixStack);
            }
        }
    }

    private void calcModules(float moduleY) {
        for (ModuleComponent module : moduleComponents) {
            if (resultReveals.get(module) == 0f) continue;
            float openAnim = module.getAnim();

            if (openAnim > 0f) {
                float settingOffset = 0.0f;

                for (SettingComponent setting : module.getSettings()) {
                    float visibleAnim = (float) setting.getVisibleAnimation().getValue();

                    if (visibleAnim > 0.0) {
                        settingOffset += (setting.getHeight() + gap()) * visibleAnim;
                    }
                }
                settingOffset *= openAnim;
                module.setHeight(module.getDefaultHeight() + (settingOffset + gap()) * openAnim);
            } else {
                module.setHeight(module.getDefaultHeight());
            }
            module.setWidth(getWidth());
            module.setRound(getRound() / 2f);
            module.setX(getX());
            module.setY((float) (getY() + scrollAnimation.getValue() + moduleY + getHeaderHeight()));

            moduleY += visibleHeight(module);
        }

        setHeight(getHeaderHeight() + moduleY);
    }

    private float visibleHeight(ModuleComponent module) {
        return module.getHeight() * resultReveals.get(module);
    }

    public float getHeaderHeight() {
        return scaled(18f);
    }

    public float getRound() {
        return getHeaderHeight() / 2.2f;
    }

    public boolean inPanel(double mouseX, double mouseY) {
        return MouseUtil.isHovered(mouseX, mouseY, getX(), getY() + getHeaderHeight(), getWidth(), getHeight() - getHeaderHeight());
    }
}
