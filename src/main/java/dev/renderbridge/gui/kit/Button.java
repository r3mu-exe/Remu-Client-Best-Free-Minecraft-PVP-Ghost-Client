package dev.renderbridge.gui.kit;


/**
 * The buttons of the interface — adin's {@code component/Button}.
 *
 * <p>Five styles: {@code FILLED} (a labelled action, filled with the same gradient an enabled
 * module row and an on toggle carry), {@code GHOST} (a labelled action on a neutral plate, for
 * the lists that hold a dozen of them - a config row's {@code Load}/{@code Export}/{@code Delete}
 * and the config page's own header), {@code TILE} (a square icon button, as used in the
 * sidebar's footer row), {@code ICON} (a bare icon, no background, for the gear inside a
 * module row) and {@code ROUND} (the circular close button of a modal's title band, which is the
 * one button the user sees before anything else in a window).
 *
 * <p>A list of {@code FILLED} buttons is a wall of gradient - the wash band is reserved for the
 * states that carry meaning (an enabled module, an on toggle, a primary action) - so a repeated
 * row action is a {@code GHOST}: the neutral one, which is also what the reference's config list
 * uses.
 *
 * <p>A filled button's label takes its colour from the band it is <b>drawn on</b>, not from
 * {@link Theme#ON_ACCENT}: the accent is the one role the user can move to anything, including
 * a pale tint, and a pale tint makes {@code ON_ACCENT} dark - which would be unreadable on the
 * band's plum end. The band never moves, so its own contrast is stable.
 */
public final class Button extends Control {
    public enum Style { FILLED, GHOST, TILE, ICON, ROUND }

    /** How long a round button takes to settle from its press bounce, and its rest zoom. */
    private static final int PRESS_MILLIS = 220;
    private static final float ROUND_REST_ZOOM = 0.94F;
    private static final int HOVER_MILLIS = 140;

    private final Style style;
    private final Icons icon;
    private final CharSequence label;
    private final Runnable action;
    private final Transition hover = new Transition(0.0F, HOVER_MILLIS, Transition.Easing.EASE_OUT_SETTLE);
    /**
     * The press bounce of a {@code ROUND} button: snapped to 1 when it is clicked and eased back
     * to 0 on the following frames, so the button recoils under the pointer and settles.
     */
    private final Transition press = new Transition(0.0F, 90, PRESS_MILLIS,
        Transition.Easing.EASE_OUT_CUBIC, Transition.Easing.EASE_OUT_CUBIC);

    public Button(float x, float y, float width, float height, float scale, Style style, Icons icon,
                  CharSequence label, Runnable action) {
        super(x, y, width, height, scale);
        this.style = style;
        this.icon = icon;
        this.label = label;
        this.action = action;
    }

    /** A labelled action button. */
    public static Button filled(float x, float y, float width, float height, float scale,
                                CharSequence label, Runnable action) {
        return new Button(x, y, width, height, scale, Style.FILLED, null, label, action);
    }

    /** A labelled action on a neutral plate - the style a repeated row action uses. */
    public static Button ghost(float x, float y, float width, float height, float scale,
                               CharSequence label, Runnable action) {
        return new Button(x, y, width, height, scale, Style.GHOST, null, label, action);
    }

    /** A square icon button with a tile background. */
    public static Button tile(float x, float y, float size, float scale, Icons icon, Runnable action) {
        return new Button(x, y, size, size, scale, Style.TILE, icon, null, action);
    }

    /** A bare icon button (hover only highlights the glyph). */
    public static Button icon(float x, float y, float size, float scale, Icons icon, Runnable action) {
        return new Button(x, y, size, size, scale, Style.ICON, icon, null, action);
    }

    /**
     * A circular icon button: the modern close affordance of a modal's title band.
     *
     * <p>It replaced a bare {@code ICON} cross, which the user read as an unprofessional little
     * glyph floating in the corner: an icon with no shape is not a control (the same rule the
     * off toggle follows). This one always has a shape - a filled circle with a hairline ring -
     * and it animates on one property, its own zoom, from {@link #ROUND_REST_ZOOM} at rest to 1
     * on hover and a short recoil on click, so it grows into its hit box instead of swapping
     * between two states.
     */
    public static Button round(float x, float y, float size, float scale, Icons icon, Runnable action) {
        return new Button(x, y, size, size, scale, Style.ROUND, icon, null, action);
    }

    /** Closes over the action only when the button should react. */
    private boolean ready() {
        return active && visible;
    }

    @Override
    public void draw(float mouseX, float mouseY) {
        boolean hovered = ready() && inside(mouseX, mouseY);
        hover.set(hovered ? 1.0F : 0.0F);
        int tint = active
            ? Colors.lerp(Theme.DIM, 0xFF000000 | Theme.TEXT, hover.value())
            : Theme.MUTED;

        switch (style) {
            case ICON -> Draw.icon(icon, x + (width - width * 0.7F) * 0.5F, y + (height - height * 0.7F) * 0.5F,
                Math.min(width, height) * 0.7F, hovered && active ? 0xFF000000 | Theme.ACCENT : tint);
            case GHOST -> {
                // A neutral plate, a hairline that takes the accent under the pointer and the
                // label in the palette's dim -> text pair: the same three moves every other
                // control here makes, so it never reads as a foreign widget.
                Draw.rect(x, y, width, height, px(4.0F), Colors.lerp(Theme.CONTROL, Theme.CONTROL_ACTIVE, hover.value()));
                Draw.outline(x, y, width, height, px(4.0F), 1.0F,
                    Colors.lerp(Theme.HAIRLINE, Theme.accent(0.85F), hover.value()));
                CharSequence shown = UiText.fit(label, width - px(8.0F), px(6.6F));
                UiText.drawIn(shown, x, y, width, height, px(6.6F), tint, false);
            }
            case TILE -> {
                Draw.rect(x, y, width, height, px(5.0F),
                    hover.value() > 0.0F ? Colors.lerp(Theme.ROW, Theme.HOVER, hover.value()) : Theme.ROW);
                float size = px(10.0F);
                Draw.icon(icon, x + (width - size) * 0.5F, y + (height - size) * 0.5F, size,
                    hovered && active ? 0xFF000000 | Theme.ACCENT : tint);
            }
            case ROUND -> {
                press.set(0.0F);
                float amount = hover.value();
                float radius = Math.min(width, height) * 0.5F;
                float centerX = x + width * 0.5F;
                float centerY = y + height * 0.5F;
                // The circle keeps its box and only its filling and ring animate, so the shape the
                // pointer is on never moves under it; the zoom is what gives the button its life.
                float zoom = (ROUND_REST_ZOOM + (1.0F - ROUND_REST_ZOOM) * amount)
                    * (1.0F - 0.06F * press.value());
                Transform.scaledAbout(centerX, centerY, zoom, () -> {
                    Draw.circle(centerX, centerY, radius, Colors.lerp(Theme.ROW, Theme.HOVER, amount));
                    Draw.outline(x, y, width, height, radius, 1.0F,
                        Colors.lerp(Theme.HAIRLINE, Theme.accent(0.85F), amount));
                    float glyph = Math.min(width, height) * 0.46F;
                    Draw.icon(icon, centerX - glyph * 0.5F, centerY - glyph * 0.5F, glyph,
                        active ? Colors.lerp(Theme.DIM, 0xFF000000 | Theme.TEXT, amount) : Theme.MUTED);
                });
            }
            case FILLED -> {
                // The shared control gradient, seen through Draw.controlWash: the same band, at
                // the same heft, as the on toggle beside it in a module's settings window. A flat
                // rose fill here is what made the window's actions look like a different product
                // from the module row that opened it.
                Draw.controlWash(x, y, width, height, px(5.0F), active ? 1.0F : 0.35F);
                if (hovered && active) Draw.rect(x, y, width, height, px(5.0F), Theme.HOVER);
                CharSequence shown = UiText.fit(label, width - px(10.0F), px(7.0F));
                UiText.drawIn(shown, x, y, width, height, px(7.0F),
                    Theme.contrast(Theme.washMid(1.0F)), true);
            }
        }
    }

    @Override
    public boolean click(float mouseX, float mouseY, int button) {
        if (button != 0 || !ready() || !inside(mouseX, mouseY)) return false;
        if (style == Style.ROUND) press.snap(1.0F);
        if (action != null) action.run();
        return true;
    }
}
