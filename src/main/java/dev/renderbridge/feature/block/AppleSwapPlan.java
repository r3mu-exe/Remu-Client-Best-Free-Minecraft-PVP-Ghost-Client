package dev.renderbridge.feature.block;

/**
 * The Pop Gapple swap, reduced to the one vanilla inventory click that performs it.
 *
 * <p>The offhand is reachable with a single {@code SlotActionType.SWAP} click whose
 * button is the offhand's place in the player's inventory ({@value #OFFHAND_BUTTON}) — the
 * exact click a player produces by pressing F while hovering a slot in an open
 * container. The server swaps the clicked stack with the offhand, so the apple lands
 * in the offhand and whatever was in the offhand lands where the apple was.
 *
 * <p>Nothing else has to move: the held item, the selected hotbar slot and the rest of
 * the inventory are untouched, and no second click has to undo anything. The previous
 * implementation reached the offhand through the held hotbar slot instead (move the
 * apple there, select it, send {@code SWAP_ITEM_WITH_OFFHAND}, put the hotbar back),
 * which on a real server is four packets that must all agree with the server's
 * inventory view at the same moment — a local test world always agreed, a live server
 * around a totem pop did not.
 */
final class AppleSwapPlan {

    private AppleSwapPlan() {
    }

    /** The inventory slot of the offhand, and the click button that selects it. */
    static final int OFFHAND_BUTTON = 40;

    /** First inventory slot that is not part of the hotbar. */
    private static final int MAIN_INVENTORY_START = 9;

    /** The player's own screen handler holds the hotbar after the 4x9 main inventory. */
    private static final int HOTBAR_SCREEN_OFFSET = 36;

    /** An apple can be swapped from any of the 36 inventory slots. */
    static boolean usable(int inventorySlot) {
        return inventorySlot >= 0 && inventorySlot < HOTBAR_SCREEN_OFFSET;
    }

    /**
     * Screen-handler slot of a player inventory slot in the player's own handler: the
     * hotbar sits at 36-44, the main inventory at 9-35, in the same order vanilla
     * builds {@code PlayerScreenHandler}.
     */
    static int screenSlot(int inventorySlot) {
        return inventorySlot < MAIN_INVENTORY_START
                ? HOTBAR_SCREEN_OFFSET + inventorySlot
                : inventorySlot;
    }
}
