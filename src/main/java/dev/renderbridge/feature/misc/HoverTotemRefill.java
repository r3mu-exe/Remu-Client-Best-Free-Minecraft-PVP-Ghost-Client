package dev.renderbridge.feature.misc;

import dev.renderbridge.util.InventoryUtils;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.Item;
import net.minecraft.item.Items;
import net.minecraft.screen.slot.Slot;
import net.minecraft.screen.slot.SlotActionType;

/**
 * Shared "hover a totem, get it into the hotbar" action.
 *
 * Auto Totem Refill's Hover mode and Hover Totem's Hotbar Refill both drive this
 * single routine, so the two modules can never drift apart: while the inventory
 * (or any other container) is open and the cursor hovers a Totem of Undying, the
 * totem is swapped into an empty hotbar slot. Nothing is ever replaced — a slot
 * that already holds an item is left untouched.
 *
 * <p>The item is a parameter, so the same routine also serves Auto Cart Refill
 * (TNT minecart) without a second copy of the logic.
 */
public final class HoverTotemRefill {

    private HoverTotemRefill() {
    }

    /** Index of the first empty hotbar slot, or -1 when every hotbar slot is used. */
    public static int firstEmptyHotbarSlot(PlayerInventory inventory) {
        if (inventory == null) return -1;
        for (int slot = 0; slot < PlayerInventory.HOTBAR_SIZE; slot++) {
            if (inventory.getStack(slot).isEmpty()) return slot;
        }
        return -1;
    }

    /**
     * Swaps the totem currently hovered by the cursor into {@code hotbarSlot}.
     *
     * @return {@code true} when the swap was sent to the server
     */
    public static boolean refillHoveredTotem(MinecraftClient mc, HandledScreen<?> screen, int hotbarSlot) {
        return refillHoveredItem(mc, screen, hotbarSlot, Items.TOTEM_OF_UNDYING);
    }

    /**
     * Swaps the {@code item} currently hovered by the cursor into {@code hotbarSlot}.
     *
     * @return {@code true} when the swap was sent to the server
     */
    public static boolean refillHoveredItem(MinecraftClient mc, HandledScreen<?> screen, int hotbarSlot, Item item) {
        return refillHoveredItem(mc, screen, hotbarSlot, item, false);
    }

    /**
     * Performs the shared hovered-item swap, optionally replacing a nonmatching target slot.
     * Callers opt in explicitly; the legacy hover refill remains empty-slot-only.
     */
    public static boolean refillHoveredItem(MinecraftClient mc, HandledScreen<?> screen, int hotbarSlot, Item item,
                                            boolean replaceOccupied) {
        if (mc.player == null || mc.interactionManager == null || screen == null || item == null) return false;
        if (hotbarSlot < 0 || hotbarSlot >= PlayerInventory.HOTBAR_SIZE) return false;

        PlayerInventory inventory = mc.player.getInventory();
        if (inventory.getStack(hotbarSlot).isOf(item)) return false;
        if (!replaceOccupied && !inventory.getStack(hotbarSlot).isEmpty()) return false;

        Slot focusedSlot = InventoryUtils.hoveredSlot(screen);
        if (focusedSlot == null || !focusedSlot.hasStack()) return false;
        // The hovered item already sits in the hotbar — nothing to refill.
        if (focusedSlot.inventory == inventory
            && focusedSlot.getIndex() < PlayerInventory.HOTBAR_SIZE) {
            return false;
        }
        if (!focusedSlot.getStack().isOf(item)) return false;

        mc.interactionManager.clickSlot(
            screen.getScreenHandler().syncId, focusedSlot.id, hotbarSlot,
            SlotActionType.SWAP, mc.player);
        return true;
    }
}
