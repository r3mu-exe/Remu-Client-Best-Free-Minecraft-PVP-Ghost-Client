package dev.renderbridge.feature.attack.quell.config;

import dev.renderbridge.feature.Feature;
import dev.renderbridge.util.ProtectedText;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.toast.SystemToast;
import net.minecraft.text.Text;

public final class NameRegistry {
    private NameRegistry() {}

    public static void postNotification(Feature feature, CharSequence message) {
        MinecraftClient client = MinecraftClient.getInstance();
        client.execute(() -> SystemToast.add(client.getToastManager(), SystemToast.Type.PERIODIC_NOTIFICATION,
            Text.literal(ProtectedText.plain(feature.getName())), Text.literal(plain(message))));
    }

    private static String plain(CharSequence text) {
        if (text instanceof ProtectedText) return ProtectedText.plain(text);
        StringBuilder result = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            char value = text.charAt(i);
            result.append(value >= 0xE100 && value < 0xE200 ? (char) ((value - 0xE100) ^ 0x5A) : value);
        }
        return result.toString();
    }
}
