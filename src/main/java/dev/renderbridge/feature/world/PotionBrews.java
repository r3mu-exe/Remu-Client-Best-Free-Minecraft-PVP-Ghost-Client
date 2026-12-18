package dev.renderbridge.feature.world;

import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.PotionContentsComponent;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.entry.RegistryEntry;

import java.util.Set;

/**
 * Which potion a stack is, for the modules that throw them.
 *
 * <p>A potion is matched by the effects it actually carries, with the brew it was made from as the
 * fallback — so a potion whose effect only travels through its registered brew is still recognised,
 * and a renamed or custom brew with the right effect still works.
 *
 * <p>PotionGuard keeps its own copy of the healing test on purpose: it is a finished module and the
 * throwing modules must not be able to change what it guards by editing a shared helper.
 */
final class PotionBrews {

	private PotionBrews() {
	}

	/** Brews whose whole point is instant health, by their registry path. */
	private static final Set<String> HEALING_BREWS = Set.of("healing", "strong_healing");

	/** Brews whose whole point is strength. */
	private static final Set<String> STRENGTH_BREWS = Set.of("strength", "long_strength", "strong_strength");

	/** Brews whose whole point is swiftness. */
	private static final Set<String> SWIFTNESS_BREWS = Set.of("swiftness", "long_swiftness", "strong_swiftness");
	private static final Set<String> FIRE_RESISTANCE_BREWS = Set.of("fire_resistance", "long_fire_resistance");

	/** Instant health is what a healing potion is: drinkable, splash or lingering. */
	static boolean isHealing(ItemStack stack) {
		return carries(stack, StatusEffects.INSTANT_HEALTH, HEALING_BREWS);
	}

	/** Strength is what a strength potion is, by the effects it carries or the brew behind them. */
	static boolean isStrength(ItemStack stack) {
		return carries(stack, StatusEffects.STRENGTH, STRENGTH_BREWS);
	}

	/** Swiftness is what a speed potion is, by the effects it carries or the brew behind them. */
	static boolean isSwiftness(ItemStack stack) {
		return carries(stack, StatusEffects.SPEED, SWIFTNESS_BREWS);
	}

	static boolean isFireResistance(ItemStack stack) {
		return carries(stack, StatusEffects.FIRE_RESISTANCE, FIRE_RESISTANCE_BREWS);
	}

	/**
	 * True when the stack is a potion of that effect: either the effect is on the potion itself, or
	 * the brew it was made from is one of {@code brews}.
	 */
	private static boolean carries(ItemStack stack, RegistryEntry<StatusEffect> effect, Set<String> brews) {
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
			if (instance.getEffectType().value() == effect.value()) {
				return true;
			}
		}
		return brews.contains(brewPath(contents));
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

	static boolean isStrengthBrew(String path) {
		return path != null && STRENGTH_BREWS.contains(path);
	}

	static boolean isSwiftnessBrew(String path) {
		return path != null && SWIFTNESS_BREWS.contains(path);
	}
}
