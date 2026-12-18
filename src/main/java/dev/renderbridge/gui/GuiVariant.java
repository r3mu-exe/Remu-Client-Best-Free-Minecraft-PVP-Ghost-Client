package dev.renderbridge.gui;

/**
 * Which Remu settings screen the client opens.
 *
 * <p>Both screens drive the same modules and settings; only the presentation differs, so a
 * user can switch at any time without losing anything. The choice is a normal setting
 * ({@code GlowOverlayFeature.guiVariant}), which means it is saved with the config, kept
 * per profile and visible in both screens.
 */
public enum GuiVariant {
    /** The original layout: one movable panel per category. */
    PANELS(GuiText.PANELS, GuiText.PANELS_HINT),
    /** The sidebar layout: categories on the left, modules expanding inline on the right. */
    SIDEBAR(GuiText.SIDEBAR, GuiText.SIDEBAR_HINT),
    /** The zxzx layout and its independent shader renderer. */
    CASCADE(GuiText.CASCADE, GuiText.CASCADE_HINT);

    public final CharSequence label;
    public final CharSequence hint;

    GuiVariant(CharSequence label, CharSequence hint) {
        this.label = label;
        this.hint = hint;
    }

    public static GuiVariant current() {
        return dev.renderbridge.feature.client.GlowOverlayFeature.guiVariant.getMode();
    }

    /** The next screen - what a "swap GUI" button switches to. */
    public GuiVariant other() {
        GuiVariant[] all = values();
        return all[(ordinal() + 1) % all.length];
    }
}
