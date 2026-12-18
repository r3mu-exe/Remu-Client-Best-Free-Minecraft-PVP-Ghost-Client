package dev.renderbridge.gui;

public final class GuiSoundOptions {
    public enum SoundId {
        DEFAULT_CLICK,
        DEFAULT_HOVER,
        DEFAULT_TOGGLE,
        KEYPRESS,
        SCROLL,
        COLLAPSE,
        TOGGLE_ON,
        TOGGLE_OFF,
        MOUSE_CLICK,
        HOVER,
        SOFT_CLICK_1,
        SOFT_CLICK_2,
        SOFT_CLICK_3,
        SOFT_CLICK_4,
        SOFT_CLICK_5,
        SOFT_CLICK_6,
        SOFT_CLICK_7,
        SOFT_CLICK_8,
        SOFT_CLICK_9,
        SOFT_CLICK_10,
        SOFT_HOVER_1,
        SOFT_HOVER_2,
        SOFT_HOVER_3,
        SOFT_HOVER_4,
        SOFT_HOVER_5,
        SOFT_HOVER_6,
        SOFT_HOVER_7,
        SOFT_HOVER_8,
        SOFT_HOVER_9,
        SOFT_HOVER_10
    }

    public enum SoundRole {
        CLICK,
        HOVER,
        KEYPRESS,
        SCROLL,
        TOGGLE,
        COLLAPSE
    }

    public enum ClickSound {
        Default,
        Mouse_Click,
        Soft_Click_1,
        Soft_Click_2,
        Soft_Click_3,
        Soft_Click_4,
        Soft_Click_5,
        Soft_Click_6,
        Soft_Click_7,
        Soft_Click_8,
        Soft_Click_9,
        Soft_Click_10
    }

    public enum HoverSound {
        Default,
        Hover,
        Soft_Hover_1,
        Soft_Hover_2,
        Soft_Hover_3,
        Soft_Hover_4,
        Soft_Hover_5,
        Soft_Hover_6,
        Soft_Hover_7,
        Soft_Hover_8,
        Soft_Hover_9,
        Soft_Hover_10
    }

    private GuiSoundOptions() {
    }

    public static String label(Enum<?> option) {
        return option.name().replace('_', ' ');
    }

    public static SoundId soundId(ClickSound option) {
        if (option == ClickSound.Default) return SoundId.DEFAULT_CLICK;
        if (option == ClickSound.Mouse_Click) return SoundId.MOUSE_CLICK;
        return SoundId.valueOf(option.name().toUpperCase(java.util.Locale.ROOT));
    }

    public static SoundId toggleSoundId(ClickSound option, boolean enabled) {
        if (option == ClickSound.Mouse_Click) return SoundId.MOUSE_CLICK;
        if (option == ClickSound.Default) return defaultSoundId(SoundRole.TOGGLE);
        return soundId(option);
    }

    public static SoundId soundId(HoverSound option) {
        if (option == HoverSound.Default) return defaultSoundId(SoundRole.HOVER);
        if (option == HoverSound.Hover) return SoundId.HOVER;
        return SoundId.valueOf(option.name().toUpperCase(java.util.Locale.ROOT));
    }

    public static SoundId defaultSoundId(SoundRole role) {
        return switch (role) {
            case CLICK -> SoundId.DEFAULT_CLICK;
            case HOVER -> SoundId.DEFAULT_HOVER;
            case KEYPRESS -> SoundId.KEYPRESS;
            case SCROLL -> SoundId.SCROLL;
            case TOGGLE -> SoundId.DEFAULT_TOGGLE;
            case COLLAPSE -> SoundId.COLLAPSE;
        };
    }

    /** The loudest the Volume row may drive a cue: 100 % is the shipped balance, not the ceiling. */
    public static final float MAX_VOLUME_SCALE = 1.5F;

    /**
     * The Volume row as a multiplier on every cue's own gain.
     *
     * <p>It used to stop at 1.0, which made 100 % mean "exactly the shipped loudness" - so a user
     * who found the interface too quiet ("sounds and volume bohot kaam hai 100 pe rakhne ke baad
     * bhi") had no way to ask for more, and the only lever left was the constants themselves. 100 %
     * is still the default and still means the shipped balance; the row simply goes to 150 % now.
     */
    public static float volumeScale(double percent) {
        return (float) Math.max(0.0, Math.min(MAX_VOLUME_SCALE, percent / 100.0));
    }
}
