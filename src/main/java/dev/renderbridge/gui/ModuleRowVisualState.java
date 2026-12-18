package dev.renderbridge.gui;

public enum ModuleRowVisualState {
    DISABLED(false),
    DISABLED_HOVERED(false),
    ENABLED(true),
    ENABLED_HOVERED(true);

    private final boolean persistentAccent;

    ModuleRowVisualState(boolean persistentAccent) {
        this.persistentAccent = persistentAccent;
    }

    public static ModuleRowVisualState resolve(boolean enabled, boolean hovered) {
        if (enabled) return hovered ? ENABLED_HOVERED : ENABLED;
        return hovered ? DISABLED_HOVERED : DISABLED;
    }

    public boolean hasPersistentAccent() {
        return persistentAccent;
    }
}
