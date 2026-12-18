package dev.renderbridge.feature.world;

import dev.renderbridge.config.BooleanSettingEntry;

import dev.renderbridge.config.KeybindSettingEntry;
import dev.renderbridge.config.ModeSettingEntry;
import dev.renderbridge.config.NumberSettingEntry;
import dev.renderbridge.config.SettingEntry;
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

import java.util.List;
import java.util.ArrayList;

/**
 * AutoAgro — hold the activation key once and a fight-start ration is thrown: two potions of
 * healing, then a potion of strength and a potion of swiftness. That is the whole ration; a hold
 * throws it once and then stops, so a key that stays down can never drink the stack away.
 *
 * <p>The throwing itself is {@link PourSession} — the very same call AutoPot makes, with only the
 * potion it asks for changed: each draught is switched into the hand (the hotbar is selected,
 * nothing is moved), thrown, and handed back when the ration is done — the hotbar selection returns
 * to the slot it was on, so the item in the hand is the one the player was holding. A draught that
 * is not in the hotbar is skipped instead of stalling the rest of the ration, and every step is
 * thrown at the {@code Throw Speed} rate with the same two modes (silent throws at the feet, legit
 * throws from the player's own view).
 *
 * <p>The ration is carried in the hotbar: the module never reaches into the backpack, because that
 * would take a slot click sent with no screen open — a packet no vanilla client produces.
 *
 * <p>Only splash potions count — a drinkable strength or speed potion is left alone, because the
 * module's whole point is the throw. Strength and swiftness are recognised by the effects the
 * potion carries (with its brew as the fallback) by {@link PotionBrews}.
 */
public final class QuaffRation extends Feature implements PlayerTickListener, ActivationOnlyFeature {

	/** One draught of the ration, in the order it is thrown. */
	public enum Draught {
		Heal, Strength, Speed, FireResistance
	}

	static final List<Draught> RATION = List.of(Draught.Strength, Draught.Speed, Draught.Heal, Draught.Heal);
	private static final List<Draught> FIRE_RATION =
			List.of(Draught.Strength, Draught.Speed, Draught.FireResistance, Draught.Heal, Draught.Heal);

	static List<Draught> ration(boolean includeFireResistance) {
		return includeFireResistance ? FIRE_RATION : RATION;
	}

	/** The potion is thrown at the feet (silently) or from the player's own view. */
	public enum Pour {
		Silent, Legit
	}

	private final KeybindSettingEntry activateKey = new KeybindSettingEntry(
			ProtectedText.fromInts(new int[]{0x5F, 0x74, 0x78, 0x6C, 0x74, 0x5A, 0x44, 0x4C, 0x06, 0x14, 0x31, 0x34}),
			GLFW.GLFW_KEY_UNKNOWN,
			false
	).setDescription(ProtectedText.fromInts(new int[]{0x56, 0x78, 0x60, 0x61, 0x22, 0x4F, 0x5F, 0x09, 0x52, 0x37, 0x26, 0x22, 0x3D, 0x63, 0x0C, 0x19, 0x0B, 0x47, 0xEE, 0xF4, 0xE6, 0xE2, 0xEF, 0xD7}));

	private final ModeSettingEntry<Pour> mode = new ModeSettingEntry<>(
			ProtectedText.fromInts(new int[]{0x53, 0x78, 0x68, 0x60}), Pour.Silent, Pour.class
	).setDescription(ProtectedText.fromInts(new int[]{0x4D, 0x7E, 0x60, 0x60, 0x6C, 0x4F, 0x10, 0x45, 0x49, 0x30, 0x3F, 0x3E, 0x6A, 0x22, 0x0C, 0x51, 0x17, 0x08, 0xE9, 0xE7, 0xB2, 0xED, 0xE5, 0xDC, 0xC2, 0x8F, 0xC2, 0xB2, 0xA8, 0xF3, 0xB1, 0xAE, 0x8B, 0xD9, 0xCC, 0xA9, 0x87, 0x7C, 0x79, 0x7D, 0x26, 0x4A, 0x47, 0x48, 0x59, 0x03, 0x21, 0x3E, 0x3B, 0x35, 0x5C, 0x1A, 0x05, 0x05, 0x40, 0xEF, 0xFF, 0xEA, 0xF3, 0x93}));

	private final NumberSettingEntry throwSpeed = new NumberSettingEntry(
			ProtectedText.fromInts(new int[]{0x4A, 0x7F, 0x7E, 0x6A, 0x75, 0x1B, 0x63, 0x59, 0x43, 0x3A, 0x30}),
			1.0, 20.0, 14.0, 1.0
	).setDescription(ProtectedText.fromInts(new int[]{0x4E, 0x78, 0x78, 0x6C, 0x6D, 0x55, 0x43, 0x09, 0x52, 0x37, 0x26, 0x22, 0x3D, 0x2D, 0x58, 0x01, 0x0B, 0x15, 0xBC, 0xE6, 0xF7, 0xE8, 0xEF, 0xD7, 0xD2, 0x8F, 0xD3, 0xB5, 0xB3, 0xBF, 0xAD, 0xE1, 0x8A, 0x9F, 0x89, 0xC5, 0x89, 0x7E, 0x69, 0x29, 0x6F, 0x4C, 0x14, 0x45, 0x4F, 0x4F, 0x3C}));

	private final PourSession session = new PourSession();
	private final BooleanSettingEntry fireResistance = new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x58, 0x7e, 0x7e, 0x60, 0x22, 0x69, 0x55, 0x5a, 0x4f, 0x2c, 0x20, 0x2c, 0x24, 0x20, 0x1d}), false)
			.setDescription(ProtectedText.fromInts(new int[]{0x4a, 0x7f, 0x7e, 0x6a, 0x75, 0x1b, 0x51, 0x09, 0x40, 0x36, 0x26, 0x28, 0x6a, 0x31, 0x1d, 0x02, 0x07, 0x14, 0xe8, 0xf4, 0xfc, 0xe8, 0xe5, 0x99, 0xc5, 0xdf, 0xc8, 0xbc, 0xa9, 0xbb, 0xe8, 0xb1, 0x91, 0x83, 0x85, 0x8a, 0x8c, 0x3b, 0x72, 0x6c, 0x60, 0x50, 0x46, 0x48, 0x0a, 0x4b, 0x3d, 0x30, 0x22, 0x2e, 0x12, 0x12, 0x5c}));
	private List<Draught> currentRation;
	private final BooleanSettingEntry silentSwitches = new BooleanSettingEntry("Silent Switches", false)
			.setDescription("Throw directly from either hand. The hotbar selection stays on the same slot.");

	/** How far into the ration this hold has got. */
	private int step;

	/** True once this hold has thrown its ration; a fresh press starts the next one. */
	private boolean spent;

	public QuaffRation() {
		super(
				ProtectedText.fromInts(new int[]{0x5F, 0x62, 0x78, 0x6A, 0x43, 0x5C, 0x42, 0x46}),
				ProtectedText.fromInts(new int[]{0x56, 0x78, 0x60, 0x61, 0x22, 0x4F, 0x58, 0x4C, 0x06, 0x34, 0x31, 0x34, 0x6A, 0x22, 0x16, 0x15, 0x4E, 0x06, 0xBC, 0xF3, 0xFB, 0xEC, 0xE8, 0xCD, 0x9B, 0xDC, 0xD0, 0xBC, 0xA8, 0xA7, 0xE8, 0xB3, 0x9F, 0x83, 0x85, 0x8A, 0x8C, 0x3B, 0x79, 0x7A, 0x26, 0x4B, 0x5C, 0x5F, 0x45, 0x54, 0x36, 0x6B, 0x6E, 0x33, 0x0B, 0x1A, 0x52, 0x03, 0x05, 0xF8, 0xFA, 0xE6, 0xEA, 0xDA, 0x9A, 0xC3, 0xC7, 0xD5, 0xB7, 0xB8, 0xA2, 0xB6, 0xEE, 0xDB, 0x84, 0x81, 0x83, 0x71, 0x34, 0x6C, 0x2A, 0x70, 0x4C, 0x43, 0x4B, 0x49, 0x3B, 0x21, 0x3A, 0x6B, 0x30, 0x16, 0x02, 0x4F, 0x05, 0xF3, 0xFE, 0xB3, 0xE9, 0xA1, 0xCD, 0xC7, 0xC9, 0xC0, 0xC6, 0xFB, 0xA0, 0xA6, 0xB2, 0xD1}),
				-1,
				FeatureCategory.WORLD
		);
		addSettings(activateKey, mode, throwSpeed, silentSwitches, fireResistance);
	}

	@Override
	public List<SettingEntry<?>> legacySettingOrder() {
		var rows = new ArrayList<>(getSettings());
		rows.remove(silentSwitches);
		rows.remove(fireResistance);
		rows.add(silentSwitches);
		rows.add(fireResistance);
		return rows;
	}

	@Override
	public void onEnable() {
		step = 0;
		spent = false;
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

	boolean ownsSilentActivation(int key) {
		return isEnabled() && silentSwitches.getValue()
				&& key == activateKey.getKey() && runnable();
	}

	@Override
	public void onPlayerTick() {
		try {
			if (!runnable() || !activationDown()) {
				release();
				return;
			}
			if (spent) {
				// Restore on the following tick so the last selection can reach the HUD.
				session.release();
				return;
			}
			pour();
		} catch (Throwable failure) {
			// Never leave a slot swapped because one throw went wrong.
			release();
		}
	}

	/**
	 * Throws the next draught of the ration, or finishes it when there is none left.
	 *
	 * <p>Every throw goes through {@link PourSession#pourOne} — literally the same call AutoPot
	 * makes — so the ration is AutoPot's throw repeated per draught, and the only thing this
	 * module adds is which potion the next draught wants and how many there are.
	 */
	private void pour() {
		PlayerInventory inventory = mc.player.getInventory();
		boolean silent = mode.isMode(Pour.Silent);
		if (currentRation == null) currentRation = ration(fireResistance.getValue());
		while (step < currentRation.size()) {
			Draught draught = currentRation.get(step);
			PourSession.Pour result = session.pourOne(inventory,
					index -> holds(draught, inventory.getStack(index)), silent, throwSpeed.getValue(), true,
					silentSwitches.getValue() ? stack -> holds(draught, stack) : null);
			switch (result) {
				case Poured -> {
					step++;
					if (step >= currentRation.size()) {
						finish();
					}
					return;
				}
				case Waiting -> {
					// A swap on its way or the rate gate: the same draught is asked for again next
					// tick, so the ration always keeps its order.
					return;
				}
				case Unavailable -> step++;
			}
		}
		finish();
	}

	/** Marks the hold spent so the next tick returns its borrowed slot. */
	private void finish() {
		spent = true;
	}

	/** Everything the hold borrowed goes back and the next press starts a fresh ration. */
	private void release() {
		session.release();
		currentRation = null;
		step = 0;
		spent = false;
	}

	/** A splash potion that carries the draught this step is waiting for. */
	static boolean holds(Draught draught, ItemStack stack) {
		if (stack == null || stack.isEmpty() || !(stack.getItem() instanceof SplashPotionItem)) {
			return false;
		}
		return switch (draught) {
			case Heal -> PotionBrews.isHealing(stack);
			case Strength -> PotionBrews.isStrength(stack);
			case Speed -> PotionBrews.isSwiftness(stack);
			case FireResistance -> PotionBrews.isFireResistance(stack);
		};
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
