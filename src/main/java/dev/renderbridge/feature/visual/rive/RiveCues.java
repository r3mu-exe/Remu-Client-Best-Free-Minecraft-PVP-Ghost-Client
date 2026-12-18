package dev.renderbridge.feature.visual.rive;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.sound.SoundEvent;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * The kill effect's own four cues, ported 1:1 from the source's {@code FragEffectSoundQueue}.
 *
 * <p><b>A hit is not one sound, it is four at different times.</b> The source plays a pulse with the
 * kill, then a knock, a scatter of sparks and an echo at three multiples of the same scaled step, so
 * the effect keeps ringing after the wave has already left. The step is scaled by the same
 * {@code Speed} multiplier everything else is, which is why it is handed in rather than computed
 * here: a fast effect is a fast sound.
 *
 * <p><b>Everything is a UI sound, at the ear.</b> The source plays each one through
 * {@code SimpleSoundInstance.forUI} - a non-positional sound on the UI channel, so it is audible
 * wherever the player is looking and cannot be attenuated by distance from a kill that may be
 * behind them. This client's own name for that factory is {@code PositionedSoundInstance.ui}, with
 * the same two arguments in the same order (pitch, volume).
 *
 * <p>A cue can never take a frame down: the sound manager is guarded and the call is wrapped, which
 * is the rule every other sound emission in this client follows.
 */
public final class RiveCues {

    private final List<Scheduled> scheduled = new ArrayList<>();

    /** Queues one cue, or plays it now when its own delay is zero. */
    public void schedule(SoundEvent sound, long delayMillis, float volume) {
        if (sound == null) {
            return;
        }
        if (delayMillis <= 0L) {
            play(sound, volume);
            return;
        }
        this.scheduled.add(new Scheduled(sound, System.currentTimeMillis() + delayMillis, volume));
    }

    /** One tick: every cue whose time has come is played and dropped. */
    public void tick() {
        if (this.scheduled.isEmpty()) {
            return;
        }
        long now = System.currentTimeMillis();
        Iterator<Scheduled> iterator = this.scheduled.iterator();
        while (iterator.hasNext()) {
            Scheduled cue = iterator.next();
            if (cue.playAtMillis <= now) {
                play(cue.sound, cue.volume);
                iterator.remove();
            }
        }
    }

    /** How many cues are waiting; the module's own bookkeeping and the tests'. */
    public int size() {
        return this.scheduled.size();
    }

    public void clear() {
        this.scheduled.clear();
    }

    private static void play(SoundEvent sound, float volume) {
        try {
            MinecraftClient client = MinecraftClient.getInstance();
            if (client == null || client.getSoundManager() == null) {
                return;
            }
            client.getSoundManager().play(PositionedSoundInstance.ui(sound, 1.0F, volume));
        } catch (Throwable ignored) {
            // A cue is the least important thing on this path; it may never take a frame down.
        }
    }

    private record Scheduled(SoundEvent sound, long playAtMillis, float volume) {
    }
}
