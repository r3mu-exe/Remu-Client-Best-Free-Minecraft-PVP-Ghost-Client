package dev.renderbridge.compat;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;

import java.util.function.Consumer;

public final class GleamCompat {
    private static Consumer<Screen> renderer;
    private static boolean registered = false;

    private GleamCompat() {}

    public static void register(Consumer<Screen> hook) {
        renderer = hook;
        registered = true;
    }

    public static void unregister() {
        renderer = null;
        registered = false;
    }

    public static boolean isRegistered() {
        return registered;
    }

    public static void render() {
        try {
            MinecraftClient mc = MinecraftClient.getInstance();
            if (mc != null && mc.currentScreen != null && renderer != null) {
                renderer.accept(mc.currentScreen);
            }
        } catch (Throwable t) {
            ModLogger.err("GleamCompat.render error: " + t.getMessage(), t);
        }
    }
}
