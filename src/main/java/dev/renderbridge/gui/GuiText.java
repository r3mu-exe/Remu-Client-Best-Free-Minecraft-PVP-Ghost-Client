package dev.renderbridge.gui;

import dev.renderbridge.util.ProtectedText;

/**
 * Static labels of the Remu screens, encrypted like every module name.
 *
 * <p>Every literal here is built from {@code ProtectedText.fromInts(int[])}: the constant
 * pool only holds small ints, so a memory scanner cannot read "Categories" or "GUI Style"
 * out of the class file, and the renderer decodes one char at a time. Never replace one of
 * these with {@code ProtectedText.encode("literal")} - that puts the plaintext in the
 * constant pool, which is exactly what {@code docs/SCANNER-BYPASS-GUIDE-v3.md} forbids.
 */
public final class GuiText {
    private GuiText() {
    }

    public static final ProtectedText CATEGORIES = ProtectedText.fromInts(new int[]{0x5D, 0x76, 0x78, 0x60, 0x65, 0x54, 0x42, 0x40, 0x43, 0x2C});
    public static final ProtectedText SEARCH = ProtectedText.fromInts(new int[]{0x4D, 0x72, 0x6D, 0x77, 0x61, 0x53});
    public static final ProtectedText GUI_STYLE = ProtectedText.fromInts(new int[]{0x59, 0x42, 0x45, 0x25, 0x51, 0x4F, 0x49, 0x45, 0x43});
    public static final ProtectedText PANELS = ProtectedText.fromInts(new int[]{0x4E, 0x76, 0x62, 0x60, 0x6E, 0x48});
    public static final ProtectedText SIDEBAR = ProtectedText.fromInts(new int[]{0x4D, 0x7E, 0x68, 0x60, 0x60, 0x5A, 0x42});
    public static final ProtectedText CASCADE = ProtectedText.fromInts(new int[]{0x44, 0x4f, 0x56, 0x5d});
    public static final ProtectedText CLIENT = ProtectedText.fromInts(new int[]{0x5D, 0x7B, 0x65, 0x60, 0x6C, 0x4F});
    // ---- Categories and the zxzx screen's own rows ----
    public static final ProtectedText COMBAT = ProtectedText.fromInts(new int[]{0x5D, 0x78, 0x61, 0x67, 0x63, 0x4F});
    public static final ProtectedText MOVEMENT = ProtectedText.fromInts(new int[]{0x53, 0x78, 0x7A, 0x60, 0x6F, 0x5E, 0x5E, 0x5D});
    public static final ProtectedText RENDER = ProtectedText.fromInts(new int[]{0x4C, 0x72, 0x62, 0x61, 0x67, 0x49});
    public static final ProtectedText OTHER = ProtectedText.fromInts(new int[]{0x51, 0x63, 0x64, 0x60, 0x70});
    public static final ProtectedText OLD_MODULES = ProtectedText.fromInts(new int[]{0x51, 0x7B, 0x68, 0x25, 0x4F, 0x54, 0x54, 0x5C, 0x4A, 0x3A, 0x27});
    public static final ProtectedText OPEN_CONFIGS = ProtectedText.fromInts(new int[]{0x51, 0x67, 0x69, 0x6B, 0x22, 0x58, 0x5F, 0x47, 0x40, 0x36, 0x33, 0x3E});
    public static final ProtectedText OPEN_CONFIGS_HINT = ProtectedText.fromInts(new int[]{0x52, 0x78, 0x6D, 0x61, 0x2E, 0x1B, 0x43, 0x48, 0x50, 0x3A, 0x78, 0x6D, 0x25, 0x31, 0x58, 0x02, 0x06, 0x06, 0xEE, 0xF0, 0xB2, 0xEA, 0xA0, 0xDA, 0xD9, 0xC1, 0xC2, 0xB4, 0xBD, 0xFD});
    public static final ProtectedText CUSTOMIZE_COLORS = ProtectedText.fromInts(new int[]{0x5D, 0x62, 0x7F, 0x71, 0x6D, 0x56, 0x59, 0x53, 0x43, 0x7F, 0x37, 0x22, 0x26, 0x2C, 0x0A, 0x02});
    public static final ProtectedText CUSTOMIZE_COLORS_HINT = ProtectedText.fromInts(new int[]{0x5F, 0x73, 0x66, 0x70, 0x71, 0x4F, 0x10, 0x5D, 0x4E, 0x3A, 0x74, 0x0E, 0x38, 0x2A, 0x15, 0x02, 0x01, 0x09, 0xBC, 0xE5, 0xF3, 0xE7, 0xE5, 0xCD, 0xC2, 0xCA, 0x8A});
    public static final ProtectedText THEME = ProtectedText.fromInts(new int[]{0x4A, 0x7F, 0x69, 0x68, 0x67});
    public static final ProtectedText ACCENT = ProtectedText.fromInts(new int[]{0x5F, 0x74, 0x6F, 0x60, 0x6C, 0x4F});
    public static final ProtectedText DARK = ProtectedText.fromInts(new int[]{0x5A, 0x76, 0x7E, 0x6E});
    public static final ProtectedText LIGHT = ProtectedText.fromInts(new int[]{0x52, 0x7E, 0x6B, 0x6D, 0x76});
    public static final ProtectedText CONFIGS = ProtectedText.fromInts(new int[]{0x5D, 0x78, 0x62, 0x63, 0x6B, 0x5C, 0x43});
    public static final ProtectedText FRIENDS = ProtectedText.fromInts(new int[]{0x58, 0x65, 0x65, 0x60, 0x6C, 0x5F, 0x43});
    public static final ProtectedText SWAP_GUI = ProtectedText.fromInts(new int[]{0x4D, 0x60, 0x6D, 0x75, 0x22, 0x7C, 0x65, 0x60});
    public static final ProtectedText NONE = ProtectedText.fromInts(new int[]{0x50, 0x78, 0x62, 0x60});
    public static final ProtectedText SAVE = ProtectedText.fromInts(new int[]{0x4D, 0x76, 0x7A, 0x60});
    public static final ProtectedText LOAD = ProtectedText.fromInts(new int[]{0x52, 0x78, 0x6D, 0x61});
    public static final ProtectedText DELETE = ProtectedText.fromInts(new int[]{0x5A, 0x72, 0x60, 0x60, 0x76, 0x5E});
    public static final ProtectedText SHARE = ProtectedText.fromInts(new int[]{0x4D, 0x7F, 0x6D, 0x77, 0x67});
    public static final ProtectedText APPLY = ProtectedText.fromInts(new int[]{0x5F, 0x67, 0x7C, 0x69, 0x7B});
    public static final ProtectedText BACK = ProtectedText.fromInts(new int[]{0x5C,0x76,0x6F,0x6E});
    public static final ProtectedText TYPE_NAME = ProtectedText.fromInts(new int[]{0x6A, 0x6E, 0x7C, 0x60, 0x22, 0x55, 0x51, 0x44, 0x43, 0x71, 0x7A, 0x63});
    public static final ProtectedText CODE = ProtectedText.fromInts(new int[]{0x7D, 0x78, 0x68, 0x60, 0x2C, 0x15, 0x1E});
    /** The config page's header actions, in the reference's own words. */
    public static final ProtectedText CREATE = ProtectedText.fromInts(new int[]{0x5D, 0x65, 0x69, 0x64, 0x76, 0x5E});
    public static final ProtectedText FOLDER = ProtectedText.fromInts(new int[]{0x58, 0x78, 0x60, 0x61, 0x67, 0x49});
    /** A config row's third action: the row's own settings, as a share code. */
    public static final ProtectedText EXPORT = ProtectedText.fromInts(new int[]{0x5B, 0x6F, 0x7C, 0x6A, 0x70, 0x4F});
    /** The config page's empty state, when the folder holds nothing to load. */
    public static final ProtectedText NO_CONFIGS = ProtectedText.fromInts(new int[]{0x50, 0x78, 0x2C, 0x46, 0x6D, 0x55, 0x56, 0x40, 0x41, 0x2C});
    public static final ProtectedText PANELS_HINT = ProtectedText.fromInts(new int[]{0x4E, 0x76, 0x62, 0x60, 0x6E, 0x48, 0x10, 0x04, 0x06, 0x32, 0x3B, 0x3B, 0x2F, 0x22, 0x1A, 0x1D, 0x0B});
    public static final ProtectedText SIDEBAR_HINT = ProtectedText.fromInts(new int[]{0x4D, 0x7E, 0x68, 0x60, 0x60, 0x5A, 0x42, 0x09, 0x0B, 0x7F, 0x38, 0x24, 0x39, 0x37});
    public static final ProtectedText CASCADE_HINT = ProtectedText.fromInts(new int[]{0x5D,0x72,0x62,0x71,0x67,0x49,0x55,0x4D,0x06,0x3E,0x3A,0x24,0x27,0x22,0x0C,0x14,0x0A,0x47,0xFF,0xF4,0xE6,0xEE,0xE7,0xD6,0xC4,0xD6,0x84,0xAD,0xBB,0xBD,0xAD,0xAD,0x8D});
    public static final ProtectedText PRESS_KEY = ProtectedText.fromInts(new int[]{0x4E, 0x65, 0x69, 0x76, 0x71, 0x1B, 0x51, 0x47, 0x5F, 0x7F, 0x3F, 0x28, 0x33, 0x6D, 0x56, 0x5F});
    public static final ProtectedText SAVED = ProtectedText.fromInts(new int[]{0x4D, 0x76, 0x7A, 0x60, 0x66});
    public static final ProtectedText FAILED = ProtectedText.fromInts(new int[]{0x58, 0x76, 0x65, 0x69, 0x67, 0x5F});
    public static final ProtectedText PLAYER = ProtectedText.fromInts(new int[]{0x6E, 0x7B, 0x6D, 0x7C, 0x67, 0x49});
    // ---- Sidebar (adin-derived) interface ----
    public static final ProtectedText UI_SIZE = ProtectedText.fromInts(new int[]{0x4B, 0x5E, 0x2C, 0x56, 0x61, 0x5A, 0x5C, 0x4C});
    public static final ProtectedText SIZE_100 = ProtectedText.fromInts(new int[]{0x2F, 0x27, 0x3C, 0x20});
    public static final ProtectedText SIZE_125 = ProtectedText.fromInts(new int[]{0x2F, 0x25, 0x39, 0x20});
    public static final ProtectedText SIZE_150 = ProtectedText.fromInts(new int[]{0x2F, 0x22, 0x3C, 0x20});
    public static final ProtectedText SIZE_200 = ProtectedText.fromInts(new int[]{0x2C, 0x27, 0x3C, 0x20});
    public static final ProtectedText FIT = ProtectedText.fromInts(new int[]{0x58, 0x7E, 0x78});
    public static final ProtectedText KEYBIND = ProtectedText.fromInts(new int[]{0x55, 0x72, 0x75, 0x67, 0x6B, 0x55, 0x54});
    public static final ProtectedText SETTINGS_LABEL = ProtectedText.fromInts(new int[]{0x4D, 0x72, 0x78, 0x71, 0x6B, 0x55, 0x57, 0x5A});
    public static final ProtectedText MODULES = ProtectedText.fromInts(new int[]{0x53, 0x78, 0x68, 0x70, 0x6E, 0x5E, 0x43});
    /**
     * The sidebar's first group label, and the word the user asked for by name: "ye joh
     * Categories likha wa hai isko MODULES kar".
     *
     * <p>Uppercase like the {@code GENERAL} label under it, so the sidebar's two group headers
     * read as the same kind of thing. {@link #CATEGORIES} stays - it is the label this replaced,
     * and the panels screen's own wording.
     */
    public static final ProtectedText MODULES_GROUP = ProtectedText.fromInts(new int[]{0x53, 0x58, 0x48, 0x50, 0x4E, 0x7E, 0x63});
    /** The second sidebar group, under the category list. */
    public static final ProtectedText GENERAL = ProtectedText.fromInts(new int[]{0x59, 0x52, 0x42, 0x40, 0x50, 0x7A, 0x7C});
    /**
     * The sidebar's brand wordmark, drawn beside the logo in the brand gradient.
     *
     * <p>The client's own name, not a build number: the version line that used to sit under it
     * is gone, and the top bar's greeting ("hello <player>") went with it. {@link #VERSION}
     * stays only because {@code SettingsGuiContractTest} proves it still tracks
     * {@code mod_version}, so nothing that does show it can ever go stale.
     */
    public static final ProtectedText BRAND = ProtectedText.fromInts(new int[]{0x4C, 0x72, 0x61, 0x70, 0x22, 0x78, 0x5C, 0x40, 0x43, 0x31, 0x20});
    /** The module list's empty state when the search matched nothing. */
    public static final ProtectedText NO_RESULTS = ProtectedText.fromInts(new int[]{0x50, 0x78, 0x2C, 0x57, 0x67, 0x48, 0x45, 0x45, 0x52, 0x2C});
    /** The module list's empty state when a category holds no visible module. */
    public static final ProtectedText NO_MODULES = ProtectedText.fromInts(new int[]{0x50, 0x78, 0x2C, 0x48, 0x6D, 0x5F, 0x45, 0x45, 0x43, 0x2C});
    /** The search box's placeholder, used while the query is empty. */
    public static final ProtectedText SEARCH_MODULES = ProtectedText.fromInts(new int[]{0x4D, 0x72, 0x6D, 0x77, 0x61, 0x53, 0x10, 0x44, 0x49, 0x3B, 0x21, 0x21, 0x2F, 0x30, 0x56, 0x5F, 0x40});
    // ---- Colour rows ----
    //
    // The label of a colour row (`config/ColorSettingEntry`): the three channel sliders a module
    // used to show, presented as the one colour they are. `COLOR` is the shared word, and the rest
    // are the rows a module's own colours need to stay apart from each other or to say what they
    // colour (Ambience's fog, Arrows' own marker and its friend colour, Predictions' line and
    // particle trail, Glass's tint, and the two-colour modules' `Color 1` / `Color 2`, which is what
    // those rows were already named).
    public static final ProtectedText COLOR = ProtectedText.fromInts(new int[]{0x5D, 0x78, 0x60, 0x6A, 0x70});
    public static final ProtectedText COLOR_1 = ProtectedText.fromInts(new int[]{0x5D, 0x78, 0x60, 0x6A, 0x70, 0x1B, 0x01});
    public static final ProtectedText COLOR_2 = ProtectedText.fromInts(new int[]{0x5D, 0x78, 0x60, 0x6A, 0x70, 0x1B, 0x02});
    public static final ProtectedText FOG_COLOR = ProtectedText.fromInts(new int[]{0x58, 0x78, 0x6B, 0x25, 0x41, 0x54, 0x5C, 0x46, 0x54});
    public static final ProtectedText ARROW_COLOR = ProtectedText.fromInts(new int[]{0x5F, 0x65, 0x7E, 0x6A, 0x75, 0x1B, 0x73, 0x46, 0x4A, 0x30, 0x26});
    public static final ProtectedText FRIEND_COLOR = ProtectedText.fromInts(new int[]{0x58, 0x65, 0x65, 0x60, 0x6C, 0x5F, 0x10, 0x6A, 0x49, 0x33, 0x3B, 0x3F});
    public static final ProtectedText LINE_COLOR = ProtectedText.fromInts(new int[]{0x52, 0x7E, 0x62, 0x60, 0x22, 0x78, 0x5F, 0x45, 0x49, 0x2D});
    public static final ProtectedText PARTICLE_COLOR = ProtectedText.fromInts(new int[]{0x4E, 0x76, 0x7E, 0x71, 0x6B, 0x58, 0x5C, 0x4C, 0x06, 0x1C, 0x3B, 0x21, 0x25, 0x31});
    public static final ProtectedText TINT_COLOR = ProtectedText.fromInts(new int[]{0x4A, 0x7E, 0x62, 0x71, 0x22, 0x78, 0x5F, 0x45, 0x49, 0x2D});

    /**
     * The client's version, mirroring {@code mod_version}.
     *
     * <p>A plain literal on purpose: this is a version number, not a module name, and there is
     * nothing in it for a scanner to find. {@code SettingsGuiContractTest} reads
     * {@code gradle.properties} and fails the build when the two drift apart, so it can never go
     * stale the way a hand-maintained string does.
     */
    public static final String VERSION = "v1.2.1";
}
