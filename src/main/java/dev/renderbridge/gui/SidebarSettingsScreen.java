package dev.renderbridge.gui;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import dev.renderbridge.compat.CompatFacade;
import dev.renderbridge.compat.ModLogger;
import dev.renderbridge.compat.GleamCompat;
import dev.renderbridge.config.ConfigStore;
import dev.renderbridge.engine.DynamicLightingEngine;
import dev.renderbridge.feature.Feature;
import dev.renderbridge.feature.FeatureCategory;
import dev.renderbridge.feature.client.GlowOverlayFeature;
import dev.renderbridge.feature.client.GlowOptionsFeature;
import dev.renderbridge.feature.client.VeilHushFeature;
import dev.renderbridge.gui.kit.Clip;
import dev.renderbridge.gui.kit.Colors;
import dev.renderbridge.gui.kit.Control;
import dev.renderbridge.gui.kit.Draw;
import dev.renderbridge.gui.kit.HoverCue;
import dev.renderbridge.gui.kit.Icons;
import dev.renderbridge.gui.kit.Opacity;
import dev.renderbridge.gui.kit.PanelLayout;
import dev.renderbridge.gui.kit.Theme;
import dev.renderbridge.gui.kit.Transform;
import dev.renderbridge.gui.kit.Transition;
import dev.renderbridge.gui.kit.UiScale;
import dev.renderbridge.gui.kit.UiText;
import dev.renderbridge.gui.search.SearchQueryModel;
import dev.renderbridge.gui.sidebar.ConfigsPage;
import dev.renderbridge.gui.sidebar.ModuleMenu;
import dev.renderbridge.gui.sidebar.ModulesPage;
import dev.renderbridge.gui.sidebar.ProfileCard;
import dev.renderbridge.gui.sidebar.SettingsMenu;
import dev.renderbridge.render.nanovg.Renderer;
import dev.renderbridge.render.nanovg.FrameManager;
import dev.renderbridge.util.KeyUtils;
import dev.renderbridge.util.ProtectedText;
import dev.renderbridge.util.VeilHush;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.CharInput;
import net.minecraft.client.input.KeyInput;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

/**
 * The sidebar interface: categories down the left, the module list on the right.
 *
 * <p>This screen is a port of adin's click-GUI onto Remu's own NanoVG renderer. The shell,
 * the geometry ({@link PanelLayout}: a 500x360 design clamped to the screen), the row and
 * overlay metrics, the easings and every animation come from that source; the palette
 * ({@link Theme}) is Remu's website, and the content is Remu's modules, settings, configs
 * and search.
 *
 * <p>Design units are vanilla GUI pixels, so the interface keeps a fixed density on every
 * resolution and monitor: one extra scale of {@code scaleFactor / (canvas unit)} is applied
 * before drawing, and the mouse is converted the same way. Size comes from the {@code UI
 * Scale} setting instead (100 %-200 %, or "Fit", which fills the screen), which is also why
 * the window no longer shrinks on a large display the way a fixed pixel-size cap made it.
 */
public final class SidebarSettingsScreen extends Screen implements ClientGuiScreen {
    // ---- Shell geometry, in design units (adin's PanelLayout / Sidebar / TabButton) ----
    //
    // The sidebar is a full-height column - the brand block at the top of it, then the MODULES
    // group, the GENERAL group and the profile card - so these have to add up inside the design
    // panel's 358 units. SidebarNavLayoutTest pins the stack *and* its leftover; the numbers below
    // leave >= 23 design units above the card at 100 %, which is deliberate: the brand block is the
    // biggest thing in the column and the one the user asked to see, so it takes the room the rows
    // do not need - but the rows' own air is never paid for out of that margin.
    /**
     * A nav row: 18 units of pill on a 22-unit stride, so two rows keep 4 units of air.
     *
     * <p>The stride has been 20, 24 and 25, and every move was a report. 20 was one crammed block
     * ("bohot chipke we hai apas me"); 25 - the pass before this one - was the other extreme, a
     * column with more air than list, which is this pass's "catagories me kafi zyada gap hai".
     * 22 is not a guess: it is the reference's own gulf, a 26-unit pitch over its 22-unit button,
     * i.e. 4 units of air. {@code SidebarNavLayoutTest} pins the leftover: the row stack still
     * clears the profile card by >= 15 units at every UI scale.
     */
    private static final float NAV_HEIGHT = 18.0F;
    /**
     * One row's pitch: 18 units of pill and 3 units of air.
     *
     * <p>It is not a free number - {@code SidebarMotionTest} pins the air into a 2..5 unit band,
     * so neither the cramped column nor the airy one can come back by accident. 22 was the last
     * report's answer and this pass took it to 21: "gap thoda bilkul thoda sa or kaam karo".
     */
    private static final float NAV_STRIDE = 21.0F;
    /**
     * Air between the two groups, above the second one's label.
     *
     * <p>The groups were separated by a label band alone, so {@code Client} and {@code GENERAL}
     * were one row's gap apart and the column read as a single list that happened to have two
     * captions in it. This is the <b>visible</b> break between "the categories" and "the
     * client's own pages", and it is the row the tab bar of the reference has and the port
     * never did.
     */
    private static final float NAV_GROUP_GAP = 5.0F;
    //
    // The hovered row's wash heft lives in GuiTheme.ROW_HOVER_STRENGTH, shared with the module
    // rows: a hovered category and a hovered module have to be the same colour, or the two
    // halves of one window read as two designs.
    //
    /** How long a row takes to light up under the pointer. Leaving is a snap - see {@link #hoverAmount}. */
    private static final int NAV_HOVER_MILLIS = 110;
    private static final float NAV_RADIUS = 6.0F;
    private static final float NAV_ICON = 12.0F;
    private static final float NAV_LABEL = 8.5F;
    private static final float NAV_INSET = 5.0F;
    /** Height of a group label ({@code CATEGORIES} / {@code GENERAL}). */
    private static final float NAV_SECTION_HEIGHT = 11.0F;
    private static final float NAV_SECTION_SIZE = 6.6F;
    /**
     * Where the group label sits inside its own band, as a fraction of the band above the row.
     *
     * <p>0.5 (dead centre) is what the label used to be, and it left the caption's own glyphs
     * two units off the first row's pill - the cramped look of "Categories" sitting on top of
     * "Combat". Pushing the caption up inside the band spends no layout height and gives the
     * gap the user asked for where it is actually read: under the label, toward its rows.
     */
    private static final float NAV_SECTION_LIFT = 0.78F;
    /** Where a row's label starts: the icon ends at 18, so this leaves it 5 units of air. */
    private static final float NAV_TEXT_INSET = 23.0F;
    /**
     * Height of the brand block: the client's logo with its wordmark beside it, <b>and the air
     * under it</b> before the first group caption.
     *
     * <p>It is the largest single element of the sidebar on purpose - the user asked for a big
     * mark at the top of the column - and the nav stack's budget test is what keeps it from
     * taking room the rows need. The version line that used to sit under the wordmark is gone:
     * the wordmark says which client this is, and "Remu Client v1.2.1" is a build number on a
     * product's own menu.
     *
     * <p>It went 38 -> 46 for the air, not for the mark: at 38 the {@code MODULES} caption sat
     * about eleven units under the wordmark's ink and read as part of the brand block ("remu
     * client jo likha uske bohot paas hai modules se"). Both halves of the fix are here - the
     * mark itself moves down ({@link #BRAND_TOP}) <i>and</i> the caption band starts lower. 46 ->
     * 48 is the follow-up that asked for the whole list, not the mark, to come down a touch:
     * "jo part mene 2nd screenshot me blue color se outline kiya sirf usse vertically thoda niche
     * karo" - that outline covers the {@code MODULES} caption and the six category rows, so the
     * room comes from this reserve and the mark stays where it is.
     */
    private static final float BRAND_HEIGHT = 48.0F;
    /**
     * How far the brand block's mark sits below the window's top edge.
     *
     * <p>8 -> 13 with the caption's own offset: the user asked for the block "thoda sa vertically
     * niche" and for the air between the wordmark and {@code MODULES}, and moving the mark without
     * moving the caption would have squeezed the two together again.
     */
    private static final float BRAND_TOP = 13.0F;
    private static final int PILL_MILLIS = 210;
    private static final float PILL_STRETCH = 0.16F;
    private static final float BRAND_SIZE = 12.0F;
    private static final float LOGO_SIZE = 24.0F;
    private static final float LOGO_RADIUS = 7.0F;
    /**
     * The mark's gap to the wordmark, measured to the mark's <b>ink</b>: the art is a tall glyph
     * inside a square canvas, so ~19 % of the box on each side is empty and the box's own padding
     * is what the eye already reads as a gap.
     */
    private static final float BRAND_GAP = 2.0F;
    /**
     * How far the brand block is nudged forward (to the right) from the sidebar's own inset.
     *
     * <p>The user asked for it by name: "remu client jo likha hai and logo laga hai usko thoda
     * horizontally agay kar thoda". The mark and the wordmark move together - the wordmark's pen
     * starts at the mark's right edge - so the block stays one object and only its place in the
     * column changes.
     */
    private static final float BRAND_OFFSET = 7.0F;
    /**
     * The brand mark: the store's own logo. It is drawn once, on the sidebar's top block, with
     * nothing behind it - the watermark that used to repeat it behind the module list is gone.
     */
    private static final String BRAND_IMAGE = "assets/renderbridge/textures/gui/modern/mark.png";
    private static final float HEADER_SIZE = 10.0F;
    /**
     * Height of the gap the module list keeps above its first row for the empty-state label.
     *
     * <p>There is deliberately no header band inside the content area: the rows start at the
     * top of it, so a band there would draw the title and the search field straight over the
     * first rows. The title and the search box live in the top bar instead.
     */
    private static final float EMPTY_INSET = 10.0F;
    /** The empty state's glyph: the selected category's own icon, faded. */
    private static final float EMPTY_ICON = 20.0F;
    /**
     * The search control: one shape in the top bar that is a button when it is closed and a
     * field when it is open.
     *
     * <p>It never leaves the top bar. The design before this one dropped a floating box under
     * the button, <i>over</i> the first row of the list - which is the "search bar looks
     * unprofessional" report: two rectangles that appeared to belong to different controls, one
     * of them covering the content. Here the button's own rectangle grows into the field
     * ({@link #searchOpen}), the icon slides from the middle to its left inset, the placeholder
     * and the caret fade in behind it, and the title beside it is refitted to the room that is
     * left. The top bar is the only strip of the window no page draws into, so the field cannot
     * cover a module row at any point of the animation.
     */
    private static final float SEARCH_BUTTON = 18.0F;
    private static final float SEARCH_ICON = 10.0F;
    /** The field's full width, clamped to the content box so a small window shrinks it. */
    private static final float SEARCH_WIDTH = 176.0F;
    /** The field's height, and the gap it keeps from the top bar's own edges. */
    private static final float SEARCH_FIELD_HEIGHT = 15.0F;
    private static final float SEARCH_INSET = 5.0F;
    /** Where the query starts, measured from the field's left edge. */
    private static final float SEARCH_TEXT_INSET = 16.0F;
    /** The clear (x) affordance inside the open field, and the gap before it. */
    private static final float SEARCH_CLEAR = 10.0F;
    private static final float SEARCH_CLEAR_GAP = 4.0F;
    /** How long the button takes to morph into the field, and back. */
    private static final int SEARCH_MILLIS = 170;
    private static final float SMALL_TEXT = 7.0F;
    private static final float SCRIM_ALPHA = 0.62F;
    /** The scrim's ceiling, reached when the window is at its most transparent. */
    private static final float SCRIM_MAX = 0.88F;

    // ---- Cross-screen state: survives switching between the two interfaces ----
    private static final SearchQueryModel searchModel = new SearchQueryModel();
    private static FeatureCategory selectedCategory = FeatureCategory.ATTACK;
    private static int dragOffsetX;
    private static int dragOffsetY;
    private static boolean offsetLoaded;
    private static SidebarSettingsScreen active;

    /**
     * The window's own entrance and exit, 0 (off screen) to 1 (open).
     *
     * <p>It starts at 0 and is sent to 1 by the constructor, which is the whole open animation:
     * the field used to be initialised at 1.0 and only ever <i>lowered</i> by {@link #close()},
     * so the interface appeared in one frame and only the exit animated ("aik buttery smooth gui
     * open and close hone ki bhi animation add kar"). 240 ms out of {@code EASE_OUT_EXPO} is the
     * long, soft settle - the curve is fast off the mark and then keeps landing - and the exit is
     * a shorter {@code EASE_IN_CUBIC}, so dismissing the window does not feel sluggish.
     */
    private final Transition panelReveal = new Transition(1.0F, 240, 180,
        Transition.Easing.EASE_OUT_EXPO, Transition.Easing.EASE_IN_CUBIC);
    /**
     * How far below its resting place the window starts, in design units.
     *
     * <p>Handed to {@code Transform.popIn}, which applies it to the drawing only: the window
     * rises into place as it opens and sinks back as it closes, at the same rate as its fade.
     */
    private static final float OPEN_RISE = 10.0F;
    /** How much smaller than life the window is at the start of its entrance (and the end of its exit). */
    private static final float OPEN_ZOOM = 0.95F;
    /**
     * 0 = the top bar holds the search button, 1 = it holds the field.
     *
     * <p>The button grows into the field instead of the field appearing under it, which is what
     * keeps the top bar from ever covering the module rows: the old floating box dropped on top
     * of the first row of the list and read as a stray white bar over the interface.
     */
    private final Transition searchOpen = new Transition(0.0F, SEARCH_MILLIS, SEARCH_MILLIS,
        Transition.Easing.EASE_OUT_CUBIC, Transition.Easing.EASE_IN_CUBIC);
    private final Transition pillY = new Transition(0.0F, PILL_MILLIS, Transition.Easing.EASE_OUT_EXPO);
    private final Transition pillHeight = new Transition(0.0F, PILL_MILLIS, Transition.Easing.EASE_OUT_EXPO);
    /**
     * One "am I on the pill" cross-fade per nav row, the source's {@code TabButton.onPill}.
     *
     * <p>The pill's arrival is animated, but the label and icon used to snap to their on-pill
     * colours on the same frame, so the row the pill was arriving at changed colour early and
     * the ones it left changed late. 150 ms per row is what makes the two line up.
     */
    private final Transition[] navOnPill = new Transition[64];
    /**
     * One "am I hovered" transition per nav row. It rises in {@link #NAV_HOVER_MILLIS} and is
     * <b>snapped</b> down the frame the pointer leaves - see {@link #hoverAmount}.
     */
    private final Transition[] navHover = new Transition[64];
    /**
     * The hover cue's edges for the two targets this screen owns itself.
     *
     * <p>The category rows and the top bar's search control are the screen's own furniture, not
     * kit controls, so {@link Control#updateHover} never sees them - see {@link HoverCue}.
     */
    private final HoverCue navCue = new HoverCue();
    private final HoverCue searchCue = new HoverCue();
    /** The search control's hover token: it is one control, so one token is enough. */
    private static final Object SEARCH_CUE = new Object();
    private static final int NAV_ON_PILL_MILLIS = 150;
    private final ModulesPage modulesPage = new ModulesPage();
    private final ModuleMenu moduleMenu = new ModuleMenu();
    private final SettingsMenu settingsMenu = new SettingsMenu();
    private final ConfigsPage configsPage = new ConfigsPage();
    private final ProfileCard profileCard = new ProfileCard();
    private final List<Nav> navs = Nav.all();

    private PanelLayout layout;
    private boolean closing;
    private boolean draggingPanel;
    private float grabX;
    private float grabY;
    private Object builtKey;
    private Page page = Page.MODULES;
    private int hoveredNav = -1;
    private boolean pillPlaced;
    /** Where the settings menu was last opened from - its own nav row's edge. */
    private float gearX;
    private float gearY;

    public SidebarSettingsScreen() {
        super(Text.literal("Render Bridge"));
        searchModel.clear();
        searchModel.blur();
        active = this;
        // The screen is constructed per open (GuiScreenFactory.create), so the entrance animation
        // has to be started here: the transition is born at 1.0 and would otherwise draw the
        // finished window on the first frame. Snap to 0, then aim at 1 - that one set() is the
        // whole open animation, and close() is its mirror.
        if (animationsOff()) {
            panelReveal.snap(1.0F);
        } else {
            panelReveal.snap(0.0F);
            panelReveal.set(1.0F);
        }
        GuiSounds.open();
        // The list keeps the gesture, the shell owns the window: a right click on any row asks
        // for that module's settings and the screen opens them. Nothing on this path can
        // consult the module's settings, which is what makes the gesture work on every row.
        modulesPage.setModuleOpener(moduleMenu::open);
        GleamCompat.register(screen -> {
            if (screen == this) {
                renderNanoVG();
            }
        });
    }

    /** The two groups the sidebar's rows are split into, under their own labels. */
    public enum Group { MODULES, GENERAL }

    /** What clicking a nav row does: pick a category, or open one of the client's own pages. */
    public enum NavTarget { CATEGORY, SETTINGS, CONFIGS, SWAP }

    /**
     * Which page the content column is showing.
     *
     * <p>One switch, two pages: the module grid (the category rows and the search) and the configs
     * ({@link ConfigsPage}, selected by the {@code Configs} row). The configs used to be a modal
     * card over the grid, which meant two different ideas of "another screen" in one window, and
     * the user asked for the reference's config screen - a page with its own header actions and a
     * list of config rows - so the sidebar's own row selects it like any other page. The row that
     * opened it is the way back, which is also why there is no close button anywhere in it.
     */
    private enum Page { MODULES, CONFIGS }

    /**
     * A sidebar row.
     *
     * <p>{@code category} marks the rows that select a module category, which are the only rows
     * the sliding pill tracks; the GENERAL rows open the settings menu, the configs overlay, the
     * theme switch and the other layout. The split exists because the reference GUI has it and
     * because "which category am I in" and "open the configs" are different kinds of thing -
     * listing them as one column of eight is what made the old sidebar read as unfinished.
     */
    public record Nav(Group group, CharSequence label, String icon, FeatureCategory category, NavTarget target) {
        /** The category rows: the client's own modules first, then the five categories. */
        public static List<Nav> categories() {
            List<Nav> rows = new ArrayList<>();
            for (FeatureCategory category : FeatureCategory.values()) {
                if (category == FeatureCategory.INTERFACE) continue;
                if (category == FeatureCategory.ARCHIVE
                        && !dev.renderbridge.feature.client.GlowOverlayFeature.showOldModules.getValue()) continue;
                rows.add(new Nav(Group.MODULES, category.name, Icons.category(category).path(), category, NavTarget.CATEGORY));
            }
            // The client's own modules are a category like the others - the last one, not the
            // first: the user asked for "Client category sabse niche, categories ki end me, not in
            // GENERAL". It is still a CATEGORY row (it selects FeatureCategory.INTERFACE), so the
            // pill, the title and the module grid treat it like every other row; only its
            // position in the list changed, which is why the GENERAL group still starts at the
            // same index and the height budget is untouched.
            rows.add(new Nav(Group.MODULES, GuiText.CLIENT, Icons.CLIENT.path(),
                FeatureCategory.INTERFACE, NavTarget.CATEGORY));
            return rows;
        }

        /** The client's own pages, under the second group label. */
        public static List<Nav> general() {
            List<Nav> rows = new ArrayList<>();
            rows.add(new Nav(Group.GENERAL, GuiText.SETTINGS_LABEL, Icons.SETTINGS.path(), null, NavTarget.SETTINGS));
            rows.add(new Nav(Group.GENERAL, GuiText.CONFIGS, Icons.CONFIGS.path(), null, NavTarget.CONFIGS));
            rows.add(new Nav(Group.GENERAL, GuiText.SWAP_GUI, Icons.SWAP.path(), null, NavTarget.SWAP));
            return rows;
        }

        /** Every row, in drawing order. */
        public static List<Nav> all() {
            List<Nav> rows = new ArrayList<>(categories());
            rows.addAll(general());
            return rows;
        }
    }

    /** The row that opens the settings menu, for the anchor that menu opens against. */
    private static int settingsNavIndex(List<Nav> navs) {
        for (int index = 0; index < navs.size(); index++) {
            if (navs.get(index).target() == NavTarget.SETTINGS) return index;
        }
        return -1;
    }

    // =================================================================================
    // Design space: matches the original size at Minecraft GUI Scale 2
    // =================================================================================

    private static final float PIXELS_PER_DESIGN_UNIT = 2.0F;

    private static float screenWidth() {
        return designUnits(framebufferWidth());
    }

    private static float screenHeight() {
        return designUnits(framebufferHeight());
    }

    /** Modern uses its own size preset on a canvas of two framebuffer pixels per unit. */
    static float designUnits(int framebufferPixels) {
        return Math.max(1.0F, framebufferPixels / PIXELS_PER_DESIGN_UNIT);
    }

    private static int framebufferWidth() {
        MinecraftClient mc = DynamicLightingEngine.mc;
        if (mc == null || mc.getWindow() == null) return 1;
        return Math.max(1, mc.getWindow().getFramebufferWidth());
    }

    private static int framebufferHeight() {
        MinecraftClient mc = DynamicLightingEngine.mc;
        if (mc == null || mc.getWindow() == null) return 1;
        return Math.max(1, mc.getWindow().getFramebufferHeight());
    }

    /** The cursor in design units. */
    private static float mouse(boolean xAxis) {
        MinecraftClient mc = DynamicLightingEngine.mc;
        if (mc == null || mc.getWindow() == null) return 0.0F;
        long handle = mc.getWindow().getHandle();
        double[] cursorX = new double[1];
        double[] cursorY = new double[1];
        GLFW.glfwGetCursorPos(handle, cursorX, cursorY);
        int framebuffer = xAxis ? framebufferWidth() : framebufferHeight();
        int window = xAxis ? mc.getWindow().getWidth() : mc.getWindow().getHeight();
        double pixels = (xAxis ? cursorX[0] : cursorY[0]) * framebuffer / Math.max(1, window);
        return (float) (pixels / PIXELS_PER_DESIGN_UNIT);
    }

    private static float mouseX() {
        return mouse(true);
    }

    private static float mouseY() {
        return mouse(false);
    }

    /**
     * The window's own opacity, 0-1, from the ClickGUI's {@code Window Alpha} row.
     *
     * <p>The sidebar used to draw an opaque window whatever the setting said - the row simply
     * did nothing here - so a user who turned the window translucent got the panels screen's
     * behaviour and a solid sidebar.
     */
    private static float windowOpacity() {
        return Math.min(1.0F, Math.max(0.235F, GlowOverlayFeature.alphaWindow.getValueInt() / 255.0F));
    }

    private static boolean controlDown() {
        MinecraftClient mc = DynamicLightingEngine.mc;
        if (mc == null || mc.getWindow() == null) return false;
        long window = mc.getWindow().getHandle();
        return GLFW.glfwGetKey(window, GLFW.GLFW_KEY_LEFT_CONTROL) == GLFW.GLFW_PRESS
            || GLFW.glfwGetKey(window, GLFW.GLFW_KEY_RIGHT_CONTROL) == GLFW.GLFW_PRESS;
    }

    // =================================================================================
    // Static helpers used by the pages
    // =================================================================================

    /**
     * Shows the configs page of the live screen, and closes the settings menu that may have opened
     * it - the menu's own {@code Configs} button is the second way in, beside the nav row.
     */
    public static void openConfigs() {
        if (active == null) return;
        active.settingsMenu.close();
        active.showConfigs();
    }

    /** Opens the client-settings menu of the live screen, if it is up. */
    public static void openSettingsMenu() {
        if (active != null && active.layout != null) {
            active.settingsMenu.open(active.gearX, active.gearY);
        }
    }

    /** The key that opens this interface - the feature's own bind. */
    public static int openKey() {
        try {
            Feature feature = DynamicLightingEngine.INSTANCE.getFeatureRegistry().getModule(GlowOverlayFeature.class);
            return feature == null ? -1 : feature.getKey();
        } catch (Throwable t) {
            return -1;
        }
    }

    public static void setOpenKey(int key) {
        try {
            Feature feature = DynamicLightingEngine.INSTANCE.getFeatureRegistry().getModule(GlowOverlayFeature.class);
            if (feature != null) feature.setKey(key);
        } catch (Throwable ignored) {
        }
    }

    /** Persists the main config (the UI size and the interface choice live in it). */
    public static void saveMainConfig() {
        try {
            DynamicLightingEngine.INSTANCE.getConfigManager().saveMainConfig();
        } catch (Throwable ignored) {
        }
    }

    // =================================================================================
    // Module list source
    // =================================================================================

    private static Set<String> hiddenSet(String raw) {
        if (raw == null || raw.isBlank()) return Set.of();
        return java.util.Arrays.stream(raw.split(",")).map(String::strip).collect(Collectors.toSet());
    }

    private static boolean isHidden(Set<String> hidden, CharSequence name) {
        if (hidden.isEmpty()) return false;
        for (String entry : hidden) {
            if (ProtectedText.equalsIgnoreCase(name, entry)) return true;
        }
        return false;
    }

    private static boolean searching() {
        return searchModel.query().length() > 0;
    }

    private List<Feature> rebuild() {
        Set<String> hiddenModules = hiddenSet(GlowOverlayFeature.hiddenModules.getValue());
        List<Feature> list = new ArrayList<>();
        var registry = DynamicLightingEngine.INSTANCE.getFeatureRegistry();
        if (searching()) {
            for (Feature module : registry.getGuiModules()) {
                if (!showModule(module)) continue;
                if (isHidden(hiddenModules, module.getName())) continue;
                if (!searchModel.matches(module.getName())) continue;
                list.add(module);
            }
            return list;
        }
        Set<String> hiddenCategories = hiddenSet(GlowOverlayFeature.hiddenCategories.getValue());
        for (FeatureCategory category : FeatureCategory.values()) {
            if (category != selectedCategory) continue;
            if (isHidden(hiddenCategories, category.name)) continue;
            for (Feature module : registry.getModulesInCategory(category)) {
                if (!showModule(module)) continue;
                if (isHidden(hiddenModules, module.getName())) continue;
                list.add(module);
            }
        }
        return list;
    }

    private static boolean showModule(Feature module) {
        return !module.isHidden() && !(module instanceof GlowOverlayFeature
            || module instanceof GlowOptionsFeature || module instanceof VeilHushFeature);
    }

    private void syncModules() {
        // The compatibility module is conditionally hidden by the ClickGUI switch. Include that
        // state in the page key so the list updates immediately after the switch is toggled.
        Object key = java.util.List.of(searching() ? searchModel.query() : selectedCategory,
                dev.renderbridge.feature.client.GlowOverlayFeature.showOldModules.getValue());
        if (builtKey != null && builtKey.equals(key)) return;
        builtKey = key;
        modulesPage.setModules(rebuild());
        pillPlaced = false;
    }

    // =================================================================================
    // Rendering
    // =================================================================================

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        // ClickGUI's Hide Vanilla HUD row is read by the loader's HUD mixin; publish it on the
        // frame so a click on the row takes effect without reopening the screen.
        GlowOverlayFeature.publishHudVisibility();
        super.render(context, mouseX, mouseY, delta);
    }

    /**
     * Stream Proof's Click GUI family: the vanilla dim behind the panel is part of what the screen
     * puts on the frame, and it can only move while the capture surface is carrying the panel.
     */
    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
        // Vanilla drawing cannot leave the game framebuffer, so the dim goes away only while the
        // panel itself is drawn into the excluded window; otherwise the player gets the ordinary
        // screen, dim included.
        if (VeilHush.overlaysPanels()) return;
        super.renderBackground(context, mouseX, mouseY, delta);
    }

    public void renderNanoVG() {
        MinecraftClient mc = DynamicLightingEngine.mc;
        if (mc == null || mc.currentScreen != this || mc.getWindow() == null) return;
        if (mc.getWindow().getHandle() == 0L) return;
        try {
            FrameManager.beginFrame();
            if (!FrameManager.isInFrame()) return;
            // Same palette as the panels screen, from the same ClickGUI setting.
            GuiTheme.syncFromSettings();

            float open = panelReveal.value();
            if (closing && open <= 0.005F) {
                finishClose();
                return;
            }

            // Scrim in canvas units (before the design-space transform). Always a black dim:
            // a light scrim in the light palette washed the game out instead of focusing the
            // interface. It deepens as the window itself gets more transparent, which is what
            // keeps a translucent window readable - and it is the layer the glass reads
            // through.
            float scrim = SCRIM_ALPHA + (1.0F - windowOpacity()) * (SCRIM_MAX - SCRIM_ALPHA);
            float frameScale = FrameManager.frameScale();
            Renderer.drawRoundedRect(0.0F, 0.0F, framebufferWidth() / frameScale, framebufferHeight() / frameScale, 0.0F,
                Colors.awt(Colors.withAlpha(0xFF000000, scrim * open)));

            syncModules();
            loadOffset();

            Renderer.save();
            float canvasToDesign = PIXELS_PER_DESIGN_UNIT / frameScale;
            Renderer.scale(canvasToDesign, canvasToDesign);
            try {
                drawInterface(mouseX(), mouseY(), open);
            } finally {
                Renderer.restore();
            }
            FrameManager.endFrame();
        } catch (Throwable t) {
            // A throw mid-frame must not leave the canvas open (and, with Stream Proof's capture
            // surface, must not leave its target bound): the rest of the game would draw into it.
            FrameManager.endFrame();
            ModLogger.err("Sidebar settings render error: " + t.getMessage(), t);
        }
    }

    private void drawInterface(float mouseX, float mouseY, float open) {
        layout = PanelLayout.of((int) screenWidth(), (int) screenHeight(), dragOffsetX, dragOffsetY,
            GlowOverlayFeature.sidebarScale());
        // Every page needs the layout before anything measures or draws with it: a page that
        // has never been laid out holds a null PanelLayout, and the first geometry call on it
        // is a NullPointerException in the middle of the frame (no GUI at all).
        modulesPage.layout(layout);
        moduleMenu.layout(layout);
        profileCard.layout(layout);
        settingsMenu.layout(layout);
        configsPage.layout(layout);

        // Two modals, stacked: the settings menu and a module's own settings window. Each takes
        // the input away from everything under it, and the page under them is inert while either
        // is up. Nothing about the module list gates on a module having settings - right click
        // asks the shell, and the shell always opens.
        boolean moduleUp = moduleMenu.isOpen() || moduleMenu.showing();
        boolean settingsUp = settingsMenu.reveal() > 0.005F;
        boolean configsUp = page == Page.CONFIGS;
        // The page - whichever one it is - is switched before its state is set: entering the
        // configs is what reads the folder, and its rows have to exist before they are frozen or
        // unfrozen. It is a page and not a modal, so the sidebar beside it stays live.
        configsPage.setPage(configsUp);
        // Everything under a modal is <b>frozen</b>, not just inert: its rows stop lighting up
        // under the pointer, its pill stops gliding and its search field stops morphing. A
        // background that keeps animating behind a modal is the "pich wali gui pe animations
        // kaam karri hai" report - the pointer is over the modal's card, but the module rows
        // under it were still being hover-tested against the raw cursor position.
        boolean interactive = !settingsUp && !moduleUp;
        profileCard.setState(interactive);
        settingsMenu.setState(!moduleUp);
        modulesPage.setState(interactive && !configsUp);
        configsPage.setState(interactive);
        moduleMenu.setState(!settingsUp);

        // The rise is the vertical half of the entrance: `open` drives the scale, the fade (every
        // colour in here goes through Opacity via popIn) and this slide, so the window arrives as
        // one object instead of a rectangle that appears and then settles.
        boolean normalMotion = GlowOverlayFeature.animationMode.isMode(GlowOverlayFeature.AnimationMode.Normal);
        Transform.popIn(layout.x() + layout.width() * 0.5F, layout.y() + layout.height() * 0.5F,
            open, normalMotion ? 1.0F : OPEN_ZOOM, 0.0F, normalMotion ? 0.0F : OPEN_RISE, () -> {
            drawPanel(!moduleUp);
            drawSidebar(mouseX, mouseY, interactive);
            if (moduleUp) {
                moduleMenu.draw(mouseX, mouseY);
            } else if (configsUp) {
                drawContentHeader(mouseX, mouseY, interactive);
                // The configs page owns the whole content box: the header actions are drawn by
                // drawContentHeader (they live in the top bar, the strip no page writes into), the
                // list and the code strip in here.
                Clip.with(layout.contentX(), layout.contentY(),
                    layout.contentWidth(), layout.contentHeight(),
                    () -> configsPage.draw(mouseX, mouseY));
            } else {
                drawContentHeader(mouseX, mouseY, interactive);
                Clip.with(layout.contentX(), layout.contentY(),
                    layout.contentWidth(), layout.contentHeight(),
                    () -> modulesPage.draw(mouseX, mouseY));
                // The list's own layer - the module description a hovered ``!`` pops - outside the
                // content clip, the way the reference draws a popup at the screen level: a tooltip
                // that is cut off by the box it describes is worse than none.
                modulesPage.drawLayer(mouseX, mouseY);
                drawEmptyState();
            }
            settingsMenu.draw(mouseX, mouseY);
        });
    }

    private void drawPanel(boolean showListDivider) {
        float x = layout.x();
        float y = layout.y();
        float radius = layout.scaled(configuredRadius());
        int windowAlpha = Math.round(windowOpacity() * 255.0F);
        // withAlpha() scales an existing alpha byte: 0x000000 has none, so the shadow would
        // silently come out fully transparent and the window would float without one. Its
        // strength follows the window's own opacity, so a clear window does not sit inside a
        // black halo.
        Draw.shadow(x, y, layout.width(), layout.height(), radius,
            Colors.withAlphaInt(0xFF000000, Math.round(140.0F * windowOpacity())), layout.scaled(14.0F));
        Draw.rect(x, y, layout.width(), layout.height(), radius, Colors.withAlphaInt(Theme.SIDEBAR, windowAlpha));
        // The content column, top bar included: the sidebar is a full-height column (brand at
        // its top, profile card at its bottom), so the content's fill reaches the window's top
        // edge and only the sidebar has a left-hand inset.
        Draw.rectV(layout.contentX(), y, layout.contentWidth(), layout.height(),
            0.0F, radius, radius, 0.0F, Colors.withAlphaInt(Theme.MAIN, windowAlpha));
        // The hairline under the top bar and the one down the sidebar's edge: they are what
        // separate the three regions of the window, the way the reference does it.
        if (showListDivider) {
            Draw.rect(layout.contentX(), layout.contentY(), layout.contentWidth(), 1.0F, 0.0F, Theme.HAIRLINE);
        }
        Draw.rect(layout.contentX(), y, 1.0F, layout.height(), 0.0F, Theme.HAIRLINE);
        // No accent line at the top of the window. It used to carry two passes of the brand ramp
        // - one across the window's own top edge, one along the top bar's bottom edge - and the
        // user saw them as a red/pink straight line lying over the top of the interface ("top me
        // line ari gui ke upar wale hisse me straight"). Both are gone; the window is divided by
        // the neutral hairline under the top bar and by its outline, which is what the reference
        // does. Do not reintroduce a coloured divider here.
        Draw.outline(x, y, layout.width(), layout.height(), radius, 1.0F, Theme.HAIRLINE);
    }

    //
    // There is no artwork behind the module list. The screen used to draw mark.png, faintly, in
    // the list's bottom-right corner - the "R wala logo" the user asked to be removed ("Modules
    // wale me background me R wala logo laga woh hatao"). The module grid is the content; it is
    // not a wallpaper. Do not bring the watermark back: SidebarNavLayoutTest pins its absence.
    //

    public static float configuredRadius() {
        if (!GlowOverlayFeature.roundedCorners.getValue()) return 0.0F;
        float amount = GlowOverlayFeature.roundQuads.getValueFloat();
        return amount <= 2.0F ? amount * 3.0F : 6.0F + (amount - 2.0F) * 1.25F;
    }

    private static boolean animationsOff() {
        return GlowOverlayFeature.animationMode.isMode(GlowOverlayFeature.AnimationMode.Off);
    }

    private void drawSidebar(float mouseX, float mouseY, boolean interactive) {
        drawBrand();

        // The rows, with the source's pill gliding between the categories.
        float pillTop = drawPill(interactive);
        int hovered = -1;
        Group previousGroup = null;
        for (int index = 0; index < navs.size(); index++) {
            Nav nav = navs.get(index);
            float rowY = navY(index);
            float rowX = layout.x() + layout.scaled(6.0F);
            float rowWidth = layout.sidebarWidth() - layout.scaled(12.0F);
            float rowHeight = layout.atLeastOne(NAV_HEIGHT);
            if (nav.group() != previousGroup) {
                // The label sits in the height the layout reserves above the group's first row,
                // lifted towards the top of that band so the air lands between the caption and
                // the rows it captions.
                drawGroupLabel(nav.group(),
                    rowY - layout.atLeastOne(NAV_SECTION_HEIGHT) * NAV_SECTION_LIFT);
                previousGroup = nav.group();
            }
            // A modal freezes the pointer: the rows under it must not light up because the
            // cursor happens to be over the modal that covers them.
            if (interactive && mouseY >= rowY && mouseY <= rowY + rowHeight
                && mouseX >= rowX && mouseX <= rowX + rowWidth) {
                hovered = index;
            }
            boolean active = nav.category() != null && !searching() && nav.category() == selectedCategory;
            // The row's own colour transition, resolved from where the pill actually is, so a
            // label lights up as the pill reaches it instead of the moment it is selected.
            float pill = onPill(index, rowY + rowHeight * 0.5F, pillTop, rowHeight);
            float hover = active ? 0.0F : hoverAmount(index, hovered == index);
            float lit = hover * (1.0F - pill);
            if (lit > 0.01F) {
                // The hovered row takes the same wash band and accent outline the selected row
                // carries, at a lighter heft. It used to be one flat grey `Theme.HOVER` plate,
                // which is the "bohot gandi" hover the user reported - on both palettes a grey
                // box that matched neither of the two states around it.
                Draw.rowWash(rowX, rowY, rowWidth, rowHeight, layout.scaled(Math.min(NAV_RADIUS, configuredRadius())),
                    GuiTheme.rowHoverAlpha(lit));
                Draw.outline(rowX, rowY, rowWidth, rowHeight, layout.scaled(Math.min(NAV_RADIUS, configuredRadius())), 1.0F,
                    Theme.accent(0.30F * lit));
            }
            // No tick beside the active row: the row's own gradient fill and outline say which
            // page is open, and the little bar that used to sit at the sidebar's left margin
            // read as a stray "|" line behind the category list.
            float iconSize = layout.atLeastOne(NAV_ICON);
            float iconX = rowX + layout.scaled(NAV_INSET + 3.0F);
            // Category icons: black on the light palette, white on the dark one, and the wash's
            // own foreground while the pill is on the row. The glyph does <b>not</b> take the
            // accent under the pointer any more: a hovered tab that changes its icon's colour
            // reads as a different icon, and the report was explicit - "catagories pe hover karne
            // pe icons ka color change hora, woh white hi rehna chahiye, sirf icons ka color".
            // The row around it still lights (the wash band and the accent outline above, the
            // label below), so the hover is unmistakable without touching the glyph.
            // The on-pill ink is GuiTheme.washInk(), not ON_ACCENT: the pill is the row wash,
            // which is a deep plum over the dark palette but a light rose-grey over the bright
            // one, so a fixed white glyph was readable on one and invisible on the other.
            int iconColor = Colors.lerp(GuiTheme.iconOnSurface(), GuiTheme.washInk(), pill);
            Draw.iconPath(nav.icon(), iconX, rowY + (rowHeight - iconSize) * 0.5F, iconSize, iconColor);
            CharSequence label = UiText.fit(nav.label(), rowWidth - layout.scaled(NAV_TEXT_INSET) - layout.scaled(6.0F),
                layout.scaled(NAV_LABEL));
            int labelColor = Colors.lerp(Colors.lerp(Theme.DIM, GuiTheme.washInk(), pill),
                Theme.TEXT, lit);
            UiText.drawCenteredY(label, rowX + layout.scaled(NAV_TEXT_INSET), rowY + rowHeight * 0.5F,
                layout.scaled(NAV_LABEL), labelColor, false);
        }
        if (hovered != hoveredNav) {
            hoveredNav = hovered;
        }
        // The category rows cue their own hover: they are drawn here, not built out of the kit, so
        // nothing else on this screen would ever play it ("hover sounds new gui me work nahi
        // karre"). A frozen page lets go of the token instead, so a modal cannot leave the cue
        // believing the pointer is still on the row it covers.
        if (!interactive) {
            navCue.reset();
        } else if (navCue.update(hovered >= 0 ? navs.get(hovered) : null)) {
            GuiSounds.hover();
        }

        profileCard.draw(mouseX, mouseY);
    }

    /**
     * How lit a nav row is under the pointer: a fast fade <b>in</b>, and nothing at all coming
     * back out.
     *
     * <p>The user's report was about the exit, not the entry: "crosshair jaise hi hatata toh
     * foran nahi hat ti hai kafi choppy lagti". Both screens eased the highlight away over 140
     * ms, which is 8 frames of a row that is no longer under the cursor - so this rises in
     * {@link #NAV_HOVER_MILLIS} and is snapped straight to zero the frame the pointer leaves.
     * The transition is kept for the entry only, which is what stops a fast pointer from
     * flickering the row on and off as it crosses it.
     */
    private float hoverAmount(int index, boolean hovered) {
        if (index < 0 || index >= navHover.length) return 0.0F;
        Transition transition = navHover[index];
        if (transition == null) {
            transition = new Transition(0.0F, NAV_HOVER_MILLIS);
            navHover[index] = transition;
        }
        if (hovered) {
            transition.set(1.0F);
        } else if (transition.value() > 0.0F) {
            transition.snap(0.0F);
        }
        return transition.value();
    }

    /**
     * The brand block at the top of the sidebar.
     *
     * <p>It used to be squeezed into the sidebar's slice of the top bar, which is only 20 units
     * tall - so the reference's logo / wordmark / version stack had nowhere to go and the version
     * line did not exist at all. The sidebar is a full-height column now and the block owns its
     * own {@link #BRAND_HEIGHT}.
     */
    private void drawBrand() {
        float logo = layout.atLeastOne(LOGO_SIZE);
        int image = Renderer.loadImage(BRAND_IMAGE);
        // The block's own horizontal nudge, on top of the sidebar's inset: the user asked for the
        // mark and the wordmark to sit further forward, and both hang off this one number.
        float logoX = layout.x() + layout.sidebarInset() + layout.scaled(BRAND_OFFSET);
        float logoY = layout.y() + layout.scaled(BRAND_TOP);
        // The mark is drawn on its own, on the column's own fill. It used to sit in a plate of the
        // brand ramp - an accent glow, a row wash and an accent outline, LOGO_TILE units larger
        // than the mark on every side - and the user asked for that background to be "bilkul
        // transparent": the ramped square behind the mark is what made the logo read as a
        // coloured tile instead of as the client's own mark. mark.png is already transparent
        // outside its glyph, so with the plate gone there is nothing behind it at all.
        if (image > 0) {
            // White means "leave the glyph alone": a brand mark keeps its own colours on both
            // palettes, which is also what makes the light theme's icons the only place a tint
            // is applied.
            Draw.imageRounded(image, logoX, logoY, logo, logo, layout.scaled(LOGO_RADIUS), 0xFFFFFFFF);
        } else {
            Draw.circle(logoX + logo * 0.5F, logoY + logo * 0.5F, logo * 0.4F, Theme.accent(1.0F));
        }
        float size = layout.scaled(BRAND_SIZE);
        float brandX = logoX + logo + layout.scaled(BRAND_GAP);
        float available = Math.max(layout.scaled(20.0F),
            layout.x() + layout.sidebarWidth() - layout.sidebarInset() - brandX);
        CharSequence wordmark = UiText.fit(GuiText.BRAND, available, size, true);
        // The wordmark is flat, and it follows the palette: near-white on the dark theme, near-
        // black on the light one (Theme.TEXT is exactly the role the row titles and the card's
        // name use, so all three agree on both palettes). It carried the three-stop brand ramp
        // before, and the user asked for "black on light, white on dark - no red or purple".
        // It is drawn bold, which is also the face it was fitted with: it was fitted bold and
        // drawn regular, so the ellipsis decision used metrics the run never had.
        UiText.drawCenteredY(wordmark, brandX, logoY + logo * 0.5F, size, Theme.TEXT, true);
    }

    /**
     * A group label, e.g. the reference's {@code MODULES} / {@code GENERAL}.
     *
     * <p>The first group is labelled <b>MODULES</b>, at the user's request: "ye joh Categories
     * likha wa hai isko MODULES kar". Uppercase, like the {@code GENERAL} label under it, so the
     * sidebar's two captions read as one kind of thing.
     */
    private void drawGroupLabel(Group group, float centerY) {
        UiText.drawCenteredY(group == Group.MODULES ? GuiText.MODULES_GROUP : GuiText.GENERAL,
            layout.x() + layout.sidebarInset(), centerY, layout.scaled(NAV_SECTION_SIZE),
            Theme.MUTED, true);
    }

    /** Draws the nav pill and returns the top of the row it is centred on. */
    private float drawPill(boolean interactive) {
        int selected = -1;
        for (int index = 0; index < navs.size(); index++) {
            Nav nav = navs.get(index);
            // The pill marks the row whose page is open: the configs page selects the Configs row
            // (a page of its own now, not a modal over the grid), and the grid selects the
            // category it is listing. A search owns no row, so the pill stays on the last one.
            if (page == Page.CONFIGS) {
                if (nav.target() == NavTarget.CONFIGS) selected = index;
            } else if (!searching() && nav.category() == selectedCategory) {
                selected = index;
            }
        }
        if (selected < 0) {
            pillPlaced = false;
            return Float.NaN;
        }
        float rowY = navY(selected);
        float rowHeight = layout.atLeastOne(NAV_HEIGHT);
        if (!pillPlaced) {
            pillY.snap(rowY);
            pillHeight.snap(rowHeight);
            pillPlaced = true;
        }
        // While a modal is up the pill is not re-targeted at all: the background is frozen, and
        // a pill that keeps easing towards a row under the modal is exactly the
        // "pich wali gui pe animations kaam karri hai" the user reported.
        if (interactive || pillY.running()) {
            pillY.set(rowY);
        }
        pillHeight.set(rowHeight);
        float y = pillY.value();
        float height = pillHeight.value() * (1.0F + PILL_STRETCH * pillY.flight());
        float rowX = layout.x() + layout.scaled(6.0F);
        float rowWidth = layout.sidebarWidth() - layout.scaled(12.0F);
        float top = y - (height - pillHeight.value()) * 0.5F;
        float radius = layout.scaled(Math.min(NAV_RADIUS, configuredRadius()));
        // The nav pill carries the same gradient an enabled module row does - the user asked for
        // the category list to be lit like a module that is on - with the accent outline every
        // other active shape in the interface keeps, so it still reads as "selected".
        Draw.rowWash(rowX, top, rowWidth, height, radius, GuiTheme.rowWashAlpha());
        Draw.outline(rowX, top, rowWidth, height, radius, 1.0F, Theme.accent(0.55F));
        return y;
    }

    /**
     * How much row {@code index} is covered by the pill, as a 150 ms cross-fade.
     *
     * <p>"Covered" is decided the way the source decides it: by whether the row's centre falls
     * inside the pill's own rectangle, which at the ends of a glide is a different row from the
     * one that is selected.
     */
    private float onPill(int index, float rowCenter, float pillTop, float rowHeight) {
        if (index >= navOnPill.length) return 0.0F;
        Transition transition = navOnPill[index];
        if (transition == null) {
            transition = new Transition(0.0F, NAV_ON_PILL_MILLIS);
            navOnPill[index] = transition;
        }
        boolean onPill = !Float.isNaN(pillTop) && rowCenter >= pillTop && rowCenter < pillTop + rowHeight;
        transition.set(onPill ? 1.0F : 0.0F);
        return transition.value();
    }

    /**
     * The y of a nav row.
     *
     * <p>Rows accumulate from the bottom of the brand block and a group change inserts a label
     * height first, so the two groups are one continuous column and there is no separate section
     * offset that could drift out of step with the list.
     */
    private float navY(int index) {
        return navTop(layout, navs, index);
    }

    /**
     * The top of row {@code index} in design units.
     *
     * <p>Static so the height budget can be pinned without a screen: it is pure layout
     * arithmetic and it is the number that decides whether the last row fits above the profile
     * card. A new group or a longer label cannot push it under the card without failing
     * {@code SidebarNavLayoutTest}.
     *
     * <p>A group change pays for a label band <b>and</b> {@link #NAV_GROUP_GAP} - the air that
     * makes the two groups two groups.
     */
    static float navTop(PanelLayout layout, List<Nav> navs, int index) {
        float y = layout.y() + layout.scaled(BRAND_HEIGHT) + layout.atLeastOne(NAV_SECTION_HEIGHT);
        for (int i = 0; i < index && i < navs.size(); i++) {
            y += layout.atLeastOne(NAV_STRIDE);
            if (i + 1 < navs.size() && navs.get(i + 1).group() != navs.get(i).group()) {
                y += layout.atLeastOne(NAV_SECTION_HEIGHT) + layout.scaled(NAV_GROUP_GAP);
            }
        }
        return y;
    }

    /** The bottom of the sidebar's last row - what the profile card has to clear. */
    static float navStackBottom(PanelLayout layout, List<Nav> navs) {
        return navTop(layout, navs, navs.size());
    }

    /**
     * The top bar, which spans the content column only.
     *
     * <p>It holds the current category's name on the left and the search control in the corner -
     * a button at rest, the field when it is open, one rectangle either way. It is the one strip
     * of the window that no page draws into, so nothing here can land on the first module row,
     * and the control grows into its field <i>inside</i> the bar rather than dropping a box over
     * the list it filters.
     *
     * <p>The name comes from the selected nav row itself, so the title and the highlighted row
     * can never disagree. The greeting and the clock that used to share this bar are gone: the
     * user asked for the client's own name in the sidebar's brand block instead of a greeting.
     */
    private void drawContentHeader(float mouseX, float mouseY, boolean interactive) {
        float padding = layout.padding();
        float left = layout.contentX() + padding;
        float centerY = layout.y() + layout.topBarHeight() * 0.5F;
        float size = layout.scaled(HEADER_SIZE);
        // The configs page keeps the same bar, with its own actions in the corner instead of the
        // search: one strip, one title on the left, the page's controls on the right. Nothing is
        // ever drawn between this bar and the first row of whatever page is up, which is what the
        // search control's own contract (SearchControlTest) is about.
        if (page == Page.CONFIGS) {
            float[] header = ConfigsPage.headerRect(layout);
            float room = header[0] - layout.scaled(8.0F) - left;
            if (room > layout.scaled(10.0F)) {
                UiText.drawCenteredY(UiText.fit(currentTitle(), room, size, true), left, centerY, size,
                    Theme.TEXT, true);
            }
            configsPage.drawHeader(mouseX, mouseY);
            return;
        }
        // The field's own morph is part of the window's furniture, not of the frozen page: it
        // still closes over the 170 ms when the user clicks away inside a modal.
        searchOpen.set(searchModel.isFocused() ? 1.0F : 0.0F);
        float morph = searchOpen.value();
        float width = searchWidth(layout, morph);
        float height = searchHeight(layout, morph);
        float x = layout.right() - padding - width;
        float y = centerY - height * 0.5F;
        float radius = layout.scaled(4.0F);
        // Frozen with the rest of the window: the pointer is over a modal, not over this control.
        boolean hovered = interactive && mouseInside(x, y, width, height, mouseX, mouseY);
        // The search control answers the pointer like every other control on this screen, so it
        // cues like one too.
        if (!interactive) {
            searchCue.reset();
        } else if (searchCue.update(hovered ? SEARCH_CUE : null)) {
            GuiSounds.hover();
        }

        // The title is refitted to whatever room is left of the control, so it can never be
        // drawn underneath the field while the field grows.
        float titleRight = x - layout.scaled(8.0F);
        float titleRoom = titleRight - left;
        if (titleRoom > layout.scaled(10.0F)) {
            CharSequence title = UiText.fit(currentTitle(), titleRoom, size, true);
            UiText.drawCenteredY(title, left, centerY, size, fade(Theme.TEXT, morph), true);
        }

        // The control's own shape: a filled, outlined plate that is a button at morph 0 and the
        // field at morph 1. CONTROL, not FIELD: on the light palette the field role is #E6E6E6
        // against a #E3E3E3 bar, i.e. an invisible box, which is half of why the old search
        // looked like a stray white bar.
        Draw.rect(x, y, width, height, radius, Colors.lerp(Theme.CONTROL, Theme.FIELD, morph));
        Draw.outline(x, y, width, height, radius, 1.0F,
            Colors.lerp(hovered ? Theme.DIM : Theme.HAIRLINE, Theme.accent(0.85F), morph));

        float icon = layout.atLeastOne(SEARCH_ICON);
        // The glyph slides from the middle of the closed button to the field's left inset, and
        // takes the accent as the field takes over - it is the affordance either way.
        float iconX = x + (width - icon) * 0.5F + (layout.scaled(SEARCH_INSET) - (width - icon) * 0.5F) * morph;
        Draw.icon(Icons.SEARCH, iconX, y + (height - icon) * 0.5F, icon,
            Colors.lerp(GuiTheme.iconOnSurface(), 0xFF000000 | Theme.ACCENT, morph));

        // The query itself only exists once the field does: fading it in with the shape is what
        // makes the two reads - "a button" and "a field" - instead of both at once.
        float textAlpha = clamp((morph - 0.30F) / 0.55F, 0.0F, 1.0F);
        if (textAlpha <= 0.01F) return;
        float textX = x + layout.scaled(SEARCH_TEXT_INSET);
        float clearRoom = searchModel.query().length() > 0
            ? layout.scaled(SEARCH_CLEAR + SEARCH_CLEAR_GAP * 2.0F) : 0.0F;
        float available = x + width - layout.scaled(SEARCH_INSET) - clearRoom - textX;
        float textSize = layout.scaled(SMALL_TEXT);
        // Only the query is ever drawn in the field - there is no placeholder. The "Search
        // modules..." hint this used to fall back to was reported as unprofessional ("search bar
        // jab open karra hu toh ye search modules text likha nahi ana chahiye"), and the field
        // does not need it: the magnifier that morphed into it is the affordance, and the caret
        // says the keyboard belongs to the field. The top bar keeps that literal as its own title
        // while a query is active; this control simply never draws it.
        CharSequence query = searchModel.query();
        float queryWidth = 0.0F;
        if (query.length() > 0) {
            CharSequence fitted = UiText.fit(query, available, textSize);
            queryWidth = UiText.width(fitted, textSize);
            Clip.with(textX, y, Math.max(1.0F, available), height, () ->
                UiText.drawCenteredY(fitted, textX, y + height * 0.5F, textSize,
                    fade(Theme.TEXT, textAlpha), false));
        }
        // The caret is the one thing on this screen that animates on its own, so it stops with
        // everything else while a modal is up. An empty field puts it at the field's own text
        // inset, which is also what makes an empty field read as "ready for input".
        if (interactive && searchModel.isFocused() && (System.currentTimeMillis() / 500L) % 2L == 0L) {
            float caret = Math.min(textX + queryWidth + 1.0F,
                x + width - layout.scaled(SEARCH_INSET) - clearRoom);
            Draw.rect(caret, y + layout.scaled(4.0F), 1.0F, height - layout.scaled(8.0F), 0.0F,
                fade(0xFF000000 | Theme.ACCENT, textAlpha));
        }
        if (clearRoom > 0.0F) {
            float clear = layout.atLeastOne(SEARCH_CLEAR);
            float clearX = x + width - layout.scaled(SEARCH_INSET) - clear;
            float clearY = y + (height - clear) * 0.5F;
            Draw.rect(clearX - 2.0F, clearY - 2.0F, clear + 4.0F, clear + 4.0F,
                layout.scaled(3.0F), Theme.HOVER);
            Draw.icon(Icons.CROSS, clearX, clearY, clear, fade(Theme.DIM, textAlpha));
        }
    }

    /**
     * The search control's width at a given morph: the button square growing into the field.
     *
     * <p>Static on the layout so the geometry is pinnable without a screen - the one property
     * that matters here is that the control is <b>always</b> inside the content box, at every
     * morph, at every UI scale (see {@code SearchControlTest}).
     */
    static float searchWidth(PanelLayout layout, float morph) {
        float button = layout.atLeastOne(SEARCH_BUTTON);
        float field = Math.min(layout.atLeastOne(SEARCH_WIDTH), layout.contentWidth() - 2.0F * layout.padding());
        return button + (field - button) * clamp(morph, 0.0F, 1.0F);
    }

    /** The control's height at a given morph. */
    static float searchHeight(PanelLayout layout, float morph) {
        float button = layout.atLeastOne(SEARCH_BUTTON);
        float field = layout.atLeastOne(SEARCH_FIELD_HEIGHT);
        return button + (field - button) * clamp(morph, 0.0F, 1.0F);
    }

    /** A colour scaled to {@code alpha}, never a literal per-channel edit. */
    private static int fade(int argb, float alpha) {
        return Colors.withAlpha(argb, clamp(alpha, 0.0F, 1.0F));
    }

    /** The current page's own name, taken from the row whose page it is. */
    private CharSequence currentTitle() {
        if (page == Page.CONFIGS) return GuiText.CONFIGS;
        if (searching()) return GuiText.SEARCH_MODULES;
        for (Nav nav : navs) {
            if (nav.category() != null && nav.category() == selectedCategory) return nav.label();
        }
        return GuiText.MODULES;
    }

    /**
     * Closes the field and drops its filter, so the list is never filtered invisibly.
     *
     * <p>The field collapses on the same frame; {@link #searchOpen} eases it back into the
     * button it came from.
     */
    private void closeSearch() {
        if (!searchModel.isFocused() && !searching()) return;
        searchModel.blur();
        searchModel.clear();
        builtKey = null;
    }

    /**
     * What the list shows when it has nothing to show.
     *
     * <p>One faded category glyph over the label, centred in the list's own box: an empty list
     * with a line of text at its top reads as a failed load, while a mark in the middle of the
     * space the rows would have filled reads as an empty state.
     */
    private void drawEmptyState() {
        if (modulesPage.hasRows()) return;
        float[] center = modulesPage.emptyCenter();
        float icon = layout.atLeastOne(EMPTY_ICON);
        Draw.iconPath(Icons.category(selectedCategory).path(), center[0] - icon * 0.5F,
            center[1] - icon * 0.5F - layout.scaled(EMPTY_INSET), icon,
            Colors.withAlpha(GuiTheme.iconOnSurface(), 0.20F));
        UiText.drawCentered(ModulesPage.emptyLabel(searching()), center[0],
            center[1] + layout.scaled(4.0F), layout.scaled(8.0F), Theme.MUTED, false);
    }

    private static boolean mouseInside(float x, float y, float width, float height, float mouseX, float mouseY) {
        return mouseX >= x && mouseX <= x + width && mouseY >= y && mouseY <= y + height;
    }

    // =================================================================================
    // Input
    // =================================================================================

    /**
     * Runs a nav row: a category picks the list, a general row opens one of the client's pages.
     *
     * <p>The second group is what replaced the standalone gear that used to sit above the profile
     * card - the reference keeps those actions in the sidebar list, where they are discoverable,
     * instead of as one unlabelled glyph.
     */
    /**
     * Switches the content column to the configs page, dropping the module search with it.
     *
     * <p>The filter goes because the field that shows it does: a query that is still filtering a
     * list the user cannot see is the one state this screen must never be in. The page reads the
     * folder itself when it is entered ({@link ConfigsPage#setPage}), so nothing here has to know
     * what is on disk.
     */
    private void showConfigs() {
        boolean already = page == Page.CONFIGS;
        page = Page.CONFIGS;
        searchModel.clear();
        searchModel.blur();
        builtKey = null;
        pillPlaced = false;
        // Selecting the row that is already selected re-reads the folder - the same click a user
        // makes after dropping a file into it by hand.
        if (already) configsPage.reload();
    }

    /**
     * One step back from whatever is on top, for the mouse's own Back button.
     *
     * <p>It closes the module window, then the settings menu, then leaves the configs page for the
     * module grid - and a press with nothing open is swallowed rather than closing the whole
     * interface behind the user's back (Escape is still the key that does that).
     */
    private boolean goBack() {
        if (moduleMenu.isOpen() || moduleMenu.showing()) {
            moduleMenu.close();
        } else if (settingsMenu.reveal() > 0.005F) {
            settingsMenu.close();
        } else if (page == Page.CONFIGS) {
            // The first navigation row is a category, which is the page this came from.
            activate(0);
            return true;
        } else {
            return true;
        }
        return true;
    }

    private void activate(int index) {
        Nav nav = navs.get(index);
        switch (nav.target()) {
            case CATEGORY -> {
                selectedCategory = nav.category();
                // Leaving the configs page for a category: the module grid is the page again, and
                // the search filter goes with it (a filter no field shows is the one state this
                // screen must never be in).
                page = Page.MODULES;
                searchModel.clear();
                searchModel.blur();
                builtKey = null;
                pillPlaced = false;
            }
            case SETTINGS -> {
                // The menu opens against its own row, so it lands under the pointer the user
                // clicked rather than at a position remembered from somewhere else.
                gearX = layout.x() + layout.scaled(6.0F);
                gearY = navY(index) + layout.atLeastOne(NAV_HEIGHT);
                settingsMenu.open(gearX, gearY);
            }
            case CONFIGS -> {
                showConfigs();
            }
            case SWAP -> GuiScreenFactory.swap(true);
        }
    }

    /**
     * The search control's rectangle as the pointer should be tested against it.
     *
     * <p>Tested at the size it is <i>heading to</i>, not the size it is drawn at: the shape
     * animates over 170 ms and a hit test that followed the animation would ignore a click on the
     * half-grown field and - because a click outside the field closes it - drop the query the
     * user was typing. Closed, it is the button's own square in the corner.
     */
    private float[] searchRect() {
        return searchRect(layout, searchModel.isFocused());
    }

    /** @see #searchRect() */
    static float[] searchRect(PanelLayout layout, boolean open) {
        float morph = open ? 1.0F : 0.0F;
        float width = searchWidth(layout, morph);
        float height = searchHeight(layout, morph);
        float centerY = layout.y() + layout.topBarHeight() * 0.5F;
        return new float[] {layout.right() - layout.padding() - width, centerY - height * 0.5F, width, height};
    }

    /** The clear (x) affordance's rectangle, only when there is a query to clear. */
    private float[] searchClearRect() {
        if (searchModel.query().length() == 0) return null;
        float[] field = searchRect();
        float clear = layout.atLeastOne(SEARCH_CLEAR);
        return new float[] {field[0] + field[2] - layout.scaled(SEARCH_INSET) - clear,
            field[1] + (field[3] - clear) * 0.5F, clear, clear};
    }

    private boolean navHit(float mouseX, float mouseY, int index) {
        float rowY = navY(index);
        float rowX = layout.x() + layout.scaled(6.0F);
        float rowWidth = layout.sidebarWidth() - layout.scaled(12.0F);
        return mouseInside(rowX, rowY, rowWidth, layout.atLeastOne(NAV_HEIGHT), mouseX, mouseY);
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        if (CompatFacade.shouldSuppressVanillaAction()) return false;
        if (CompatFacade.isSyntheticMouseEvent()) return false;
        if (closing || layout == null) return true;
        float mouseX = mouseX();
        float mouseY = mouseY();
        int button = click.button();

        if (captureMouseKeybind(button)) return true;

        // The side buttons have a purpose instead of none - they used to do nothing at all in the
        // interface ("side buttons do nothing"). Mouse 5 is the right mouse button's alias, so the
        // gesture that opens a module's window, opens a list or dismisses a modal also works from
        // the mouse's side; mouse 4 is Back, closing the layer that is on top.
        if (button == KeyUtils.SIDE_FORWARD) {
            button = GLFW.GLFW_MOUSE_BUTTON_RIGHT;
        } else if (button == KeyUtils.SIDE_BACK) {
            return goBack();
        }

        // The modals take the click first, in the order they are stacked.
        if (settingsMenu.reveal() > 0.005F) {
            settingsMenu.click(mouseX, mouseY, button);
            return true;
        }
        // The editor owns input until Back returns to the module list.
        if (moduleMenu.isOpen() || moduleMenu.showing()) {
            moduleMenu.click(mouseX, mouseY, button, doubled);
            return true;
        }
        // The search control: the button at rest, the field once it has the keyboard. One
        // rectangle either way - the field is the same shape the button grew into, so there is
        // never a second box to reason about, and it is never over the module rows.
        //
        // The configs page has no search field at all, and its own header actions sit in the
        // corner this control occupies when it is a button - so the hit test has to be skipped
        // there, or the first click on `Folder` would be spent focusing a field that is not on
        // screen.
        float[] search = page == Page.CONFIGS ? null : searchRect();
        if (search != null && mouseInside(search[0], search[1], search[2], search[3], mouseX, mouseY)) {
            float[] clear = searchClearRect();
            if (clear != null
                && mouseInside(clear[0] - 2.0F, clear[1] - 2.0F, clear[2] + 4.0F, clear[3] + 4.0F, mouseX, mouseY)) {
                searchModel.clear();
                builtKey = null;
                return true;
            }
            if (searchModel.isFocused()) return true;
            searchModel.focus();
            return true;
        }
        // Clicking anywhere else puts the field away, and the filter with it: a hidden filter
        // over an unfiltered-looking list is the one state this screen must never be in.
        closeSearch();

        for (int index = 0; index < navs.size(); index++) {
            if (!navHit(mouseX, mouseY, index)) continue;
            activate(index);
            return true;
        }

        if (profileCard.click(mouseX, mouseY, button)) return true;
        // Whichever page the content column is showing owns the clicks inside it: the configs
        // page first when it is up (it has its own header actions in the top bar), the module
        // grid otherwise. The nav rows above are already handled, so the sidebar stays live while
        // the configs are open - they are a page, not a modal.
        if (page == Page.CONFIGS) {
            // A click the page does not want (the empty part of the top bar beside its actions)
            // still falls through, so the window can be dragged by its bar on this page too.
            if (configsPage.click(mouseX, mouseY, button)) return true;
        } else if (modulesPage.click(mouseX, mouseY, button)) {
            return true;
        }

        if (button == 0 && layout.inTopBar(mouseX, mouseY)) {
            draggingPanel = true;
            grabX = mouseX - layout.x();
            grabY = mouseY - layout.y();
            return true;
        }
        return super.mouseClicked(click, doubled);
    }

    @Override
    public boolean mouseDragged(Click click, double deltaX, double deltaY) {
        if (CompatFacade.isSyntheticMouseEvent()) return false;
        if (closing || layout == null) return true;
        if (configsPage.drag(mouseX(), mouseY())) return true;
        if (settingsMenu.reveal() > 0.005F && settingsMenu.drag(mouseX(), mouseY())) return true;
        if (moduleMenu.drag(mouseX(), mouseY())) return true;
        if (modulesPage.drag(mouseX(), mouseY())) return true;
        if (!draggingPanel) return super.mouseDragged(click, deltaX, deltaY);

        PanelLayout before = layout;
        float mouseX = mouseX();
        float mouseY = mouseY();
        int x = Math.round(clamp(mouseX - grabX, 0.0F, Math.max(0.0F, screenWidth() - before.width())));
        int y = Math.round(clamp(mouseY - grabY, 0.0F, Math.max(0.0F, screenHeight() - before.height())));
        dragOffsetX = x - (int) ((screenWidth() - before.width()) / 2.0F);
        dragOffsetY = y - (int) ((screenHeight() - before.height()) / 2.0F);
        pillPlaced = false;
        return true;
    }

    @Override
    public boolean mouseReleased(Click click) {
        if (closing) return true;
        if (draggingPanel) {
            draggingPanel = false;
            saveOffset();
            return true;
        }
        boolean handled = modulesPage.release();
        handled |= moduleMenu.release();
        handled |= settingsMenu.release();
        handled |= configsPage.release();
        return handled || super.mouseReleased(click);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        if (closing || layout == null) return true;
        if (controlDown()) {
            resize(verticalAmount);
            return true;
        }
        float x = mouseX();
        float y = mouseY();
        // One throttled cue per notch that actually moved something - a wheel over empty space
        // is silent, exactly as it is in the backup.
        if (settingsMenu.reveal() > 0.005F && settingsMenu.scrolled(x, y, verticalAmount)) {
            GuiSounds.scroll();
            return true;
        }
        if (moduleMenu.scrolled(x, y, verticalAmount)) {
            GuiSounds.scroll();
            return true;
        }
        if (page == Page.CONFIGS && configsPage.mouseScrolled(x, y, verticalAmount)) {
            GuiSounds.scroll();
            return true;
        }
        if (modulesPage.mouseScrolled(x, y, verticalAmount)) {
            GuiSounds.scroll();
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    private void resize(double wheelAmount) {
        float previous = GlowOverlayFeature.sidebarScale();
        float next = UiScale.step(previous, wheelAmount);
        if (Math.abs(next - previous) < 0.0001F) return;
        GlowOverlayFeature.setSidebarScale(next);
        pillPlaced = false;
        saveMainConfig();
    }

    @Override
    public boolean keyPressed(KeyInput keyInput) {
        if (closing) return true;
        int keyCode = keyInput.key();
        if (settingsMenu.reveal() > 0.005F && settingsMenu.key(keyCode, keyInput.modifiers())) return true;
        // A field of the configs page (the name, the code) owns the keyboard while it is focused,
        // Escape included: there it means "let go of the field", not "close the interface".
        if (configsPage.key(keyCode, keyInput.modifiers())) return true;
        if (moduleMenu.isOpen() || moduleMenu.showing()) {
            if (moduleMenu.key(keyCode, keyInput.modifiers())) return true;
            // Escape closes the window, whatever its rows are doing: a modal you cannot leave
            // with Escape is a modal that feels stuck.
            if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
                moduleMenu.close();
            }
            return true;
        }

        if (searchModel.isFocused()) {
            if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
                searchModel.escape();
                builtKey = null;
                return true;
            }
            if (keyCode == GLFW.GLFW_KEY_BACKSPACE) {
                searchModel.backspace();
                builtKey = null;
                return true;
            }
            if (keyCode == GLFW.GLFW_KEY_V && (keyInput.modifiers() & GLFW.GLFW_MOD_CONTROL) != 0) {
                MinecraftClient mc = DynamicLightingEngine.mc;
                if (mc != null) searchModel.paste(mc.keyboard.getClipboard());
                builtKey = null;
                return true;
            }
            if (keyCode == GLFW.GLFW_KEY_ENTER) {
                // Enter keeps the field and its filter: committing a query the user can still see
                // is the point, and a filter with no visible field is the one state this screen
                // must never be in. Escape (above) and a click outside both close it.
                return true;
            }
        }
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            close();
            return true;
        }
        return super.keyPressed(keyInput);
    }

    @Override
    public boolean charTyped(CharInput charInput) {
        if (closing) return true;
        if (configsPage.typed(charInput.asString().isEmpty()
            ? '\0' : charInput.asString().charAt(0))) {
            return true;
        }
        if (moduleMenu.showing() && charInput.isValidChar()
            && moduleMenu.typed(charInput.asString().isEmpty() ? '\0' : charInput.asString().charAt(0))) {
            return true;
        }
        if (searchModel.isFocused() && charInput.isValidChar()) {
            searchModel.paste(charInput.asString());
            builtKey = null;
            return true;
        }
        return super.charTyped(charInput);
    }

    @Override
    public boolean captureMouseKeybind(int button) {
        if (button < GLFW.GLFW_MOUSE_BUTTON_1 || button > GLFW.GLFW_MOUSE_BUTTON_LAST) return false;
        if (settingsMenu.reveal() > 0.005F && settingsMenu.captureMouse(button)) return true;
        if (moduleMenu.showing() && moduleMenu.captureMouse(button)) return true;
        return false;
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    // =================================================================================
    // Lifecycle
    // =================================================================================

    @Override
    public void close() {
        if (closing) return;
        closing = true;
        GuiSounds.close();
        if (animationsOff()) panelReveal.snap(0.0F);
        else panelReveal.set(0.0F);
        searchModel.blur();
        saveOffset();
    }

    @Override
    public void requestClose() {
        close();
    }

    @Override
    public boolean isClosing() {
        return closing;
    }

    private void finishClose() {
        // A screen that has been superseded while its exit was animating (the key pressed again,
        // a GUI swap) must not tear down the screen that replaced it.
        if (active != this) return;
        onGuiClose();
    }

    @Override
    public void onGuiClose() {
        // The module's `enabled` flag is the GUI's own open/closed state, and this is the one
        // teardown point every path goes through (the exit animation, Escape, and the module's
        // own onDisable). Leaving it true after an Escape is the "you have to press RShift twice"
        // bug: the next press spent itself turning the flag off for a window that was already
        // gone, so only the press after that actually opened the interface. The panels screen has
        // always done this in its own close(); the sidebar never did.
        try {
            Feature feature = DynamicLightingEngine.INSTANCE.getFeatureRegistry()
                .getModule(GlowOverlayFeature.class);
            if (feature != null) feature.setEnabledStatus(false);
        } catch (Throwable ignored) {
        }
        searchModel.clear();
        searchModel.blur();
        try {
            DynamicLightingEngine.INSTANCE.getProfileManager().saveProfile();
            DynamicLightingEngine.INSTANCE.getConfigManager().saveMainConfig();
        } catch (Throwable ignored) {
        }
        MinecraftClient mc = DynamicLightingEngine.mc;
        if (active == this) active = null;
        GleamCompat.unregister();
        if (mc != null) mc.setScreenAndRender(DynamicLightingEngine.INSTANCE.previousScreen);
    }

    private static float clamp(float value, float min, float max) {
        return value < min ? min : (value > max ? max : value);
    }

    // =================================================================================
    // Panel position persistence
    // =================================================================================

    private void loadOffset() {
        if (offsetLoaded) return;
        offsetLoaded = true;
        try {
            ConfigStore store = DynamicLightingEngine.INSTANCE.getConfigManager();
            if (store == null) return;
            Map<String, double[]> positions = store.loadGuiPositions();
            double[] offset = positions.get(OFFSET_KEY);
            if (offset == null || offset.length < 2) return;
            dragOffsetX = (int) Math.round(offset[0] * screenWidth());
            dragOffsetY = (int) Math.round(offset[1] * screenHeight());
        } catch (Throwable ignored) {
        }
    }

    private void saveOffset() {
        if (layout == null) return;
        try {
            ConfigStore store = DynamicLightingEngine.INSTANCE.getConfigManager();
            if (store == null) return;
            Map<String, double[]> positions = new HashMap<>(store.loadGuiPositions());
            positions.put(OFFSET_KEY, new double[]{
                dragOffsetX / Math.max(1.0F, screenWidth()),
                dragOffsetY / Math.max(1.0F, screenHeight())});
            store.saveGuiPositions(positions);
        } catch (Throwable ignored) {
        }
    }

    private static final String OFFSET_KEY = "sidebar";
}
