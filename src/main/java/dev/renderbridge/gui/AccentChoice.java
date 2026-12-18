package dev.renderbridge.gui;

/**
 * The accents the interface can be drawn in - adin's accent swatches, with the Remu rose first.
 *
 * <p>It is a normal setting ({@code clickGuiAccent}), so it saves with the config and keeps per
 * profile. The point of the list is the one thing a free colour picker gets wrong: every entry
 * has to stay legible under {@code Theme.contrast}, which is what decides whether the text and
 * glyphs on top of the accent come out white or near-black. A user-chosen colour could land
 * anywhere; these twelve are the palette the design was drawn against.
 *
 * <p>The label is the swatch's hex code, which the settings menu prints next to it. Hex is not
 * secret text, so it is a plain {@link String} - unlike the UI's own labels, which go through
 * {@link dev.renderbridge.util.ProtectedText}.
 */
public enum AccentChoice {
    ROSE(0xE11D48),
    CRIMSON(0xDC2626),
    AMBER(0xF59E0B),
    LIME(0x84CC16),
    EMERALD(0x10B981),
    CYAN(0x06B6D4),
    AZURE(0x3B82F6),
    INDIGO(0x6366F1),
    VIOLET(0x8B5CF6),
    MAGENTA(0xD946EF),
    SLATE(0x64748B),
    FROST(0xE5E7EB);

    public static final AccentChoice[] ALL = values();

    private final int rgb;
    private final String label;

    AccentChoice(int rgb) {
        this.rgb = rgb & 0xFFFFFF;
        this.label = String.format("#%06X", this.rgb);
    }

    /** The accent as a bare RGB, ready for {@code Theme.setAccent}. */
    public int rgb() {
        return rgb;
    }

    /** The hex code shown beside the swatch, e.g. {@code #E11D48}. */
    public CharSequence label() {
        return label;
    }

    /** True when this accent is light enough to need dark text on top of it. */
    public boolean needsDarkText() {
        return dev.renderbridge.gui.kit.Theme.contrast(0xFF000000 | rgb) != 0xFFFFFFFF;
    }
}
