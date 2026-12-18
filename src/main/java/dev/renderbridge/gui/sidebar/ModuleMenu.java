package dev.renderbridge.gui.sidebar;

import java.util.ArrayList;
import java.util.List;

import dev.renderbridge.config.BooleanSettingEntry;
import dev.renderbridge.config.ChoiceSettingEntry;
import dev.renderbridge.config.ColorSettingEntry;
import dev.renderbridge.config.KeybindSettingEntry;
import dev.renderbridge.config.ModeSettingEntry;
import dev.renderbridge.config.NumberSettingEntry;
import dev.renderbridge.config.RangeSettingEntry;
import dev.renderbridge.config.SettingEntry;
import dev.renderbridge.compat.ModLogger;
import dev.renderbridge.config.StringSettingEntry;
import dev.renderbridge.feature.attack.quell.settings.RegistryPickerSettingEntry;
import dev.renderbridge.feature.Feature;
import dev.renderbridge.gui.GuiText;
import dev.renderbridge.gui.SidebarSettingsScreen;
import dev.renderbridge.gui.kit.Button;
import dev.renderbridge.gui.kit.Clip;
import dev.renderbridge.gui.kit.ColorField;
import dev.renderbridge.gui.kit.Colors;
import dev.renderbridge.gui.kit.Control;
import dev.renderbridge.gui.kit.Draw;
import dev.renderbridge.gui.kit.Dropdown;
import dev.renderbridge.gui.kit.HelpDot;
import dev.renderbridge.gui.kit.Icons;
import dev.renderbridge.gui.kit.Keybind;
import dev.renderbridge.gui.kit.Opacity;
import dev.renderbridge.gui.kit.PanelLayout;
import dev.renderbridge.gui.kit.Scroll;
import dev.renderbridge.gui.kit.Slider;
import dev.renderbridge.gui.kit.TextInput;
import dev.renderbridge.gui.kit.RegistryPicker;
import dev.renderbridge.gui.kit.Theme;
import dev.renderbridge.gui.kit.Toggle;
import dev.renderbridge.gui.kit.Transform;
import dev.renderbridge.gui.kit.Transition;
import dev.renderbridge.gui.kit.UiText;
import dev.renderbridge.util.ProtectedText;

/** A module's settings page inside the Modern content pane. */
public final class ModuleMenu {
    /** The header band: the module's category icon, its name and the close button. */
    private static final float HEADER = 30.0F;
    /** One setting row. */
    private static final float ROW_STRIDE = 22.0F;
    private static final float PADDING = 10.0F;
    private static final float LABEL_INSET = 9.0F;
    /** Category icon in the header, and its gap to the title. */
    private static final float HEAD_ICON = 12.0F;
    private static final float HEAD_GAP = 6.0F;
    private static final float LABEL_SIZE = 8.0F;
    private static final float TITLE_SIZE = 9.5F;
    private static final float BIND_WIDTH = 44.0F;
    private static final float BIND_HEIGHT = 16.0F;
    private static final float FIELD_HEIGHT = 18.0F;
    private static final float TOGGLE_WIDTH = 24.0F;
    private static final float TOGGLE_HEIGHT = 12.0F;
    private static final float HELP_SIZE = 12.0F;
    /** The close button: a real target, not the little glyph it used to be. */
    private static final float CLOSE = 16.0F;
    /** Height of the fade at the body's bottom edge, where the list is cut by the card. */
    private static final float FADE_HEIGHT = 22.0F;
    private static final int STAGGER_MILLIS = 22;
    private static final int GROW_MILLIS = 190;
    /** How far below its resting place the window starts, for the pop's own slide. */
    private static final float POP_RISE = 6.0F;

    /** What kind of control a row holds, so its geometry can be computed on a resize. */
    private enum Kind { KEYBIND, SLIDER, TOGGLE, CHOICE, COLOR, FIELD }

    private static final class Row {
        private final SettingEntry<?> setting;
        private final Control control;
        private final HelpDot help;
        private final CharSequence label;
        private final Kind kind;
        private final Transition reveal;

        private Row(SettingEntry<?> setting, Control control, HelpDot help, CharSequence label,
                    Kind kind, boolean shown) {
            this.setting = setting;
            this.control = control;
            this.help = help;
            this.label = label;
            this.kind = kind;
            this.reveal = new Transition(shown ? 1.0F : 0.0F, 180);
        }

        /** A row is shown when it belongs to the module itself or its setting is visible. */
        private boolean visible() {
            return setting == null || setting.isVisible();
        }
    }

    private final Transition grow = new Transition(0.0F, GROW_MILLIS, GROW_MILLIS,
        Transition.Easing.EASE_OUT_SETTLE, Transition.Easing.EASE_OUT_CUBIC);
    private final List<Row> rows = new ArrayList<>();
    private final List<Control> controls = new ArrayList<>();
    private final Scroll scroll = new Scroll(ROW_STRIDE);
    private Button close;
    private Feature module;
    private boolean open;
    private PanelLayout layout;
    private float scale = 1.0F;
    private float closeScale = -1.0F;
    private float cardX;
    private float cardY;
    private float cardWidth;
    private float cardHeight;
    private float bodyTop;
    private float bodyHeight;
    private float maxScroll;

    // =================================================================================
    // State
    // =================================================================================

    /**
     * Opens the window for {@code module}, rebuilding its rows at the current scale.
     *
     * <p>{@code open} is only set once the rows exist. The previous order set it first, so a
     * build that failed (a setting with no description - see {@link #build}) left the window
     * "open" with nothing but its keybind row, which is what the user saw as "the right-click
     * menu does not open properly for some modules".
     */
    public void open(Feature module) {
        if (module == null) return;
        this.module = module;
        build(module);
        this.open = true;
        scroll.reset();
        stagger();
        grow.set(1.0F);
    }

    /**
     * Starts closing. The rows are kept until the next {@link #open}, so {@link #reveal()} can
     * animate the window away instead of it vanishing.
     */
    public void close() {
        if (!open) return;
        open = false;
        grow.set(0.0F);
        // An open list is dropped with the window: its own reveal would otherwise keep fading
        // behind a window that is going away, and its owner is gone with it.
        Controls.dismiss(controls);
    }

    public boolean isOpen() {
        return open;
    }

    /** How far the window has faded in (0 = closed, 1 = fully open). */
    public float reveal() {
        return grow.value();
    }

    public Feature module() {
        return module;
    }

    /** The rows this window holds, keybind first. Exposed so a test can prove none is empty. */
    public List<?> rows() {
        return List.copyOf(rows);
    }

    /** The rows' labels in order - the keybind row's label first. */
    public List<CharSequence> labels() {
        List<CharSequence> labels = new ArrayList<>();
        for (Row row : rows) labels.add(row.label);
        return labels;
    }

    // =================================================================================
    // Building
    // =================================================================================

    private void build(Feature module) {
        controls.clear();
        rows.clear();
        // The module's own keybind, always, before a single setting is looked at: this is what
        // makes "this window is never empty" a property of the code rather than of the module.
        Keybind moduleBind = new Keybind(0.0F, 0.0F, 0.0F, 0.0F, scale, module::getKey, key -> {
            module.setKey(key);
            Profiles.save();
        });
        // Clearable, like the panels screen's own keybind and like adin's module rows: Escape,
        // Backspace and Delete take the bind away ("new gui me keybind hat nahi ri hai"). It was
        // the one chip in the interface that refused to clear, so pressing Escape on a listening
        // chip did nothing at all - the chip stopped blinking and the key stayed bound.
        controls.add(moduleBind);
        rows.add(new Row(null, moduleBind, null, GuiText.KEYBIND, Kind.KEYBIND, true));

        for (SettingEntry<?> setting : module.getSettings()) {
            // One unreadable setting must never take the window down with it: the loop is the
            // only place that touches module metadata, and a throw here used to leave the
            // window half-built (the crash behind "right click works on some modules only").
            try {
                // The registry appends a synthetic module keybind to every module
                // (FeatureRegistry.addKeybinds(), KeybindSettingEntry.isModuleKey()). This window
                // already opens with the module's own keybind row, so that entry would be a
                // second "Keybind" box - and at the bottom of the list, where it is easy to miss
                // and easy to report as "2 keybind boxes dikhre". Skipping it is what makes the
                // window hold exactly one bind per module; a keybind a module declares itself (a
                // friend key, an activation key) is not a module key and keeps its own row.
                if (setting instanceof KeybindSettingEntry bind && bind.isModuleKey()) continue;
                Control control = buildControl(setting, scale);
                if (control == null) continue;
                HelpDot help = null;
                // A setting may legitimately have no description. Testing it without the null
                // check is what threw: isBlankEncoded(null) used to call toString() on it.
                CharSequence description = setting.getDescription();
                if (description != null && !ProtectedText.isBlankEncoded(description)) {
                    help = new HelpDot(0.0F, 0.0F, HELP_SIZE, scale, setting::getDescription);
                    controls.add(help);
                }
                controls.add(control);
                rows.add(new Row(setting, control, help, setting.getName(), kindOf(setting),
                    setting.isVisible()));
            } catch (Throwable t) {
                // Logged without the setting's name: names are PUA-encoded and materializing
                // one for a log line is exactly what the scanner bypass avoids.
                ModLogger.err("ModuleMenu: skipped a setting that could not be read: "
                    + t.getClass().getSimpleName(), t);
            }
        }
    }

    public static Control buildControl(SettingEntry<?> setting, float scale) {
        if (setting instanceof BooleanSettingEntry bool) {
            return new Toggle(0.0F, 0.0F, 0.0F, 0.0F, scale, bool::getValue, value -> {
                bool.setValue(value);
                Profiles.save();
            });
        }
        if (setting instanceof NumberSettingEntry number) {
            // The setting's own step comes along: the value text is drawn at the precision the
            // step has, so a 0.85 in a 0.01-step slider reads as 0.85 and not as "0.9".
            return Slider.single(0.0F, 0.0F, 0.0F, 0.0F, scale, number::getMin, number::getMax,
                number::getValue, value -> {
                    number.setValue(value);
                    Profiles.save();
                }, number::getIncrement);
        }
        if (setting instanceof RangeSettingEntry range) {
            return Slider.range(0.0F, 0.0F, 0.0F, 0.0F, scale, range::getMin, range::getMax,
                range::getMinValue, value -> {
                    range.setMinValue(value);
                    Profiles.save();
                },
                range::getMaxValue, value -> {
                    range.setMaxValue(value);
                    Profiles.save();
                }, range::getIncrement);
        }
        if (setting instanceof ModeSettingEntry<?> mode) {
            return new Dropdown(0.0F, 0.0F, 0.0F, 0.0F, scale, modeOptions(mode), mode::getModeIndex,
                index -> {
                    mode.setModeIndex(index);
                    Profiles.save();
                });
        }
        if (setting instanceof ColorSettingEntry color) {
            // The picker edits the row's colour through the three channels the module reads - see
            // `ColorSettingEntry`. `Profiles.save()` on every step is the same contract a slider's
            // own setter carries.
            return new ColorField(0.0F, 0.0F, 0.0F, 0.0F, scale, color::getColor, rgb -> {
                color.setColor(rgb);
                Profiles.save();
            });
        }
        if (setting instanceof RegistryPickerSettingEntry<?> picker) {
            return new RegistryPicker(0.0F, 0.0F, 0.0F, 0.0F, scale, picker);
        }
        if (setting instanceof KeybindSettingEntry bind) {
            return new Keybind(0.0F, 0.0F, 0.0F, 0.0F, scale, bind::getKey, key -> {
                bind.setKey(key);
                Profiles.save();
            });
        }
        if (setting instanceof ChoiceSettingEntry choice) {
            // A choice row is a list of answers, not a number to type: the same dropdown a mode
            // row uses, so the Echo ports' option names read exactly as they shipped.
            return new Dropdown(0.0F, 0.0F, 0.0F, 0.0F, scale, choice.options(), choice::index,
                index -> {
                    choice.select(index);
                    Profiles.save();
                });
        }
        if (setting instanceof StringSettingEntry text) {
            return new TextInput(0.0F, 0.0F, 0.0F, 0.0F, scale, GuiText.NONE, 32, text::getValue,
                value -> {
                    text.setValue(value);
                    Profiles.save();
                });
        }
        return null;
    }

    private static <T extends Enum<T>> CharSequence[] modeOptions(ModeSettingEntry<T> mode) {
        T[] constants = mode.getMode().getDeclaringClass().getEnumConstants();
        CharSequence[] names = new CharSequence[constants.length];
        for (int i = 0; i < constants.length; i++) {
            names[i] = constants[i] instanceof dev.renderbridge.gui.GuiVariant variant
                ? variant.label : constants[i].name();
        }
        return names;
    }

    private static Kind kindOf(SettingEntry<?> setting) {
        if (setting instanceof BooleanSettingEntry) return Kind.TOGGLE;
        if (setting instanceof NumberSettingEntry || setting instanceof RangeSettingEntry) return Kind.SLIDER;
        if (setting instanceof ModeSettingEntry<?>) return Kind.CHOICE;
        if (setting instanceof ChoiceSettingEntry) return Kind.CHOICE;
        if (setting instanceof ColorSettingEntry) return Kind.COLOR;
        if (setting instanceof RegistryPickerSettingEntry<?>) return Kind.FIELD;
        if (setting instanceof StringSettingEntry) return Kind.FIELD;
        return Kind.KEYBIND;
    }

    private void stagger() {
        int index = 0;
        for (Row row : rows) {
            row.reveal.snap(0.0F);
            if (!row.visible()) continue;
            row.reveal.set(1.0F, index++ * STAGGER_MILLIS);
        }
    }

    /** The close button bakes the scale into its geometry, so a size change rebuilds it. */
    private void ensureClose() {
        if (close != null && Math.abs(closeScale - scale) < 0.0001F) return;
        closeScale = scale;
        // A round, animated button: the bare icon this used to be had no shape of its own, which
        // is what the user read as an unprofessional little cross in the corner.
        close = Button.round(0.0F, 0.0F, 0.0F, scale, Icons.BACK, this::close);
    }

    // =================================================================================
    // Geometry
    // =================================================================================

    /**
     * How far the rows reach, capped so the window never fills the panel.
     *
     * <p>Deliberately <b>not</b> animated: the previous inline block grew its card as its rows
     * arrived, which is what made its geometry depend on the frame it was measured in. The
     * opening animation here is the pop, the staggered rows and their fades - the window's
     * rectangle is settled the moment it opens.
     */
    /**
     * The rows' span for a number of <b>drawn</b> rows.
     *
     * <p>Static and pure over the constants, so the scroll arithmetic can be pinned without a
     * game window - see {@code ModuleWindowTest}. It is the only place the body's height and the
     * scroll range come from, which is what keeps the two from disagreeing.
     */
    static float spanFor(int visibleRows, float scale) {
        if (visibleRows <= 0) return 0.0F;
        return (2.0F * PADDING + visibleRows * ROW_STRIDE) * scale;
    }

    /** The body's height: {@link #spanFor}, capped so the window never fills the panel. */
    static float bodyFor(int visibleRows, float scale, float maxBody) {
        return Math.min(spanFor(visibleRows, scale), maxBody);
    }

    /** The scroll range: what does not fit in the body, and never less than nothing. */
    static float scrollFor(int visibleRows, float scale, float maxBody) {
        return Math.max(0.0F, spanFor(visibleRows, scale) - bodyFor(visibleRows, scale, maxBody));
    }

    /**
     * How many rows this window actually shows.
     *
     * <p>Not {@code rows.size()}: a setting whose {@code isVisible()} is false is not drawn, and
     * counting it anyway is what made the body scroll past the last row into empty space - the
     * "scroll bohot niche tak hora" report. The span is the <b>visible</b> rows, so the body's
     * height and the scroll range are both exactly what is on screen, and a setting that appears
     * or disappears re-clamps the scroll on the next frame (the screen lays the window out every
     * frame - {@code layout} recomputes all of this).
     */
    private int visibleRows() {
        int count = 0;
        for (Row row : rows) {
            if (row.visible()) count++;
        }
        return count;
    }

    public void layout(PanelLayout layout) {
        if (layout == null) return;
        this.layout = layout;
        float newScale = layout.scale();
        if (Math.abs(newScale - scale) > 0.0001F) {
            scale = newScale;
            if (module != null) {
                Feature current = module;
                boolean wasOpen = open;
                build(current);
                if (wasOpen) {
                    stagger();
                    grow.snap(1.0F);
                } else {
                    grow.snap(0.0F);
                }
                open = wasOpen;
            }
        }
        ensureClose();

        cardX = layout.contentX();
        cardY = layout.y();
        cardWidth = layout.contentWidth();
        cardHeight = layout.height();
        bodyTop = cardY + HEADER * scale;
        bodyHeight = cardHeight - HEADER * scale;

        maxScroll = scrollFor(visibleRows(), scale, bodyHeight);
        scroll.clamp(maxScroll);

        float backSize = layout.atLeastOne(CLOSE);
        close.setWidth(backSize);
        close.setHeight(backSize);
        close.setX(cardX + layout.scaled(PADDING));
        close.setY(cardY + (HEADER * scale - backSize) * 0.5F);

        float settingX = cardX + scale * PADDING;
        float settingWidth = Math.max(scale * 40.0F, cardWidth - 2.0F * scale * PADDING);
        float right = settingX + settingWidth - scale * 8.0F;
        float halfX = settingX + settingWidth * 0.5F;

        // One slot per *drawn* row, and the slot is static: the offset no longer accumulates the
        // animated reveal, so the card's rectangle and the scroll range are settled from the
        // frame the window opens. The stagger is a fade plus a few units of slide (see
        // drawRows), which cannot move a row onto another row's controls.
        float top = bodyTop + scale * PADDING - scroll.value();
        int slot = 0;
        for (Row row : rows) {
            if (!row.visible()) continue;
            place(row, settingX, settingWidth, right, halfX,
                top + scale * (slot + 0.5F) * ROW_STRIDE);
            slot++;
        }
        // A list may hang past the card's own bottom edge and over the dimmed panel - that is how
        // the reference draws a popup, and it is what keeps a dropdown in the last row usable
        // ("new gui me modes change nahi kar para hu"). Its limit is the window, not the card.
        float listLimit = layout.bottom() - layout.scaled(PADDING);
        for (Row row : rows) {
            if (row.control instanceof Dropdown dropdown) {
                dropdown.setBottomLimit(listLimit);
            } else if (row.control instanceof ColorField color) {
                // A picker is taller than the row that owns it, so it needs the same limit the mode
                // lists get: it opens below the row, or above it when there is no room - never past
                // the window it belongs to.
                color.setBottomLimit(listLimit);
            } else if (row.control instanceof RegistryPicker picker) {
                picker.setBottomLimit(listLimit);
            }
        }
    }

    private void place(Row row, float settingX, float settingWidth, float right, float halfX, float rowCenter) {
        float bindWidth = scale * BIND_WIDTH;
        float bindHeight = scale * BIND_HEIGHT;
        float fieldHeight = scale * FIELD_HEIGHT;
        float toggleWidth = scale * TOGGLE_WIDTH;
        float toggleHeight = scale * TOGGLE_HEIGHT;
        Control control = row.control;
        float controlHeight;
        switch (row.kind) {
            case SLIDER -> {
                control.setX(halfX);
                control.setWidth(Math.max(scale * 20.0F, right - halfX));
                controlHeight = bindHeight;
            }
            case TOGGLE -> {
                control.setWidth(toggleWidth);
                control.setX(right - toggleWidth);
                controlHeight = toggleHeight;
            }
            // The colour row is a value chip like the mode chip: hex and swatch in the same column,
            // so the two kinds of value line up in one window.
            case CHOICE, COLOR -> {
                control.setX(right - Math.max(scale * 70.0F, settingWidth * 0.45F));
                control.setWidth(Math.max(scale * 50.0F, settingWidth * 0.45F));
                controlHeight = fieldHeight;
            }
            case FIELD -> {
                float width = Math.max(scale * 50.0F, settingWidth * 0.55F);
                control.setWidth(width);
                control.setX(right - width);
                controlHeight = fieldHeight;
            }
            default -> {
                control.setWidth(bindWidth);
                control.setX(right - bindWidth);
                controlHeight = bindHeight;
            }
        }
        control.setHeight(controlHeight);
        control.setY(rowCenter - controlHeight * 0.5F);
        if (row.help != null) {
            float size = scale * HELP_SIZE;
            row.help.setWidth(size);
            row.help.setHeight(size);
            row.help.setX(control.x() - scale * PanelLayout.GAP - size);
            row.help.setY(rowCenter - size * 0.5F);
            row.help.setLimits(settingX, right);
        }
    }

    /** True while the pointer is inside the window's own rectangle. */
    public boolean inside(double mouseX, double mouseY) {
        return layout != null && rows.size() > 0
            && mouseX >= cardX && mouseX <= cardX + cardWidth
            && mouseY >= cardY && mouseY <= cardY + cardHeight;
    }

    /** True while the window is on screen, including the frames it takes to fade out. */
    public boolean showing() {
        return layout != null && grow.value() > 0.005F;
    }

    // =================================================================================
    // Drawing
    // =================================================================================

    public void draw(float mouseX, float mouseY) {
        if (layout == null || rows.isEmpty() || cardHeight <= 0.5F) return;
        float reveal = grow.value();
        if (reveal <= 0.005F) return;
        for (Row row : rows) {
            if (row.setting != null) row.reveal.set(row.visible() ? 1.0F : 0.0F);
        }
        Transform.popIn(cardX + cardWidth * 0.5F, cardY + cardHeight * 0.5F, reveal, 0.985F,
            0.0F, POP_RISE, () -> {
                drawHeader(mouseX, mouseY);
                drawRows(mouseX, mouseY);
                Controls.drawLayers(controls, mouseX, mouseY);
            });
    }

    private void drawHeader(float mouseX, float mouseY) {
        Draw.rect(cardX, bodyTop - 1.0F, cardWidth, 1.0F, 0.0F, Theme.HAIRLINE);
        close.draw(mouseX, mouseY);
        float centerY = cardY + HEADER * scale * 0.5F;
        float titleX = close.right() + scale * 7.0F;
        if (module != null && module.getCategory() != null) {
            float icon = scale * HEAD_ICON;
            Draw.iconPath(Icons.category(module.getCategory()).path(), titleX, centerY - icon * 0.5F,
                icon, Theme.DIM);
            titleX += icon + scale * HEAD_GAP;
        }
        CharSequence title = module == null ? GuiText.SETTINGS_LABEL : module.getName();
        float titleWidth = cardX + cardWidth - titleX - scale * PADDING;
        UiText.drawCenteredY(UiText.fit(title, titleWidth, scale * TITLE_SIZE, true),
            titleX, centerY, scale * TITLE_SIZE, Theme.TEXT, true);
    }

    private void drawRows(float mouseX, float mouseY) {
        Clip.with(cardX, bodyTop, cardWidth, bodyHeight, () -> {
            for (Row row : rows) {
                float shown = row.reveal.value();
                if (shown <= 0.01F) continue;
                // Fade, not scale: a control that pops inside a card that is still opening reads
                // as two animations fighting each other. The few units of slide are the stagger's
                // own movement, and they are applied here, to the drawing - never to the geometry.
                Opacity.with(shown, () -> Transform.translated(0.0F,
                    layout.scaled(2.0F) * (1.0F - shown), () -> drawRow(row, mouseX, mouseY)));
            }
            drawFade();
        });
    }

    /**
     * The fade where the body is cut by the card's bottom edge.
     *
     * <p>The window had a scroll rail instead (a hairline track with an accent thumb down the
     * body's right edge). The user asked for that line to go, and the module list's rail went with
     * it; a gradient into the card is the signal the reference GUI uses for a clipped list, and it
     * never draws a vertical line into the interface.
     */
    private void drawFade() {
        float remaining = maxScroll - scroll.value();
        if (remaining <= 0.0F) return;
        float height = Math.min(layout.scaled(FADE_HEIGHT), bodyHeight * 0.5F);
        if (height <= 0.5F) return;
        float t = Math.max(0.0F, Math.min(1.0F, remaining / height));
        Draw.gradient(cardX, bodyTop + bodyHeight - height, cardWidth, height,
            layout.scaled(SidebarSettingsScreen.configuredRadius()), Colors.withAlpha(0xFF000000 | Theme.MAIN, 0.0F),
            Colors.withAlpha(0xFF000000 | Theme.MAIN, t));
    }

    private void drawRow(Row row, float mouseX, float mouseY) {
        float centerY = row.control.centerY();
        if (row.label != null) {
            float x = cardX + scale * PADDING;
            Draw.rect(x, centerY - scale * 10.0F, cardWidth - scale * 2 * PADDING,
                scale * 20.0F, layout.scaled(SidebarSettingsScreen.configuredRadius()), Theme.ROW);
            float textX = x + scale * LABEL_INSET;
            float end = row.help == null ? row.control.x() : row.help.x();
            CharSequence label = UiText.fit(row.label, end - textX - scale * 4.0F, scale * LABEL_SIZE);
            UiText.drawCenteredY(label, textX, centerY, scale * LABEL_SIZE, Theme.TEXT, false);
        }
        if (row.control.visible) row.control.draw(mouseX, mouseY);
        if (row.help != null && row.help.visible) row.help.draw(mouseX, mouseY);
    }

    // =================================================================================
    // Input
    // =================================================================================

    public void setState(boolean interactive) {
        boolean ready = open && grow.value() >= 0.995F && interactive;
        for (Row row : rows) {
            // A row whose setting is not visible is not drawn, so it is not a control either: it
            // would otherwise keep its slot's hit box while another row is drawn there.
            boolean shown = row.visible();
            row.control.visible = shown && (open || grow.value() > 0.01F);
            row.control.active = ready && shown && row.reveal.value() >= 0.999F
                && overlapsBody(row.control);
            if (row.help != null) {
                row.help.visible = row.control.visible;
                row.help.active = shown && ready && row.help.visible && overlapsBody(row.help);
            }
        }
        if (close != null) {
            close.visible = grow.value() > 0.01F;
            close.active = ready;
        }
    }

    /** A partly visible row remains usable inside the scroll viewport. */
    private boolean overlapsBody(Control control) {
        return control.y() + control.height() >= bodyTop - 1.0F
            && control.y() <= bodyTop + bodyHeight + 1.0F;
    }

    /**
     * The editor takes clicks until the back button or Escape returns to the module list.
     */
    public boolean click(float mouseX, float mouseY, int button) {
        return click(mouseX, mouseY, button, false);
    }

    public boolean click(float mouseX, float mouseY, int button, boolean doubled) {
        if (!showing()) return false;
        if (mouseY < bodyTop) {
            Control popup = Controls.focused(controls);
            if (popup != null && popup.click(mouseX, mouseY, button)) {
                popup.cueClick();
                return true;
            }
            if (close != null && close.active && close.click(mouseX, mouseY, button)) close.cueClick();
            return true;
        }
        if (Controls.click(controls, mouseX, mouseY, button, doubled)) return true;
        return true;
    }

    public boolean drag(float mouseX, float mouseY) {
        return Controls.drag(controls, mouseX, mouseY);
    }

    public boolean release() {
        return Controls.release(controls);
    }

    public boolean key(int keyCode, int modifiers) {
        if (Controls.key(controls, keyCode, modifiers)) return true;
        return false;
    }

    public boolean typed(char character) {
        return Controls.typed(controls, character);
    }

    /** The wheel scrolls an open list first, then the body when the pointer is over the window. */
    public boolean scrolled(float mouseX, float mouseY, double amount) {
        if (!showing()) return false;
        // A list that is taller than the space it opened into scrolls itself, the way it does in
        // the reference; the body only takes the wheel when no list is under the pointer.
        if (Controls.scrolled(controls, mouseX, mouseY, amount)) return true;
        if (!inside(mouseX, mouseY)) return true;
        if (maxScroll > 0.0F) {
            scroll.wheel(amount);
            scroll.clamp(maxScroll);
        }
        return true;
    }

    /** A capturing control (a keybind waiting for a key) owns the next mouse click. */
    public boolean captureMouse(int button) {
        for (Control control : controls) {
            if (control instanceof Keybind bind && bind.captureMouse(button)) return true;
        }
        return false;
    }
}
