package dev.renderbridge.gui.sidebar;

import java.util.ArrayList;
import java.util.List;

import dev.renderbridge.feature.client.GlowOverlayFeature;
import dev.renderbridge.engine.DynamicLightingEngine;
import dev.renderbridge.gui.GuiScreenFactory;
import dev.renderbridge.gui.GuiText;
import dev.renderbridge.gui.GuiVariant;
import dev.renderbridge.gui.kit.Button;
import dev.renderbridge.gui.kit.Clip;
import dev.renderbridge.gui.kit.Control;
import dev.renderbridge.gui.kit.Draw;
import dev.renderbridge.gui.kit.Dropdown;
import dev.renderbridge.gui.kit.Icons;
import dev.renderbridge.gui.kit.Keybind;
import dev.renderbridge.gui.kit.PanelLayout;
import dev.renderbridge.gui.kit.Segmented;
import dev.renderbridge.gui.kit.Theme;
import dev.renderbridge.gui.kit.Toggle;
import dev.renderbridge.gui.kit.Transform;
import dev.renderbridge.gui.kit.Transition;
import dev.renderbridge.gui.kit.UiText;
import dev.renderbridge.gui.SidebarSettingsScreen;

/** Settings shared by the Modern screen and its client preferences. */
public final class SettingsMenu {
    private static final float WIDTH = 224.0F;
    private static final float PADDING = 10.0F;
    private static final float TITLE_HEIGHT = 18.0F;
    private static final float ROW_STRIDE = 22.0F;
    private static final float LEFT_INSET = 2.0F;
    private static final float CLOSE_SIZE = 12.0F;

    private final Transition reveal = new Transition(0.0F, 180, 110,
        Transition.Easing.EASE_OUT_SETTLE, Transition.Easing.EASE_IN_CUBIC);
    private final List<Control> controls = new ArrayList<>();
    private final List<Row> rows = new ArrayList<>();
    private PanelLayout layout;
    private float scale = 1.0F;
    private float builtScale = -1.0F;
    private boolean open;
    private Dropdown size;
    private Segmented style;
    private Keybind bind;
    private Button close;
    private float anchorX;
    private float anchorY;

    /** A label and the control it belongs to. */
    private record Row(CharSequence label, Control control, float rightWidth) {
    }

    public void open(float anchorX, float anchorY) {
        this.anchorX = anchorX;
        this.anchorY = anchorY;
        open = true;
        reveal.set(1.0F);
    }

    public void close() {
        if (open) Controls.dismiss(controls);
        open = false;
        reveal.set(0.0F);
    }

    public boolean isOpen() {
        return open;
    }

    public float reveal() {
        return reveal.value();
    }

    public boolean ready() {
        return open && reveal.value() >= 0.999F;
    }

    public List<Control> controls() {
        return controls;
    }

    private float width() {
        return Math.min(layout.width() - 2.0F * layout.padding(), layout.scaled(WIDTH));
    }

    private float height() {
        return 2.0F * layout.scaled(PADDING) + layout.scaled(TITLE_HEIGHT) + rows.size() * layout.atLeastOne(ROW_STRIDE);
    }

    private float x() {
        return layout.x() + layout.atLeastOne(LEFT_INSET);
    }

    private float y() {
        return Math.max(layout.y() + layout.padding(), anchorY - layout.scaled(6.0F) - height());
    }

    public boolean inside(double mouseX, double mouseY) {
        if (layout == null) return false;
        return mouseX >= x() && mouseX < x() + width() && mouseY >= y() && mouseY < y() + height();
    }

    private float rowY(int index) {
        return y() + layout.scaled(PADDING) + layout.scaled(TITLE_HEIGHT) + index * layout.atLeastOne(ROW_STRIDE);
    }

    // ---- building ----------------------------------------------------------------------

    public void layout(PanelLayout layout) {
        if (layout == null) return;
        this.layout = layout;
        this.scale = layout.scale();
        if (Math.abs(builtScale - scale) > 0.0001F || controls.isEmpty()) build();
        position();
    }

    private void build() {
        builtScale = scale;
        controls.clear();
        rows.clear();
        float closeSize = layout.atLeastOne(CLOSE_SIZE);
        float dropdownHeight = layout.atLeastOne(18.0F);
        float switchHeight = layout.atLeastOne(16.0F);
        float bindWidth = layout.atLeastOne(56.0F);
        float bindHeight = layout.atLeastOne(16.0F);

        close = Button.icon(0.0F, 0.0F, closeSize, scale, Icons.CROSS, this::close);
        controls.add(close);

        CharSequence[] sizes = {GuiText.SIZE_100, GuiText.SIZE_125, GuiText.SIZE_150, GuiText.SIZE_200};
        size = new Dropdown(0.0F, 0.0F, 0.0F, dropdownHeight, scale, sizes,
            GlowOverlayFeature::sidebarScaleIndex, index -> {
                GlowOverlayFeature.setSidebarScaleIndex(index);
                SidebarSettingsScreen.saveMainConfig();
            });
        controls.add(size);
        rows.add(new Row(GuiText.UI_SIZE, size, 91));

        style = new Segmented(0.0F, 0.0F, 0.0F, switchHeight, scale,
            new Segmented.Segment[]{Segmented.Segment.of(GuiText.PANELS), Segmented.Segment.of(GuiText.SIDEBAR),
                Segmented.Segment.of(GuiText.CASCADE)},
            () -> GuiVariant.current().ordinal(),
            index -> GuiScreenFactory.switchTo(GuiVariant.values()[index], false));
        controls.add(style);
        rows.add(new Row(GuiText.GUI_STYLE, style, 112));

        bind = new Keybind(0.0F, 0.0F, bindWidth, bindHeight, scale,
            () -> SidebarSettingsScreen.openKey(), key -> {
                SidebarSettingsScreen.setOpenKey(key);
                Profiles.save();
            });
        // Clearing it is allowed, and nothing can lock the user out: FeatureRegistry falls back to
        // Right Shift whenever the interface's own key is -1, and an unbound key never fires
        // (it ignores codes below zero). The chip used to refuse an Escape, which is half of the
        // "new gui me keybind hat nahi ri hai" report.
        controls.add(bind);
        rows.add(new Row(GuiText.KEYBIND, bind, 56));
        addSetting(GlowOverlayFeature.roundedCorners, 26, 12);
        addSetting(GlowOverlayFeature.roundQuads, 104, 16);
        addSetting(GlowOverlayFeature.alphaWindow, 104, 16);
        addSetting(GlowOverlayFeature.animationMode, 91, 18);

    }

    private void addSetting(dev.renderbridge.config.SettingEntry<?> setting, float width, float height) {
        Control control = ModuleMenu.buildControl(setting, scale);
        if (control == null) return;
        control.setHeight(layout.atLeastOne(height));
        addRow(setting.getName(), control, width);
    }

    private void addRow(CharSequence label, Control control, float width) {
        controls.add(control);
        rows.add(new Row(label, control, width));
    }

    private void position() {
        if (controls.isEmpty()) return;
        float inner = layout.scaled(PADDING);
        float closeSize = layout.atLeastOne(CLOSE_SIZE);
        float rowHeight = layout.atLeastOne(ROW_STRIDE);
        close.setX(x() + width() - inner - closeSize);
        close.setY(y() + inner + (layout.scaled(TITLE_HEIGHT) - closeSize) * 0.5F);
        for (int index = 0; index < rows.size(); index++) {
            Row row = rows.get(index);
            Control control = row.control();
            control.setWidth(layout.atLeastOne(row.rightWidth()));
            control.setX(x() + width() - inner - control.width());
            control.setY(rowY(index) + (rowHeight - control.height()) * 0.5F);
            if (control instanceof Dropdown dropdown) dropdown.setBottomLimit(layout.bottom() - inner);
        }
    }

    // ---- drawing -----------------------------------------------------------------------

    public void draw(float mouseX, float mouseY) {
        float shown = reveal.value();
        if (shown <= 0.005F || layout == null) return;
        float panelX = x();
        float panelY = y();
        float panelWidth = width();
        float panelHeight = height();
        Transform.popIn(panelX + layout.scaled(8.0F), panelY + panelHeight, shown, 0.94F, () ->
            Transform.translated(0.0F, layout.scaled(4.0F) * (1.0F - shown), () -> {
                Draw.bordered(panelX, panelY, panelWidth, panelHeight, layout.scaled(SidebarSettingsScreen.configuredRadius()),
                    Theme.OVERLAY, Theme.POPUP_BORDER);
                Clip.with(panelX, panelY, panelWidth, panelHeight, () -> {
                    UiText.drawCenteredY(GuiText.SETTINGS_LABEL, panelX + layout.scaled(PADDING),
                        panelY + layout.scaled(PADDING + TITLE_HEIGHT * 0.5F), layout.scaled(8.0F), Theme.TEXT, true);
                    for (Row row : rows) {
                        if (row.label() == null) continue;
                        UiText.drawCenteredY(row.label(),
                            panelX + layout.scaled(PADDING),
                            row.control().centerY(), layout.scaled(7.0F), Theme.TEXT, false);
                    }
                    Controls.draw(controls, mouseX, mouseY);
                });
                Controls.drawLayers(controls, mouseX, mouseY);
            }));
    }

    public void setState(boolean interactive) {
        boolean ready = ready() && interactive;
        for (Control control : controls) {
            control.visible = reveal.value() > 0.01F;
            control.active = ready;
        }
    }

    // ---- input -------------------------------------------------------------------------

    public boolean click(float mouseX, float mouseY, int button) {
        if (reveal.value() <= 0.005F) return false;
        if (!inside(mouseX, mouseY)) {
            close();
            return true;
        }
        if (!ready()) return true;
        return Controls.click(controls, mouseX, mouseY, button);
    }

    public boolean drag(float mouseX, float mouseY) {
        return ready() && Controls.drag(controls, mouseX, mouseY);
    }

    public boolean release() {
        return Controls.release(controls);
    }

    public boolean key(int keyCode, int modifiers) {
        return ready() && Controls.key(controls, keyCode, modifiers);
    }

    public boolean scrolled(float mouseX, float mouseY, double amount) {
        if (!ready()) return false;
        if (!inside(mouseX, mouseY)) return false;
        return Controls.scrolled(controls, mouseX, mouseY, amount);
    }

    public boolean captureMouse(int button) {
        return ready() && bind.captureMouse(button);
    }

    public boolean capturesInput() {
        return ready() && Controls.focused(controls) != null;
    }
}
