package dev.renderbridge.feature.client;

import dev.renderbridge.engine.DynamicLightingEngine;
import dev.renderbridge.feature.Feature;
import dev.renderbridge.feature.FeatureCategory;
import dev.renderbridge.config.ModeSettingEntry;
import dev.renderbridge.config.NumberSettingEntry;
import dev.renderbridge.gui.GuiSoundOptions;
import dev.renderbridge.util.ProtectedText;

public final class AudioCueFeature extends Feature {
    public static final ModeSettingEntry<GuiSoundOptions.ClickSound> CLICK_SOUNDS = new ModeSettingEntry<>(
        ProtectedText.fromInts(new int[]{0x5D,0x7B,0x65,0x66,0x69,0x1B,0x63,0x46,0x53,0x31,0x30,0x3E}),
        GuiSoundOptions.ClickSound.Default,
        GuiSoundOptions.ClickSound.class
    );
    public static final ModeSettingEntry<GuiSoundOptions.HoverSound> HOVER_SOUNDS = new ModeSettingEntry<>(
        ProtectedText.fromInts(new int[]{0x56,0x78,0x7A,0x60,0x70,0x1B,0x63,0x46,0x53,0x31,0x30,0x3E}),
        GuiSoundOptions.HoverSound.Default,
        GuiSoundOptions.HoverSound.class
    );
    // "Volume" — 0..150 %, because 100 % is the shipped balance rather than the ceiling: a user
    // who finds the cues quiet can ask for more instead of being stuck at "exactly as loud as the
    // defaults". See GuiSoundOptions.volumeScale.
    public static final NumberSettingEntry VOLUME = new NumberSettingEntry(
        ProtectedText.fromInts(new int[]{0x48,0x78,0x60,0x70,0x6F,0x5E}),
        0.0, 150.0, 100.0, 1.0
    );

    public AudioCueFeature() {
        super(
            ProtectedText.fromInts(new int[]{0x4D,0x78,0x79,0x6B,0x66,0x48}),
            ProtectedText.fromInts(new int[]{0x5D,0x7F,0x63,0x6A,0x71,0x5E,0x10,0x6A,0x4A,0x36,0x37,0x26,0x0D,0x16,0x31,0x51,0x0D,0x0B,0xF5,0xF6,0xF9,0xAB,0xE1,0xD7,0xD2,0x8F,0xCC,0xB2,0xAC,0xB6,0xBA,0xE1,0x8D,0x98,0x99,0x8B,0x86,0x68,0x3E}),
            -1,
            FeatureCategory.INTERFACE
        );
        CLICK_SOUNDS.setDescription("Play a sound when clicking GUI controls.");
        HOVER_SOUNDS.setDescription("Play a sound when hovering over GUI controls.");
        VOLUME.setDescription("Set the volume of interface sounds.");
        addSettings(CLICK_SOUNDS, HOVER_SOUNDS, VOLUME);
    }

    public static boolean isActive() {
        if (DynamicLightingEngine.INSTANCE == null
            || DynamicLightingEngine.INSTANCE.getFeatureRegistry() == null) return false;
        AudioCueFeature feature = DynamicLightingEngine.INSTANCE.getFeatureRegistry().getModule(AudioCueFeature.class);
        return feature != null && feature.isEnabled();
    }

    public static GuiSoundOptions.SoundId selectedClickSound() {
        return GuiSoundOptions.soundId(CLICK_SOUNDS.getMode());
    }

    public static GuiSoundOptions.SoundId selectedHoverSound() {
        return GuiSoundOptions.soundId(HOVER_SOUNDS.getMode());
    }

    public static GuiSoundOptions.SoundId selectedToggleSound(boolean enabled) {
        return GuiSoundOptions.toggleSoundId(CLICK_SOUNDS.getMode(), enabled);
    }

    public static float volumeScale() {
        return GuiSoundOptions.volumeScale(VOLUME.getValue());
    }

    @Override
    public boolean isEnabledByDefault() {
        return true;
    }
}
