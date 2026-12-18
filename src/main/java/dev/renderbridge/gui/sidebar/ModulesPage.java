package dev.renderbridge.gui.sidebar;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import dev.renderbridge.feature.Feature;
import dev.renderbridge.feature.client.GlowOverlayFeature;
import dev.renderbridge.gui.GuiSounds;
import dev.renderbridge.gui.GuiText;
import dev.renderbridge.gui.GuiTheme;
import dev.renderbridge.gui.kit.Clip;
import dev.renderbridge.gui.kit.Colors;
import dev.renderbridge.gui.kit.Control;
import dev.renderbridge.gui.kit.Draw;
import dev.renderbridge.gui.kit.HoverCue;
import dev.renderbridge.gui.kit.Opacity;
import dev.renderbridge.gui.kit.PanelLayout;
import dev.renderbridge.gui.kit.Scroll;
import dev.renderbridge.gui.kit.Theme;
import dev.renderbridge.gui.kit.Toggle;
import dev.renderbridge.gui.kit.Transform;
import dev.renderbridge.gui.kit.Transition;
import dev.renderbridge.gui.kit.UiText;
import dev.renderbridge.util.CharSequences;
import dev.renderbridge.util.KeyUtils;
import dev.renderbridge.util.ProtectedText;

/**
 * The module list: the reference's two-column grid of module rows.
 *
 * <p>A row is one line of identity and one line of keybind, with the module's switch on the
 * first line and a small {@code !} badge after its name. There is no settings gear: <b>right
 * clicking the row</b> opens its settings, which is also what the panels screen does, so the same
 * muscle memory works on both layouts, and the badge explains what the module does on hover.
 *
 * <p>Right clicking asks the screen to open {@link ModuleMenu}: the module's settings arrive in
 * a window of their own rather than expanding the row. That is a deliberate simplification of
 * the previous design, whose expansion had to grow the row's card, move every row below it and
 * keep its own geometry in step - and which was reported as "right clicking does not open the
 * settings". This page now knows nothing about settings at all: every row, whatever module it
 * holds, does the same thing when it is right clicked.
 *
 * <p>An enabled row takes the brand's orange → rose wash band at the heft the panels screen's
 * rows carry (both read it from {@link GuiTheme#washStart}), and a hovered row takes the same
 * band and accent ring at {@link GuiTheme#ROW_HOVER_STRENGTH}.
 *
 * <p>A rebuilt grid <b>arrives</b> rather than appearing: after a category switch or a new search
 * every row fades and slides in a few milliseconds after the row before it (see
 * {@link #buildRows(boolean)}). The stagger is applied to the <i>drawing</i> only - the grid's
 * geometry, and with it every hit box in it, is settled from the frame the category changes, which
 * is the rule the old inline settings block broke.
 */
public final class ModulesPage {
    //
    // One spacing pass, in design units, for the whole grid: a 34-unit row with a 5-unit gap
    // down a column and 8 units between the two columns. The rows used to be 40 tall with the
    // same 6-unit gap in both directions, which read as one uneven block - the vertical gap
    // between two rows of a column and the horizontal gap between the columns are not the same
    // distance, and giving them the same number made the grid look like it had been assembled
    // row by row. The padding is one value (10) shared by the grid, the title and the scrollbar
    // rail, so the first character of every row and the rail at the right edge agree.
    private static final float ROW_HEIGHT = 34.0F;
    private static final float ROW_GAP = 5.0F;
    private static final float COLUMN_GAP = 8.0F;
    private static final float ROW_RADIUS = 6.0F;
    private static final float ROW_PADDING = 10.0F;
    private static final float TITLE_SIZE = 8.5F;
    private static final float KEY_SIZE = 6.6F;
    /** Centre of the name line, measured from the row's top edge. */
    private static final float TITLE_CENTER = 11.5F;
    /** Centre of the keybind line. */
    private static final float KEY_CENTER = 24.0F;
    private static final float TOGGLE_WIDTH = 24.0F;
    private static final float TOGGLE_HEIGHT = 12.0F;
    /** The {@code !} badge after a module's name: hover it and the row explains itself. */
    private static final float INFO_SIZE = 9.0F;
    private static final float INFO_GAP = 4.0F;
    /** The glyph on the badge, as a fraction of the badge's own circle. */
    private static final float INFO_GLYPH = 0.74F;
    private static final float FADE_HEIGHT = 22.0F;
    /** How much of the accent an enabled row carries before recomposition. */
    private static final float ENABLED_WASH = 0.25F;
    /**
     * The hover's <b>enter</b> time. There is no exit at all - see {@link #hoverAmount}.
     *
     * <p>140 ms each way was the shipped number, and the user's report was about the way out:
     * "crosshair jaise hi hatata toh foran nahi hat ti hai kafi choppy lagti". A highlight that
     * eases away over eight frames after the pointer has left reads as lag, not as animation, so
     * the fade is kept for the entry only and the exit is a snap.
     */
    private static final int HOVER_MILLIS = 110;
    /** The description tooltip's own fade, and the gap it keeps from its badge. */
    private static final int TOOLTIP_MILLIS = 110;
    private static final float TOOLTIP_GAP = 5.0F;
    private static final float TOOLTIP_PADDING = 5.0F;
    private static final float TOOLTIP_LINE = 9.0F;
    private static final int TOOLTIP_LINES = 3;
    /** How long one row takes to arrive after the grid is rebuilt. */
    private static final int REVEAL_MILLIS = 200;
    /** The step between two rows of a rebuilt grid. */
    private static final int STAGGER_MILLIS = 16;
    /** The most steps a row may wait, so a long category does not keep its last row waiting. */
    private static final int STAGGER_CAP = 10;
    /** How far a row slides as it arrives, in design units. Drawing only - never geometry. */
    private static final float REVEAL_SLIDE = 4.0F;

    private static final class Row {
        private final Feature module;
        private final Toggle toggle;
        private final Transition hover = new Transition(0.0F, HOVER_MILLIS);
        private final Transition info = new Transition(0.0F, TOOLTIP_MILLIS);
        /**
         * 0 -> 1 while this row arrives in a rebuilt grid.
         *
         * <p>Born at 1.0, because a row that was not built by a rebuild is simply there: only
         * {@link #buildRows(boolean)} sends it from 0, and only for a category or a search.
         */
        private final Transition reveal = new Transition(1.0F, REVEAL_MILLIS);
        private CharSequence keyLabel;
        private int keyValue = Integer.MIN_VALUE;
        private float x;
        private float y;
        private int width;
        private int height;
        /** The {@code !} badge's own rectangle, as last drawn. */
        private float infoX;
        private float infoY;
        private float infoSize;

        private Row(Feature module, Toggle toggle) {
            this.module = module;
            this.toggle = toggle;
        }

        /**
         * What this module does, for the {@code !} badge's tooltip - or {@code null}.
         *
         * <p>Guarded like every other description entry point: a module without one must make
         * the badge silent, never throw inside the frame that is drawing the row (the null
         * description is what took the settings window down once).
         */
        private CharSequence description() {
            CharSequence text = module.getDescription();
            return ProtectedText.isBlankEncoded(text) ? null : text;
        }

        /** {@code Keybind: [Right Shift]} - rebuilt only when the module's key changes. */
        private CharSequence keyLabel() {
            int key = module.getKey();
            if (keyLabel == null || keyValue != key) {
                keyValue = key;
                CharSequence name = key == -1 ? GuiText.NONE : KeyUtils.getKey(key);
                if (name == null) name = GuiText.NONE;
                keyLabel = CharSequences.concat(GuiText.KEYBIND, ": [", name, "]");
            }
            return keyLabel;
        }
    }

    private final List<Row> rows = new ArrayList<>();
    private final List<Control> controls = new ArrayList<>();
    private final Scroll scroll = new Scroll(ROW_HEIGHT + ROW_GAP);
    /**
     * The row hover's cue edge.
     *
     * <p>A module row is drawn here rather than built out of the kit, so {@link Control#updateHover}
     * never saw it and a hovered row was silent - the module grid is the one place the pointer
     * spends most of its time in this layout.
     */
    private final HoverCue rowCue = new HoverCue();
    private PanelLayout layout;
    private float scale = 1.0F;
    private float builtScale = -1.0F;
    private List<Feature> modules = List.of();
    /** Asked to open a module's window. Set by the screen; never null. */
    private Consumer<Feature> opener = module -> { };
    private float maxScroll;
    /**
     * False while a modal covers this page: the list is then frozen, not merely inert.
     *
     * <p>A modal takes the input away from everything under it, but the pointer is still <i>on</i>
     * the screen - and the rows underneath were still being hover-tested against its raw position,
     * so a module row lit up behind the card that covers it. That is the "jab me module settings
     * menu kholra right click karke tab bhi pich wali gui pe animations kaam karri hai" report.
     */
    private boolean interactive = true;

    /**
     * Rebuilds the row list; the screen calls this when the category or the search changes.
     *
     * <p>Animated, because this is the one path on which the grid's contents change under the
     * user: a category switch is the "modules buttery smooth animation ke sath appear ho" the
     * stagger answers. A rebuild from a <i>size</i> change passes {@code false} - resizing must
     * not make the list flicker.
     */
    public void setModules(List<Feature> modules) {
        this.modules = List.copyOf(modules);
        buildRows(true);
    }

    /**
     * The callback that opens a module's settings window.
     *
     * <p>A callback rather than a flag here: this page must not know whether such a window
     * exists, which is exactly what keeps "right clicking a module opens something" true for
     * every module rather than for the ones this page happens to think have settings.
     */
    public void setModuleOpener(Consumer<Feature> opener) {
        this.opener = opener == null ? module -> { } : opener;
    }

    private void buildRows(boolean animate) {
        rows.clear();
        controls.clear();
        builtScale = scale;
        int step = 0;
        for (Feature module : modules) {
            Toggle toggle = new Toggle(0.0F, 0.0F, 0.0F, 0.0F, scale, module::isEnabled, value -> {
                if (module.isEnabled() != value) module.toggle();
                Profiles.save();
            });
            Row row = new Row(module, toggle);
            // Each row starts a little after the one drawn before it, in the order the grid is
            // laid out, so the two columns fill together and the grid reads as one movement. The
            // delay is capped: a category with thirty modules must not keep its last row waiting.
            if (animate) {
                row.reveal.snap(0.0F);
                row.reveal.set(1.0F, Math.min(step, STAGGER_CAP) * STAGGER_MILLIS);
            }
            rows.add(row);
            controls.add(toggle);
            step++;
        }
        scroll.reset();
    }

    // =================================================================================
    // Geometry - one place, so drawing and hit testing can never disagree
    // =================================================================================

    private int columnWidth() {
        return Math.max(1, (layout.rowWidth() - layout.atLeastOne(COLUMN_GAP)) / 2);
    }

    private int columnX(int index, int cardWidth) {
        return layout.rowX() + (index % 2) * (cardWidth + layout.atLeastOne(COLUMN_GAP));
    }

    public void layout(PanelLayout layout) {
        if (layout == null) return;
        this.layout = layout;
        this.scale = layout.scale();
        // Controls bake the scale into their own geometry, so a size change rebuilds them -
        // without the stagger: this is not a new grid, it is the same one at a new size.
        if (Math.abs(builtScale - scale) > 0.0001F) buildRows(false);

        int cardWidth = columnWidth();
        int gap = layout.atLeastOne(ROW_GAP);
        int rowHeight = layout.atLeastOne(ROW_HEIGHT);
        int padding = layout.scaled(ROW_PADDING);
        int toggleWidth = layout.atLeastOne(TOGGLE_WIDTH);
        int toggleHeight = layout.atLeastOne(TOGGLE_HEIGHT);

        maxScroll = Math.max(0.0F, rowsSpan(gap) - (layout.contentHeight() - 2.0F * layout.padding()));
        scroll.clamp(maxScroll);
        float scrollValue = scroll.value();

        float base = layout.contentY() + layout.padding() - scrollValue;
        float[] cursor = {base, base};
        for (int index = 0; index < rows.size(); index++) {
            Row row = rows.get(index);
            int column = index % 2;
            row.x = columnX(index, cardWidth);
            row.y = Math.round(cursor[column]);
            row.width = cardWidth;
            row.height = rowHeight;
            cursor[column] += rowHeight + gap;
            row.toggle.setWidth(toggleWidth);
            row.toggle.setHeight(toggleHeight);
            row.toggle.setX(Math.round(row.x + row.width - padding - toggleWidth));
            row.toggle.setY(Math.round(row.y + layout.scaled(TITLE_CENTER) - toggleHeight * 0.5F));
        }
    }

    /** How tall the two columns are together, including the list's own padding. */
    private float rowsSpan(int gap) {
        float[] column = {0.0F, 0.0F};
        for (int index = 0; index < rows.size(); index++) {
            column[index % 2] += rows.get(index).height + gap;
        }
        float tallest = Math.max(column[0], column[1]);
        return tallest <= 0.0F ? 0.0F : 2.0F * layout.padding() + tallest - gap;
    }

    /** True while a row is at least partly inside the visible list. */
    private boolean within(Row row) {
        float top = layout.contentY();
        float bottom = layout.contentY() + layout.contentHeight();
        return row.y + row.height > top && row.y < bottom;
    }

    /**
     * The bounds of row {@code index} as {@code [x, y, width, height]}, or {@code null}.
     *
     * <p>Public so a test can address every row the page draws without re-deriving the grid -
     * the coverage test has to be able to click each one.
     */
    public float[] rowBounds(int index) {
        if (layout == null || index < 0 || index >= rows.size()) return null;
        Row row = rows.get(index);
        return new float[] {row.x, row.y, row.width, row.height};
    }

    /** The row under the point, or {@code -1}. The whole row is the target. */
    private int rowAt(float mouseX, float mouseY) {
        if (layout == null || !layout.inContent(mouseX, mouseY)) return -1;
        for (int index = rows.size() - 1; index >= 0; index--) {
            Row row = rows.get(index);
            if (mouseX < row.x || mouseX > row.x + row.width) continue;
            if (mouseY < row.y || mouseY > row.y + row.height) continue;
            return index;
        }
        return -1;
    }

    public void setState(boolean interactive) {
        this.interactive = interactive;
        boolean ready = layout != null && interactive;
        // A frozen list forgets where the pointer was as well: the modal covering it owns the
        // pointer now, and the cue must not fire when the card closes with the cursor still on
        // the row underneath.
        if (!interactive) rowCue.reset();
        for (Row row : rows) {
            row.toggle.visible = true;
            row.toggle.active = ready && within(row);
        }
    }

    /**
     * How lit a row is under the pointer: a fast fade <b>in</b> and an instant snap out.
     *
     * <p>The exit is deliberately not animated. The shipped 140 ms fade meant a row stayed lit
     * for eight frames after the crosshair had left it - the user's "foran nahi hat ti hai kafi
     * choppy lagti" - so leaving snaps to zero on the frame it happens and only the entry eases.
     */
    private float hoverAmount(Row row, boolean hovered) {
        if (hovered) {
            row.hover.set(1.0F);
        } else if (row.hover.value() > 0.0F) {
            row.hover.snap(0.0F);
        }
        return row.hover.value();
    }

    /** The same curve for the {@code !} badge's tooltip. */
    private static float tooltipAmount(Row row, boolean hovered) {
        if (hovered) {
            row.info.set(1.0F);
        } else if (row.info.value() > 0.0F) {
            row.info.snap(0.0F);
        }
        return row.info.value();
    }

    // ---- drawing ----------------------------------------------------------------------

    public void draw(float mouseX, float mouseY) {
        if (layout == null) return;
        // The row hover's own cue, from the page's single hit test: a row is the pointer's target
        // or it is not, and the cue plays on the frame the pointer arrives on one. Every row
        // offering itself here would clear the token again on the row after the hovered one and
        // replay the sound every frame - which is why this is fed once, from rowAt.
        int hoveredIndex = interactive ? rowAt(mouseX, mouseY) : -1;
        if (rowCue.update(hoveredIndex >= 0 ? rows.get(hoveredIndex) : null)) {
            GuiSounds.hover();
        }
        float scrollValue = scroll.value();
        Clip.with(layout.contentX(), layout.contentY(), layout.contentWidth(), layout.contentHeight(), () -> {
            for (Row row : rows) drawRow(row, mouseX, mouseY);
            drawFade(scrollValue);
        });
    }

    /**
     * Draws a row: the reveal's fade and slide, then the row itself.
     *
     * <p>The reveal is wrapped around the whole row - its wash, its texts and its switch - so a
     * rebuilt grid arrives as rows and not as a flicker of controls, and the transition is asked
     * for here rather than in {@code layout()}: geometry must never depend on the frame it was
     * measured in.
     */
    private void drawRow(Row row, float mouseX, float mouseY) {
        float reveal = row.reveal.value();
        if (reveal <= 0.01F) return;
        Opacity.with(reveal, () -> Transform.translated(0.0F,
            layout.scaled(REVEAL_SLIDE) * (1.0F - reveal),
            () -> drawRowContent(row, mouseX, mouseY)));
    }

    private void drawRowContent(Row row, float mouseX, float mouseY) {
        float x = row.x;
        float y = row.y;
        int width = row.width;
        int height = row.height;
        float radius = layout.scaled(Math.min(ROW_RADIUS,
            dev.renderbridge.gui.SidebarSettingsScreen.configuredRadius()));
        if (y + height < layout.contentY() || y > layout.contentY() + layout.contentHeight()) return;

        boolean enabled = row.module.isEnabled();
        // Frozen while a modal is up: the pointer is over the modal, not over this row.
        boolean hovered = interactive
            && mouseX >= x && mouseX <= x + width && mouseY >= y && mouseY <= y + height;
        float hover = hoverAmount(row, hovered);

        Draw.rect(x, y, width, height, radius, Theme.ROW);
        if (enabled) {
            // The wash band of the brand ramp, at the heft the panels screen's enabled rows
            // carry: the two screens must never disagree about what "this module is on" is.
            Draw.rowWash(x, y, width, height, radius, accentWash(ENABLED_WASH + 0.06F * hover));
            Draw.outline(x, y, width, height, radius, 1.0F, Theme.accent(0.32F + 0.22F * hover));
        } else if (hover > 0.01F) {
            // The same band and the same accent ring the nav rows and the enabled rows use, at
            // the lighter heft GuiTheme.ROW_HOVER_STRENGTH holds. The flat neutral plate this
            // replaced was the "hover ki animation bohot gandi hai" complaint: on both palettes
            // it was a grey box that belonged to neither state around it.
            Draw.rowWash(x, y, width, height, radius, GuiTheme.rowHoverAlpha(hover));
            Draw.outline(x, y, width, height, radius, 1.0F, Theme.accent(0.30F * hover));
        }

        float padding = layout.scaled(ROW_PADDING);
        float textX = x + padding;
        float centerY = y + layout.scaled(TITLE_CENTER);
        float titleSize = layout.scaled(TITLE_SIZE);
        float info = layout.atLeastOne(INFO_SIZE);
        float reserved = padding + layout.atLeastOne(TOGGLE_WIDTH) + layout.scaled(INFO_GAP) + info;
        float titleWidth = Math.max(layout.scaled(20.0F), width - padding - reserved);
        CharSequence title = UiText.fit(row.module.getName(), titleWidth, titleSize, true);
        UiText.drawCenteredY(title, textX, centerY, titleSize,
            Colors.lerp(enabled ? Theme.TEXT : Theme.MUTED_TEXT, Theme.TEXT, hover), true);
        // The `!` badge after the name: hover it and the row says what the module does. It used
        // to be the kit's `(i)` glyph drawn with no behaviour at all - an icon that does nothing
        // when the pointer is on it, which is the one thing an affordance may not be.
        float infoX = Math.min(textX + UiText.widthBold(title, titleSize) + layout.scaled(INFO_GAP),
            x + width - padding - layout.atLeastOne(TOGGLE_WIDTH) - layout.scaled(INFO_GAP) - info);
        row.infoX = infoX;
        row.infoY = centerY - info * 0.5F;
        row.infoSize = info;
        // The description is only read when the pointer is actually on the badge: it is an
        // encrypted run, and asking for it per row per frame is exactly the kind of per-frame
        // decode this interface is written to avoid.
        boolean infoHovered = interactive
            && mouseX >= infoX - 1.0F && mouseX <= infoX + info + 1.0F
            && mouseY >= row.infoY - 1.0F && mouseY <= row.infoY + info + 1.0F
            && row.description() != null;
        float infoLit = tooltipAmount(row, infoHovered);
        // A filled circle with the glyph centred on its <b>ink</b>: a bare `!` reads as
        // punctuation in the middle of a line of text, so the badge gives it its own shape - and
        // the shape is what the pointer is tested against, like every other control here.
        Draw.circle(infoX + info * 0.5F, row.infoY + info * 0.5F, info * 0.5F,
            Colors.lerp(Theme.CONTROL, Theme.accent(1.0F), infoLit));
        UiText.drawGlyphCentered("!", infoX + info * 0.5F, row.infoY + info * 0.5F, info * INFO_GLYPH,
            Colors.lerp(Theme.DIM, 0xFF000000 | Theme.ON_ACCENT, infoLit), false);
        UiText.drawCenteredY(
            UiText.fit(row.keyLabel(), width - 2.0F * padding, layout.scaled(KEY_SIZE)),
            textX, y + layout.scaled(KEY_CENTER), layout.scaled(KEY_SIZE), Theme.MUTED, false);

        row.toggle.draw(mouseX, mouseY);
    }

    /** The row wash's coverage, recomposited from the pre-rewrite two-pass stack. */
    private static float accentWash(float strength) {
        return GuiTheme.recompose(strength, GuiTheme.WASH_PASSES);
    }

    /**
     * The description of a hovered {@code !} badge, drawn <b>over</b> the list.
     *
     * <p>The screen calls this outside its content clip, the way the reference draws a popup at
     * the screen level: a tooltip cut off by the box it explains is worse than no tooltip. Only
     * one row is ever hovered, so at most one card is drawn, and a row that has scrolled out of
     * the viewport cannot keep one alive.
     */
    public void drawLayer(float mouseX, float mouseY) {
        if (layout == null || !interactive) return;
        for (Row row : rows) {
            float amount = row.info.value();
            if (amount <= 0.01F || !within(row)) continue;
            CharSequence text = row.description();
            if (text == null) continue;
            drawTooltip(row, text, amount);
        }
    }

    private void drawTooltip(Row row, CharSequence text, float amount) {
        float tooltipScale = GlowOverlayFeature.hoverDescriptionScale();
        float textSize = layout.scaled(6.5F) * tooltipScale;
        float padding = layout.scaled(TOOLTIP_PADDING) * tooltipScale;
        float lineHeight = layout.scaled(TOOLTIP_LINE) * tooltipScale;
        float available = Math.max(layout.scaled(40.0F), layout.contentWidth() - 2.0F * padding - 8.0F);
        List<CharSequence> lines = UiText.wrap(text, available, textSize, TOOLTIP_LINES);
        if (lines.isEmpty()) return;
        float widest = 0.0F;
        for (CharSequence line : lines) widest = Math.max(widest, UiText.width(line, textSize));
        float boxWidth = widest + 2.0F * padding;
        float verticalPadding = layout.scaled(2.5F) * tooltipScale;
        float boxHeight = lines.size() * lineHeight + 2.0F * verticalPadding;
        float anchorX = row.infoX + row.infoSize * 0.5F;
        // Above the badge, or under it when there is no room between the row and the top bar.
        float above = row.infoY - layout.scaled(TOOLTIP_GAP) - boxHeight;
        float below = row.infoY + row.infoSize + layout.scaled(TOOLTIP_GAP);
        float wanted = above >= layout.contentY() ? above : below;
        float tooltipY = Math.min(wanted, layout.contentY() + layout.contentHeight() - boxHeight);
        float tooltipX = Math.max(Math.min(anchorX - boxWidth * 0.5F,
            layout.right() - layout.padding() - boxWidth), layout.contentX() + layout.padding());

        Transform.translated(0.0F, layout.scaled(3.0F) * (1.0F - amount), () -> Opacity.with(amount, () -> {
            Draw.bordered(tooltipX, tooltipY, boxWidth, boxHeight, layout.scaled(4.0F),
                Theme.POPUP, Theme.POPUP_BORDER);
            for (int i = 0; i < lines.size(); i++) {
                UiText.drawCenteredY(lines.get(i), tooltipX + padding,
                    tooltipY + verticalPadding + lineHeight * (i + 0.5F), textSize, Theme.TEXT, false);
            }
        }));
    }

    private void drawFade(float scrollValue) {
        float height = Math.min(layout.scaled(FADE_HEIGHT), layout.contentHeight());
        float remaining = maxScroll - scrollValue;
        if (remaining <= 0.0F || height <= 0.0F) return;
        float t = Math.max(0.0F, Math.min(1.0F, remaining / height));
        Draw.gradient(layout.contentX(), layout.contentY() + layout.contentHeight() - height,
            layout.contentWidth(), height, layout.scaled(ROW_RADIUS),
            Colors.withAlpha(0xFF000000 | Theme.MAIN, 0.0F), Colors.withAlpha(0xFF000000 | Theme.MAIN, t));
    }

    //
    // There is no scroll rail. The page used to paint one on every list - a hairline track with a
    // row-wash thumb - and the user read that vertical bar down the right of the grid as a stray
    // "line" in the interface ("scroll wala indicator wali line hata"). The reference GUI this
    // page is ported from has no rail either: it signals a scrolled list with a gradient at the
    // bottom edge, which is what {@link #drawFade} does here.
    //

    // ---- input ------------------------------------------------------------------------

    /**
     * A click on the list.
     *
     * <p>Left click anywhere on a row toggles the module (the switch itself is a control and
     * gets the click first); <b>right click anywhere on a row asks for that module's window</b>
     * - the same branch for every row, with nothing asked about the module in between.
     */
    public boolean click(float mouseX, float mouseY, int button) {
        if (layout == null) return false;
        int index = rowAt(mouseX, mouseY);
        if (index < 0) return false;
        Row row = rows.get(index);
        if (button == 1) {
            // Opening a module's window is a click, and the row's own switch - when it is the
            // thing under the pointer - cues itself through Controls, so neither path can cue
            // twice.
            opener.accept(row.module);
            GuiSounds.click();
            return true;
        }
        if (button != 0) return true;
        if (Controls.click(controls, mouseX, mouseY, button)) return true;
        row.module.toggle();
        GuiSounds.toggle(row.module.isEnabled());
        Profiles.save();
        return true;
    }

    public boolean drag(float mouseX, float mouseY) {
        return Controls.drag(controls, mouseX, mouseY);
    }

    public boolean release() {
        return Controls.release(controls);
    }

    public boolean mouseScrolled(float mouseX, float mouseY, double amount) {
        if (layout == null) return false;
        if (!layout.inContent(mouseX, mouseY) || maxScroll <= 0.0F) return false;
        scroll.wheel(amount);
        scroll.clamp(maxScroll);
        return true;
    }

    /** True when the page has at least one row to show. */
    public boolean hasRows() {
        return !rows.isEmpty();
    }

    /**
     * The fallback text when a search matched nothing, or a category holds no visible module.
     *
     * <p>Two labels rather than one: "no results" is the search telling the user the query was
     * wrong, while an empty category is a statement about the category's modules being hidden -
     * the same sentence for both reads as a bug whichever way it is phrased.
     */
    public static CharSequence emptyLabel(boolean searching) {
        return searching ? GuiText.NO_RESULTS : GuiText.NO_MODULES;
    }

    /**
     * The centre of the empty state: the middle of the list's own box, on the grid's own
     * padding, so the illustration and the label sit inside the space the rows would have
     * filled rather than hanging off the top bar.
     */
    public float[] emptyCenter() {
        if (layout == null) return new float[] {0.0F, 0.0F};
        return new float[] {
            layout.contentX() + layout.contentWidth() * 0.5F,
            layout.contentY() + layout.contentHeight() * 0.5F};
    }

    /** The layout this page is currently using (the shell's, but the empty state reads it). */
    PanelLayout panel() {
        return layout;
    }
}
