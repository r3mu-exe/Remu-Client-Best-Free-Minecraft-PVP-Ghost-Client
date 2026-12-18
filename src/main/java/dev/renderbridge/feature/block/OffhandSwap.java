package dev.renderbridge.feature.block;

import net.minecraft.screen.slot.SlotActionType;

import static dev.renderbridge.engine.DynamicLightingEngine.mc;

/**
 * The one vanilla inventory click that trades a stack with the offhand.
 *
 * <p>Pressing F while hovering a slot sends {@code SlotActionType.SWAP} with the offhand's
 * button ({@link AppleSwapPlan#OFFHAND_BUTTON}); the server trades the clicked stack with
 * the offhand, so the wanted item lands in the offhand and whatever was there lands where
 * the item was. Nothing else has to move or be undone, which is why both offhand modules
 * (the gapple swap and the safe totem) share this single call.
 */
public final class OffhandSwap {

	private OffhandSwap() {
	}

	/**
	 * Sends the offhand swap for a player-inventory slot.
	 *
	 * @param inventorySlot 0-8 hotbar, 9-35 main inventory
	 * @return true when the click was sent
	 */
	public static boolean swapIntoOffhand(int inventorySlot) {
		if (mc == null || mc.player == null || mc.interactionManager == null) {
			return false;
		}
		// A container screen would make the server drop the click (and AGC-style checks
		// flag it), so never click while one is open.
		if (mc.currentScreen != null) {
			return false;
		}
		if (!AppleSwapPlan.usable(inventorySlot)) {
			return false;
		}
		mc.interactionManager.clickSlot(mc.player.currentScreenHandler.syncId,
				AppleSwapPlan.screenSlot(inventorySlot), AppleSwapPlan.OFFHAND_BUTTON,
				SlotActionType.SWAP, mc.player);
		return true;
	}
}
