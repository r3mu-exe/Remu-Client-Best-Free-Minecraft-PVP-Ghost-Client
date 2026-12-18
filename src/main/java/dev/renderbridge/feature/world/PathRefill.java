package dev.renderbridge.feature.world;

import dev.renderbridge.config.BooleanSettingEntry;
import dev.renderbridge.config.ModeSettingEntry;
import dev.renderbridge.config.NumberSettingEntry;
import dev.renderbridge.event.events.TickListener;
import dev.renderbridge.feature.Feature;
import dev.renderbridge.feature.FeatureCategory;
import dev.renderbridge.feature.misc.HoverTotemRefill;
import dev.renderbridge.util.ProtectedText;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.screen.slot.SlotActionType;

/**
 * Auto Cart Refill — Auto Totem Refill's exact behaviour, one item over: it keeps
 * a TNT minecart stocked in a chosen hotbar slot instead of a totem.
 *
 * <p>The three modes, the target slot, the Stationary Only gate and the swap
 * cadence are the same as the totem module's: Auto swaps through silent packets
 * with no inventory GUI, Hover refills while the cursor hovers a cart in an open
 * inventory, Manual refills as soon as the inventory is open. Only the item that
 * gets searched for — and therefore refilled — differs.
 */
public final class PathRefill extends Feature implements TickListener {
    // Auto = silent packet-based (no inventory GUI), Hover = inventory + hover, Manual = inventory + auto-swap
    public enum Mode { Auto, Hover, Manual }

    /** The item this module keeps stocked in the hotbar. */
    private static final Item REFILL_ITEM = Items.TNT_MINECART;

    private final ModeSettingEntry<Mode> mode = new ModeSettingEntry<>(ProtectedText.fromInts(new int[]{0x53,0x78,0x68,0x60}), Mode.Auto, Mode.class);
    private final NumberSettingEntry targetSlot = new NumberSettingEntry(ProtectedText.fromInts(new int[]{0x4A,0x76,0x7E,0x62,0x67,0x4F,0x10,0x7A,0x4A,0x30,0x20}), 1, 9, 1, 1);
    private final BooleanSettingEntry stationaryOnly = new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x4D,0x63,0x6D,0x71,0x6B,0x54,0x5E,0x48,0x54,0x26,0x74,0x02,0x24,0x2F,0x01}), false);

    private static final int MAX_SWAPS_PER_TICK = 4;
    private int clock;

    public PathRefill() {
        super(ProtectedText.fromInts(new int[]{0x5F,0x62,0x78,0x6A,0x22,0x78,0x51,0x5B,0x52,0x7F,0x06,0x28,0x2C,0x2A,0x14,0x1D}),
                ProtectedText.fromInts(new int[]{0x5F,0x62,0x78,0x6A,0x6F,0x5A,0x44,0x40,0x45,0x3E,0x38,0x21,0x33,0x63,0x0A,0x14,0x08,0x0E,0xF0,0xF9,0xE1,0xAB,0xD4,0xF7,0xE2,0x8F,0xC9,0xB4,0xB4,0xB6,0xAB,0xA0,0x8C,0x83,0xCC,0x8C,0x8C,0x3B,0x78,0x66,0x72,0x5D,0x55,0x5F}),
                -1, FeatureCategory.WORLD);
        mode.setDescription("Choose when to refill the cart slot: automatically, on hover, or with the inventory open.");
        targetSlot.setDescription("Choose which hotbar slot receives the cart.");
        stationaryOnly.setDescription("Refill only while the player is standing still.");
        addSettings(mode, targetSlot, stationaryOnly);
        clock = 0;
    }

    @Override
    public void onEnable() {
        eventBus.add(TickListener.class, this);
        clock = 0;
        super.onEnable();
    }

    @Override
    public void onDisable() {
        eventBus.remove(TickListener.class, this);
        super.onDisable();
    }

    @Override
    public void onTick() {
        if (mc.player == null || mc.interactionManager == null) return;

        // Stationary Only check
        if (stationaryOnly.getValue() && isPlayerMoving()) return;

        int hotbarIdx = targetSlot.getValueInt() - 1;

        // Auto mode — silent packet-based swap, no inventory GUI needed
        if (mode.isMode(Mode.Auto) && mc.currentScreen == null) {
            tickInstantSwap(hotbarIdx);
            return;
        }

        // Manual / Hover modes — require inventory screen open
        if (!(mc.currentScreen instanceof InventoryScreen inventoryScreen)) return;

        PlayerInventory inventory = mc.player.getInventory();

        // Skip if the slot already holds a cart
        if (!inventory.getStack(hotbarIdx).isEmpty()) return;

        if (mode.isMode(Mode.Hover)) {
            if (clock < 1) { clock++; return; }
            // Same hover-refill routine Auto Totem Refill uses, one item over.
            if (HoverTotemRefill.refillHoveredItem(mc, inventoryScreen, hotbarIdx, REFILL_ITEM)) {
                clock = 0;
            }
        }

        if (mode.isMode(Mode.Manual)) {
            if (clock < 1) { clock++; return; }
            int syncId = inventoryScreen.getScreenHandler().syncId;
            int swapsThisTick = 0;

            while (inventory.getStack(hotbarIdx).isEmpty() && swapsThisTick < MAX_SWAPS_PER_TICK) {
                int src = findRefillInInventory(inventory);
                if (src == -1) break;
                mc.interactionManager.clickSlot(syncId, src, hotbarIdx, SlotActionType.SWAP, mc.player);
                swapsThisTick++;
            }

            clock = swapsThisTick > 0 ? 0 : 1;
        }
    }

    /** Silent packet-based inventory swap — no GUI opened. */
    private void tickInstantSwap(int hotbarIdx) {
        PlayerInventory inventory = mc.player.getInventory();

        // Already has a cart in the target slot
        if (!inventory.getStack(hotbarIdx).isEmpty()) return;

        // 2-tick cooldown between batches to let server process transactions
        if (clock < 2) { clock++; return; }

        int syncId = mc.player.playerScreenHandler.syncId;
        int swapsThisTick = 0;

        while (swapsThisTick < MAX_SWAPS_PER_TICK) {
            if (!inventory.getStack(hotbarIdx).isEmpty()) break;
            int src = findRefillInInventory(inventory);
            if (src == -1) break;
            mc.interactionManager.clickSlot(syncId, src, hotbarIdx, SlotActionType.SWAP, mc.player);
            swapsThisTick++;
        }

        clock = swapsThisTick > 0 ? 0 : 2;
    }

    /** Find first inventory slot (9-35) containing a TNT minecart. */
    private int findRefillInInventory(PlayerInventory inventory) {
        for (int i = 9; i < 36; i++) {
            ItemStack stack = inventory.getStack(i);
            if (!stack.isEmpty() && stack.isOf(REFILL_ITEM)) return i;
        }
        return -1;
    }

    /** Check if player is moving (WASD, jumping, or falling). */
    private boolean isPlayerMoving() {
        return mc.options.forwardKey.isPressed() || mc.options.backKey.isPressed()
                || mc.options.leftKey.isPressed() || mc.options.rightKey.isPressed()
                || mc.options.jumpKey.isPressed() || !mc.player.isOnGround();
    }
}
