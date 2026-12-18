package dev.renderbridge.gui.zxzx.client.ui.clickgui;

import lombok.Getter;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.CharInput;
import net.minecraft.client.input.KeyInput;
import net.minecraft.client.gui.Click;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;
import dev.renderbridge.gui.zxzx.api.module.Category;
import dev.renderbridge.gui.zxzx.api.module.ModuleManager;
import dev.renderbridge.gui.ClientGuiScreen;
import dev.renderbridge.gui.kit.NumberEditor;
import dev.renderbridge.gui.zxzx.api.utils.render.KawaseBlurProgram;
import dev.renderbridge.gui.zxzx.api.utils.render.RenderUtil;
import dev.renderbridge.gui.zxzx.api.utils.render.ScissorUtil;
import dev.renderbridge.gui.zxzx.api.utils.render.pipeline.ZxcvRenderer;
import dev.renderbridge.engine.DynamicLightingEngine;
import dev.renderbridge.feature.client.GlowOverlayFeature;
import dev.renderbridge.gui.zxzx.api.system.interfaces.QuickImports;
import dev.renderbridge.gui.zxzx.api.utils.animation.AnimationUtil;
import dev.renderbridge.gui.zxzx.api.utils.animation.Easing;
import dev.renderbridge.gui.zxzx.client.services.RenderService;
import dev.renderbridge.gui.zxzx.client.ui.theme.ThemeEditor;

import java.util.ArrayList;
import java.util.List;

@Getter
public class ScreenClickGUI extends Screen implements QuickImports, ClientGuiScreen {

    private float scroll;
    private final AnimationUtil scrollAnimation = new AnimationUtil();

    private boolean open;
    private final AnimationUtil openAnimation = new AnimationUtil();

    private final List<Panel> panels = new ArrayList<>();
    private final ThemeEditor themeEditor = ThemeEditor.getInstance();
    private ConfigsPanel configsPanel;
    private final ModuleSearch search = new ModuleSearch();
    private final HoverTooltip hoverTooltip = new HoverTooltip();
    private final NumberEditor numberEditor = new NumberEditor();
    private List<Panel> visiblePanels = List.of();
    private final java.util.Map<Panel, CategoryMotion> categoryMotion = new java.util.IdentityHashMap<>();
    private long lastLayoutFrame;

    public void openConfigs() {
        var store = DynamicLightingEngine.INSTANCE.getConfigManager();
        if (store != null) configsPanel = new ConfigsPanel(store);
    }

    public ScreenClickGUI() {
        super(Text.literal(""));

        List<Category> categories = ModuleManager.getInstance().categories();
        for (int i = 0; i < categories.size(); i++) {
            Category category = categories.get(i);
            Panel panel = new Panel(category);
            panel.setCategoryIndex(i * 45);
            panels.add(panel);
        }
    }

    @Override
    public void close() {
        requestClose();
    }

    @Override
    public void requestClose() {
        numberEditor.blur();
        if (configsPanel != null) configsPanel.close();
        open = false;
    }

    @Override
    public boolean isClosing() {
        return !open;
    }

    @Override
    public void onGuiClose() {
        if (mc.currentScreen != this) return;
        themeEditor.setOpen(false);
        var engine = DynamicLightingEngine.INSTANCE;
        if (engine.getConfigManager() != null) engine.getConfigManager().saveMainConfig();
        mc.setScreen(engine.previousScreen == this ? null : engine.previousScreen);
        engine.getFeatureRegistry().getModulesInCategory(
            dev.renderbridge.feature.FeatureCategory.INTERFACE).stream()
            .filter(GlowOverlayFeature.class::isInstance).findFirst()
            .filter(dev.renderbridge.feature.Feature::isEnabled)
            .ifPresent(dev.renderbridge.feature.Feature::toggle);
    }

    @Override
    protected void init() {
        ThemeEditor.getInstance().init();
        panels.forEach(Panel::initializeSize);

        open = true;

        super.init();
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);
        GlowOverlayFeature.publishHudVisibility();
        if (mc.getFramebuffer().textureWidth <= 0 || mc.getFramebuffer().textureHeight <= 0) return;

        RenderService.getInstance().updateScale();
        themeEditor.resizeEditor();
        panels.forEach(Panel::initializeSize);
        scrollAnimation.update();
        scrollAnimation.run(scroll, 600, Easing.EXPO_OUT);

        openAnimation.update();
        openAnimation.run(open ? 1.0 : 0.0, 500, Easing.EXPO_OUT);

        float openAnim = (float) openAnimation.getValue();
        if (!open && openAnim < 0.1) {
            onGuiClose();
            return;
        }
        var renderer = ZxcvRenderer.getInstance();
        try {
            KawaseBlurProgram.load();
            KawaseBlurProgram.render(renderer.matrices());
            renderPanels(context, mouseX, mouseY, delta, openAnim);
        } catch (RuntimeException | Error failure) {
            renderer.finishFrame();
            throw failure;
        }
        renderer.flush();
    }

    private void renderPanels(DrawContext context, int mouseX, int mouseY, float delta, float openAnim) {
        float windowHeight = mc.getWindow().getScaledHeight();
        float windowWidth = mc.getWindow().getScaledWidth();
        float off = RenderService.getInstance().scaled(12f);
        visiblePanels = panels.stream()
            .filter(panel -> panel.getCategory() != Category.ARCHIVE || GlowOverlayFeature.showOldModules.getValue())
            .filter(panel -> search.query().isEmpty() || panel.hasResults())
            .toList();
        int count = Math.max(1, visiblePanels.size());
        float gap = Math.min(off / 2f, windowWidth / (count * 10f));
        float column = Math.min(RenderService.getInstance().scaled(99f), (windowWidth - 8f - (count - 1) * gap) / count);
        float totalWidth = count * column + (count - 1) * gap;

        float travel = open ? openAnim - 1f : 1f - openAnim;
        float panelY = (float) (Math.max(28f, windowHeight / 12f) + scrollAnimation.getValue()) * openAnim + windowHeight * travel;
        float firstX = (windowWidth - totalWidth) / 2f;
        long now = System.nanoTime();
        float elapsed = lastLayoutFrame == 0 ? 1f / 60f : Math.min(.05f, (now - lastLayoutFrame) / 1e9f);
        lastLayoutFrame = now;
        float blend = 1f - (float) Math.exp(-18f * elapsed);

        if (themeEditor.isOpen()) {
            themeEditor.setAnim(openAnim);
            themeEditor.setX(windowWidth - themeEditor.getWidth() * openAnim);
            themeEditor.setY(windowHeight / 2f - themeEditor.getHeight() / 2f);
        }

        var matrices = RenderUtil.matrices();
        ScissorUtil.start(matrices, 0, ModuleSearch.BOTTOM, windowWidth, Math.max(0, windowHeight - ModuleSearch.BOTTOM));
        try {
            for (Panel panel : panels) {
                panel.animateResults(blend);
                int index = visiblePanels.indexOf(panel);
                float target = firstX + Math.max(0, index) * (column + gap);
                var motion = categoryMotion.computeIfAbsent(panel, ignored -> new CategoryMotion(target));
                motion.update(index >= 0, target, blend);
                if (motion.reveal < .005f) continue;
                panel.setAlpha(openAnim * motion.reveal);
                panel.setY(panelY + (1f - motion.reveal) * 8f);
                panel.setWidth(column);
                panel.setX(motion.x);

                ScissorUtil.start(matrices, panel.getX(), ModuleSearch.BOTTOM,
                    column, Math.max(0, windowHeight - ModuleSearch.BOTTOM));
                try {
                    panel.render(context, configsPanel == null ? mouseX : -1, mouseY, delta);
                } finally {
                    ScissorUtil.stop(matrices);
                }
            }
        } finally {
            ScissorUtil.stop(matrices);
        }

        themeEditor.render(context, configsPanel == null ? mouseX : -1, mouseY, delta);
        if (configsPanel == null) search.render(windowWidth, mouseX, mouseY, openAnim, visiblePanels.isEmpty());
        if (configsPanel != null) {
            configsPanel.render(windowWidth, windowHeight, mouseX, mouseY);
            if (configsPanel.isClosed()) configsPanel = null;
        }
        hoverTooltip.render(tooltipAt(mouseX, mouseY), mouseX, mouseY, windowWidth, windowHeight);
    }

    private HoverTooltip.Content tooltipAt(int mouseX, int mouseY) {
        if (!open || numberEditor.active() || !GlowOverlayFeature.hoverDescriptions.getValue()
                || configsPanel != null || mouseY < ModuleSearch.BOTTOM
                || themeEditor.contains(mouseX, mouseY)
                || GLFW.glfwGetMouseButton(mc.getWindow().getHandle(), GLFW.GLFW_MOUSE_BUTTON_LEFT) == GLFW.GLFW_PRESS) {
            return null;
        }
        for (Panel panel : panels.reversed()) {
            if (visiblePanels.contains(panel) && panel.inPanel(mouseX, mouseY)) return panel.tooltipAt(mouseX, mouseY);
        }
        return null;
    }

    @Override
    public boolean keyPressed(KeyInput input) {
        if (numberEditor.key(input.key(), input.modifiers())) return true;
        if (configsPanel != null) {
            if (input.key() == GLFW.GLFW_KEY_ESCAPE && !configsPanel.cancelDelete()) configsPanel.close();
            else configsPanel.key(input.key(), input.modifiers());
            return true;
        }
        if (search.isOpen()) {
            search.key(input.key());
            filterPanels();
            return true;
        }
        if (input.key() == GLFW.GLFW_KEY_ESCAPE) {
            if (themeEditor.isOpen()) {
                themeEditor.setOpen(false);
                return true;
            }
            open = false;
            
            return true;
        }

        visiblePanels.forEach(panel -> panel.keyPressed(input.key(), input.scancode(), input.modifiers()));
        themeEditor.keyPressed(input.key(), input.scancode(), input.modifiers());
        return super.keyPressed(input);
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        if (!open) return false;
        numberEditor.blur();
        if (configsPanel != null) {
            if (configsPanel.click(click.x(), click.y(), click.button())) configsPanel.close();
            return true;
        }
        if (search.click(click.x(), click.y(), click.button())) {
            filterPanels();
            return true;
        }
        if (themeEditor.contains(click.x(), click.y())) {
            themeEditor.mouseClicked(click.x(), click.y(), click.button());
            return true;
        }
        if (click.y() >= ModuleSearch.BOTTOM) {
            for (Panel panel : panels.reversed()) {
                if (visiblePanels.contains(panel) && panel.inPanel(click.x(), click.y())) {
                    panel.mouseClicked(click.x(), click.y(), click.button(), doubled);
                    return true;
                }
            }
        }
        return super.mouseClicked(click, doubled);
    }

    @Override
    public boolean mouseReleased(Click click) {
        if (configsPanel != null) return true;
        panels.forEach(panel -> panel.mouseReleased(click.x(), click.y(), click.button()));
        themeEditor.mouseReleased(click.x(), click.y(), click.button());
        return super.mouseReleased(click);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        if (!open || verticalAmount == 0) return false;
        numberEditor.blur();
        if (configsPanel != null) {
            configsPanel.scroll(verticalAmount);
            return true;
        }
        if (themeEditor.contains(mouseX, mouseY)) {
            themeEditor.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
            return true;
        }
        long window = mc.getWindow().getHandle();
        if (GLFW.glfwGetKey(window, GLFW.GLFW_KEY_LEFT_CONTROL) == GLFW.GLFW_PRESS
                || GLFW.glfwGetKey(window, GLFW.GLFW_KEY_RIGHT_CONTROL) == GLFW.GLFW_PRESS) {
            var scale = GlowOverlayFeature.modernScale;
            scale.setValue(scale.getValue() + Math.copySign(scale.getIncrement(), verticalAmount));
            return true;
        }
        float step = RenderService.getInstance().scaled(15f);
        float viewport = mc.getWindow().getScaledHeight();
        float tallestPanel = visiblePanels.stream().map(Panel::getHeight).max(Float::compare).orElse(0f);
        float panelStart = Math.max(ModuleSearch.BOTTOM, viewport / 12f);
        float minScroll = Math.min(0f, viewport - panelStart - 6f - tallestPanel);
        scroll = Math.clamp(scroll + (float) verticalAmount * step, minScroll, 0f);
        return true;
    }

    @Override
    public boolean charTyped(CharInput input) {
        if (numberEditor.active()) {
            if (input.isValidChar()) numberEditor.type(input.asString());
            return true;
        }
        if (configsPanel != null) {
            configsPanel.type(input.codepoint());
            return true;
        }
        if (search.isOpen()) {
            search.type(input.codepoint());
            filterPanels();
            return true;
        }
        return super.charTyped(input);
    }

    private void filterPanels() {
        String query = search.query().strip().toLowerCase(java.util.Locale.ROOT);
        panels.forEach(panel -> panel.filter(query));
        scroll = 0;
    }

    private static final class CategoryMotion {
        private float x, reveal;
        private CategoryMotion(float x) { this.x = x; }

        private void update(boolean visible, float targetX, float blend) {
            if (visible) x += (targetX - x) * blend;
            reveal += ((visible ? 1f : 0f) - reveal) * blend;
        }
    }

    @Override public boolean shouldCloseOnEsc() { return false; }
    @Override public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) { }
    @Override public boolean shouldPause() { return false; }
}
