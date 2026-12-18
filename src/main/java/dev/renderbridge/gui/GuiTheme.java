package dev.renderbridge.gui;

import net.minecraft.util.math.MathHelper;


import dev.renderbridge.feature.client.GlowOverlayFeature;

/**
 * The one place both Remu screens get their colours, radii and animation curves from.
 *
 * <p>The values mirror the Remu website (its inline tailwind config, {@code index.css}
 * glass utilities and the {@code Card}/{@code Button} components), so the client looks
 * like the store: near-black surfaces, glass panels, the orange accent, and the site's
 * {@code cubic-bezier(0.22, 1, 0.36, 1)} easing with 300 ms hover transitions.
 *
 * <p>The palette is <b>fixed</b>: every colour below is a constant, and neither screen reads
 * the old colour settings any more. A config saved by an older build therefore cannot bring
 * its own palette back with it — the client always draws the website's theme, whose hero
 * gradient (orange → rose → purple) is what fills the pills, toggles, sliders and titles.
 */
public final class GuiTheme {
    private GuiTheme() {
    }

    // ---- Brand: the hero gradient's stops. These never change with the theme ----
    /** {@code remu.tertiary} - the gradient's first stop */
    public static final int SITE_ORANGE = 0xF97316;
    /** {@code remu.primary} - the gradient's middle stop, and the flat control accent. */
    public static final int SITE_ROSE = 0xE11D48;

    // ---- Roles: the part of the palette the theme swaps ----
    //  Every value here carries its own alpha byte, for the same reason the kit's Palette does:
    //  the panels screen builds its fills from these, and a bare RGB is a transparent colour.
    /** {@code remu.bg} */
    public static int SITE_BG = 0xFF08090A;
    /** {@code remu.surface} */
    public static int SITE_SURFACE = 0xFF111113;
    /** {@code remu.elevated} */
    public static int SITE_ELEVATED = 0xFF1A1A1D;
    /** {@code remu.border} */
    public static int SITE_BORDER = 0xFF222226;
    /** {@code remu.text} */
    public static int SITE_TEXT = 0xFFFAFAFA;
    /** {@code remu.text} (body copy) */
    public static int SITE_BODY = 0xFFA1A1AA;
    /** {@code remu.muted} */
    public static int SITE_MUTED = 0xFF52525B;
    /** Slider/control track, a step above the surface. */
    public static int SITE_TRACK = 0xFF27272C;
    /** True while the light palette is active. */
    public static boolean LIGHT;
    /** {@code remu.secondary} - the gradient's last stop */
    public static final int SITE_PURPLE = 0xA855F7;
    /** {@code remu.accent} */
    public static final int SITE_INDIGO = 0x4F46E5;
    /** {@code bg-white/[0.03]} - the site's `.glass` fill */
    public static int GLASS = 0x08FFFFFF;
    /** {@code hover:bg-white/[0.05]} - the site's `.glass-hover` */
    public static int GLASS_HOVER = 0x0DFFFFFF;
    /** {@code border-white/5} */
    public static int HAIRLINE = 0x0DFFFFFF;
    /**
     * The RGB of the neutral wash behind hovers, glows and "a shade above the surface" fills:
     * white on the dark palette, black on the light one.
     *
     * <p>Every wash must come from here. A hardcoded white wash is invisible (or worse,
     * brightens the wrong way) as soon as the light palette is selected.
     */
    public static int WASH_RGB = 0xFFFFFF;

    /** Track of a control that is off. */
    public static int TOGGLE_OFF_TRACK = 0xFF171717;
    /**
     * Outline of a control that is off.
     *
     * <p>An off toggle is *outlined*: its fill is the same value as the surface it sits on, so
     * the outline is the whole shape. Drawn without it, an off toggle is invisible.
     */
    public static int TOGGLE_OFF_BORDER = 0xFF2B2B2B;
    /** The knob of a control that is off - a light grey on the light palette. */
    public static int KNOB_OFF = 0xFF484848;
    /**
     * The knob of a control that is on.
     *
     * <p>Contrast-derived from the live accent, never a fixed white: the off knob has to stay
     * visible against the light track, and the on knob has to stay visible against the accent,
     * which the user can change to anything - a literal near-white did both jobs badly and left
     * the light palette with a white knob on a white track, i.e. no visible toggle at all.
     */
    public static int KNOB_ON = 0xFFFFFFFF;

    /**
     * Applies a palette immediately, without the cross-fade.
     *
     * <p>This is the snapping entry point: tests and any one-shot setup want a palette that is
     * already in effect. The interface uses {@link #syncFromSettings()} instead, which starts a
     * timed blend so a theme change sweeps rather than flashes.
     */
    public static void apply(boolean light) {
        dev.renderbridge.gui.kit.Theme.apply(light);
        mirror();
    }

    /**
     * Applies whatever the ClickGUI module is set to, and advances the cross-fade.
     *
     * <p>Both screens call this as they start drawing, so the two layouts can never disagree
     * about the theme. It is safe - and expected - to call it every frame: an unchanged setting
     * is a no-op, and the per-frame {@code update()} is what animates a change that did happen.
     */
    public static void syncFromSettings() {
        boolean light = dev.renderbridge.gui.ClickGuiTheme.isLight();
        dev.renderbridge.gui.kit.Theme.Mode wanted = light
            ? dev.renderbridge.gui.kit.Theme.Mode.LIGHT
            : dev.renderbridge.gui.kit.Theme.Mode.DARK;
        if (dev.renderbridge.gui.kit.Theme.mode() != wanted) {
            dev.renderbridge.gui.kit.Theme.setMode(wanted);
        }
        int accent = GlowOverlayFeature.clickGuiAccentRgb();
        if (accent != dev.renderbridge.gui.kit.Theme.accentRgb()) {
            dev.renderbridge.gui.kit.Theme.setAccent(accent);
        }
        dev.renderbridge.gui.kit.Theme.update();
        mirror();
    }

    /**
     * Copies the kit's animated roles onto this class's own names.
     *
     * <p>The panels screen was written against {@code GuiTheme.SITE_*}; the sidebar kit was
     * written against {@code kit.Theme.*}. They are one palette now, and this is the one-way
     * copy that keeps both spellings in step - including mid-cross-fade, so the two screens can
     * never be seen with different colours while the theme is animating.
     */
    private static void mirror() {
        LIGHT = dev.renderbridge.gui.kit.Theme.mode()
            == dev.renderbridge.gui.kit.Theme.Mode.LIGHT;
        SITE_BG = dev.renderbridge.gui.kit.Theme.MAIN;
        SITE_SURFACE = dev.renderbridge.gui.kit.Theme.OVERLAY;
        SITE_ELEVATED = dev.renderbridge.gui.kit.Theme.ROW;
        // CONTROL reads as an outline in both palettes; the popup border is deliberately
        // transparent in the dark palette and would leave the panels with no edge at all.
        SITE_BORDER = dev.renderbridge.gui.kit.Theme.CONTROL;
        SITE_TEXT = dev.renderbridge.gui.kit.Theme.TEXT;
        SITE_BODY = dev.renderbridge.gui.kit.Theme.MUTED;
        SITE_MUTED = dev.renderbridge.gui.kit.Theme.DIM;
        SITE_TRACK = dev.renderbridge.gui.kit.Theme.TRACK;
        HAIRLINE = dev.renderbridge.gui.kit.Theme.HAIRLINE;
        TOGGLE_OFF_TRACK = dev.renderbridge.gui.kit.Theme.TOGGLE_OFF;
        TOGGLE_OFF_BORDER = dev.renderbridge.gui.kit.Theme.TOGGLE_OFF_BORDER;
        KNOB_OFF = dev.renderbridge.gui.kit.Theme.THUMB_OFF;
        KNOB_ON = dev.renderbridge.gui.kit.Theme.ON_ACCENT;
        // The neutral wash follows the palette: white on the dark surfaces, black on the light
        // ones, so a hover fill always moves away from the surface it sits on.
        WASH_RGB = dev.renderbridge.gui.kit.Theme.luminance(
            dev.renderbridge.gui.kit.Theme.MAIN) > 0.5F ? 0x000000 : 0xFFFFFF;
        GLASS = withAlpha(WASH_RGB, 8);
        GLASS_HOVER = withAlpha(WASH_RGB, 13);
    }

    // ---- Geometry (site: rounded-2xl = 16px, rounded-xl = 12px) ----
    public static final float RADIUS_WINDOW = 16.0F;
    public static final float RADIUS_CARD = 12.0F;
    public static final float RADIUS_CONTROL = 8.0F;

    // ---- Motion (site: cubic-bezier(0.22, 1, 0.36, 1); transition-colors 300ms) ----
    private static final float EASE_X1 = 0.22F;
    private static final float EASE_Y1 = 1.0F;
    private static final float EASE_X2 = 0.36F;
    private static final float EASE_Y2 = 1.0F;
    /** Hover / colour transitions. */
    public static final float HOVER_MS = 300.0F;
    /** Expanding a module into its inline settings, and collapsing it again. */
    public static final float EXPAND_MS = 260.0F;
    /** Screen open: fade + slight scale, like the site's card entrance. */
    public static final float OPEN_MS = 200.0F;

    /**
     * The site's easing curve, evaluated in JS terms ({@code y} for a linear {@code t}).
     * Solved numerically because the curve is a bezier in both axes.
     */
    public static float ease(float t) {
        t = MathHelper.clamp(t, 0.0F, 1.0F);
        if (t <= 0.0F) return 0.0F;
        if (t >= 1.0F) return 1.0F;
        float guess = t;
        for (int i = 0; i < 6; i++) {
            float x = bezier(guess, EASE_X1, EASE_X2) - t;
            float slope = bezierSlope(guess, EASE_X1, EASE_X2);
            if (Math.abs(slope) < 1.0E-6F) break;
            guess = MathHelper.clamp(guess - x / slope, 0.0F, 1.0F);
        }
        return bezier(guess, EASE_Y1, EASE_Y2);
    }

    private static float bezier(float t, float p1, float p2) {
        float oneMinusT = 1.0F - t;
        return 3.0F * oneMinusT * oneMinusT * t * p1 + 3.0F * oneMinusT * t * t * p2 + t * t * t;
    }

    private static float bezierSlope(float t, float p1, float p2) {
        float oneMinusT = 1.0F - t;
        return 3.0F * oneMinusT * oneMinusT * p1
            + 6.0F * oneMinusT * t * (p2 - p1)
            + 3.0F * t * t * (1.0F - p2);
    }

    /** Progress of a timed transition running from {@code startedAt}, eased like the site. */
    public static float progress(long startedAt, float durationMs) {
        if (durationMs <= 0.0F) return 1.0F;
        float linear = MathHelper.clamp((System.currentTimeMillis() - startedAt) / durationMs, 0.0F, 1.0F);
        return ease(linear);
    }

    // ---- Alphas (the only palette values a user still owns) ----
    /** Default window opacity. */
    public static final int WINDOW_ALPHA = 245;
    /** Default opacity of a sub-panel inside a window. */
    public static final int PANEL_ALPHA = 250;
    /** Row hover wash - the site's {@code bg-white/[0.05]}. */
    public static final int HOVER_ALPHA = 20;
    /** The white glow the site puts behind primary buttons. */
    public static final int GLOW_ALPHA = 46;
    /** Window / card outline opacity. */
    public static final int BORDER_ALPHA = 105;

    // ---- The hero gradient (the website headline and primary button) ----
    /** Orange → rose → purple, opaque. */
    public static final int[] GRADIENT = {
        0xFF000000 | SITE_ORANGE, 0xFF000000 | SITE_ROSE, 0xFF000000 | SITE_PURPLE
    };

    /**
     * The hero gradient sampled at {@code t} (0 = orange, 1 = purple).
     *
     * <p>Delegates to the kit's sampler instead of walking its own copy of the stops. A second
     * implementation rounded differently ({@link #mix} truncates each channel, the kit's
     * {@code Colors.lerp} rounds it), so the same stop came out one unit apart on the two
     * screens - and the wash band is exactly the case where "one unit apart" is still two
     * different colours for the same enabled row.
     */
    public static int gradientAt(float t) {
        return dev.renderbridge.gui.kit.Theme.gradientAt(t);
    }

    /** The hero gradient sampled at {@code t} with a given opacity. */
    public static int gradientAt(float t, int alpha) {
        return withAlpha(gradientAt(t), alpha);
    }

    /** A gradient stop (0 = orange, 1 = rose, 2 = purple) at a given opacity. */
    public static int gradientStop(int index, int alpha) {
        return withAlpha(GRADIENT[MathHelper.clamp(index, 0, GRADIENT.length - 1)], alpha);
    }

    // ---- The wash band of an enabled module row ------------------------------------------

    /**
     * Where an enabled row's wash enters and leaves the hero ramp (0 = orange, 1 = purple).
     *
     * <p>Compile-time references to the kit's own constants, not copies: the two screens read
     * one band, and there is no mirroring step that could let them drift apart.
     */
    public static final float WASH_T0 = dev.renderbridge.gui.kit.Theme.WASH_T0;

    /** @see #WASH_T0 */
    public static final float WASH_T1 = dev.renderbridge.gui.kit.Theme.WASH_T1;

    /**
     * How opaque a control's gradient fill is (a slider's fill, an on toggle's track).
     *
     * <p>A compile-time reference to the kit's own constant, like the band above: a slider and a
     * toggle on the two screens must be the same colour, not two colours that resemble each
     * other.
     */
    public static final float CONTROL_WASH = dev.renderbridge.gui.kit.Theme.CONTROL_WASH;

    /**
     * The pre-recomposition strength of an <b>enabled row's</b> wash - the panels screen's own
     * number, which the sidebar's rows and its category pill now share.
     *
     * <p>One strength for every enabled row in the client: a category row that is "on" and the
     * module rows it lists have to be the same colour at the same heft, or the sidebar reads as
     * a second design next to the panels.
     */
    public static final float ROW_WASH_STRENGTH = 0.20F;

    /**
     * The coverage an enabled row's wash is painted at (the two-pass stack, recomposited to one).
     *
     * <p>A method rather than a field so it can use {@link #WASH_PASSES} wherever it is declared
     * in this file - a constant that depended on a field below it would be zero at class-init
     * time, which is the kind of bug that shows up as one invisible row.
     */
    public static float rowWashAlpha() {
        return recompose(ROW_WASH_STRENGTH, WASH_PASSES);
    }

    /**
     * How much of an enabled row's wash a <b>hovered</b> row carries.
     *
     * <p>Both screens light a row under the pointer the same way: the wash band and the accent
     * outline the enabled / selected row already carries, at a bit over half its heft. They used
     * to draw one flat neutral plate instead, which is the report this came from - "catagory and
     * module pe jo hover karne ki animation hai woh bohot gandi hai" - a grey box that matched
     * neither the enabled row's ramp nor the accent the rest of the interface is drawn with. One
     * constant, so a hovered module row and a hovered category row are the same colour.
     */
    public static final float ROW_HOVER_STRENGTH = 0.62F;

    /**
     * A hovered row's wash coverage: {@link #rowWashAlpha()} at {@link #ROW_HOVER_STRENGTH}, for
     * an eased hover amount (0 = the pointer is away, 1 = it is on the row).
     */
    public static float rowHoverAlpha(float amount) {
        return rowWashAlpha() * ROW_HOVER_STRENGTH * MathHelper.clamp(amount, 0.0F, 1.0F);
    }

    /** The wash band's start stop (orange-warm, no violet) at a given opacity. */
    public static int washStart(int alpha) {
        return gradientAt(WASH_T0, alpha);
    }

    /** The wash band's middle stop (rose) at a given opacity. */
    public static int washMid(int alpha) {
        return gradientAt((WASH_T0 + WASH_T1) * 0.5F, alpha);
    }

    /** The wash band's end stop (rose, purple-free) at a given opacity. */
    public static int washEnd(int alpha) {
        return gradientAt(WASH_T1, alpha);
    }

    /**
     * The legible foreground for a label or a glyph drawn <b>on</b> the wash band.
     *
     * <p>{@link dev.renderbridge.gui.kit.Theme#ON_ACCENT} is the wrong role for
     * this: it is the accent's own contrast, and the wash is not the accent. The band at
     * {@link #rowWashAlpha()} composites over the surface underneath it, and that composite is
     * what the text actually sits on - a deep plum on the dark palette (white ink) but a
     * <i>light</i> rose-grey on the bright one, where white ink is unreadable. So the ink is
     * derived from the real composite, the same way the accent's own foreground is derived from
     * the accent.
     */
    public static int washInk(float coverage) {
        int band = washMid(Math.round(MathHelper.clamp(coverage, 0.0F, 1.0F) * 255.0F));
        return dev.renderbridge.gui.kit.Theme.contrast(
            dev.renderbridge.gui.kit.Colors.over(
                band, 0xFF000000 | dev.renderbridge.gui.kit.Theme.SIDEBAR));
    }

    /** The ink for the full-strength enabled-row wash, over the surface it is drawn on. */
    public static int washInk() {
        return washInk(rowWashAlpha());
    }

    /**
     * The flat control accent: active nav, toggles, sliders, outlines, badges.
     *
     * <p>Rose by default, not the gradient's orange start. Controls used to be painted with the
     * hero gradient, which read as yellow on sliders and as a wash of colour everywhere else;
     * the gradient is now reserved for the enabled module rows it was actually liked on.
     *
     * <p>The value is the kit's animated accent, so picking a different accent in the settings
     * menu cross-fades every control on both screens at once.
     */
    public static int accent() {
        return dev.renderbridge.gui.kit.Theme.ACCENT;
    }

    /** Accent at a given opacity (0-1). */
    public static int accent(float alpha) {
        return withAlpha(accent(), (int) (MathHelper.clamp(alpha, 0.0F, 1.0F) * 255.0F));
    }

    /** Destructive actions (delete a config, disable) - the same rose, one step louder. */
    public static int danger() {
        return 0xFF000000 | SITE_ROSE;
    }

    /** The legible foreground for the current accent, as the kit derives it. */
    public static int onAccent() {
        return dev.renderbridge.gui.kit.Theme.ON_ACCENT;
    }

    /** Secondary tags and the share/apply actions - site purple. */
    public static int secondary() {
        return 0xFF000000 | SITE_PURPLE;
    }

    /** Window body - the panel colour at the site's glass opacity. */
    public static int surface(int alpha) {
        return withAlpha(panel(), alpha);
    }

    /** Cards and inputs, one step lighter than the window - {@code remu.elevated}. */
    public static int elevated(int alpha) {
        return withAlpha(0xFF000000 | SITE_ELEVATED, alpha);
    }

    /** Window and card outline - the site's {@code remu.border}. */
    public static int border(int alpha) {
        return withAlpha(0xFF000000 | SITE_BORDER, alpha);
    }

    /** Panel base colour - the site's {@code remu.surface}. */
    public static int panel() {
        return 0xFF000000 | SITE_SURFACE;
    }

    /** Titles - the site's {@code remu.text}. */
    public static int text() {
        return 0xFF000000 | SITE_TEXT;
    }

    /** Descriptions and secondary labels. */
    public static int body() {
        return 0xFF000000 | SITE_BODY;
    }

    /** Disabled labels - the site's {@code remu.muted}. */
    public static int muted() {
        return 0xFF000000 | SITE_MUTED;
    }

    /** Slider/track base. */
    public static int track() {
        return 0xFF000000 | SITE_TRACK;
    }

    /** Site's {@code hover:bg-white/[0.05]}, in the theme's wash colour. */
    public static int hover() {
        return withAlpha(WASH_RGB, HOVER_ALPHA);
    }

    /**
     * The colour a category icon is drawn in: black on the light palette, white on the dark one.
     *
     * <p>Category glyphs are the one thing on screen that has to read as a symbol rather than as
     * text, so they do not go through the muted / dim text roles - on a dark surface a dim grey
     * icon and on a bright surface a pale one both read as a smudge.
     */
    public static int iconOnSurface() {
        return LIGHT ? 0xFF000000 : 0xFFFFFFFF;
    }

    /**
     * The knob of a toggle at {@code progress} (0 = off, 1 = on), blended so the pill reads as
     * one shape sliding rather than two states swapping.
     */
    public static int knob(float progress) {
        return mix(KNOB_OFF, KNOB_ON, progress);
    }

    /** The hover wash at a given strength (0-1), for rows fading in and out. */
    public static int hover(float strength) {
        return withAlpha(WASH_RGB, (int) (HOVER_ALPHA * MathHelper.clamp(strength, 0.0F, 1.0F)));
    }

    /**
     * The wash at an explicit alpha byte, ready to be folded into a fading draw.
     *
     * <p>This is the theme-aware replacement for literals like {@code 0x1AFFFFFF}: the caller
     * keeps its alpha and the palette supplies the colour.
     */
    public static int wash(int alpha) {
        return MathHelper.clamp(alpha, 0, 255) << 24 | WASH_RGB;
    }

    /**
     * The coverage a stack of washes at coverage {@code p} leaves behind, as a single pass.
     *
     * <p>An area wash composited {@code n} times at coverage {@code p} leaves
     * {@code 1-(1-p)^n}; painting it once at this value is the same picture. The enabled module
     * rows used to be painted twice (two full-width gradient passes), which is the saturated
     * look the shipped build was liked for, and dropping to a single pass at the old {@code p}
     * is what turned every enabled row muddy. The conversion lives in exactly one place, so
     * "how heavy is an enabled row" stays a single number.
     */
    public static float recompose(float p) {
        return recompose(p, WASH_PASSES);
    }

    /** The number of passes the pre-rewrite row wash was painted in. */
    public static final int WASH_PASSES = 2;

    /**
     * The general form: an area wash composited {@code passes} times at coverage {@code p}.
     */
    public static float recompose(float p, int passes) {
        p = MathHelper.clamp(p, 0.0F, 1.0F);
        float remaining = 1.0F;
        for (int i = 0; i < Math.max(1, passes); i++) remaining *= 1.0F - p;
        return 1.0F - remaining;
    }

    public static int withAlpha(int argb, int alpha) {
        return MathHelper.clamp(alpha, 0, 255) << 24 | argb & 0xFFFFFF;
    }

    /** Blends every channel, including alpha, by {@code t} (0 = from, 1 = to). */
    public static int mix(int from, int to, float t) {
        t = MathHelper.clamp(t, 0.0F, 1.0F);
        int a = (int) ((from >>> 24 & 0xFF) + ((to >>> 24 & 0xFF) - (from >>> 24 & 0xFF)) * t);
        int r = (int) ((from >>> 16 & 0xFF) + ((to >>> 16 & 0xFF) - (from >>> 16 & 0xFF)) * t);
        int g = (int) ((from >>> 8 & 0xFF) + ((to >>> 8 & 0xFF) - (from >>> 8 & 0xFF)) * t);
        int b = (int) ((from & 0xFF) + ((to & 0xFF) - (from & 0xFF)) * t);
        return a << 24 | r << 16 | g << 8 | b;
    }

    /** Moves an rgb colour towards white by {@code amount} (0-1). */
    public static int lighten(int rgb, float amount) {
        int r = (int) ((rgb >>> 16 & 0xFF) + (255 - (rgb >>> 16 & 0xFF)) * amount);
        int g = (int) ((rgb >>> 8 & 0xFF) + (255 - (rgb >>> 8 & 0xFF)) * amount);
        int b = (int) ((rgb & 0xFF) + (255 - (rgb & 0xFF)) * amount);
        return r << 16 | g << 8 | b;
    }

    /** The site's button variants, as colours: primary is white-on-black with a glow. */
    public static int buttonFill(ButtonStyle style, boolean hovered, boolean enabled) {
        if (!enabled) return withAlpha(panel(), 150);
        return switch (style) {
            case PRIMARY -> hovered ? withAlpha(0xFFFFFF, 235) : withAlpha(0xFFFFFF, 215);
            case SECONDARY -> hovered ? GLASS_HOVER : GLASS;
            case GHOST -> hovered ? GLASS : 0x00000000;
            case DANGER -> hovered ? withAlpha(0xFF000000 | SITE_ROSE, 200) : withAlpha(0xFF000000 | SITE_ROSE, 150);
            case ACCENT -> hovered ? accent(0.95F) : accent(0.80F);
        };
    }

    /** Text colour that pairs with {@link #buttonFill}. */
    public static int buttonText(ButtonStyle style, boolean enabled) {
        if (!enabled) return muted();
        return switch (style) {
            case PRIMARY -> 0xFF08090A;
            case SECONDARY, GHOST, DANGER, ACCENT -> text();
        };
    }

    public static int buttonOutline(ButtonStyle style, boolean hovered) {
        return switch (style) {
            case PRIMARY -> 0x00000000;
            case DANGER -> withAlpha(0xFF000000 | SITE_ROSE, hovered ? 220 : 160);
            case ACCENT -> withAlpha(accent(), hovered ? 220 : 160);
            default -> hovered ? GLASS_HOVER : GLASS;
        };
    }

    /** Button variants from the site's {@code Button} component. */
    public enum ButtonStyle {
        PRIMARY,
        SECONDARY,
        GHOST,
        DANGER,
        ACCENT
    }
}
