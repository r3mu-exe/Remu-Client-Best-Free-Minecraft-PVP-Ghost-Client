package dev.renderbridge.gui.sidebar;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

import dev.renderbridge.config.ConfigStore;
import dev.renderbridge.engine.DynamicLightingEngine;
import dev.renderbridge.gui.GuiText;
import dev.renderbridge.gui.GuiTheme;
import dev.renderbridge.gui.kit.Button;
import dev.renderbridge.gui.kit.Clip;
import dev.renderbridge.gui.kit.Colors;
import dev.renderbridge.gui.kit.Control;
import dev.renderbridge.gui.kit.Draw;
import dev.renderbridge.gui.kit.Icons;
import dev.renderbridge.gui.kit.Opacity;
import dev.renderbridge.gui.kit.PanelLayout;
import dev.renderbridge.gui.kit.Scroll;
import dev.renderbridge.gui.kit.TextInput;
import dev.renderbridge.gui.kit.Theme;
import dev.renderbridge.gui.kit.Transform;
import dev.renderbridge.gui.kit.Transition;
import dev.renderbridge.gui.kit.UiText;
import dev.renderbridge.util.ConfigCloud;
import net.minecraft.util.Util;

/**
 * The configs page: the client's saved setups, in the layout the reference GUI uses.
 *
 * <p>It replaced the configs <b>overlay</b> - a small centred card holding a name field, five
 * icon buttons, a list and a share-code field. The user asked for the reference's config screen by
 * screenshot: a header of named actions, a full-width list of config rows that carry their own
 * actions, and the config folder one click away. Every action the overlay had is still here:
 *
 * <ul>
 *   <li>the header (drawn in the content's top bar, the one strip no page writes into) holds the
 *       name field, {@code Create}, {@code Save} and {@code Folder}. {@code Create} writes the
 *       current settings under the typed name - a new config - and {@code Save} writes them into
 *       the one the field names. The reference has both; for a settings client the two writes are
 *       the same file write, so they share one implementation rather than inventing a difference
 *       the user would have to learn;</li>
 *   <li>a row is a config's name plus {@code Load}, {@code Export} and {@code Delete}.
 *       {@code Export} is the old share button applied to <b>that</b> file, so the code it puts in
 *       the strip below belongs to the config the row names instead of to whatever is loaded;</li>
 *   <li>the strip along the bottom keeps the code exchange: {@code Share} publishes the current
 *       settings and {@code Apply} takes a code - a local one from {@code Export}, or a published
 *       one from {@code Share}.</li>
 * </ul>
 *
 * <p>It is a <b>page</b>, not a modal: the sidebar's own {@code Configs} row selects it (that row
 * carries the pill while it is up) and every other nav row stays live, so the interface has one
 * way of moving between its screens. That is also why it has no close button - the row that opened
 * it is the way back.
 */
public final class ConfigsPage {
    // ---- the header, which is drawn in the content's top bar ---------------------------------
    private static final float HEADER_FIELD = 128.0F;
    private static final float HEADER_BUTTON = 42.0F;
    private static final float HEADER_GAP = 4.0F;
    private static final float HEADER_HEIGHT = 16.0F;

    // ---- the list -----------------------------------------------------------------------------
    private static final float ROW_HEIGHT = 26.0F;
    private static final float ROW_GAP = 4.0F;
    private static final float ROW_RADIUS = 6.0F;
    private static final float ROW_PADDING = 8.0F;
    private static final float NAME_SIZE = 8.0F;
    private static final float ACTION_WIDTH = 40.0F;
    private static final float ACTION_HEIGHT = 16.0F;
    private static final float ACTION_GAP = 4.0F;
    private static final float FADE_HEIGHT = 22.0F;
    /** The tick on the selected row, and the room it takes from the name. */
    private static final float MARK_SIZE = 8.0F;
    private static final float MARK_GAP = 3.0F;
    private static final float EMPTY_ICON = 16.0F;
    private static final float EMPTY_INSET = 14.0F;

    // ---- the code strip, pinned to the bottom of the page -------------------------------------
    private static final float FOOTER_HEIGHT = 16.0F;
    private static final float FOOTER_BUTTON = 42.0F;
    private static final float FOOTER_GAP = 4.0F;
    /** The air between the list's bottom edge and the code strip's divider. */
    private static final float FOOTER_SPACE = 6.0F;

    private static final int HOVER_MILLIS = 110;
    private static final int REVEAL_MILLIS = 200;
    private static final int STAGGER_MILLIS = 16;
    private static final int STAGGER_CAP = 10;
    /** How far a row slides as it arrives, in design units. Drawing only - never geometry. */
    private static final float REVEAL_SLIDE = 4.0F;
    private static final long FEEDBACK_MILLIS = 2200L;

    /**
     * The field's text, kept across the page being left and re-entered.
     *
     * <p>It is both the name a save writes and the name of the config the user is "on" - a row
     * click writes it here - which is what the old overlay did with its one name field.
     */
    private static String name = "";
    /** The code strip's own text: what {@code Share}/{@code Export} produced, or what was pasted. */
    private static String code = "";
    /** A code that has not reached the clipboard yet. Consumed on the render thread. */
    private static String pendingCopy;
    /** A published code's payload, fetched on a worker and applied on the render thread. */
    private static String pendingImport;
    private static boolean pendingImportReady;
    private static boolean pendingImportOk;
    /** One of two fixed encrypted labels, or {@code null}. Never a config name read from disk. */
    private static CharSequence feedback;
    private static boolean feedbackOk;
    private static long feedbackAt;

    /**
     * One config: its name and its three actions.
     *
     * <p>The buttons are controls of the page, so the kit's dispatch reaches them, but the row that
     * owns them draws them - which is what lets a row's own rectangle and the three plates inside
     * it be computed in one place.
     */
    private final class Row {
        private final String name;
        private final Button load;
        private final Button export;
        private final Button delete;
        private final Transition hover = new Transition(0.0F, HOVER_MILLIS);
        /** Born at 1.0: a row that was not built by an entrance is simply there. */
        private final Transition reveal = new Transition(1.0F, REVEAL_MILLIS);
        private float x;
        private float y;
        private float width;
        private float height;

        private Row(String name) {
            this.name = name;
            this.load = Button.ghost(0.0F, 0.0F, 0.0F, 0.0F, scale, GuiText.LOAD, () -> load(name));
            this.export = Button.ghost(0.0F, 0.0F, 0.0F, 0.0F, scale, GuiText.EXPORT, () -> export(name));
            this.delete = Button.ghost(0.0F, 0.0F, 0.0F, 0.0F, scale, GuiText.DELETE, () -> delete(name));
        }
    }

    private final List<Row> rows = new ArrayList<>();
    private final List<Control> controls = new ArrayList<>();
    /** The header's and the strip's controls, for the per-frame state pass. Never re-allocated. */
    private final Control[] chrome = new Control[7];
    /** A row's three controls, reused as the loop's scratch array. Never re-allocated. */
    private final Control[] rowControls = new Control[3];
    private final Scroll scroll = new Scroll(ROW_HEIGHT + ROW_GAP);
    private PanelLayout layout;
    private float scale = 1.0F;
    private float builtScale = -1.0F;
    private boolean up;
    private boolean interactive = true;
    private List<String> entries = List.of();

    private TextInput nameField;
    private TextInput codeField;
    private Button create;
    private Button save;
    private Button folder;
    private Button share;
    private Button apply;

    private float listX;
    private float listY;
    private float listWidth;
    private float listHeight;
    private float footerTop;
    private float maxScroll;

    // =================================================================================
    // State
    // =================================================================================

    /**
     * Shows or hides the page. This is the screen's own page switch, and the transition into it is
     * where the list is read from disk: a config may have appeared or gone since the page was last
     * up - written by another instance of the game, by the folder button, or by hand.
     */
    public void setPage(boolean up) {
        if (up == this.up) return;
        this.up = up;
        // A field left focused would keep the caret (and the keyboard) after the page is gone, and
        // a chip that was listening for a key must stop listening.
        Controls.dismiss(controls);
        if (up) {
            scroll.reset();
            refresh(true);
        }
    }

    public boolean isUp() {
        return up;
    }

    /**
     * Re-reads the folder while the page is already open - what clicking its own nav row again
     * does, for a config the user dropped in by hand or another instance of the game wrote.
     */
    public void reload() {
        if (!up) return;
        Controls.dismiss(controls);
        refresh(true);
    }

    /** True when the page has at least one config to show. */
    public boolean hasRows() {
        return !rows.isEmpty();
    }

    /**
     * Reads the folder and rebuilds the rows.
     *
     * <p>Animated only when the page is <b>entered</b>: a save that made one row appear is a change
     * the user is watching, and re-staggering the whole list under them would read as the page
     * reloading. A size change passes {@code false} for the module list's own reason - resizing
     * must not make a list flicker.
     */
    private void refresh(boolean animate) {
        List<String> found = new ArrayList<>();
        ConfigStore store = store();
        if (store != null) found.addAll(store.list());
        found.sort(String.CASE_INSENSITIVE_ORDER);
        entries = List.copyOf(found);
        buildRows(animate);
        collect();
    }

    /**
     * The rows this page shows.
     *
     * <p>Package-private so the geometry can be pinned without a config folder: the sort, the
     * scroll range and every rectangle derive from this list, so a test has to be able to hand it
     * one it knows.
     */
    void setEntries(List<String> entries) {
        this.entries = List.copyOf(entries);
        buildRows(false);
        collect();
    }

    private void buildRows(boolean animate) {
        rows.clear();
        int step = 0;
        for (String entry : entries) {
            Row row = new Row(entry);
            if (animate) {
                row.reveal.snap(0.0F);
                row.reveal.set(1.0F, Math.min(step, STAGGER_CAP) * STAGGER_MILLIS);
            }
            rows.add(row);
            step++;
        }
    }

    private void buildChrome() {
        nameField = new TextInput(0.0F, 0.0F, 0.0F, 0.0F, scale, GuiText.TYPE_NAME, 24,
            () -> name, value -> name = value);
        create = Button.ghost(0.0F, 0.0F, 0.0F, 0.0F, scale, GuiText.CREATE, this::saveCurrent);
        save = Button.ghost(0.0F, 0.0F, 0.0F, 0.0F, scale, GuiText.SAVE, this::saveCurrent);
        folder = Button.ghost(0.0F, 0.0F, 0.0F, 0.0F, scale, GuiText.FOLDER, this::openFolder);
        codeField = new TextInput(0.0F, 0.0F, 0.0F, 0.0F, scale, GuiText.CODE, 64,
            () -> code, value -> code = value);
        share = Button.ghost(0.0F, 0.0F, 0.0F, 0.0F, scale, GuiText.SHARE, this::share);
        apply = Button.ghost(0.0F, 0.0F, 0.0F, 0.0F, scale, GuiText.APPLY, this::apply);
        chrome[0] = nameField;
        chrome[1] = create;
        chrome[2] = save;
        chrome[3] = folder;
        chrome[4] = codeField;
        chrome[5] = share;
        chrome[6] = apply;
    }

    /** The page's whole control list: the header, every row's actions and the code strip. */
    private void collect() {
        controls.clear();
        for (Control control : chrome) {
            if (control != null) controls.add(control);
        }
        for (Row row : rows) {
            controls.add(row.load);
            controls.add(row.export);
            controls.add(row.delete);
        }
    }

    // =================================================================================
    // Geometry - one place, so drawing and hit testing can never disagree
    // =================================================================================

    /** The header group's width in design units, before scaling. */
    static float headerDesignWidth() {
        return HEADER_FIELD + 3.0F * (HEADER_BUTTON + HEADER_GAP);
    }

    /**
     * The header group's rectangle as {@code [x, y, width, height]}.
     *
     * <p>Static and pure over the layout, so the screen can ask where the actions are (it refits
     * the page's title to the room they leave) and a test can prove, at every UI scale, that they
     * stay inside the top bar and inside the content column. That is the search control's own
     * contract ({@code SearchControlTest}), and this header is the same kind of furniture: it lives
     * in the strip no page draws into, so it can never land on a row.
     */
    public static float[] headerRect(PanelLayout layout) {
        float field = layout.scaled(HEADER_FIELD);
        float button = layout.atLeastOne(HEADER_BUTTON);
        float gap = layout.scaled(HEADER_GAP);
        float width = field + 3.0F * button + 3.0F * gap;
        float height = layout.atLeastOne(HEADER_HEIGHT);
        return new float[] {
            layout.right() - layout.padding() - width,
            layout.y() + (layout.topBarHeight() - height) * 0.5F,
            width, height};
    }

    /** The list's own rectangle as {@code [x, y, width, height]}. */
    public float[] listBounds() {
        return new float[] {listX, listY, listWidth, listHeight};
    }

    /** The bounds of row {@code index} as {@code [x, y, width, height]}, or {@code null}. */
    public float[] rowBounds(int index) {
        if (layout == null || index < 0 || index >= rows.size()) return null;
        Row row = rows.get(index);
        return new float[] {row.x, row.y, row.width, row.height};
    }

    /**
     * The bounds of one of row {@code index}'s actions ({@code 0} = load, {@code 1} = export,
     * {@code 2} = delete), so a test can prove each plate stays inside the row it belongs to.
     */
    public float[] actionBounds(int index, int action) {
        if (layout == null || index < 0 || index >= rows.size()) return null;
        Row row = rows.get(index);
        Control control = switch (action) {
            case 0 -> row.load;
            case 1 -> row.export;
            case 2 -> row.delete;
            default -> null;
        };
        return control == null ? null
            : new float[] {control.x(), control.y(), control.width(), control.height()};
    }

    public void layout(PanelLayout layout) {
        if (layout == null) return;
        this.layout = layout;
        this.scale = layout.scale();
        if (Math.abs(builtScale - scale) > 0.0001F || chrome[0] == null) {
            builtScale = scale;
            buildChrome();
            // The row controls bake the scale in too, so they are rebuilt without the stagger:
            // this is not a new list, it is the same one at a new size.
            buildRows(false);
            collect();
        }
        position();
    }

    private void position() {
        float padding = layout.padding();
        float rowX = layout.rowX();
        float rowWidth = layout.rowWidth();
        float rowHeight = layout.atLeastOne(ROW_HEIGHT);
        float rowGap = layout.scaled(ROW_GAP);
        float actionWidth = layout.atLeastOne(ACTION_WIDTH);
        float actionHeight = layout.atLeastOne(ACTION_HEIGHT);
        float actionGap = layout.scaled(ACTION_GAP);
        float inner = layout.scaled(ROW_PADDING);

        // The header: the field, then the three actions, right-aligned inside the top bar.
        float[] header = headerRect(layout);
        float field = layout.scaled(HEADER_FIELD);
        float button = layout.atLeastOne(HEADER_BUTTON);
        nameField.setWidth(field);
        nameField.setHeight(header[3]);
        nameField.setX(header[0]);
        nameField.setY(header[1]);
        float actionX = header[0] + field + layout.scaled(HEADER_GAP);
        for (Button control : new Button[] {create, save, folder}) {
            control.setWidth(button);
            control.setHeight(header[3]);
            control.setX(actionX);
            control.setY(header[1]);
            actionX += button + layout.scaled(HEADER_GAP);
        }

        // The list, between the top bar and the code strip.
        footerTop = layout.bottom() - padding - layout.atLeastOne(FOOTER_HEIGHT);
        listX = rowX;
        listWidth = rowWidth;
        listY = layout.contentY() + padding;
        listHeight = Math.max(1.0F, footerTop - layout.scaled(FOOTER_SPACE) - listY);

        // The range the wheel can move: what does not fit, and never less than nothing.
        float span = rows.isEmpty() ? 0.0F : rows.size() * (rowHeight + rowGap) - rowGap;
        maxScroll = Math.max(0.0F, span - listHeight);
        scroll.clamp(maxScroll);
        float offset = scroll.value();

        for (int index = 0; index < rows.size(); index++) {
            Row row = rows.get(index);
            row.x = rowX;
            row.y = listY + index * (rowHeight + rowGap) - offset;
            row.width = rowWidth;
            row.height = rowHeight;
            float actionsRight = row.x + row.width - inner;
            row.delete.setWidth(actionWidth);
            row.delete.setHeight(actionHeight);
            row.delete.setX(actionsRight - actionWidth);
            row.export.setWidth(actionWidth);
            row.export.setHeight(actionHeight);
            row.export.setX(actionsRight - 2.0F * actionWidth - actionGap);
            row.load.setWidth(actionWidth);
            row.load.setHeight(actionHeight);
            row.load.setX(actionsRight - 3.0F * actionWidth - 2.0F * actionGap);
            float actionY = Math.round(row.y + (rowHeight - actionHeight) * 0.5F);
            row.load.setY(actionY);
            row.export.setY(actionY);
            row.delete.setY(actionY);
        }

        // The code strip: the field takes everything the two buttons leave.
        float stripButton = layout.atLeastOne(FOOTER_BUTTON);
        float stripHeight = layout.atLeastOne(FOOTER_HEIGHT);
        float stripGap = layout.scaled(FOOTER_GAP);
        float stripRight = rowX + rowWidth;
        apply.setWidth(stripButton);
        apply.setHeight(stripHeight);
        apply.setX(stripRight - stripButton);
        apply.setY(footerTop);
        share.setWidth(stripButton);
        share.setHeight(stripHeight);
        share.setX(stripRight - 2.0F * stripButton - stripGap);
        share.setY(footerTop);
        codeField.setX(rowX);
        codeField.setY(footerTop);
        codeField.setHeight(stripHeight);
        codeField.setWidth(Math.max(layout.scaled(40.0F),
            stripRight - 2.0F * stripButton - 2.0F * stripGap - rowX));
    }

    /** True while a row is at least partly inside the visible list. */
    private boolean within(Row row) {
        return row.y + row.height > listY - 1.0F && row.y < listY + listHeight + 1.0F;
    }

    /** True while the point is inside the list's own box (not its chrome). */
    private boolean inList(float mouseX, float mouseY) {
        return mouseX >= listX && mouseX <= listX + listWidth
            && mouseY >= listY && mouseY <= listY + listHeight;
    }

    /** The row under the point, or {@code -1}. The whole row is the target. */
    private int rowAt(float mouseX, float mouseY) {
        if (!inList(mouseX, mouseY)) return -1;
        for (int index = rows.size() - 1; index >= 0; index--) {
            Row row = rows.get(index);
            if (mouseX < row.x || mouseX > row.x + row.width) continue;
            if (mouseY < row.y || mouseY > row.y + row.height) continue;
            return index;
        }
        return -1;
    }

    /** True while the point is anywhere this page owns: its header, its list or its code strip. */
    public boolean inside(float mouseX, float mouseY) {
        if (layout == null) return false;
        float[] header = headerRect(layout);
        if (mouseX >= header[0] - 1.0F && mouseX <= header[0] + header[2] + 1.0F
            && mouseY >= layout.y() && mouseY <= layout.y() + layout.topBarHeight()) {
            return true;
        }
        return layout.inContent(mouseX, mouseY);
    }

    // =================================================================================
    // State the screen drives
    // =================================================================================

    public void setState(boolean interactive) {
        this.interactive = interactive;
        boolean ready = up && interactive;
        if (chrome[0] == null) return;
        for (Control control : chrome) {
            control.visible = up;
            control.active = ready;
        }
        for (Row row : rows) {
            // A row that has scrolled out of the viewport is not a target: its actions would
            // otherwise keep hit boxes outside the box they are drawn in.
            boolean shown = up && within(row);
            rowControls[0] = row.load;
            rowControls[1] = row.export;
            rowControls[2] = row.delete;
            for (Control control : rowControls) {
                control.visible = up;
                control.active = ready && shown;
            }
        }
    }

    // =================================================================================
    // Drawing
    // =================================================================================

    /** The list and the code strip. The header is drawn by the screen, in the top bar. */
    public void draw(float mouseX, float mouseY) {
        if (layout == null || !up) return;
        consumePending();
        float offset = scroll.value();
        Clip.with(listX, listY, listWidth, listHeight, () -> {
            for (Row row : rows) {
                float shown = row.reveal.value();
                if (shown <= 0.01F) continue;
                // Fade, not scale, and applied to the drawing: a list whose geometry depended on
                // the frame it was measured in is the bug the module grid's inline settings block
                // shipped, so the reveal never touches a hit box.
                Opacity.with(shown, () -> Transform.translated(0.0F,
                    layout.scaled(REVEAL_SLIDE) * (1.0F - shown),
                    () -> drawRow(row, mouseX, mouseY)));
            }
            if (rows.isEmpty()) drawEmptyState();
            drawFade(offset);
        });
        drawFooter(mouseX, mouseY);
    }

    /** The header actions, which live in the content's top bar. */
    public void drawHeader(float mouseX, float mouseY) {
        if (layout == null || !up) return;
        nameField.draw(mouseX, mouseY);
        create.draw(mouseX, mouseY);
        save.draw(mouseX, mouseY);
        folder.draw(mouseX, mouseY);
    }

    private void drawRow(Row row, float mouseX, float mouseY) {
        if (row.y + row.height < listY || row.y > listY + listHeight) return;
        boolean hovered = interactive && up
            && mouseX >= row.x && mouseX <= row.x + row.width
            && mouseY >= row.y && mouseY <= row.y + row.height;
        // A fast fade in and an instant snap out, exactly like the module rows and the nav:
        // 140 ms each way left a row lit for eight frames after the crosshair had left it.
        if (hovered) {
            row.hover.set(1.0F);
        } else if (row.hover.value() > 0.0F) {
            row.hover.snap(0.0F);
        }
        float hover = row.hover.value();

        boolean selected = row.name.equals(name);
        float radius = layout.scaled(ROW_RADIUS);
        Draw.rect(row.x, row.y, row.width, row.height, radius, Theme.ROW);
        if (selected) {
            // The config the field names carries "this is the one" the way a selected nav row
            // does, at the row wash's own heft: it is a selection, not a state the user switched
            // on, so it must not shout like an enabled module.
            Draw.rowWash(row.x, row.y, row.width, row.height, radius, GuiTheme.rowWashAlpha());
            Draw.outline(row.x, row.y, row.width, row.height, radius, 1.0F, Theme.accent(0.55F));
        } else if (hover > 0.01F) {
            Draw.rowWash(row.x, row.y, row.width, row.height, radius, GuiTheme.rowHoverAlpha(hover));
            Draw.outline(row.x, row.y, row.width, row.height, radius, 1.0F, Theme.accent(0.30F * hover));
        }

        float nameLeft = row.x + layout.scaled(ROW_PADDING);
        if (selected) {
            float mark = layout.atLeastOne(MARK_SIZE);
            float markY = row.y + (row.height - mark) * 0.5F;
            Draw.icon(Icons.CHECK, nameLeft, markY, mark, 0xFF000000 | Theme.ACCENT);
            nameLeft += mark + layout.scaled(MARK_GAP);
        }
        // The name, centred in the room the three actions leave - the reference centres it in the
        // row, and the actions are a fixed strip on the right.
        float nameRight = row.load.x() - layout.scaled(ACTION_GAP);
        float room = Math.max(layout.scaled(20.0F), nameRight - nameLeft);
        CharSequence shown = UiText.fit(row.name, room, layout.scaled(NAME_SIZE), true);
        UiText.drawCentered(shown, nameLeft + room * 0.5F, row.y + row.height * 0.5F,
            layout.scaled(NAME_SIZE),
            Colors.lerp(selected ? Theme.TEXT : Theme.MUTED_TEXT, Theme.TEXT, hover), true);

        row.load.draw(mouseX, mouseY);
        row.export.draw(mouseX, mouseY);
        row.delete.draw(mouseX, mouseY);
    }

    /**
     * The empty state: the config glyph over its label, centred in the box the rows would have
     * filled. A crossed-out list would be simpler and would read as a failed load.
     */
    private void drawEmptyState() {
        float icon = layout.atLeastOne(EMPTY_ICON);
        float centerX = listX + listWidth * 0.5F;
        float centerY = listY + listHeight * 0.5F;
        Draw.icon(Icons.CONFIGS, centerX - icon * 0.5F,
            centerY - icon * 0.5F - layout.scaled(EMPTY_INSET), icon,
            Colors.withAlpha(GuiTheme.iconOnSurface(), 0.20F));
        UiText.drawCentered(GuiText.NO_CONFIGS, centerX, centerY + layout.scaled(4.0F),
            layout.scaled(8.0F), Theme.MUTED, false);
    }

    private void drawFooter(float mouseX, float mouseY) {
        // The strip is separated from the list by the same neutral hairline the window divides its
        // own regions with - never a coloured bar, and never a scroll rail beside the list.
        Draw.rect(listX, footerTop - layout.scaled(FOOTER_SPACE), listWidth, 1.0F, 0.0F, Theme.HAIRLINE);
        codeField.draw(mouseX, mouseY);
        share.draw(mouseX, mouseY);
        apply.draw(mouseX, mouseY);
        drawFeedback();
    }

    /** The strip's own feedback: one fixed label, fading out, right-aligned against the buttons. */
    private void drawFeedback() {
        if (feedback == null) return;
        float age = (System.currentTimeMillis() - feedbackAt) / (float) FEEDBACK_MILLIS;
        if (age >= 1.0F) {
            feedback = null;
            return;
        }
        float size = layout.scaled(6.6F);
        int color = feedbackOk ? Theme.accent(1.0F) : 0xFF000000 | Theme.DANGER;
        UiText.drawRight(feedback, share.x() - layout.scaled(FOOTER_GAP),
            footerTop + layout.atLeastOne(FOOTER_HEIGHT) * 0.5F, size,
            Colors.withAlpha(color, Math.max(0.0F, 1.0F - age)), false);
    }

    private void drawFade(float offset) {
        float remaining = maxScroll - offset;
        if (remaining <= 0.0F) return;
        float height = Math.min(layout.scaled(FADE_HEIGHT), listHeight * 0.5F);
        if (height <= 0.5F) return;
        float t = Math.max(0.0F, Math.min(1.0F, remaining / height));
        Draw.gradient(listX, listY + listHeight - height, listWidth, height,
            layout.scaled(ROW_RADIUS), Colors.withAlpha(0xFF000000 | Theme.MAIN, 0.0F),
            Colors.withAlpha(0xFF000000 | Theme.MAIN, t));
    }

    // =================================================================================
    // Input
    // =================================================================================

    public boolean click(float mouseX, float mouseY, int button) {
        if (layout == null || !up || !inside(mouseX, mouseY)) return false;
        // An action plate comes first, wherever it is: the header, a row, or the strip.
        if (Controls.click(controls, mouseX, mouseY, button)) return true;
        if (button != 0) return true;
        int index = rowAt(mouseX, mouseY);
        if (index >= 0) {
            name = rows.get(index).name;
        }
        // Everything else is swallowed: a click on empty space in the content box must not reach
        // the window behind it and start dragging the panel.
        return true;
    }

    public boolean drag(float mouseX, float mouseY) {
        return up && Controls.drag(controls, mouseX, mouseY);
    }

    public boolean release() {
        return Controls.release(controls);
    }

    public boolean key(int keyCode, int modifiers) {
        return up && Controls.key(controls, keyCode, modifiers);
    }

    public boolean typed(char character) {
        return up && Controls.typed(controls, character);
    }

    /** True while one of this page's fields owns the keyboard. */
    public boolean capturesInput() {
        return up && Controls.focused(controls) != null;
    }

    public boolean mouseScrolled(float mouseX, float mouseY, double amount) {
        if (layout == null || !up || !inside(mouseX, mouseY)) return false;
        if (Controls.scrolled(controls, mouseX, mouseY, amount)) return true;
        if (inList(mouseX, mouseY) && maxScroll > 0.0F) {
            scroll.wheel(amount);
            scroll.clamp(maxScroll);
        }
        return true;
    }

    // =================================================================================
    // Actions
    // =================================================================================

    private static ConfigStore store() {
        try {
            return DynamicLightingEngine.INSTANCE.getConfigManager();
        } catch (Throwable t) {
            return null;
        }
    }

    private static void setFeedback(boolean ok) {
        feedbackOk = ok;
        feedbackAt = System.currentTimeMillis();
        feedback = ok ? GuiText.SAVED : GuiText.FAILED;
    }

    /** {@code Create} and {@code Save}: the current settings, written under the field's name. */
    private void saveCurrent() {
        ConfigStore store = store();
        String value = name.strip();
        if (store == null || value.isEmpty()) {
            setFeedback(false);
            return;
        }
        boolean ok = store.save(value);
        setFeedback(ok);
        if (ok) {
            name = value;
            refresh(false);
        } else {
        }
    }

    private void load(String value) {
        ConfigStore store = store();
        if (store == null) {
            setFeedback(false);
            return;
        }
        boolean ok = store.load(value);
        setFeedback(ok);
        if (ok) {
            name = value;
        } else {
        }
    }

    /** This row's stored config as a share code: the local half of the exchange, no network. */
    private void export(String value) {
        ConfigStore store = store();
        String encoded = store == null ? null : store.exportNamed(value);
        if (encoded == null) {
            setFeedback(false);
            return;
        }
        code = encoded;
        pendingCopy = encoded;
        name = value;
        setFeedback(true);
    }

    private void delete(String value) {
        ConfigStore store = store();
        if (store == null) {
            setFeedback(false);
            return;
        }
        boolean ok = store.delete(value);
        setFeedback(ok);
        if (ok) {
            // The field named a config that no longer exists; leaving its name there would offer
            // a row that is not in the list.
            if (value.equals(name)) name = "";
            refresh(false);
        } else {
        }
    }

    /**
     * Opens the config folder in the OS's file manager.
     *
     * <p>The game's own helper first - that is the path the rest of the client uses for links - and
     * then AWT's, so the button still does something on a build where the helper's member is not
     * reachable. Both are guarded: a file manager the OS refuses to launch must cost a feedback
     * line, never a frame.
     */
    private void openFolder() {
        ConfigStore store = store();
        if (store == null) {
            setFeedback(false);
            return;
        }
        File folder = store.folder().toFile();
        try {
            Util.getOperatingSystem().open(folder);
            setFeedback(true);
            return;
        } catch (Throwable ignored) {
        }
        try {
            if (java.awt.Desktop.isDesktopSupported()) {
                java.awt.Desktop.getDesktop().open(folder);
                setFeedback(true);
                return;
            }
        } catch (Throwable ignored) {
        }
        setFeedback(false);
    }

    /** Publishes the current settings and shows the code. This is the one action that uses the cloud. */
    private void share() {
        ConfigStore store = store();
        String exported = store == null ? null : store.export();
        if (exported == null) {
            setFeedback(false);
            return;
        }
        new Thread(() -> {
            try {
                String value = ConfigCloud.share(exported);
                code = value;
                pendingCopy = value;
                setFeedback(true);
            } catch (Throwable t) {
                setFeedback(false);
            }
        }, "sidebar-config-share").start();
    }

    /**
     * Takes a code: a local one from {@code Export} first, a published one otherwise.
     *
     * <p>A local code is the base64 of one config file, and {@link ConfigStore#importFrom} decodes
     * it here, on the render thread. A published code needs the cloud, so only the <b>fetch</b>
     * goes to a worker: {@code Share}'s codes are stored upper-case, while base64 is case
     * <i>sensitive</i>, so the two are asked for in their own spelling.
     */
    private void apply() {
        String raw = code.strip();
        if (raw.isEmpty()) return;
        ConfigStore store = store();
        if (store != null && store.importFrom(raw)) {
            setFeedback(true);
            return;
        }
        String published = raw.toUpperCase(java.util.Locale.ROOT);
        new Thread(() -> {
            try {
                pendingImport = ConfigCloud.fetch(published);
                pendingImportOk = true;
            } catch (Throwable t) {
                pendingImport = null;
                pendingImportOk = false;
            }
            pendingImportReady = true;
        }, "sidebar-config-apply").start();
    }

    /**
     * The work a worker may not do: the clipboard is the game's own, and applying a config enables
     * and disables modules, which belongs on the render thread. Runs once per frame, and allocates
     * nothing until there is something to collect.
     */
    private void consumePending() {
        String copy = pendingCopy;
        if (copy != null) {
            pendingCopy = null;
            try {
                if (DynamicLightingEngine.mc != null) {
                    DynamicLightingEngine.mc.keyboard.setClipboard(copy);
                }
            } catch (Throwable ignored) {
            }
        }
        if (!pendingImportReady) return;
        pendingImportReady = false;
        String json = pendingImport;
        pendingImport = null;
        if (!pendingImportOk) {
            setFeedback(false);
            return;
        }
        ConfigStore store = store();
        boolean ok = store != null && store.importFrom(json);
        setFeedback(ok);
    }
}
