package dev.renderbridge.gui.kit;

/**
 * The palette of the sidebar interface: adin's colour <b>roles</b>, with adin's dark and light
 * values, plus the animation adin puts on top of them.
 *
 * <p>Two things matter here and both are ports, not inventions:
 *
 * <ul>
 *   <li><b>The role values.</b> adin's light palette is contrast-tuned on purpose
 *       ({@code TEXT #141414}, {@code DIM #4E4E4E}, {@code MUTED #666666} on
 *       {@code SIDEBAR #D6D6D6} / {@code MAIN #E3E3E3}) - lighter greys disappear against a
 *       light surface, which is exactly what made nav labels, icons and toggles unreadable
 *       when the light theme first shipped here.</li>
 *   <li><b>The cross-fade.</b> A theme change does not assign new colours, it starts a
 *       {@link Transition}: the current value of every role is kept in {@code from}, the target
 *       in {@code to}, and {@link #update()} (called once per frame by the screen) lerps them
 *       over 220 ms. The accent has its own 120 ms blend. That is why adin's theme switch
 *       looks like a sweep instead of a flash.</li>
 * </ul>
 *
 * <p>The role names are kept from the design the interface was ported from ({@code SIDEBAR},
 * {@code MAIN}, {@code ROW}, {@code OVERLAY}, {@code FIELD}, {@code CONTROL}, {@code TRACK},
 * …) so the ported drawing code still reads the same way.
 *
 * <p>{@link #ON_ACCENT} is the one role the user can move: it is derived from the accent's
 * luminance rather than being fixed, so a pale accent gets dark text and a deep one gets white
 * text, and picking any accent in the settings menu can never produce unreadable text on it.
 */
public final class Theme {
    /** The two palettes the interface ships. */
    public enum Mode {
        DARK,
        LIGHT;

        public Mode other() {
            return this == DARK ? LIGHT : DARK;
        }
    }

    /**
     * adin's role table: every role's dark value and its light value.
     *
     * <p><b>Every value must carry its own alpha byte.</b> A role written as a bare RGB
     * ({@code 0xEAEAEA}) has an alpha of {@code 0x00}, and {@link Colors#lerp} blends the alpha
     * channel along with the colours - so after one {@link #update()} every such role became a
     * fully transparent colour. The sidebar draws its fills, text and icons with these values
     * straight through {@code Colors.awt}, so the whole interface went invisible while the only
     * things left on screen were the ones built from {@code Colors.opaque(...)} (the nav pill
     * and its label). {@code ThemePaletteAlphaTest} fails the build if a role loses its alpha.
     *
     * <p>Only three values are see-through on purpose: {@code HAIRLINE} and {@code HOVER} (they
     * are washes that have to let the surface below show through) and {@code POPUP_BORDER} in
     * the dark palette (the darkened surface is separation enough there, and it is a real
     * hairline in the light one).
     */
    private enum Palette {
        TEXT(0xFFEAEAEA, 0xFF141414),
        // The light secondary greys are deliberately deeper than a mid grey: on a bright
        // surface a #666666 description and a #7xxxxx icon read as "there is nothing there",
        // which is what "light theme me text aur icons nazar nahi aate" was.
        MUTED(0xFF858585, 0xFF4B4B52),
        DIM(0xFF999999, 0xFF39393F),
        SIDEBAR(0xFF161616, 0xFFD6D6D6),
        MAIN(0xFF0F0F0F, 0xFFE3E3E3),
        ROW(0xFF1C1C1C, 0xFFF1F1F1),
        OVERLAY(0xFF171717, 0xFFFFFFFF),
        FIELD(0xFF141414, 0xFFE6E6E6),
        CONTROL(0xFF262626, 0xFFDADADA),
        CONTROL_ACTIVE(0xFF3A3A3A, 0xFFC2C2C2),
        TRACK(0xFF343434, 0xFFCACACA),
        POPUP(0xFF202020, 0xFFFFFFFF),
        POPUP_BORDER(0x000000, 0xFFC8C8C8),
        UNCHECKED(0xFF444444, 0xFFB0B0B0),
        TOGGLE_OFF(0xFF171717, 0xFFD0D0D0),
        TOGGLE_OFF_BORDER(0xFF2B2B2B, 0xFFB4B4B4),
        THUMB_OFF(0xFF484848, 0xFF7A7A7A),
        /** Ours, not adin's: the hairline the port uses for dividers and outlines. */
        HAIRLINE(0x1AFFFFFF, 0x14000000),
        /** Ours, not adin's: the neutral hover wash over a row. */
        HOVER(0x14FFFFFF, 0x0F000000);

        private final int dark;
        private final int light;

        Palette(int dark, int light) {
            this.dark = dark;
            this.light = light;
        }

        private int in(Mode mode) {
            return mode == Mode.LIGHT ? light : dark;
        }
    }

    // ---- The hero gradient: the website headline / primary button. Brand: fixed ----
    /** Orange, the start of the hero gradient. */
    public static final int ACCENT_START = 0xF97316;
    /** Rose, the gradient's middle stop and the default control accent. */
    public static final int ACCENT_MID = 0xE11D48;
    /** Purple, the end of the hero gradient. */
    public static final int ACCENT_END = 0xA855F7;
    /** Destructive actions. */
    public static final int DANGER = 0xE11D48;
    /** The accent a fresh install gets. */
    public static final int DEFAULT_ACCENT = ACCENT_MID;

    // ---- Roles: swapped (and cross-faded) by the theme ----
    /** The flat control accent: toggles, slider fills, the nav pill, active outlines. */
    public static int ACCENT = DEFAULT_ACCENT;
    /** Text and glyphs drawn on top of {@link #ACCENT}, chosen for contrast. */
    public static int ON_ACCENT = 0xFFFFFF;
    /** Filled text, and the glyph colour when a control is active. */
    public static int TEXT = 0xEAEAEA;
    /** Disabled / secondary labels. */
    public static int MUTED = 0x858585;
    /** Inactive nav labels and icons. */
    public static int DIM = 0x999999;
    /** The sidebar column, a step darker than the content. */
    public static int SIDEBAR = 0x161616;
    /** The content background. */
    public static int MAIN = 0x0F0F0F;
    /** A module row / list item. */
    public static int ROW = 0x1C1C1C;
    /** The module-settings overlay, and popups. */
    public static int OVERLAY = 0x171717;
    /** Text fields and keybind chips. */
    public static int FIELD = 0x141414;
    /** A control's resting fill (segmented background, value chips). */
    public static int CONTROL = 0x262626;
    /** The selected segment inside a control. */
    public static int CONTROL_ACTIVE = 0x3A3A3A;
    /** Slider track. */
    public static int TRACK = 0x343434;
    /** Popup surface (dropdown lists, tooltips). */
    public static int POPUP = 0x202020;
    /** Popup / overlay hairline. */
    public static int POPUP_BORDER = 0x000000;
    /** Off state of a control that is neither on nor interactive. */
    public static int UNCHECKED = 0x444444;
    /** Toggle off state. */
    public static int TOGGLE_OFF = 0x171717;
    /** Toggle off outline. */
    public static int TOGGLE_OFF_BORDER = 0x2B2B2B;
    /** Off knob. */
    public static int THUMB_OFF = 0x484848;
    /** Dividers and outlines. */
    public static int HAIRLINE = 0x1AFFFFFF;
    /** A hovered row / nav entry. */
    public static int HOVER = 0x14FFFFFF;

    // ---- Aliases kept for the drawing code that was written against these names ----
    /** Window background ({@link #MAIN}). */
    public static int BG = MAIN;
    /** Alias of {@link #MAIN}. */
    public static int SURFACE = MAIN;
    /** Alias of {@link #ROW}. */
    public static int ELEVATED = ROW;
    /** Card / window outline; the light palette's popup border. */
    public static int BORDER = POPUP_BORDER;
    /** Alias of {@link #TEXT}. */
    public static int WHITE = TEXT;
    /** Alias of {@link #TEXT}. */
    public static int MUTED_TEXT = TEXT;
    /** Alias of {@link #MUTED}. */
    public static int BODY = MUTED;
    /** An enabled module's card wash, derived from the accent. */
    public static int ENABLED_WASH = 0x1FE11D48;

    // ---- Geometry ---------------------------------------------------------------------
    /** A card: the design's rounded row. */
    public static final float RADIUS_ROW = 6.0F;
    /** The window: the design's rounded panel. */
    public static final float RADIUS_WINDOW = 6.0F;
    /** Small controls (chips, value boxes). */
    public static final float RADIUS_CONTROL = 4.0F;

    // ---- The cross-fade -----------------------------------------------------------------
    private static final Palette[] COLORS = Palette.values();
    private static final int[] from = new int[COLORS.length];
    private static final int[] to = new int[COLORS.length];
    /** Role cross-fade: the source's 220 ms sweep. */
    private static final Transition blend = new Transition(1.0F, 220);
    /** Accent cross-fade: quicker, so a colour pick feels immediate. */
    private static final Transition accentBlend = new Transition(1.0F, 120);
    private static int accentFrom = DEFAULT_ACCENT;
    private static int accentTo = DEFAULT_ACCENT;
    private static int accentRgb = DEFAULT_ACCENT;
    private static Mode mode = Mode.DARK;

    static {
        for (Palette color : COLORS) {
            from[color.ordinal()] = color.in(mode);
            to[color.ordinal()] = color.in(mode);
        }
        update();
    }

    private Theme() {
    }

    /** The active palette. */
    public static Mode mode() {
        return mode;
    }

    /** Switches palette, cross-fading every role over 220 ms. */
    public static void setMode(Mode newMode) {
        if (newMode == mode) return;
        startBlend(newMode, false);
        mode = newMode;
        setAccent(accentRgb);
    }

    /**
     * Applies a palette immediately, without the cross-fade.
     *
     * <p>Used by {@code GuiTheme.apply} and by the contract tests: with no time passing, a
     * blend would leave every role on its old value and there would be nothing to assert.
     */
    public static void apply(boolean light) {
        Mode wanted = light ? Mode.LIGHT : Mode.DARK;
        startBlend(wanted, true);
        mode = wanted;
        // Recompute the accent for the palette we just landed on: the light palette deepens it,
        // and an accent that was picked in the other mode would otherwise keep the wrong
        // variant until the next pick.
        accentTo = mode == Mode.LIGHT ? Colors.darken(accentRgb, 0.28F) : accentRgb;
        accentFrom = accentTo;
        accentBlend.snap(1.0F);
        update();
    }

    private static void startBlend(Mode wanted, boolean snap) {
        float progress = snap ? 1.0F : blend.value();
        for (Palette color : COLORS) {
            from[color.ordinal()] = Colors.lerp(from[color.ordinal()], to[color.ordinal()], progress);
            to[color.ordinal()] = color.in(wanted);
        }
        if (snap) {
            blend.snap(1.0F);
        } else {
            blend.snap(0.0F);
            blend.set(1.0F);
        }
    }

    /** The accent the user picked, as a bare RGB. */
    public static int accentRgb() {
        return accentRgb;
    }

    /** Picks a new accent, cross-fading the controls over 120 ms. */
    public static void setAccent(int rgb) {
        accentRgb = Colors.rgb(rgb);
        accentFrom = ACCENT;
        // Deepen it on the light palette so controls keep their weight against a bright surface.
        accentTo = mode == Mode.LIGHT ? Colors.darken(accentRgb, 0.28F) : accentRgb;
        accentBlend.snap(0.0F);
        accentBlend.set(1.0F);
    }

    /**
     * Advances the cross-fades and publishes the current value of every role.
     *
     * <p>Called once per frame by the screen, before anything is drawn - that is what makes the
     * theme change animate instead of snapping.
     */
    public static void update() {
        float t = blend.value();
        TEXT = blended(Palette.TEXT, t);
        MUTED = blended(Palette.MUTED, t);
        DIM = blended(Palette.DIM, t);
        SIDEBAR = blended(Palette.SIDEBAR, t);
        MAIN = blended(Palette.MAIN, t);
        ROW = blended(Palette.ROW, t);
        OVERLAY = blended(Palette.OVERLAY, t);
        FIELD = blended(Palette.FIELD, t);
        CONTROL = blended(Palette.CONTROL, t);
        CONTROL_ACTIVE = blended(Palette.CONTROL_ACTIVE, t);
        TRACK = blended(Palette.TRACK, t);
        POPUP = blended(Palette.POPUP, t);
        POPUP_BORDER = blended(Palette.POPUP_BORDER, t);
        UNCHECKED = blended(Palette.UNCHECKED, t);
        TOGGLE_OFF = blended(Palette.TOGGLE_OFF, t);
        TOGGLE_OFF_BORDER = blended(Palette.TOGGLE_OFF_BORDER, t);
        THUMB_OFF = blended(Palette.THUMB_OFF, t);
        HAIRLINE = blended(Palette.HAIRLINE, t);
        HOVER = blended(Palette.HOVER, t);

        ACCENT = Colors.opaque(Colors.lerp(Colors.opaque(accentFrom), Colors.opaque(accentTo), accentBlend.value()));
        // Derived, never fixed: the accent is the one role the user can move, so the text on
        // top of it is chosen from the accent that is actually on screen right now.
        ON_ACCENT = Colors.opaque(contrast(ACCENT));

        BG = MAIN;
        SURFACE = MAIN;
        ELEVATED = ROW;
        BORDER = POPUP_BORDER;
        WHITE = TEXT;
        // Descriptions and secondary labels. The source draws them in MUTED, not in TEXT:
        // running the body copy at full brightness flattens every row into one weight.
        MUTED_TEXT = MUTED;
        BODY = MUTED;
        ENABLED_WASH = Colors.withAlpha(ACCENT, 0.12F);
    }

    private static int blended(Palette color, float t) {
        return Colors.lerp(from[color.ordinal()], to[color.ordinal()], t);
    }

    /**
     * The legible foreground for {@code argb}: whichever of white and near-black actually wins.
     *
     * <p>The crossover is where the two ratios meet, at a relative luminance of about 0.19 -
     * not the 0.5 a first guess suggests. A mid-tone accent like {@code #F59E0B} has a
     * luminance near 0.44, where white text only reaches 2.1:1 and dark text reaches 8.9:1;
     * picking by eye (or by a 0.5 threshold) is how an accent ends up with unreadable text on
     * it.
     */
    public static int contrast(int argb) {
        float light = luminance(0xFF000000 | LOW_CONTRAST_TEXT);
        float dark = luminance(0xFF000000 | HIGH_CONTRAST_TEXT);
        float background = luminance(argb);
        float withLight = (Math.max(light, background) + 0.05F) / (Math.min(light, background) + 0.05F);
        float withDark = (Math.max(dark, background) + 0.05F) / (Math.min(dark, background) + 0.05F);
        return 0xFF000000 | (withLight >= withDark ? LOW_CONTRAST_TEXT : HIGH_CONTRAST_TEXT);
    }

    /** The "dark text" candidate for {@link #contrast} - near-black, not pure black. */
    private static final int HIGH_CONTRAST_TEXT = 0x101010;
    /** The "light text" candidate for {@link #contrast}. */
    private static final int LOW_CONTRAST_TEXT = 0xFFFFFF;

    /** Relative luminance (WCAG) of an RGB colour, 0 = black, 1 = white. */
    public static float luminance(int rgb) {
        float red = channel(rgb >>> 16 & 0xFF);
        float green = channel(rgb >>> 8 & 0xFF);
        float blue = channel(rgb & 0xFF);
        return 0.2126F * red + 0.7152F * green + 0.0722F * blue;
    }

    private static float channel(int value) {
        float normalized = value / 255.0F;
        return normalized <= 0.03928F
            ? normalized / 12.92F
            : (float) Math.pow((normalized + 0.055F) / 1.055F, 2.4F);
    }

    // ---- Gradient helpers ----------------------------------------------------------------

    /** The hero gradient sampled at {@code t} (0 = orange, 1 = purple). */
    public static int gradientAt(float t) {
        t = t < 0.0F ? 0.0F : (t > 1.0F ? 1.0F : t);
        return t <= 0.5F
            ? Colors.lerp(0xFF000000 | ACCENT_START, 0xFF000000 | ACCENT_MID, t * 2.0F)
            : Colors.lerp(0xFF000000 | ACCENT_MID, 0xFF000000 | ACCENT_END, (t - 0.5F) * 2.0F);
    }

    /** The hero gradient sampled at {@code t}, at a given opacity. */
    public static int gradientAt(float t, float alpha) {
        return Colors.withAlpha(gradientAt(t), alpha);
    }

    /** The hero gradient's start stop at a given opacity. */
    public static int gradientStart(float alpha) {
        return Colors.withAlpha(0xFF000000 | ACCENT_START, alpha);
    }

    /** The hero gradient's middle stop at a given opacity. */
    public static int gradientMid(float alpha) {
        return Colors.withAlpha(0xFF000000 | ACCENT_MID, alpha);
    }

    /** The hero gradient's end stop at a given opacity. */
    public static int gradientEnd(float alpha) {
        return Colors.withAlpha(0xFF000000 | ACCENT_END, alpha);
    }

    // ---- The wash band -------------------------------------------------------------------

    /**
     * Where the enabled-row wash enters and leaves the hero gradient: 0 = orange, 1 = purple.
     *
     * <p>The wash is <b>not</b> the whole hero gradient. These two numbers are the band the
     * reference (and the user's own screenshots of the old build) actually paint, measured from
     * the pixels: an enabled row runs from {@code #612421} on its left to {@code #542247} on its
     * right, over a {@code #121314} surface. Fitting the ramp to those two ends gives
     * {@code t = 0.42..0.78} - the ramp's crimson → plum stretch - at roughly 0.36 coverage:
     *
     * <pre>
     *   gradientAt(0.42) = #E52B40  ->  over #121314 at 0.36 = #5E1C24   (reference #612421)
     *   gradientAt(0.78) = #51224A  ->  over #121314 at 0.36 = #4F2450   (reference #542247)
     * </pre>
     *
     * <p>Two earlier bands shipped and were both wrong in the user's eyes: the whole ramp (which
     * ended every row in violet) and {@code 0.10..0.60} (which starts on the orange half and made
     * a row read brown/orange rather than crimson). Do not "brighten" the band by moving
     * {@code WASH_T0} back towards the orange stop - that is the muddy row.
     *
     * <p>Both screens read the band from here ({@code gui/GuiTheme} mirrors it), so the panels
     * GUI and the sidebar can never disagree about what "this module is on" looks like, and
     * every gradient control (a slider's fill, an on toggle's track) samples the same band.
     */
    public static final float WASH_T0 = 0.42F;

    /** @see #WASH_T0 */
    public static final float WASH_T1 = 0.78F;

    /**
     * How opaque a <b>control's</b> gradient fill is: a slider's fill and an on toggle's track.
     *
     * <p>Controls draw the same band as an enabled module row, at their own heft. A row is a
     * large surface that has to stay quiet under its own text, so it carries 0.36 coverage; a
     * 24-unit pill or a 3-unit track is a fraction of that area and has to read at a glance, so
     * it draws the band nearly solid. Same stops, same direction - the thing the user asked for
     * when they said the settings window's controls "do not match a module turned on".
     */
    public static final float CONTROL_WASH = 0.88F;

    /** The wash band's start stop (orange-warm) at a given opacity. */
    public static int washStart(float alpha) {
        return Colors.withAlpha(gradientAt(WASH_T0), alpha);
    }

    /** The wash band's middle stop (rose) at a given opacity. */
    public static int washMid(float alpha) {
        return Colors.withAlpha(gradientAt((WASH_T0 + WASH_T1) * 0.5F), alpha);
    }

    /** The wash band's end stop (rose, purple-free) at a given opacity. */
    public static int washEnd(float alpha) {
        return Colors.withAlpha(gradientAt(WASH_T1), alpha);
    }

    /** The animated accent at a given opacity. */
    public static int accent(float alpha) {
        return Colors.withAlpha(ACCENT, alpha);
    }

    // ---- The wordmark ---------------------------------------------------------------------

    /**
     * The wordmark's last stop: the blue-violet the client's own logo ends on.
     *
     * <p>It is deliberately <b>not</b> {@link #ACCENT_END}: the hero gradient's violet is the
     * website's button ramp, while the mark beside the wordmark runs orange → rose →
     * blue-violet, and a wordmark that ended on the purple stop visibly disagreed with the logo
     * it is drawn next to. The ramp never moves with the theme (the brand is fixed), which is
     * also why the three helpers below take no palette value.
     */
    public static final int WORDMARK_END = 0x6149E9;

    /** The wordmark ramp's first stop at a given opacity. */
    public static int wordmarkStart(float alpha) {
        return Colors.withAlpha(0xFF000000 | ACCENT_START, alpha);
    }

    /** The wordmark ramp's middle stop at a given opacity. */
    public static int wordmarkMid(float alpha) {
        return Colors.withAlpha(0xFF000000 | ACCENT_MID, alpha);
    }

    /** The wordmark ramp's last stop at a given opacity. */
    public static int wordmarkEnd(float alpha) {
        return Colors.withAlpha(0xFF000000 | WORDMARK_END, alpha);
    }
}
