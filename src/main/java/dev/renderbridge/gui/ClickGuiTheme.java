package dev.renderbridge.gui;

/**
 * The two palettes the Remu interfaces ship: {@link #DARK} (near-black surfaces, the site's
 * look) and {@link #LIGHT}.
 *
 * <p>It is a normal setting on the ClickGUI module ({@code clickGuiTheme}), so it saves with
 * the config, keeps per profile and shows up as a row in the module's own settings. Both
 * shipped layouts read it through {@link GuiTheme}, so the movable-panel layout and the
 * sidebar can never disagree about the theme.
 *
 * <p>Only the <b>roles</b> change with it (surfaces, borders, text, controls). The brand
 * gradient - orange, rose, purple - stays where it is, because it is the product's identity
 * rather than part of the surface palette.
 */
public enum ClickGuiTheme {
    /** Near-black surfaces with light text. */
    DARK(GuiText.DARK),
    /** Light surfaces with dark text. */
    LIGHT(GuiText.LIGHT);

    public final CharSequence label;

    ClickGuiTheme(CharSequence label) {
        this.label = label;
    }

    /** Older profiles can still contain a palette ordinal. The GUI uses dark surfaces. */
    public static ClickGuiTheme current() {
        return DARK;
    }

    public static boolean isLight() {
        return current() == LIGHT;
    }

    public ClickGuiTheme other() {
        return this == DARK ? LIGHT : DARK;
    }
}
