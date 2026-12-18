package dev.renderbridge.gui.sidebar;

import dev.renderbridge.engine.DynamicLightingEngine;

/**
 * Profile persistence for the sidebar interface.
 *
 * <p>Toggling a module, moving a slider or binding a key has to survive a restart, and every
 * interaction in the pages already ends in a call to here. It is deliberately tiny and never
 * throws: a screen that fails to save must not break the frame it is drawing.
 */
public final class Profiles {
    private Profiles() {
    }

    /** Writes the current profile to disk (silently). */
    public static void save() {
        try {
            DynamicLightingEngine.INSTANCE.getProfileManager().saveProfile();
        } catch (Throwable ignored) {
        }
    }
}
