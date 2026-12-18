package dev.renderbridge.gui;

import net.minecraft.registry.Registry;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.Identifier;

/**
 * The one place a cue becomes addressable, and the only registration the core performs.
 *
 * <p>A client that ships in {@code mods/} registers its cues while the game is still starting, so
 * the registry is open. A ghost client attaches to a game that is already running, and the client
 * freezes its registries at the end of mod init (Fabric's registry sync calls
 * {@code Registries.freezeRegistries()} from {@code MinecraftMixin.afterModInit}), so
 * {@code Registry.register} throws {@code IllegalStateException: Registry is already frozen}.
 * Letting that escape kills the whole core inside {@code DynamicLightingEngine}'s constructor.
 *
 * <p>The registry is an index, never the sound itself: playback resolves the event's id through
 * the resource pack's {@code sounds.json} ({@code SoundInstance.getSoundSet} asks
 * {@code SoundManager.get(Identifier)}), so an event that was never indexed plays exactly the
 * same. Losing the entry is cosmetic (no {@code /playsound} name), never a reason to fail.
 */
final class SoundCues {

	private SoundCues() {
	}

	static SoundEvent register(Registry<SoundEvent> registry, String path) {
		Identifier id = Identifier.of("renderbridge", path);
		SoundEvent event = SoundEvent.of(id);
		try {
			return Registry.register(registry, id, event);
		} catch (IllegalStateException frozen) {
			return event;
		}
	}
}
