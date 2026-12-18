package dev.renderbridge.feature.world;

import dev.renderbridge.util.InventoryUtils;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Hand;

import java.util.function.IntPredicate;
import java.util.function.Predicate;

/**
 * The potion-in-hand machinery the potion modules share.
 *
 * <p>A session keeps the hand holding one of the potions the caller accepts — the potion is put in
 * the hand by switching the hotbar to it, which is the only thing a player can do without opening
 * an inventory — throws it, and gives the old selection back afterwards, so the item in the hand
 * is the one the player was holding.
 *
 * <p><b>Only the hotbar is used.</b> Reaching into the backpack later (a swap into the hand's slot
 * through a screen-handler click) is deliberately not done any more: the vanilla client only ever
 * sends {@code ClickSlotC2SPacket} while a container screen is open, so a slot click sent with no
 * screen open is a packet no real client produces — precisely what an anti-cheat reads as a silent
 * inventory move. A potion that is only in the backpack is therefore left where it is and the
 * throw is skipped (AutoAgro moves on to the next draught) instead of being "fetched".
 *
 * <p>The whole throw — potion into the hand, the vanilla cooldown guard, the throw, the cadence —
 * is one method, {@link #pourOne}, and every potion module calls that same method. AutoPot and
 * AutoAgro differ in nothing but which potion they ask for next (and how many of each), so the
 * two can never drift apart into different in-game behaviour: there is only one code path.
 *
 * <p>Nothing here writes rotation either, apart from the one instant explained on
 * {@link #throwHand(boolean)}: the modules own their choice of potion, the session owns the
 * inventory and the rate.
 */
final class PourSession {

	/** What one {@link #pourOne} attempt ended up doing. */
	enum Pour {
		/** A potion was in the hand and went out. */
		Poured,
		/** Nothing this tick, but the throw is still coming (the rate gate, or a cooldown). */
		Waiting,
		/** The potion the caller asked for is not in the hotbar. */
		Unavailable
	}

	/**
	 * Straight down. A splash potion only heals or buffs the one who threw it when it is thrown at
	 * the feet, so the silent throw is sent with the camera pitched all the way down.
	 */
	static final float FEET_PITCH = 90.0F;

	/** Slots 0-8 are the hotbar; only these can be selected without an inventory click. */
	static final int HOTBAR_SLOTS = 9;

	/** Hotbar slot to select again when the session ends, or -1. */
	private int reselectSlot = -1;

	/** Ticks left before the next throw; the session owns the rate so every module shares it. */
	private int gapTicks;

	/**
	 * Ticks between two throws at a rate of {@code potionsPerSecond} — never less than one tick,
	 * because the game sends at most one use per tick.
	 */
	static int gapTicks(double potionsPerSecond) {
		return Math.max(1, (int) Math.round(20.0 / Math.max(1.0, potionsPerSecond)));
	}

	/**
	 * One pour attempt, start to finish: make sure the hand holds one of the potions the predicate
	 * accepts, refuse while the game is still cooling the item down, else throw it and set the next
	 * throw's cadence.
	 *
	 * <p>This is <em>the</em> throw both potion modules use — AutoPot asks for a potion of healing
	 * every time, AutoAgro walks its ration and asks for the next draught — so the two are the same
	 * in-game behaviour by construction.
	 *
	 * @param inventory        the player's inventory
	 * @param matches          what counts as the potion this throw wants, by slot index
	 * @param silent           true → the throw is sent pitched at the feet, the camera untouched
	 * @param potionsPerSecond the rate the next throw is spaced at
	 * @return what the attempt did, so the caller knows whether to advance its own bookkeeping
	 */
	Pour pourOne(PlayerInventory inventory, IntPredicate matches, boolean silent, double potionsPerSecond) {
		return pourOne(inventory, matches, silent, potionsPerSecond, false, null);
	}

	Pour pourOne(PlayerInventory inventory, IntPredicate matches, boolean silent, double potionsPerSecond,
			boolean ration, Predicate<ItemStack> heldOnly) {
		if (gapTicks > 0) {
			gapTicks--;
			if (gapTicks > 0) return Pour.Waiting;
		}
		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc.player == null || mc.interactionManager == null) return Pour.Waiting;
		if (heldOnly != null) {
			Hand hand;
			if (heldOnly.test(mc.player.getOffHandStack())) hand = Hand.OFF_HAND;
			else if (matches.test(inventory.getSelectedSlot())) hand = Hand.MAIN_HAND;
			else return Pour.Unavailable;
			if (mc.player.getItemCooldownManager().getCooldownProgress(mc.player.getStackInHand(hand), 1f) > 0f) {
				return Pour.Waiting;
			}
			throwHand(silent, hand);
			gapTicks = gapTicks(potionsPerSecond);
			return Pour.Poured;
		}
		int originalSlot = inventory.getSelectedSlot();
		int slot = ration ? pickPotSlot(originalSlot, matches) : hold(inventory, matches);
		if (slot < 0) {
			// Nothing this module may throw: the caller decides whether that ends the hold
			// (AutoPot keeps waiting for the key) or just moves on (AutoAgro skips the draught).
			return Pour.Unavailable;
		}
		if (mc.player.getItemCooldownManager().getCooldownProgress(inventory.getStack(slot), 1.0F) > 0.0F) {
			return Pour.Waiting;
		}
		if (ration) hold(inventory, matches);
		throwHand(silent);
		gapTicks = gapTicks(potionsPerSecond);
		return Pour.Poured;
	}

	/**
	 * Makes sure the hand holds one of the potions the predicate accepts.
	 *
	 * <p>Only a hotbar slot is ever used, and only the selection changes: nothing is moved, so the
	 * give-back is just the old selection. A potion that is not in the hotbar is not fetched — see
	 * the class comment for why.
	 *
	 * @param inventory the player's inventory
	 * @param matches   what counts as a potion for this throw, by slot index
	 * @return the hotbar slot the potion is in, or -1 when the hotbar has none
	 */
	int hold(PlayerInventory inventory, IntPredicate matches) {
		int selected = inventory.getSelectedSlot();
		if (matches.test(selected)) {
			return selected;
		}
		int slot = pickPotSlot(selected, matches);
		if (slot < 0) {
			return -1;
		}
		if (reselectSlot < 0) {
			reselectSlot = selected;
		}
		InventoryUtils.setInvSlot(slot);
		return slot;
	}

	/**
	 * The slot the next potion has to come from: the one already in the hand, else the first hotbar
	 * slot that holds one.
	 *
	 * <p>What is in a slot is asked through the predicate, so the search itself is pure logic.
	 *
	 * @return the hotbar slot index, or -1 when the hotbar holds no such potion
	 */
	static int pickPotSlot(int selectedSlot, IntPredicate isPot) {
		if (isPot.test(selectedSlot)) {
			return selectedSlot;
		}
		for (int slot = 0; slot < HOTBAR_SLOTS; slot++) {
			if (slot != selectedSlot && isPot.test(slot)) {
				return slot;
			}
		}
		return -1;
	}

	/**
	 * One throw. In silent mode the camera is pitched at the feet for exactly the instant the use
	 * is sent — the use packet carries that pitch to the server, which applies it before running
	 * the item's use — and is put back before this method returns, so nothing that renders can ever
	 * see it. Otherwise no pitch is written and the throw follows the player's own view.
	 */
	void throwHand(boolean silent) {
		throwHand(silent, Hand.MAIN_HAND);
	}

	private void throwHand(boolean silent, Hand hand) {
		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc == null || mc.player == null || mc.interactionManager == null) {
			return;
		}
		float truePitch = mc.player.getPitch();
		try {
			if (silent) {
				mc.player.setPitch(FEET_PITCH);
			}
			if (mc.interactionManager.interactItem(mc.player, hand).isAccepted()) {
				mc.player.swingHand(hand);
			}
		} finally {
			mc.player.setPitch(truePitch);
		}
	}

	/** Hands back everything the session borrowed: the old selection, and the cadence. */
	void release() {
		gapTicks = 0;
		if (reselectSlot >= 0) {
			MinecraftClient mc = MinecraftClient.getInstance();
			if (mc != null && mc.player != null) {
				InventoryUtils.setInvSlot(reselectSlot);
			}
			reselectSlot = -1;
		}
	}
}
