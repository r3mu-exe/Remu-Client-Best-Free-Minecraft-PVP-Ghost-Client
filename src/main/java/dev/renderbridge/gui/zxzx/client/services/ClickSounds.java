package dev.renderbridge.gui.zxzx.client.services;

import dev.renderbridge.feature.client.GlowOverlayFeature;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.Identifier;

public final class ClickSounds {
    public enum Pack {
        OFF("Off"), SMOOTH("Smooth"), CELESTIAL("Celestial"), NURSULTAN("Nursultan"),
        AKRIEN("Akrien"), TECH("Tech"), BLOP("Blop");

        private final String title;

        Pack(String title) { this.title = title; }

        @Override
        public String toString() { return title; }
    }

    public static void play(boolean enabled) {
        Pack pack = GlowOverlayFeature.modernSound.getMode();
        float volume = GlowOverlayFeature.modernSoundVolume.getValueFloat();
        if (pack == Pack.OFF || volume <= 0f) return;
        String file = pack.name().toLowerCase(java.util.Locale.ROOT) + (enabled ? "_on" : "_off");
        var manager = MinecraftClient.getInstance().getSoundManager();
        if (manager != null) {
            manager.play(PositionedSoundInstance.ui(SoundEvent.of(Identifier.of("zxcv", file)), 1f, volume));
        }
    }

    private ClickSounds() {}
}
