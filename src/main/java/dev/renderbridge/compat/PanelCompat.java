package dev.renderbridge.compat;

import net.minecraft.client.gui.screen.Screen;

import java.util.ArrayList;
import java.util.List;

public final class PanelCompat {
    private static final List<Class<?>> settingsScreens = new ArrayList<>();

    private PanelCompat() {}

    public static void registerSettingsScreen(Class<?> clazz) {
        if (clazz != null && !settingsScreens.contains(clazz)) {
            settingsScreens.add(clazz);
        }
    }

    public static boolean isSettingsScreen(Screen screen) {
        if (screen == null) return false;
        for (Class<?> clazz : settingsScreens) {
            if (clazz.isInstance(screen)) return true;
        }
        return false;
    }
}
