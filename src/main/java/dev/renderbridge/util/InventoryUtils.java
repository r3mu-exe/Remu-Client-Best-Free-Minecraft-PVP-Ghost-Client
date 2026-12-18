package dev.renderbridge.util;

import dev.renderbridge.compat.Access;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.inventory.Inventory;
import net.minecraft.screen.slot.Slot;
import net.minecraft.item.*;
import net.minecraft.registry.Registries;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.function.Predicate;

import static dev.renderbridge.engine.DynamicLightingEngine.mc;

public final class InventoryUtils {

	/**
	 * The enabled slot under the cursor, resolved exactly the way the game resolves its own
	 * hovered slot: the cursor's scaled position fed into the screen's own private slot lookup
	 * (through {@code compat/Access}). No member of the screen is read by name, so
	 * nothing about the screen's internals ships in this jar.
	 *
	 * @return the slot under the cursor, or {@code null} when the cursor is not over one
	 */
	public static Slot hoveredSlot(HandledScreen<?> screen) {
		if (screen == null) return null;
		if (mc == null || mc.mouse == null || mc.getWindow() == null) return null;
		return Access.pointedSlot(screen,
				mc.mouse.getScaledX(mc.getWindow()), mc.mouse.getScaledY(mc.getWindow()));
	}

	public static void setInvSlot(int slot) {
		if (mc == null || mc.player == null) return;
		mc.player.getInventory().setSelectedSlot(slot);
		// Push the change to the server right away: anything the caller does next
		// (placing, charging, attacking) is resolved by the server against this slot,
		// and the normal per-tick sync would land after that packet.
		if (mc.interactionManager != null) Access.syncSelectedSlot(mc.interactionManager);
	}

	/**
	 * Same as {@link #selectItemFromHotbar(Predicate)} but tells the server about the
	 * new slot immediately. Used by the macros that interact in the same tick as the
	 * switch — for those the plain client-side selection is too late to be effective
	 * (the server would still resolve the interaction with the previous item).
	 */
	public static boolean selectItemFromHotbarSynced(Predicate<Item> item) {
		if (mc == null || mc.player == null) return false;
		if (!selectItemFromHotbar(item)) return false;
		if (mc.interactionManager != null) Access.syncSelectedSlot(mc.interactionManager);
		return true;
	}

	public static boolean selectItemFromHotbar(Predicate<Item> item) {
		PlayerInventory inv = mc.player.getInventory();

		for (int i = 0; i < 9; i++) {
			ItemStack itemStack = inv.getStack(i);
			if (!item.test(itemStack.getItem()))
				continue;

			inv.setSelectedSlot(i);
			return true;
		}

		return false;
	}

	public static boolean selectItemFromHotbar(Item item) {
		return selectItemFromHotbar(i -> i == item);
	}

	public static boolean hasItemInHotbar(Predicate<Item> item) {
		PlayerInventory inv = mc.player.getInventory();

		for (int i = 0; i < 9; i++) {
			ItemStack itemStack = inv.getStack(i);
			if (item.test(itemStack.getItem()))
				return true;
		}
		return false;
	}

	public static int countItem(Predicate<Item> item) {
		PlayerInventory inv = mc.player.getInventory();

		int count = 0;

		for (int i = 0; i < 36; i++) {
			ItemStack itemStack = inv.getStack(i);
			if (item.test(itemStack.getItem()))
				count += itemStack.getCount();
		}

		return count;
	}

	public static int countItemExceptHotbar(Predicate<Item> item) {
		PlayerInventory inv = mc.player.getInventory();

		int count = 0;

		for (int i = 9; i < 36; i++) {
			ItemStack itemStack = inv.getStack(i);
			if (item.test(itemStack.getItem()))
				count += itemStack.getCount();
		}

		return count;
	}

	public static int getSwordSlot() {
		Inventory playerInventory = mc.player.getInventory();

		for (int itemIndex = 0; itemIndex < 9; itemIndex++) {
			if (WorldUtils.isSword(playerInventory.getStack(itemIndex)))
				return itemIndex;
		}

		return -1;
	}

	public static boolean selectSword() {
		int itemIndex = getSwordSlot();

		if (itemIndex != -1) {
			InventoryUtils.setInvSlot(itemIndex);
			return true;
		} else return false;
	}

	public static int findSplash(StatusEffect type, int duration, int amplifier) {
		PlayerInventory inv = mc.player.getInventory();
		StatusEffectInstance brew = new StatusEffectInstance(Registries.STATUS_EFFECT.getEntry(type), duration, amplifier);

		for (int i = 0; i < 9; i++) {
			ItemStack itemStack = inv.getStack(i);

			if (!(itemStack.getItem() instanceof SplashPotionItem))
				continue;

			
			String s = itemStack.get(DataComponentTypes.POTION_CONTENTS).getEffects().toString();
			if (s.contains(brew.toString())) {
				return i;
			}
		}

		return -1;
	}

	public static boolean isThatSplash(StatusEffect type, int duration, int amplifier, ItemStack itemStack) {
		StatusEffectInstance brew = new StatusEffectInstance(Registries.STATUS_EFFECT.getEntry(type), duration, amplifier);

		return itemStack.getItem() instanceof SplashPotionItem &&
				itemStack.get(DataComponentTypes.POTION_CONTENTS).getEffects().toString().contains(brew.toString());
	}

	public static int findWardSlot() {
		assert mc.player != null;
		PlayerInventory inv = mc.player.getInventory();
		for (int index = 9; index < 36; index++) {
			if (inv.getStack(index).getItem() == Items.TOTEM_OF_UNDYING)
				return index;
		}
		return -1;
	}

	public static boolean selectAxe() {
		int itemIndex = getAxeSlot();

		if (itemIndex != -1) {
			mc.player.getInventory().setSelectedSlot(itemIndex);
			return true;
		} else return false;
	}

	public static int findRandomWardSlot() {
		PlayerInventory inventory = mc.player.getInventory();
		Random random = new Random();
		List<Integer> wardIndexes = new ArrayList<>();

		for(int i = 9; i < 36; i++) {
			if(inventory.getStack(i).getItem() == Items.TOTEM_OF_UNDYING)
				wardIndexes.add(i);
		}

		if(!wardIndexes.isEmpty()) {
			return wardIndexes.get(random.nextInt(wardIndexes.size()));
		} else return -1;
	}

	//effect.minecraft.instant_health
	//effect.minecraft.strength
	//effect.minecraft.speed
	public static int findRandomBottle(String potion) {
		PlayerInventory inventory = mc.player.getInventory();
		Random random = new Random();

		int slotIndex = random.nextInt(27) + 9;
		for (int i = 0; i < 27; i++) {
			int index = (slotIndex + i) % 36;
			ItemStack itemStack = inventory.getStack(index);
			if (itemStack.getItem() instanceof SplashPotionItem && (index != 36 || index != 37 || index != 38 || index != 39)) {
				if (!itemStack.get(DataComponentTypes.POTION_CONTENTS).getEffects().toString().contains(potion.toString()))
					return -1;

				return index;
			}
		}
		return -1;
	}

	public static int findPot(StatusEffect effect, int duration, int amplifier) {
		assert mc.player != null;
		PlayerInventory inv = mc.player.getInventory();
		StatusEffectInstance instance = new StatusEffectInstance(Registries.STATUS_EFFECT.getEntry(effect), duration, amplifier);

		for (int index = 9; index < 34; index++)
			if (inv.getStack(index).getItem() instanceof SplashPotionItem)
				if (inv.getStack(index).get(DataComponentTypes.POTION_CONTENTS).getEffects().toString().contains(instance.toString()))
					return index;

		return -1;
	}

	public static List<Integer> getEmptyHotbarSlots() {
		PlayerInventory inventory = mc.player.getInventory();
		List<Integer> slots = new ArrayList<>();

		for (int i = 0; i < 9; i++) {
			if (inventory.getStack(i).isEmpty())
				slots.add(i);
			else if (slots.contains(i) && !inventory.getStack(i).isEmpty())
				slots.remove(i);
		}

		return slots;
	}

	public static int getAxeSlot() {
		Inventory playerInventory = mc.player.getInventory();

		for (int itemIndex = 0; itemIndex < 9; itemIndex++) {
			if (WorldUtils.isAxe(playerInventory.getStack(itemIndex)))
				return itemIndex;
		}

		return -1;
	}

	public static int countItem(Item item) {
		return countItem(i -> i == item);
	}

	// ─── Spear utilities (ported from Echo) ───────────────────────

	public static boolean isItemSpear(Item item) {
		return item == Items.WOODEN_SPEAR ||
				item == Items.STONE_SPEAR ||
				item == Items.COPPER_SPEAR ||
				item == Items.IRON_SPEAR ||
				item == Items.GOLDEN_SPEAR ||
				item == Items.DIAMOND_SPEAR ||
				item == Items.NETHERITE_SPEAR;
	}

	public static int findSpearInHotbar() {
		return findItemWithPredicateInHotbar(stack -> isItemSpear(stack.getItem()));
	}

	public static boolean isHoldingSpearItem() {
		return mc.player != null && isItemSpear(mc.player.getMainHandStack().getItem());
	}

	public static int findItemWithPredicateInHotbar(java.util.function.Predicate<ItemStack> predicate) {
		if (mc.player == null) return -1;
		var inv = mc.player.getInventory();
		for (int i = 0; i <= 8; i++) {
			if (predicate.test(inv.getStack(i))) {
				return i;
			}
		}
		return -1;
	}

	public static void quietSwapTo(int slot) {
		if (mc.player == null || mc.player.networkHandler == null) return;
		mc.player.networkHandler.sendPacket(
				new net.minecraft.network.packet.c2s.play.UpdateSelectedSlotC2SPacket(slot));
	}

	public static void quietSwapBack() {
		if (mc.player == null || mc.player.networkHandler == null) return;
		mc.player.networkHandler.sendPacket(
				new net.minecraft.network.packet.c2s.play.UpdateSelectedSlotC2SPacket(
						mc.player.getInventory().getSelectedSlot()));
	}
}

