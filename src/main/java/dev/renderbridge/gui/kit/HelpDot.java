package dev.renderbridge.gui.kit;

import dev.renderbridge.feature.client.GlowOverlayFeature;

import java.util.List;
import java.util.function.Supplier;

/**
 * The "?" dot that explains a setting — adin's {@code component/HelpDot}.
 *
 * <p>Hovering pops a small bordered card with the setting's description, wrapped to at most
 * three lines and kept inside the panel by {@link #setLimits}.
 */
public final class HelpDot extends Control {
    private static final float TOOLTIP_PADDING = 5.0F;
    private static final float TOOLTIP_GAP = 4.0F;
    private static final float TOOLTIP_LINE = 9.0F;
    private static final int TOOLTIP_LINES = 3;

    private final Supplier<CharSequence> tooltip;
    private final Transition shown = new Transition(0.0F, 120);
    private float leftLimit;
    private float rightLimit = Float.MAX_VALUE;

    public HelpDot(float x, float y, float size, float scale, Supplier<CharSequence> tooltip) {
        super(x, y, size, size, scale);
        this.tooltip = tooltip;
    }

    /** Keeps the tooltip inside the overlay it belongs to. */
    public void setLimits(float left, float right) {
        this.leftLimit = left;
        this.rightLimit = right;
    }

    private CharSequence text() {
        CharSequence value = tooltip == null ? null : tooltip.get();
        return value == null ? "" : value;
    }

    @Override
    public void draw(float mouseX, float mouseY) {
        boolean hovered = active && visible && inside(mouseX, mouseY);
        shown.set(hovered ? 1.0F : 0.0F);
        Draw.rect(x, y, width, height, width * 0.5F, Theme.CONTROL);
        // The glyph's own ink goes on the circle's centre, not its advance box: a "?" is not
        // centred in the box a centred label uses, which is why it looked off-centre in here.
        UiText.drawGlyphCentered("?", x + width * 0.5F, centerY(), px(6.5F), Theme.DIM, false);
    }

    @Override
    public void drawLayer(float mouseX, float mouseY) {
        float amount = shown.value();
        if (amount <= 0.01F || text().length() == 0) return;
        float tooltipScale = GlowOverlayFeature.hoverDescriptionScale();
        float textSize = px(6.5F) * tooltipScale;
        float padding = px(TOOLTIP_PADDING) * tooltipScale;
        float lineHeight = px(TOOLTIP_LINE) * tooltipScale;
        float available = Math.max(px(40.0F), rightLimit - leftLimit - 2.0F * padding);
        List<CharSequence> lines = UiText.wrap(text(), available, textSize, TOOLTIP_LINES);
        if (lines.isEmpty()) return;
        float widest = 0.0F;
        for (CharSequence line : lines) widest = Math.max(widest, UiText.width(line, textSize));
        float boxWidth = widest + 2.0F * padding;
        float verticalPadding = px(2.5F) * tooltipScale;
        float boxHeight = lines.size() * lineHeight + 2.0F * verticalPadding;
        float boxX = Math.max(Math.min(x + width * 0.5F - boxWidth * 0.5F, rightLimit - boxWidth), leftLimit);
        float boxY = y - px(TOOLTIP_GAP) - boxHeight;

        Transform.translated(0.0F, px(3.0F) * (1.0F - amount), () -> Opacity.with(amount, () -> {
            Draw.bordered(boxX, boxY, boxWidth, boxHeight, px(4.0F), Theme.POPUP, Theme.POPUP_BORDER);
            for (int i = 0; i < lines.size(); i++) {
                UiText.drawCenteredY(lines.get(i), boxX + padding, boxY + verticalPadding + lineHeight * (i + 0.5F),
                    textSize, Theme.TEXT, false);
            }
        }));
    }

    @Override
    public boolean click(float mouseX, float mouseY, int button) {
        return inside(mouseX, mouseY);
    }
}
