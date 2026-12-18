package dev.renderbridge.feature.world;

import dev.renderbridge.compat.Access;
import dev.renderbridge.event.events.ItemUseListener;
import dev.renderbridge.event.events.TickListener;
import dev.renderbridge.feature.Feature;
import dev.renderbridge.feature.FeatureCategory;
import dev.renderbridge.util.InputState;
import dev.renderbridge.util.ProtectedText;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.PotionContentsComponent;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.PotionItem;
import net.minecraft.registry.entry.RegistryEntry;
import org.lwjgl.glfw.GLFW;

/**
 * PotionGuard — a healing potion is not used while the health bar is full.
 *
 * <p>One rule, nothing to configure: full health plus a potion of healing in the hand
 * means the use is dropped. Nothing is thrown, nothing is drunk and the potion stays in
 * the stack. Half a heart missing is already worth the potion, so the guard only ever
 * fires on a completely full bar.
 *
 * <p>Only potions that carry instant health count. Regeneration, strength, speed and
 * every other brew goes out normally — they are not wasted on a full bar.
 *
 * <p>The use is stopped two ways so that neither a tap nor a held button can slip past:
 * the item-use event is cancelled, and while the use key is really held down the button
 * is claimed ({@link InputState}), which is what makes the game drop the use on its own.
 */
public final class QuaffGate extends Feature implements ItemUseListener, TickListener {

	/** How long one claim covers; the use key is re-checked and re-claimed every tick. */
	private static final long CLAIM_MILLIS = 120L;

	public QuaffGate() {
		super(
				ProtectedText.fromInts(new int[]{0x4E,0x78,0x78,0x6C,0x6D,0x55,0x77,0x5C,0x47,0x2D,0x30}),
				ProtectedText.fromInts(new int[]{0x5C,0x7B,0x63,0x66,0x69,0x48,0x10,0x41,0x43,0x3E,0x38,0x24,0x24,0x24,0x58,0x01,0x01,0x13,0xF5,0xFA,0xFC,0xF8,0xA0,0xCE,0xDE,0xC6,0xC8,0xB8,0xFA,0xAA,0xA7,0xB4,0x8C,0xD7,0x84,0x80,0x83,0x77,0x64,0x61,0x26,0x56,0x47,0x0D,0x4C,0x56,0x34,0x3D}),
				-1,
				FeatureCategory.WORLD
		);
	}

	@Override
	public void onEnable() {
		eventBus.add(ItemUseListener.class, this);
		eventBus.add(TickListener.class, this);
		super.onEnable();
	}

	@Override
	public void onDisable() {
		eventBus.remove(ItemUseListener.class, this);
		eventBus.remove(TickListener.class, this);
		super.onDisable();
	}

	@Override
	public void onItemUse(ItemUseListener.ItemUseEvent event) {
		if (wouldWaste()) {
			event.cancel();
		}
	}

	@Override
	public void onTick() {
		if (!wouldWaste() || mc.options == null) {
			return;
		}
		// Held button: the click that starts the use is the vanilla one, so the button is
		// claimed while it is really down. The game then drops the use itself.
		if (Access.isActuallyPressed(mc.options.useKey)) {
			InputState.suppress(GLFW.GLFW_MOUSE_BUTTON_RIGHT, CLAIM_MILLIS);
		}
	}

	/** True while the hand the game would use holds a healing potion on a completely full bar. */
	private boolean wouldWaste() {
		if (mc == null || mc.player == null || mc.world == null || mc.currentScreen != null) {
			return false;
		}
		if (!isFullHealth(mc.player.getHealth(), mc.player.getMaxHealth())) {
			return false;
		}
		ItemStack main = mc.player.getMainHandStack();
		if (isHealingPotion(main)) {
			return true;
		}
		if (!isHealingPotion(mc.player.getOffHandStack())) {
			return false;
		}
		// The click goes to the off hand only when nothing in the main hand wants it — a
		// sword, a tool or an empty hand. A block, food or another potion in the main hand
		// takes the click for itself, and guarding that would break placing and eating for
		// anyone who keeps a healing potion across the swap.
		Item item = main.getItem();
		return !(item instanceof BlockItem || item instanceof PotionItem || main.contains(DataComponentTypes.FOOD));
	}

	/** The potion is worthless exactly at a full bar; half a heart missing spends it. */
	static boolean isFullHealth(float health, float maxHealth) {
		return health >= maxHealth;
	}

	/** Brews whose whole point is instant health, by their registry path. */
	private static final java.util.Set<String> HEALING_BREWS = java.util.Set.of("healing", "strong_healing");

	/** Instant health is what a healing potion is: drinkable, splash or lingering. */
	static boolean isHealingPotion(ItemStack stack) {
		if (stack == null || stack.isEmpty()) {
			return false;
		}
		PotionContentsComponent contents = stack.get(DataComponentTypes.POTION_CONTENTS);
		if (contents == null) {
			return false;
		}
		for (StatusEffectInstance instance : contents.getEffects()) {
			// Note: the entry's own value, not the registry entry itself — comparing the
			// wrapped RegistryEntry against the StatusEffect is never true.
			if (instance.getEffectType().value() == StatusEffects.INSTANT_HEALTH.value()) {
				return true;
			}
		}
		// Fall back to the brew itself, so a potion that carries its effect only through
		// its registered brew is still recognised.
		return isHealingBrew(brewPath(contents));
	}

	/** Registry path of the potion the stack was brewed from, or {@code null}. */
	private static String brewPath(PotionContentsComponent contents) {
		return contents.potion()
				.flatMap(RegistryEntry::getKey)
				.map(key -> key.getValue().getPath())
				.orElse(null);
	}

	static boolean isHealingBrew(String path) {
		return path != null && HEALING_BREWS.contains(path);
	}
}
