package dev.renderbridge.gui;

import dev.renderbridge.engine.DynamicLightingEngine;
import dev.renderbridge.feature.client.GlowOverlayFeature;
import net.minecraft.client.gui.screen.Screen;

/**
 * Opens ZXZX. The legacy layout enum remains readable for older configs.
 */
public final class GuiScreenFactory {
    private GuiScreenFactory() {
    }

    /** The screen the user selected. */
    public static Screen createSelected() {
        GlowOverlayFeature.guiVariant.setMode(GuiVariant.CASCADE);
        return create(GuiVariant.CASCADE);
    }

    public static Screen create(GuiVariant variant) {
        return new dev.renderbridge.gui.zxzx.client.ui.clickgui.ScreenClickGUI();
    }

    /** True when {@code screen} belongs to {@code variant}. */
    public static boolean matches(Screen screen, GuiVariant variant) {
        return screen instanceof dev.renderbridge.gui.zxzx.client.ui.clickgui.ScreenClickGUI;
    }

    /**
     * Switches layouts: stores the choice, drops the cached screen and (when asked) reopens
     * the new one immediately, so a switcher control swaps the GUI in place.
     */
    public static void switchTo(GuiVariant variant, boolean reopen) {
        if (variant == null) return;
        GlowOverlayFeature.guiVariant.setMode(GuiVariant.CASCADE);
        DynamicLightingEngine engine = DynamicLightingEngine.INSTANCE;
        if (engine != null) engine.invalidateSettingsScreen();
        saveChoice();
        if (reopen && DynamicLightingEngine.mc != null) {
            try {
                DynamicLightingEngine.mc.setScreenAndRender(create(variant));
            } catch (Throwable ignored) {
            }
        }
    }

    /** Flips to the other screen, for a one-click "swap GUI" control. */
    public static void swap(boolean reopen) {
        switchTo(GuiVariant.current().other(), reopen);
    }

    /** Persists the selection with the main config. */
    public static void saveChoice() {
        try {
            if (DynamicLightingEngine.INSTANCE != null && DynamicLightingEngine.INSTANCE.getConfigManager() != null) {
                DynamicLightingEngine.INSTANCE.getConfigManager().saveMainConfig();
            }
        } catch (Throwable ignored) {
        }
    }

}
