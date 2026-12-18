package dev.renderbridge.feature.attack;

import dev.renderbridge.config.BooleanSettingEntry;
import dev.renderbridge.config.ModeSettingEntry;
import dev.renderbridge.config.NumberSettingEntry;
import dev.renderbridge.event.events.AttackListener;
import dev.renderbridge.feature.Feature;
import dev.renderbridge.feature.FeatureCategory;
import dev.renderbridge.gui.ModSounds;
import dev.renderbridge.util.ProtectedText;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.client.sound.SoundInstance;
import net.minecraft.entity.LivingEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.random.Random;

import java.util.concurrent.ThreadLocalRandom;

/**
 * Hit Sound — one recording per landed hit.
 *
 * <p>The recording is played as a <b>held</b> {@link SoundInstance} rather than through
 * {@code world.playSound}, because a sound the module cannot name is a sound it cannot stop. The
 * instance is built with the very constructor vanilla builds for
 * {@code playSound(player, blockPos, sound, category, volume, pitch)} - the same category, volume,
 * pitch and block-centre position - so the sound itself is unchanged; what is new is that the module
 * keeps the handle.
 *
 * <p><b>{@code Cut Previous} is what that handle is for.</b> At real CPS a two-to-three second
 * recording outlives the next several hits, so a burst stacks every recording on top of the last one
 * and none of them is legible. With the switch on (the default) each new hit stops the recording it
 * is replacing first, so a burst is always one voice: the newest one. With it off the module behaves
 * exactly as it always did and the recordings stack.
 */
public final class HitSoundFeature extends Feature implements AttackListener {
	public enum SoundType {
		MOAN("Moan"), METALLIC("Metallic"), CRIME("Crime"), MADARCHOD("Le Madarchod");

		private final String label;

		SoundType(String label) {
			this.label = label;
		}

		@Override
		public String toString() {
			return label;
		}
	}

	private final ModeSettingEntry<SoundType> soundType = new ModeSettingEntry<>(ProtectedText.fromInts(new int[]{0x4d,0x78,0x79,0x6b,0x66,0x1b,0x64,0x50,0x56,0x3a}), SoundType.MOAN, SoundType.class);
	private final NumberSettingEntry volume = new NumberSettingEntry(ProtectedText.fromInts(new int[]{0x48,0x78,0x60,0x70,0x6f,0x5e}), 0.1, 2.0, 1.0, 0.1);
	/** The next hit stops the recording this one is replacing, instead of stacking on top of it. */
	private final BooleanSettingEntry cutPrevious = new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x5D,0x62,0x78,0x25,0x52,0x49,0x55,0x5F,0x4F,0x30,0x21,0x3E}), true);

	/** The recording this module last started, so the next hit can stop it. */
	private SoundInstance playing;

	public HitSoundFeature() {
		super(ProtectedText.fromInts(new int[]{0x56,0x7e,0x78,0x56,0x6d,0x4e,0x5e,0x4d}), ProtectedText.fromInts(new int[]{0x4e,0x7b,0x6d,0x7c,0x71,0x1b,0x44,0x41,0x43,0x7f,0x27,0x28,0x26,0x26,0x1b,0x5,0xb,0x3,0xbc,0xe6,0xfd,0xfe,0xee,0xdd,0x96,0xd8,0xcc,0xb8,0xb4,0xf3,0xb1,0xae,0x8b,0xd7,0x84,0x8c,0x96,0x3b,0x71,0x67,0x26,0x5a,0x5a,0x59,0x43,0x57,0x21}), -1, FeatureCategory.VISUAL);
		addSettings(soundType, volume, cutPrevious);
	}

	@Override
	public void onEnable() {
		eventBus.add(AttackListener.class, this);
		super.onEnable();
	}

	@Override
	public void onDisable() {
		eventBus.remove(AttackListener.class, this);
		stopPlaying();
		super.onDisable();
	}

	@Override
	public void onAttack(AttackEvent event) {
		if (mc.player == null || mc.world == null || !(event.getTarget() instanceof LivingEntity)) return;

		SoundEvent sound = switch (soundType.getMode()) {
			case MOAN -> switch (ThreadLocalRandom.current().nextInt(4)) {
				case 0 -> ModSounds.HIT_MOAN_1;
				case 1 -> ModSounds.HIT_MOAN_2;
				case 2 -> ModSounds.HIT_MOAN_3;
				default -> ModSounds.HIT_MOAN_4;
			};
			case METALLIC -> ModSounds.HIT_METALLIC;
			case CRIME -> ModSounds.HIT_CRIME;
			case MADARCHOD -> ModSounds.HIT_MADARCHOD;
		};
		play(sound);
	}

	/**
	 * Plays one recording, cutting the one it replaces first when the switch is on.
	 *
	 * <p>The cut is asked for before the new instance is built, so the module never stops the sound it
	 * is about to start, and the pair of calls sits behind the same {@code getSoundManager()} guard -
	 * a client whose sound system is not up yet simply plays nothing, as it always has.
	 */
	private void play(SoundEvent sound) {
		if (mc.player == null || mc.getSoundManager() == null) return;
		try {
			boolean previousPlaying = playing != null && mc.getSoundManager().isPlaying(playing);
			if (shouldCutPrevious(cutPrevious.getValue(), previousPlaying)) {
				mc.getSoundManager().stop(playing);
			}
			BlockPos pos = mc.player.getBlockPos();
			PositionedSoundInstance instance = new PositionedSoundInstance(sound, SoundCategory.BLOCKS,
					volume.getValueFloat(), 1.0F, Random.create(),
					pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D);
			mc.getSoundManager().play(instance);
			playing = instance;
		} catch (Throwable ignored) {
			// A sound is the least important thing on this path; it may never take a frame down.
		}
	}

	/** Stops whatever this module last started, if it is still audible. */
	private void stopPlaying() {
		try {
			if (playing != null && mc.getSoundManager() != null) {
				mc.getSoundManager().stop(playing);
			}
		} catch (Throwable ignored) {
		} finally {
			playing = null;
		}
	}

	/**
	 * Whether the recording a new hit is replacing has to be stopped.
	 *
	 * <p>Pure, so the rule can be pinned without a game: the switch has to be on <b>and</b> there has
	 * to be something still playing - a finished recording needs no cut, and asking the sound manager
	 * to stop an instance it has already released is a call with nothing behind it.
	 */
	static boolean shouldCutPrevious(boolean cutPrevious, boolean previousStillPlaying) {
		return cutPrevious && previousStillPlaying;
	}
}
