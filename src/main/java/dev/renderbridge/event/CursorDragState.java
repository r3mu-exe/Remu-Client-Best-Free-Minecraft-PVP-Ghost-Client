package dev.renderbridge.event;

/**
 * Static state holder for the cursor RMB drag state.
 * Lives in the loader jar (event package) so the mixin can access it
 * without referencing core.bin classes.
 */
public final class CursorDragState {
    private static volatile boolean rmbDragActive = false;

    public static boolean isRmbDragActive() {
        return rmbDragActive;
    }

    public static void setRmbDragActive(boolean active) {
        rmbDragActive = active;
    }
}
