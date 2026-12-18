package dev.renderbridge.gui.zxzx.client.ui.clickgui;

import dev.renderbridge.config.ConfigStore;
import dev.renderbridge.feature.client.GlowOverlayFeature;
import dev.renderbridge.gui.GuiText;
import dev.renderbridge.gui.GuiVariant;
import dev.renderbridge.gui.zxzx.api.utils.animation.AnimationUtil;
import dev.renderbridge.gui.zxzx.api.utils.animation.Easing;
import dev.renderbridge.gui.zxzx.api.utils.color.UIColors;
import dev.renderbridge.gui.zxzx.api.utils.render.KawaseBlurProgram;
import dev.renderbridge.gui.zxzx.api.utils.render.RenderUtil;
import dev.renderbridge.gui.zxzx.api.utils.render.ScissorUtil;
import dev.renderbridge.gui.zxzx.api.utils.render.fonts.Fonts;
import dev.renderbridge.util.ConfigCloud;
import net.minecraft.client.MinecraftClient;
import org.lwjgl.glfw.GLFW;

import java.awt.Color;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

final class ConfigsPanel {
    private enum Page { SAVED, SAVE, IMPORT }

    private static final int WIDTH = 308;
    private static final int HEIGHT = 214;
    private static final int ROW_TOP = 68;
    private static final int ROW_HEIGHT = 21;
    private static final int VISIBLE_ROWS = 6;
    private static final int MAX_CODE_LENGTH = 2_000_000;

    private final ConfigStore store;
    private final AnimationUtil opening = new AnimationUtil();
    private final AnimationUtil scrollMotion = new AnimationUtil();
    private final AnimationUtil pageMotion = new AnimationUtil();
    private List<String> configs;
    private Page page = Page.SAVED;
    private String name = "";
    private String code = "";
    private String status = "";
    private String pendingDelete;
    private CompletableFuture<String> pendingImport;
    private boolean selected;
    private boolean closing;
    private int firstRow;
    private float x, y, unit, opacity;

    ConfigsPanel(ConfigStore store) {
        this.store = store;
        refresh();
        opening.run(1, 220, Easing.QUINT_OUT);
    }

    void render(float width, float height, int mx, int my) {
        finishImport();
        opening.update();
        pageMotion.update();
        opacity = (float) opening.getValue();
        unit = (.97f + .03f * opacity) * Math.min(1f, Math.min((width - 12f) / WIDTH, (height - 12f) / HEIGHT));
        if (opacity <= 0f || unit <= 0f) return;
        x = (width - WIDTH * unit) / 2f;
        y = (height - HEIGHT * unit) / 2f + (1f - opacity) * 7f;

        var matrices = RenderUtil.matrices();
        RenderUtil.RECT.draw(matrices, 0, 0, width, height, 0, fade(new Color(0, 0, 0, 98)));
        if (KawaseBlurProgram.fbos.isEmpty()) {
            rect(0, 0, WIDTH, HEIGHT, 9, UIColors.blur());
        } else {
            RenderUtil.BLUR_RECT.draw(matrices, x, y, WIDTH * unit, HEIGHT * unit, 9 * unit, fade(UIColors.blur()));
        }
        label(GuiText.CONFIGS, 12, 10, 12, true, UIColors.textColor());
        chip("X", 278, 7, 18, mx, my, false);
        rect(12, 31, 284, 21, 6, UIColors.backgroundBlur());
        float tab = (float) pageMotion.getValue();
        rect(14 + tab * 94, 33, 92, 17, 4, UIColors.primary(130));
        tabLabel("Saved", 14, Page.SAVED);
        tabLabel("Save new", 108, Page.SAVE);
        tabLabel("Import code", 202, Page.IMPORT);

        switch (page) {
            case SAVED -> renderSaved(mx, my);
            case SAVE -> renderSave(mx, my);
            case IMPORT -> renderImport(mx, my);
        }
    }

    private void renderSaved(int mx, int my) {
        if (pendingDelete != null) {
            label("Delete this config?", 15, 72, 11, true, UIColors.textColor());
            label(fit(pendingDelete, 270), 15, 91, 8, false, UIColors.inactiveTextColor());
            chip("Cancel", 15, 120, 66, mx, my, false);
            chip("Delete config", 88, 120, 79, mx, my, true);
            return;
        }

        label(configs.size() == 1 ? "1 saved config" : configs.size() + " saved configs", 13, 57, 8, false,
            UIColors.inactiveTextColor());
        if (configs.isEmpty()) {
            label("Save your current settings to get started.", 15, 83, 9, false, UIColors.textColor());
            chip("Save new", 15, 104, 67, mx, my, true);
        }
        scrollMotion.update();
        if (scrollMotion.getToValue() != firstRow) scrollMotion.run(firstRow, 165, Easing.QUINT_OUT);
        float scroll = (float) scrollMotion.getValue();
        int start = (int) scroll;
        var matrices = RenderUtil.matrices();
        ScissorUtil.start(matrices, x + 12 * unit, y + ROW_TOP * unit, 284 * unit, VISIBLE_ROWS * ROW_HEIGHT * unit);
        try {
            for (int index = start; index < Math.min(configs.size(), start + VISIBLE_ROWS + 1); index++) {
                float top = ROW_TOP + (index - scroll) * ROW_HEIGHT;
                rect(12, top, 284, 19, 4, UIColors.widgetBlur());
                label(fit(configs.get(index), 140), 17, top + 5, 8, false, UIColors.textColor());
                chip("Load", 162, top + 1, 40, mx, my, true);
                chip("Copy code", 205, top + 1, 47, mx, my, false);
                chip("Delete", 255, top + 1, 37, mx, my, false);
            }
        } finally {
            ScissorUtil.stop(matrices);
        }
        if (!status.isEmpty()) label(status, 13, 199, 8, false, UIColors.textColor());
    }

    private void renderSave(int mx, int my) {
        label("Save current settings", 15, 69, 10, true, UIColors.textColor());
        label("Create a named preset you can load from Saved.", 15, 86, 8, false, UIColors.inactiveTextColor());
        field(name.isEmpty() ? "Config name" : fit(name, 251), name.isEmpty());
        chip("Save config", 15, 133, 77, mx, my, true);
        label(status, 15, 161, 8, false, UIColors.textColor());
    }

    private void renderImport(int mx, int my) {
        label("Load from a code", 15, 69, 10, true, UIColors.textColor());
        label("Paste a share code or export with Ctrl+V.", 15, 86, 8, false, UIColors.inactiveTextColor());
        String preview = code.length() > 40 ? code.substring(0, 12) + "..." + code.substring(code.length() - 8) : code;
        field(code.isEmpty() ? "Enter or paste a code" : fit(preview, 251), code.isEmpty());
        chip("Paste", 15, 133, 53, mx, my, false);
        chip(pendingImport == null ? "Load code" : "Loading...", 75, 133, 72, mx, my, pendingImport == null);
        label(status, 15, 161, 8, false, UIColors.textColor());
        label("Use Save new to keep a named copy.", 15, 183, 8, false, UIColors.inactiveTextColor());
    }

    private void tabLabel(String text, int left, Page tab) {
        label(text, left + (92 - Fonts.PS_MEDIUM.getWidth(text, 8)) / 2f, 38, 8,
            false, page == tab ? UIColors.textColor() : UIColors.inactiveTextColor());
    }

    private void field(String text, boolean placeholder) {
        rect(15, 101, 278, 22, 5, UIColors.widgetBlur());
        float textWidth = Fonts.PS_MEDIUM.getWidth(text, 8);
        if (selected && !placeholder) {
            rect(20, 106, textWidth + 3, 12, 2, UIColors.primary(120));
        } else if (pendingImport == null && System.currentTimeMillis() % 1000 < 530) {
            rect(21 + (placeholder ? 0 : textWidth + 1), 107, 0.8f, 9, 0, UIColors.knob());
        }
        if (placeholder) {
            label(text, 24, 108, 8, false, UIColors.inactiveTextColor());
            return;
        }
        label(text, 21, 108, 8, false, UIColors.textColor());
    }

    private void rect(float left, float top, float width, float height, float radius, Color color) {
        RenderUtil.RECT.draw(RenderUtil.matrices(), x + left * unit, y + top * unit,
            width * unit, height * unit, radius * unit, fade(color));
    }

    private void chip(String text, int left, float top, int width, int mx, int my, boolean accent) {
        boolean hover = hit(mx, my, left, top, width, 17);
        Color color = accent ? UIColors.primary(hover ? 225 : 165)
            : hover ? UIColors.blur() : UIColors.backgroundBlur();
        rect(left, top, width, 17, 4, color);
        label(text, left + (width - Fonts.PS_MEDIUM.getWidth(text, 8)) / 2f,
            top + 5, 8, false, UIColors.textColor());
    }

    private void label(CharSequence text, float left, float top, float size, boolean bold, Color color) {
        var font = bold ? Fonts.PS_BOLD : Fonts.PS_MEDIUM;
        font.drawText(RenderUtil.matrices(), text, x + left * unit, y + top * unit, size * unit, fade(color));
    }

    private Color fade(Color color) {
        return new Color(color.getRed(), color.getGreen(), color.getBlue(), Math.round(color.getAlpha() * opacity));
    }

    private static String fit(String text, float maxWidth) {
        if (Fonts.PS_MEDIUM.getWidth(text, 8) <= maxWidth) return text;
        int end = text.length();
        while (end > 0 && Fonts.PS_MEDIUM.getWidth(text.substring(0, end) + "...", 8) > maxWidth) {
            end = text.offsetByCodePoints(end, -1);
        }
        return text.substring(0, end) + "...";
    }

    private boolean hit(double mx, double my, float left, float top, float width, float height) {
        if (unit <= 0 || closing || opacity < .65f) return false;
        double px = (mx - x) / unit;
        double py = (my - y) / unit;
        return px >= left && px < left + width && py >= top && py < top + height;
    }

    boolean click(double mx, double my, int button) {
        if (button != GLFW.GLFW_MOUSE_BUTTON_LEFT || closing) return false;
        if (hit(mx, my, 278, 7, 18, 17)) return true;
        if (pendingDelete != null) {
            if (hit(mx, my, 15, 120, 66, 17)) cancelDelete();
            if (hit(mx, my, 88, 120, 79, 17)) delete();
            return false;
        }
        for (Page tab : Page.values()) {
            if (hit(mx, my, 14 + 94 * tab.ordinal(), 31, 92, 21)) {
                show(tab);
                return false;
            }
        }
        if (page == Page.SAVED) {
            clickSaved(mx, my);
        } else if (page == Page.SAVE) {
            if (hit(mx, my, 15, 133, 77, 17)) save();
        } else if (pendingImport == null) {
            if (hit(mx, my, 15, 133, 53, 17)) pasteCode();
            if (hit(mx, my, 75, 133, 72, 17)) loadCode();
        }
        return false;
    }

    private void clickSaved(double mx, double my) {
        if (configs.isEmpty()) {
            if (hit(mx, my, 15, 104, 67, 17)) show(Page.SAVE);
            return;
        }
        if (!hit(mx, my, 12, ROW_TOP, 284, ROW_HEIGHT * VISIBLE_ROWS)) return;
        float scroll = (float) scrollMotion.getValue();
        int index = (int) (((my - y) / unit - ROW_TOP) / ROW_HEIGHT + scroll);
        if (index >= configs.size()) return;
        String config = configs.get(index);
        float top = ROW_TOP + (index - scroll) * ROW_HEIGHT + 1;
        if (hit(mx, my, 162, top, 40, 17)) {
            feedback(store.load(config), "Config loaded", "Could not load config");
        } else if (hit(mx, my, 205, top, 47, 17)) {
            String exported = store.exportNamed(config);
            if (exported != null) MinecraftClient.getInstance().keyboard.setClipboard(exported);
            status = exported == null ? "Could not copy the code" : "Config code copied";
        } else if (hit(mx, my, 255, top, 37, 17)) {
            pendingDelete = config;
        }
    }

    void key(int key, int modifiers) {
        if (closing || pendingDelete != null || pendingImport != null || page == Page.SAVED) return;
        if ((modifiers & GLFW.GLFW_MOD_CONTROL) != 0) {
            if (key == GLFW.GLFW_KEY_A) selected = true;
            if (key == GLFW.GLFW_KEY_V) {
                if (page == Page.IMPORT) pasteCode();
                else {
                    String pasted = MinecraftClient.getInstance().keyboard.getClipboard();
                    name = (selected ? "" : name) + pasted.strip().replaceAll("[^a-zA-Z0-9_ -]", "");
                    if (name.length() > 32) name = name.substring(0, 32);
                    selected = false;
                }
            }
            return;
        }
        if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
            if (page == Page.SAVE) save();
            else loadCode();
        } else if (key == GLFW.GLFW_KEY_BACKSPACE || (key == GLFW.GLFW_KEY_DELETE && selected)) {
            String value = page == Page.SAVE ? name : code;
            String remaining = selected || value.isEmpty() ? "" : value.substring(0, value.offsetByCodePoints(value.length(), -1));
            if (page == Page.SAVE) name = remaining;
            else code = remaining;
            selected = false;
        }
    }

    void type(int codePoint) {
        if (closing || pendingDelete != null || pendingImport != null || page == Page.SAVED) return;
        if (!Character.isLetterOrDigit(codePoint) && !"-_+/= ".contains(Character.toString(codePoint))) return;
        if (page == Page.SAVE && !"+/=".contains(Character.toString(codePoint))) {
            if (selected) name = "";
            if (name.length() < 32) name += Character.toString(codePoint);
        } else if (page == Page.IMPORT) {
            if (selected) code = "";
            if (code.length() < MAX_CODE_LENGTH) code += Character.toString(codePoint);
        }
        selected = false;
    }

    void scroll(double amount) {
        if (!closing && page == Page.SAVED && pendingDelete == null) {
            firstRow = Math.clamp(firstRow - (int) Math.signum(amount), 0, Math.max(0, configs.size() - VISIBLE_ROWS));
        }
    }

    boolean cancelDelete() {
        if (pendingDelete == null) return false;
        pendingDelete = null;
        return true;
    }

    void close() {
        if (closing) return;
        closing = true;
        pendingImport = null;
        opening.run(0, 155, Easing.QUINT_OUT);
    }

    boolean isClosed() { return closing && opening.isFinished(); }

    private void show(Page tab) {
        if (tab == page) return;
        page = tab;
        pendingImport = null;
        selected = false;
        status = "";
        pageMotion.run(tab.ordinal(), 180, Easing.QUINT_OUT);
    }

    private void refresh() {
        configs = store.list().stream().sorted(String.CASE_INSENSITIVE_ORDER).toList();
        firstRow = Math.clamp(firstRow, 0, Math.max(0, configs.size() - VISIBLE_ROWS));
    }

    private void delete() {
        boolean deleted = store.delete(pendingDelete);
        pendingDelete = null;
        status = deleted ? "Config deleted" : "Could not delete config";
        refresh();
    }

    private void save() {
        String value = name.strip();
        if (value.isEmpty()) status = "Enter a config name";
        else if (configs.stream().anyMatch(value::equalsIgnoreCase)) status = "That name already exists";
        else if (store.saveNew(value)) {
            refresh();
            show(Page.SAVED);
            status = "Config saved";
            name = "";
        } else status = "Could not save config";
    }

    private void pasteCode() {
        String clipboard = MinecraftClient.getInstance().keyboard.getClipboard().strip();
        if (clipboard.length() > MAX_CODE_LENGTH) {
            status = "Config code is too long";
            return;
        }
        code = clipboard;
        selected = false;
        status = code.isEmpty() ? "Clipboard is empty" : "Code pasted";
    }

    private void loadCode() {
        String value = code.strip();
        if (value.isEmpty()) {
            status = "Enter or paste a config code";
            return;
        }
        if (store.importFrom(value)) {
            feedback(true, "Config code loaded", "Could not load config code");
            return;
        }
        String shareCode = value.toUpperCase(Locale.ROOT);
        if (!shareCode.matches("[A-HJ-NP-Z2-9]{8}")) {
            status = "Invalid config code";
            return;
        }
        status = "Looking up share code...";
        pendingImport = CompletableFuture.supplyAsync(() -> {
            try {
                return ConfigCloud.fetch(shareCode);
            } catch (Exception failure) {
                throw new CompletionException(failure);
            }
        });
    }

    private void finishImport() {
        if (pendingImport == null || !pendingImport.isDone()) return;
        var completed = pendingImport;
        pendingImport = null;
        try {
            String exported = completed.join();
            boolean loaded = exported != null && exported.length() <= MAX_CODE_LENGTH && store.importFrom(exported);
            feedback(loaded, "Share code loaded", "Invalid shared config");
        } catch (CompletionException failure) {
            status = "Couldn't load the share code. It may have expired.";
        }
    }

    private void feedback(boolean ok, String success, String failure) {
        if (ok) GlowOverlayFeature.guiVariant.setMode(GuiVariant.CASCADE);
        status = ok ? success : failure;
    }
}
