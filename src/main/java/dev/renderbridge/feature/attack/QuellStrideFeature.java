package dev.renderbridge.feature.attack;

import dev.renderbridge.compat.Access;
import dev.renderbridge.config.BooleanSettingEntry;
import dev.renderbridge.config.NumberSettingEntry;
import dev.renderbridge.event.events.AttackListener;
import dev.renderbridge.event.events.TickListener;
import dev.renderbridge.feature.Feature;
import dev.renderbridge.feature.FeatureCategory;
import dev.renderbridge.util.MathUtils;
import dev.renderbridge.util.ProtectedText;
import dev.renderbridge.util.WorldUtils;

/**
 * Auto Sneak Hit — crouches for you the moment a hit lands, and lets go again on its own.
 *
 * <p><b>Nothing here touches the network.</b> The crouch is the player's own sneak key being held
 * down ({@code mc.options.sneakKey.setPressed(true)}), which is exactly what a finger on Ctrl does,
 * and the state packet the server receives is the one vanilla sends for it — the game reads the key
 * in its own player tick, decides the crouch and announces the change itself. There is no packet
 * this module builds, no ability it claims and no flag to set on the player, so a server sees the
 * same crouch it would see from a player pressing the key: which is the point. A module that sent
 * the crouch command itself, or that pressed and released it several times inside one tick, is the
 * shape an anticheat reads as a macro.
 *
 * <p><b>The crouch is pressed with the hit.</b> An attack is fired from the game's own input
 * handling, in front of the entity ticks, so the key is already down when the player's own tick runs
 * — the crouch starts the same tick the hit is made in, and never one after it (a crouch that
 * arrives late is the "hit then crouch" pair a knockback/velocity check can tell apart from the real
 * thing). A module that banks its hit for the head of the next tick (the crystal hits) is therefore
 * already holding the crouch when the packet lands. The hold is then carried out of {@link #onTick},
 * the head of each following tick, and let go on the tick the slider's count runs out.
 *
 * <p><b>The player's own crouch is theirs.</b> A finger already on the key means there is nothing to
 * add and nothing to take away: the module does not arm on that hit, and the release below only ever
 * gives back a key this module pressed ({@link Access#resetPressed} restores the real
 * physical state rather than forcing the key up), so a player who was crouching before the fight
 * stays crouched through it.
 *
 * <p>The hold is never instantaneous: the count is at least one tick, so the press and the release
 * can never land in the same tick and a server never sees a crouch that began and ended between two
 * of its own packets.
 */
public final class QuellStrideFeature extends Feature implements AttackListener, TickListener {

	/** Whether only a weapon in the hand counts as a hit worth crouching for. */
	private final BooleanSettingEntry weaponOnly = new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x51,0x79,0x60,0x7C,0x22,0x6C,0x55,0x48,0x56,0x30,0x3A}), true)
			.setDescription(ProtectedText.fromInts(new int[]{0x51,0x79,0x60,0x7C,0x22,0x53,0x59,0x5D,0x55,0x7F,0x39,0x2C,0x2E,0x26,0x58,0x06,0x07,0x13,0xF4,0xB5,0xF3,0xAB,0xF7,0xDC,0xD7,0xDF,0xCB,0xB3,0xFA,0xBA,0xA6,0xE1,0x8A,0x9F,0x89,0xC5,0x8A,0x7A,0x7E,0x6D,0x26,0x5C,0x46,0x42,0x5F,0x40,0x30,0x7F}));

	/** Ticks the crouch is held for, one tick at the floor so a press and a release never share one. */
	private final NumberSettingEntry holdTicks = new NumberSettingEntry(ProtectedText.fromInts(new int[]{0x4D,0x79,0x69,0x64,0x69,0x1B,0x64,0x40,0x4B,0x3A}), 1, 20, 4, 1)
			.setDescription(ProtectedText.fromInts(new int[]{0x56,0x78,0x7B,0x25,0x6F,0x5A,0x5E,0x50,0x06,0x2B,0x3D,0x2E,0x21,0x30,0x58,0x05,0x06,0x02,0xBC,0xF6,0xE0,0xE4,0xF5,0xDA,0xDE,0x8F,0xCD,0xAE,0xFA,0xBB,0xAD,0xAD,0x9A,0xD7,0x8D,0x83,0x96,0x7E,0x62,0x29,0x63,0x5E,0x57,0x45,0x0A,0x4B,0x31,0x25,0x60}));

	/** How many extra ticks are added at random, so no two holds are the same length. */
	private final NumberSettingEntry jitterTicks = new NumberSettingEntry(ProtectedText.fromInts(new int[]{0x4C,0x76,0x62,0x61,0x6D,0x56}), 0, 10, 2, 1)
			.setDescription(ProtectedText.fromInts(new int[]{0x4B,0x67,0x2C,0x71,0x6D,0x1B,0x44,0x41,0x4F,0x2C,0x74,0x20,0x2B,0x2D,0x01,0x51,0x0B,0x1F,0xE8,0xE7,0xF3,0xAB,0xF4,0xD0,0xD5,0xC4,0xD7,0xFD,0xBB,0xA1,0xAD,0xE1,0x9F,0x93,0x88,0x80,0x86,0x3B,0x64,0x66,0x26,0x5A,0x55,0x4E,0x42,0x03,0x30,0x3E,0x22,0x23,0x5C,0x14,0x06,0x4B,0x12,0xF8,0xF8,0xEB,0xEB,0xD0,0x94}));

	/** Ticks still owed to the crouch that is being held right now. */
	private int ticksLeft;
	/** True while the press on the sneak key is this module's, so the release only undoes ours. */
	private boolean forcing;

	public QuellStrideFeature() {
		super(ProtectedText.fromInts(new int[]{0x5F,0x62,0x78,0x6A,0x22,0x68,0x5E,0x4C,0x47,0x34,0x74,0x05,0x23,0x37}),
				ProtectedText.fromInts(new int[]{0x5D,0x65,0x63,0x70,0x61,0x53,0x55,0x5A,0x06,0x2B,0x3C,0x28,0x6A,0x2E,0x17,0x1C,0x0B,0x09,0xE8,0xB5,0xF3,0xAB,0xE8,0xD0,0xC2,0x8F,0xC8,0xBC,0xB4,0xB7,0xBB,0xE1,0x9F,0x99,0x88,0xC5,0x8E,0x7E,0x64,0x7A,0x26,0x58,0x5B,0x0D,0x4B,0x44,0x39,0x38,0x20,0x67,0x13,0x1B,0x52,0x02,0x14,0xEA,0xB6,0xE0,0xF3,0xD3,0x96,0x93,0xDC,0xC9,0xAC,0xB8,0xB9,0xA2,0xAA,0xDB,0x84,0x81,0x83,0x3F,0x73,0x6C,0x67,0x66,0x1F,0x42,0x0E,0x48,0x2B,0x3B,0x72,0x38,0x2E,0x1C,0x17,0x04,0x44,0xF6,0xFF,0xEA,0xA4,0xA1,0xCD,0xD8,0x8C,0xD1,0xCA,0xBE,0xF0,0xBA,0xA3,0x8D,0x82,0x88,0x98,0xC3,0x6B,0x74,0x6B,0x74,0x1C,0x54,0x12,0x59,0x45,0x38,0x3A,0x6F,0x27,0x0F,0x15,0x06,0x0B,0x09,0xB0}),
				-1,
				FeatureCategory.ATTACK);
		addSettings(weaponOnly, holdTicks, jitterTicks);
	}

	@Override
	public void onEnable() {
		ticksLeft = 0;
		forcing = false;
		eventBus.add(AttackListener.class, this);
		eventBus.add(TickListener.class, this);
		super.onEnable();
	}

	@Override
	public void onDisable() {
		eventBus.remove(AttackListener.class, this);
		eventBus.remove(TickListener.class, this);
		// The crouch is this module's while it is armed, so switching it off stands the player up -
		// the same release the end of a hold does.
		release();
		super.onDisable();
	}

	/**
	 * The hit has landed: the crouch starts here.
	 *
	 * <p>Pressed rather than counted for later, because the tick this fires in is still ahead of the
	 * player's own tick — the game reads the key, sees the crouch and announces it in the very tick
	 * the hit went out in, which is the only order that reads as one movement to a server.
	 */
	@Override
	public void onAttack(AttackListener.AttackEvent event) {
		if (!runtimeReady()) return;
		if (weaponOnly.getValue() && !WorldUtils.isWeapon(mc.player.getMainHandStack())) return;
		// A finger on the key is the player crouching, not an empty key waiting to be pressed: there
		// is nothing to add, and arming here would only give the module a key of the player's to let
		// go of later.
		if (isSneakPhysicallyHeld()) return;

		int hold = holdTicks.getValueInt();
		int jitter = jitterTicks.getValueInt();
		ticksLeft = hold + (jitter > 0 ? MathUtils.randomInt(0, jitter) : 0);
		press();
	}

	/** The head of every following tick: one tick off the hold, and the key let go on the last one. */
	@Override
	public void onTick() {
		if (ticksLeft <= 0) return;
		if (!runtimeReady()) {
			release();
			return;
		}
		ticksLeft--;
		if (ticksLeft <= 0) release();
	}

	private void press() {
		if (forcing) return;
		mc.options.sneakKey.setPressed(true);
		forcing = true;
	}

	/** Lets go, and only of the press this module made - a key the player is holding is left down. */
	private void release() {
		if (forcing && mc != null && mc.options != null) {
			Access.resetPressed(mc.options.sneakKey);
		}
		forcing = false;
		ticksLeft = 0;
	}

	/** True while the player's own finger is on the sneak key. */
	private boolean isSneakPhysicallyHeld() {
		return Access.isActuallyPressed(mc.options.sneakKey);
	}

	private boolean runtimeReady() {
		return mc != null && mc.player != null && mc.world != null
				&& mc.options != null && mc.currentScreen == null;
	}
}
