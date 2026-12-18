package dev.renderbridge.gui;

import net.minecraft.registry.Registries;
import net.minecraft.sound.SoundEvent;

import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;

public final class ModSounds {
	public static final SoundEvent CLICK = register("ui.click");
	public static final SoundEvent OPEN = register("ui.open");
	public static final SoundEvent CLOSE = register("ui.close");
	public static final SoundEvent TOGGLE_ON = register("ui.toggle_on");
	public static final SoundEvent TOGGLE_OFF = register("ui.toggle_off");
	public static final SoundEvent SUCCESS = register("ui.success");
	public static final SoundEvent ERROR = register("ui.error");
	public static final SoundEvent MOUSE_CLICK = register("ui.mouse_click");
	public static final SoundEvent HOVER = register("ui.hover");
	public static final SoundEvent HIT_MOAN_1 = register("hit.moan1");
	public static final SoundEvent HIT_MOAN_2 = register("hit.moan2");
	public static final SoundEvent HIT_MOAN_3 = register("hit.moan3");
	public static final SoundEvent HIT_MOAN_4 = register("hit.moan4");
	public static final SoundEvent HIT_METALLIC = register("hit.metallic");
	public static final SoundEvent HIT_CRIME = register("hit.crime");
	public static final SoundEvent HIT_MADARCHOD = register("hit.madarchod");
	/**
	 * Kill Effect's own four cues, on the same protocol as the hit recordings above: a registry entry
	 * and a sounds.json block, so the module names them and the sound engine can find them. The pulse
	 * is one event over the five takes the source ships for it, which is what gives a streak of kills
	 * a slightly different first beat each time.
	 */
	public static final SoundEvent RIVE_PULSE = register("rive.pulse");
	public static final SoundEvent RIVE_KNOCK = register("rive.knock");
	public static final SoundEvent RIVE_SPARKS = register("rive.sparks");
	public static final SoundEvent RIVE_ECHO = register("rive.echo");
	private static final Map<GuiSoundOptions.SoundId, SoundEvent> SELECTABLE = registerSelectable();

	private ModSounds() {
	}

	public static void register() {
	}

	public static SoundEvent resolve(GuiSoundOptions.SoundId soundId) {
		return SELECTABLE.getOrDefault(soundId, CLICK);
	}

	private static Map<GuiSoundOptions.SoundId, SoundEvent> registerSelectable() {
		Map<GuiSoundOptions.SoundId, SoundEvent> sounds = new EnumMap<>(GuiSoundOptions.SoundId.class);
		for (GuiSoundOptions.SoundId soundId : GuiSoundOptions.SoundId.values()) {
			SoundEvent event = switch (soundId) {
				case DEFAULT_CLICK -> CLICK;
				case TOGGLE_ON -> TOGGLE_ON;
				case TOGGLE_OFF -> TOGGLE_OFF;
				case MOUSE_CLICK -> MOUSE_CLICK;
				case HOVER -> HOVER;
				default -> register("ui." + soundId.name().toLowerCase(Locale.ROOT));
			};
			sounds.put(soundId, event);
		}
		return sounds;
	}

	private static SoundEvent register(String path) {
		return SoundCues.register(Registries.SOUND_EVENT, path);
	}
}
