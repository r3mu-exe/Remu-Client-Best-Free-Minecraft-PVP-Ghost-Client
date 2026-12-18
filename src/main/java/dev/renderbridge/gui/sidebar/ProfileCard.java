package dev.renderbridge.gui.sidebar;

import java.util.ArrayList;
import java.util.List;

import dev.renderbridge.engine.DynamicLightingEngine;
import dev.renderbridge.gui.GuiText;
import dev.renderbridge.gui.PlayerAvatar;
import dev.renderbridge.gui.kit.Button;
import dev.renderbridge.gui.kit.Control;
import dev.renderbridge.gui.kit.Draw;
import dev.renderbridge.gui.kit.Icons;
import dev.renderbridge.gui.kit.PanelLayout;
import dev.renderbridge.gui.kit.Theme;
import dev.renderbridge.gui.kit.UiText;
import dev.renderbridge.render.nanovg.Renderer;

/**
 * The card at the bottom of the sidebar: the player's own head, their name and their UID.
 *
 * <p>It is an identity card, as in the reference interface - not a toolbar. The buttons it used
 * to carry (configs, client settings, the other layout) are rows of the sidebar's {@code GENERAL}
 * group now, where they are labelled instead of being four unmarked glyphs whose only hint was
 * the tooltip. One control stays here: the power button that closes the interface, because a
 * card at the bottom of a window is exactly where that belongs.
 *
 * <p>Everything derives from the card's own rectangle: the card's width fixes how much room the
 * name has and the height is a constant band plus its padding, so the text can never overrun the
 * card on a smaller window.
 */
public final class ProfileCard {
    /** Side padding, and the gap between the avatar and the text. */
    private static final float PAD = 5.0F;
    private static final float TEXT_GAP = 4.0F;
    /** Height of the avatar / name / UID band. */
    private static final float IDENTITY = 24.0F;
    private static final float AVATAR = 16.0F;
    private static final float RADIUS = 6.0F;
    private static final float NAME_SIZE = 7.5F;
    private static final float UID_SIZE = 6.0F;
    /** The status dot at the card's right edge. */
    private static final float DOT = 3.5F;
    private static final float CLOSE = 12.0F;

    private final List<Control> controls = new ArrayList<>();
    private PanelLayout layout;
    private float scale = 1.0F;
    private float builtScale = -1.0F;
    private Button close;

    public List<Control> controls() {
        return controls;
    }

    public void layout(PanelLayout layout) {
        if (layout == null) return;
        this.layout = layout;
        this.scale = layout.scale();
        if (Math.abs(builtScale - scale) > 0.0001F || controls.isEmpty()) build();
        position();
    }

    private void build() {
        builtScale = scale;
        controls.clear();
        close = Button.icon(0.0F, 0.0F, 0.0F, scale, Icons.POWER, ProfileCard::closeUi);
        controls.add(close);
    }

    private void position() {
        float size = layout.atLeastOne(CLOSE);
        float rowX = x() + width() - layout.scaled(PAD) - size;
        close.setWidth(size);
        close.setHeight(size);
        close.setX(rowX);
        close.setY(centerY() - size * 0.5F);
    }

    private float x() {
        return layout.x() + layout.sidebarInset();
    }

    private float y() {
        return layout.bottom() - layout.sidebarInset() - cardHeight();
    }

    private float width() {
        return layout.sidebarWidth() - 2.0F * layout.sidebarInset();
    }

    /** The card's centre line, which the avatar, both text lines and the power button share. */
    private float centerY() {
        return y() + cardHeight() * 0.5F;
    }

    /**
     * Card height: the identity band plus its padding.
     *
     * <p>Static because it is pure arithmetic over the layout and the sidebar's height budget is
     * pinned with it - the nav rows have to clear this number.
     */
    public static float cardHeight(PanelLayout layout) {
        return 2.0F * layout.scaled(PAD) + layout.scaled(IDENTITY);
    }

    /** {@link #cardHeight(PanelLayout)} for this card's current layout. */
    public float cardHeight() {
        return cardHeight(layout);
    }

    public void setState(boolean interactive) {
        for (Control control : controls) {
            control.visible = true;
            control.active = interactive;
        }
    }

    public void draw(float mouseX, float mouseY) {
        if (layout == null) return;
        float cardX = x();
        float cardY = y();
        float cardWidth = width();
        float cardHeight = cardHeight();

        Draw.rect(cardX, cardY, cardWidth, cardHeight, layout.scaled(RADIUS), Theme.ROW);
        Draw.outline(cardX, cardY, cardWidth, cardHeight, layout.scaled(RADIUS), 1.0F, Theme.HAIRLINE);
        // No lit top edge any more: the card carried a hairline of the brand ramp, and the user
        // read that one-unit line across the name as "a colour line coming out of the card".
        // The fill and the neutral outline are what make it a card.

        float avatar = layout.atLeastOne(AVATAR);
        float avatarX = cardX + layout.scaled(PAD);
        float avatarY = centerY() - avatar * 0.5F;
        int image = PlayerAvatar.image();
        if (image <= 0) image = Renderer.loadImage(Icons.AVATAR.path());
        if (image > 0) {
            Draw.imageRounded(image, avatarX, avatarY, avatar, avatar, layout.scaled(4.0F), 0xFFFFFFFF);
        } else {
            Draw.rect(avatarX, avatarY, avatar, avatar, layout.scaled(4.0F), Theme.CONTROL);
        }
        Draw.outline(avatarX, avatarY, avatar, avatar, layout.scaled(4.0F), 1.0F, Theme.accent(0.55F));

        float textX = avatarX + avatar + layout.scaled(TEXT_GAP);
        float textRight = cardX + cardWidth - layout.scaled(PAD) - layout.atLeastOne(CLOSE) - layout.scaled(3.0F);
        float textWidth = Math.max(layout.scaled(16.0F), textRight - textX);
        UiText.drawCenteredY(UiText.fit(sessionName(), textWidth, layout.scaled(NAME_SIZE)),
            textX, centerY() - layout.scaled(4.0F), layout.scaled(NAME_SIZE), Theme.TEXT, true);
        UiText.drawCenteredY(UiText.fit(uid(), textWidth, layout.scaled(UID_SIZE)),
            textX, centerY() + layout.scaled(4.0F), layout.scaled(UID_SIZE), Theme.MUTED_TEXT, false);

        // The status dot, in the accent: the reference marks the card with one, and a literal
        // green would be the only colour in either interface that no palette can move.
        Draw.circle(textRight + layout.scaled(DOT) * 0.5F, centerY(), layout.scaled(DOT) * 0.5F,
            Theme.accent(1.0F));

        for (Control control : controls) control.draw(mouseX, mouseY);
    }

    private static CharSequence sessionName() {
        try {
            var mc = DynamicLightingEngine.mc;
            String name = mc == null ? null : mc.getSession().getUsername();
            return name == null || name.isBlank() ? GuiText.PLAYER : name;
        } catch (Throwable t) {
            return GuiText.PLAYER;
        }
    }

    private static String uid() {
        try {
            var mc = DynamicLightingEngine.mc;
            if (mc != null && mc.player != null) {
                String uuid = mc.player.getUuidAsString();
                return "UID" + uuid.substring(0, 4).toUpperCase(java.util.Locale.ROOT);
            }
        } catch (Throwable ignored) {
        }
        return "UID0000";
    }

    /** The card consumes a click when it lands on one of its buttons. */
    public boolean click(float mouseX, float mouseY, int button) {
        if (button != 0) return false;
        for (int i = controls.size() - 1; i >= 0; i--) {
            Control control = controls.get(i);
            if (control.active && control.inside(mouseX, mouseY) && control.click(mouseX, mouseY, button)) {
                return true;
            }
        }
        return false;
    }

    /** Closes the interface, the same way the power button does. */
    public static void closeUi() {
        var mc = DynamicLightingEngine.mc;
        if (mc != null) mc.setScreen(null);
    }
}
