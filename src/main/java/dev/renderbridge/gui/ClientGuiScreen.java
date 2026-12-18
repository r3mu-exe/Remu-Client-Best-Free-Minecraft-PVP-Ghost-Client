package dev.renderbridge.gui;

/**
 * Common lifecycle and mouse-bind hooks shared by every Remu settings screen.
 */
public interface ClientGuiScreen {
    /**
     * Tears the screen down: this is the end of the close, not the start of it.
     *
     * <p>Every close path lands here exactly once - the exit animation finishing, Escape, and
     * the module's own {@code onDisable}.
     */
    void onGuiClose();

    /**
     * Asks the screen to close.
     *
     * <p>A screen with a closing animation starts it here and calls {@link #onGuiClose()} itself
     * when the animation is done; a screen without one may tear down immediately. The distinction
     * matters because the module's off-switch ({@code GlowOverlayFeature.onDisable}) is not the
     * screen's own close: calling {@link #onGuiClose()} from there skipped the animation, which
     * is why pressing RShift closed the interface instantly while Escape animated it.
     */
    default void requestClose() {
        onGuiClose();
    }

    /** Whether the screen is already on its way out. */
    default boolean isClosing() {
        return false;
    }

    default boolean captureMouseKeybind(int button) {
        return false;
    }
}
