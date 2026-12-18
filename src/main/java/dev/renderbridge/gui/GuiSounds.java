package dev.renderbridge.gui;

import dev.renderbridge.engine.DynamicLightingEngine;
import dev.renderbridge.feature.client.AudioCueFeature;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.sound.SoundEvent;

/**
 * Plays the interface's own cues - the backup's {@code ModernUiSupport} emitters, ported as they were.
 *
 * <p>The cues themselves are the backup's, 1:1, but the <b>gains are not any more</b>: the ported
 * numbers (click 0.60, hover 0.22, open 0.80, close 0.65, keypress 0.35, scroll 0.30) turned out to
 * be a third of the loudness the interface needs, because the Volume row is a 0-1 multiplier on top
 * of them rather than a boost - at 100 % the constants here are exactly what is heard, and hover at
 * 0.22 was inaudible under the game. Every cue is lifted (hover 0.70, click 0.90, toggle 0.95/0.85,
 * open 1.00, close 0.85, keypress 0.70, scroll 0.60) and the panels screen's own quieter copies are
 * lifted with them, so the two layouts still agree about how loud this interface is.
 *
 * <p>Nothing here may throw. These calls sit inside per-frame UI code, and a cue is never worth an
 * exception: the resolution of the selected sound, the sound manager and the module lookup are all
 * guarded, because they run before the engine is fully bootstrapped on the first frames.
 */
public final class GuiSounds {
    /** The backup's slider-tick throttle: a drag is one cue, not one per pixel. */
    private static final long SLIDER_TICK_MILLIS = 90L;
    /** The backup's scroll throttle. */
    private static final long SCROLL_MILLIS = 45L;

    private static long lastSliderTick;
    private static long lastScroll;

    private GuiSounds() {
    }

    /** The main click cue: a button, a row, a picker option. */
    public static void click() {
        play(() -> ModSounds.resolve(AudioCueFeature.selectedClickSound()), 0.90f, 1.0f);
    }

    /** A toggle's cue: which of the two it is depends on the value it just took. */
    public static void toggle(boolean enabled) {
        play(() -> ModSounds.resolve(AudioCueFeature.selectedToggleSound(enabled)),
            enabled ? 0.95f : 0.85f, 1.0f);
    }

    /**
     * The hover cue, played once per control as the pointer arrives on it.
     *
     * <p>0.22 was the backup's own number, and it is why the user read the sidebar's hover as
     * broken - "hover sounds new gui me work nahi karre ... sounds and volume bohot kaam hai 100 pe
     * rakhne ke baad bhi". The cue was playing all along, at about a third of a click's loudness, so
     * it disappeared under the game. The Volume row does not scale these: it is a 0-1 multiplier on
     * top of them, so the constants here <i>are</i> the ceiling and they have to be audible on their
     * own. 0.70 is roughly a click's heft at the pitch the hover voice sits at.
     */
    public static void hover() {
        play(() -> ModSounds.resolve(AudioCueFeature.selectedHoverSound()), 0.70f, 1.0f);
    }

    public static void open() {
        play(() -> ModSounds.OPEN, 1.00f, 1.0f);
    }

    public static void close() {
        play(() -> ModSounds.CLOSE, 0.85f, 1.0f);
    }

    /** A key typed into a text field. */
    public static void keypress() {
        play(() -> ModSounds.resolve(GuiSoundOptions.defaultSoundId(GuiSoundOptions.SoundRole.KEYPRESS)),
            0.70f, 1.0f);
    }

    /** A slider moving: at most one cue every {@link #SLIDER_TICK_MILLIS}. */
    public static void sliderTick() {
        long now = System.currentTimeMillis();
        if (now - lastSliderTick < SLIDER_TICK_MILLIS) return;
        lastSliderTick = now;
        play(() -> ModSounds.resolve(AudioCueFeature.selectedClickSound()), 0.85f, 1.0f);
    }

    /** A wheel notch: at most one cue every {@link #SCROLL_MILLIS}. */
    public static void scroll() {
        long now = System.currentTimeMillis();
        if (now - lastScroll < SCROLL_MILLIS) return;
        lastScroll = now;
        play(() -> ModSounds.resolve(GuiSoundOptions.defaultSoundId(GuiSoundOptions.SoundRole.SCROLL)),
            0.60f, 1.0f);
    }

    /**
     * Emits one cue, swallowing everything.
     *
     * <p>The supplier is resolved <b>inside</b> the guard: {@code ModSounds.resolve} touches the
     * registry and {@code AudioCueFeature} touches the module registry, both of which can be
     * unavailable on the very first frames - and a cue that throws from a widget's draw is a blank
     * screen, which is far worse than silence.
     */
    private static void play(java.util.function.Supplier<SoundEvent> sound, float gain, float pitch) {
        try {
            MinecraftClient mc = DynamicLightingEngine.mc;
            if (mc == null || mc.getSoundManager() == null) return;
            if (!AudioCueFeature.isActive()) return;
            float volume = AudioCueFeature.volumeScale() * gain;
            if (volume <= 0.0f) return;
            SoundEvent event = sound.get();
            if (event == null) return;
            mc.getSoundManager().play(PositionedSoundInstance.ui(event, pitch, volume));
        } catch (Throwable ignored) {
            // A cue is never worth an exception.
        }
    }
}
