package dev.renderbridge.feature.world;

import dev.renderbridge.config.KeybindSettingEntry;
import dev.renderbridge.config.ModeSettingEntry;
import dev.renderbridge.config.NumberSettingEntry;
import dev.renderbridge.engine.DynamicLightingEngine;
import dev.renderbridge.event.events.PlayerTickListener;
import dev.renderbridge.feature.ActivationOnlyFeature;
import dev.renderbridge.feature.Feature;
import dev.renderbridge.feature.FeatureCategory;
import dev.renderbridge.util.KeyUtils;
import dev.renderbridge.util.ProtectedText;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.item.SplashPotionItem;
import org.lwjgl.glfw.GLFW;

/**
 * AutoPot — hold the activation key and healing potions are thrown for you, from the potion
 * that is switched into the hand for it, until the key comes back up.
 *
 * <p>While the key is held the module keeps a potion of healing in the hand — the hotbar is simply
 * switched to it, nothing is moved, all through {@link PourSession} — and throws one potion every
 * {@code 20 / Throw Speed} ticks. The potions themselves have no vanilla cooldown, so the slider is
 * the whole rate: 1 potion a second at the bottom, one every tick at the top. A stack that runs
 * dry is followed by the next potion on the very next tick, so a hold keeps throwing for as long
 * as there are potions to throw. On release the hotbar selection returns to the slot it was on, so
 * the item in the hand is the one the player was holding.
 *
 * <p>Potions have to be in the hotbar. Reaching into the backpack needs a slot click, and a slot
 * click sent with no screen open is a packet the vanilla client never produces — so it is not sent
 * (see {@link PourSession}); a key held with no healing potion in the hotbar simply throws nothing.
 *
 * <h2>The two modes</h2>
 *
 * <p><b>Silent</b> — the player never sees a thing. A splash potion has to be thrown <em>down</em>
 * to heal the one who threw it, so the throw is sent with the camera pitched at the feet
 * ({@value PourSession#FEET_PITCH}°) while the client-side rotation is left alone. It works because
 * the use packet carries the rotation itself: {@code PlayerInteractItemC2SPacket} is built from
 * {@code player.getYaw()/getPitch()} at the moment the use is sent, and the server applies exactly
 * those angles to its player ({@code ServerPlayNetworkHandler.onPlayerInteractItem} →
 * {@code setAngles}) before running the item's use. So the pitch is written, the vanilla use is
 * sent, and the pitch is put back inside the same call — the frame that gets drawn afterwards
 * never sees it, and the camera stays exactly where the player put it.
 *
 * <p><b>Legit</b> — no rotation is written at all. The throw goes out with the view the player has
 * themselves, so the ground has to be looked at by hand; the pots themselves are still switched
 * in and thrown while the key is held.
 *
 * <p>Only splash potions of healing are ever used, and only for throwing. Other brews (strength,
 * swiftness, regeneration) and drinkable or lingering healing potions are left alone: the module
 * never throws something the player did not ask it to throw. PotionGuard is not consulted either
 * way — a held AutoPot key is an explicit instruction to throw, and the two modules stay
 * independent so neither can silently disable the other.
 */
public final class QuaffStream extends Feature implements PlayerTickListener, ActivationOnlyFeature {

	/** The potion is thrown at the feet (silently) or from the player's own view. */
	public enum Pour {
		Silent, Legit
	}

	private final KeybindSettingEntry activateKey = new KeybindSettingEntry(
			ProtectedText.fromInts(new int[]{0x5F, 0x74, 0x78, 0x6C, 0x74, 0x5A, 0x44, 0x4C, 0x06, 0x14, 0x31, 0x34}),
			GLFW.GLFW_KEY_UNKNOWN,
			false
	).setDescription(ProtectedText.fromInts(new int[]{0x56, 0x78, 0x60, 0x61, 0x22, 0x4F, 0x5F, 0x09, 0x52, 0x37, 0x26, 0x22, 0x3D, 0x63, 0x10, 0x14, 0x0F, 0x0B, 0xF5, 0xFB, 0xF5, 0xAB, 0xF0, 0xD6, 0xC2, 0xC6, 0xCB, 0xB3, 0xA9}));

	private final ModeSettingEntry<Pour> mode = new ModeSettingEntry<>(
			ProtectedText.fromInts(new int[]{0x53, 0x78, 0x68, 0x60}), Pour.Silent, Pour.class
	).setDescription(ProtectedText.fromInts(new int[]{0x4D, 0x7E, 0x60, 0x60, 0x6C, 0x4F, 0x10, 0x45, 0x49, 0x30, 0x3F, 0x3E, 0x6A, 0x22, 0x0C, 0x51, 0x17, 0x08, 0xE9, 0xE7, 0xB2, 0xED, 0xE5, 0xDC, 0xC2, 0x8F, 0xC2, 0xB2, 0xA8, 0xF3, 0xB1, 0xAE, 0x8B, 0xD9, 0xCC, 0xA9, 0x87, 0x7C, 0x79, 0x7D, 0x26, 0x4A, 0x47, 0x48, 0x59, 0x03, 0x21, 0x3E, 0x3B, 0x35, 0x5C, 0x1A, 0x05, 0x05, 0x40, 0xEF, 0xFF, 0xEA, 0xF3, 0x93}));

	private final NumberSettingEntry throwSpeed = new NumberSettingEntry(
			ProtectedText.fromInts(new int[]{0x4A, 0x7F, 0x7E, 0x6A, 0x75, 0x1B, 0x63, 0x59, 0x43, 0x3A, 0x30}),
			1.0, 20.0, 14.0, 1.0
	).setDescription(ProtectedText.fromInts(new int[]{0x4E, 0x78, 0x78, 0x6C, 0x6D, 0x55, 0x43, 0x09, 0x52, 0x37, 0x26, 0x22, 0x3D, 0x2D, 0x58, 0x01, 0x0B, 0x15, 0xBC, 0xE6, 0xF7, 0xE8, 0xEF, 0xD7, 0xD2, 0x8F, 0xD3, 0xB5, 0xB3, 0xBF, 0xAD, 0xE1, 0x8A, 0x9F, 0x89, 0xC5, 0x89, 0x7E, 0x69, 0x29, 0x6F, 0x4C, 0x14, 0x45, 0x4F, 0x4F, 0x3C}));

	private final PourSession session = new PourSession();

	public QuaffStream() {
		super(
				ProtectedText.fromInts(new int[]{0x5F, 0x62, 0x78, 0x6A, 0x52, 0x54, 0x44}),
				ProtectedText.fromInts(new int[]{0x56, 0x78, 0x60, 0x61, 0x22, 0x4F, 0x58, 0x4C, 0x06, 0x34, 0x31, 0x34, 0x6A, 0x37, 0x17, 0x51, 0x1A, 0x0F, 0xEE, 0xFA, 0xE5, 0xAB, 0xE8, 0xDC, 0xD7, 0xC3, 0xCD, 0xB3, 0xBD, 0xF3, 0xB8, 0xAE, 0x8A, 0x9E, 0x83, 0x8B, 0x91, 0x35, 0x30, 0x5A, 0x6F, 0x53, 0x51, 0x43, 0x5E, 0x03, 0x39, 0x38, 0x23, 0x34, 0x5C, 0x01, 0x1A, 0x0E, 0x0D, 0xB9, 0xF7, 0xFB, 0xA4, 0xC4, 0xD5, 0xC6, 0xDA, 0x81, 0xB8, 0xB2, 0xA9, 0xB1, 0xF9, 0xDB, 0xBC, 0x8C, 0x81, 0x76, 0x60, 0x2D, 0x7E, 0x6B, 0x4A, 0x5E, 0x59, 0x54, 0x7C, 0x33, 0x20, 0x24, 0x2D, 0x59, 0x0F, 0x00, 0x11, 0xEF, 0xBA, 0xFC, 0xFF, 0xEF, 0x9E, 0xC1, 0xC5, 0xC0, 0xD5, 0xF5}),
				-1,
				FeatureCategory.WORLD
		);
		addSettings(activateKey, mode, throwSpeed);
	}

	@Override
	public void onEnable() {
		eventBus.add(PlayerTickListener.class, this);
		super.onEnable();
	}

	@Override
	public void onDisable() {
		eventBus.remove(PlayerTickListener.class, this);
		release();
		super.onDisable();
	}

	@Override
	public KeybindSettingEntry getActivationKeySetting() {
		return activateKey;
	}

	/**
	 * Runs before this tick's own action, so the pot is in the hand before anything else looks at
	 * it. Every tick that is not a held key inside a world is a release: whatever the hold borrowed
	 * is given back, and the give-back is idempotent so it can be asked for as often as the state
	 * keeps being wrong.
	 */
	@Override
	public void onPlayerTick() {
		try {
			if (!runnable() || !activationDown()) {
				release();
				return;
			}
			var ration = DynamicLightingEngine.INSTANCE.getFeatureRegistry().getModule(QuaffRation.class);
			if (ration != null && ration.ownsSilentActivation(activateKey.getKey())) {
				release();
				return;
			}
			// The one throw both potion modules share: hand → cooldown guard → throw → cadence.
			// AutoAgro calls the very same method, so the two can never behave differently.
			PlayerInventory inventory = mc.player.getInventory();
			session.pourOne(inventory, index -> isHealingSplash(inventory.getStack(index)),
					mode.isMode(Pour.Silent), throwSpeed.getValue());
		} catch (Throwable failure) {
			// A throw that went wrong must never leave the player's slot swapped or a cooldown
			// ticking: give everything back and let the next tick start clean.
			release();
		}
	}

	/** Hands back everything the hold borrowed and lets the next hold start on a clean cadence. */
	private void release() {
		session.release();
	}

	/** A splash potion of instant healing — the only thing this module throws. */
	static boolean isHealingSplash(ItemStack stack) {
		return stack != null && !stack.isEmpty()
				&& stack.getItem() instanceof SplashPotionItem
				&& PotionBrews.isHealing(stack);
	}

	/** In a world, no screen open, alive and not a spectator. */
	private boolean runnable() {
		return mc != null && mc.player != null && mc.world != null && mc.interactionManager != null
				&& mc.currentScreen == null
				&& !mc.player.isDead()
				&& !mc.player.isSpectator()
				&& mc.player.getHealth() > 0.0F;
	}

	/** A bound key must be held; an unbound key means the module never fires. */
	private boolean activationDown() {
		int key = activateKey.getKey();
		return key != GLFW.GLFW_KEY_UNKNOWN && KeyUtils.isKeyPressed(key);
	}
}
