package dev.renderbridge.feature.world;

import dev.renderbridge.event.events.TickListener;
import dev.renderbridge.util.InventoryUtils;
import dev.renderbridge.feature.FeatureCategory;
import dev.renderbridge.feature.Feature;
import dev.renderbridge.config.BooleanSettingEntry;
import dev.renderbridge.config.RangeSettingEntry;
import dev.renderbridge.config.ModeSettingEntry;
import dev.renderbridge.config.NumberSettingEntry;
import dev.renderbridge.util.ProtectedText;
import dev.renderbridge.util.InventoryUtils;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.PotionContentsComponent;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.slot.Slot;
import net.minecraft.screen.slot.SlotActionType;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

public final class BottleUseHelper extends Feature implements TickListener {
    // Auto = silent packet-based (no inventory GUI), Hover = inventory + hover, Manual = inventory + auto-swap
    public enum Mode { Auto, Hover, Manual }

    private final ModeSettingEntry<Mode> mode = new ModeSettingEntry<>(ProtectedText.fromInts(new int[]{0x53,0x78,0x68,0x60}), Mode.Auto, Mode.class);
    private final NumberSettingEntry delay = new NumberSettingEntry(ProtectedText.fromInts(new int[]{0x5A,0x72,0x60,0x64,0x7B}), 0, 10, 0, 1);
    private final BooleanSettingEntry randomPicker = new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x4C,0x76,0x62,0x61,0x6D,0x56,0x10,0x79,0x4F,0x3C,0x3F,0x28,0x38}), true);

    private final RangeSettingEntry healthSlots = new RangeSettingEntry(
            ProtectedText.fromInts(new int[]{0x56,0x72,0x6D,0x69,0x76,0x53,0x10,0x7A,0x4A,0x30,0x20,0x3E}), 1, 9, 1, 4, 9
    ).setDescription(ProtectedText.fromInts(new int[]{0x56,0x78,0x78,0x67,0x63,0x49,0x10,0x5A,0x4A,0x30,0x20,0x3E,0x6A,0x25,0x17,0x03,0x4E,0x2E,0xF2,0xE6,0xE6,0xEA,0xEE,0xCD,0x96,0xE7,0xC1,0xBC,0xB6,0xA7,0xA0,0xE1,0x8E,0x98,0x98,0x8C,0x8D,0x75,0x63}));

    private final BooleanSettingEntry autoSpeed = new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x4C,0x72,0x6A,0x6C,0x6E,0x57,0x10,0x7A,0x56,0x3A,0x31,0x29}), false);
    private final NumberSettingEntry speedSlot = new NumberSettingEntry(ProtectedText.fromInts(new int[]{0x4D,0x67,0x69,0x60,0x66,0x1B,0x63,0x45,0x49,0x2B}), 1, 9, 8, 1);

    private final BooleanSettingEntry autoStrength = new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x4C,0x72,0x6A,0x6C,0x6E,0x57,0x10,0x7A,0x52,0x2D,0x31,0x23,0x2D,0x37,0x10}), false);
    private final NumberSettingEntry strengthSlot = new NumberSettingEntry(ProtectedText.fromInts(new int[]{0x4D,0x63,0x7E,0x60,0x6C,0x5C,0x44,0x41,0x06,0x0C,0x38,0x22,0x3E}), 1, 9, 9, 1);

    private final BooleanSettingEntry autoFireRes = new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x4C,0x72,0x6A,0x6C,0x6E,0x57,0x10,0x6F,0x4F,0x2D,0x31,0x6D,0x18,0x26,0x0B}), false);
    private final NumberSettingEntry fireResSlot = new NumberSettingEntry(ProtectedText.fromInts(new int[]{0x58,0x7E,0x7E,0x60,0x22,0x68,0x5C,0x46,0x52}), 1, 9, 7, 1);

    // "Stationary Only" — only refill when player is not moving (prevents suspicious movement+inventory packets)
    private final BooleanSettingEntry stationaryOnly = new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x4D,0x63,0x6D,0x71,0x6B,0x54,0x5E,0x48,0x54,0x26,0x74,0x02,0x24,0x2F,0x01}), false);

    private static final int MAX_SWAPS_PER_TICK = 4;
    private int clock;

    public BottleUseHelper() {
        super(ProtectedText.fromInts(new int[]{0x5F,0x62,0x78,0x6A,0x22,0x6B,0x5F,0x5D,0x06,0x0D,0x31,0x2B,0x23,0x2F,0x14}),
                ProtectedText.fromInts(new int[]{0x4C,0x72,0x6A,0x6C,0x6E,0x57,0x43,0x09,0x5F,0x30,0x21,0x3F,0x6A,0x2B,0x17,0x05,0x0C,0x06,0xEE,0xB5,0xE5,0xE2,0xF4,0xD1,0x96,0xDF,0xCB,0xA9,0xB3,0xBC,0xA6,0xB2,0xDE,0x84,0x81,0x8A,0x8D,0x6F,0x78,0x65,0x7F}),
                -1, FeatureCategory.WORLD);
        // Delay hidden from GUI — kept at default 0 internally
        speedSlot.setVisible(() -> autoSpeed.getValue());
        strengthSlot.setVisible(() -> autoStrength.getValue());
        fireResSlot.setVisible(() -> autoFireRes.getValue());
        mode.setDescription("Choose when to refill potion slots: automatically, on hover, or with the inventory open.");
        addSettings(mode, randomPicker, healthSlots, autoSpeed, speedSlot, autoStrength, strengthSlot, autoFireRes, fireResSlot, stationaryOnly);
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
        if (mc.player == null) return;

        // Stationary Only check — skip refill if player is moving (works in all modes)
        if (stationaryOnly.getValue() && isPlayerMoving()) return;

        // Auto mode — silent packet-based swap, no inventory GUI needed
        if (mode.isMode(Mode.Auto) && mc.currentScreen == null) {
            tickInstantSwap();
            return;
        }

        // Manual / Hover modes — require inventory screen open
        if (!(mc.currentScreen instanceof InventoryScreen inventoryScreen)) return;

        PlayerInventory inventory = mc.player.getInventory();

        if (mode.isMode(Mode.Hover)) {
            Slot focusedSlot = InventoryUtils.hoveredSlot(inventoryScreen);
            // Menu slot IDs differ from the underlying inventory index for armor and hotbar.
            if (focusedSlot == null || focusedSlot.inventory != inventory
                    || focusedSlot.getIndex() < 9 || focusedSlot.getIndex() > 35) return;
            ItemStack hoveredStack = focusedSlot.getStack();
            int targetEmptySlot = -1;
            if (hasStatusEffect(hoveredStack, StatusEffects.INSTANT_HEALTH.value())) {
                targetEmptySlot = findEmptySlotInRange(inventory, healthSlots.getMinInt() - 1, healthSlots.getMaxInt() - 1);
            } else if (autoSpeed.getValue() && hasStatusEffect(hoveredStack, StatusEffects.SPEED.value())) {
                int exactSlot = speedSlot.getValueInt() - 1;
                if (inventory.getStack(exactSlot).isEmpty()) targetEmptySlot = exactSlot;
            } else if (autoStrength.getValue() && hasStatusEffect(hoveredStack, StatusEffects.STRENGTH.value())) {
                int exactSlot = strengthSlot.getValueInt() - 1;
                if (inventory.getStack(exactSlot).isEmpty()) targetEmptySlot = exactSlot;
            } else if (autoFireRes.getValue() && hasStatusEffect(hoveredStack, StatusEffects.FIRE_RESISTANCE.value())) {
                int exactSlot = fireResSlot.getValueInt() - 1;
                if (inventory.getStack(exactSlot).isEmpty()) targetEmptySlot = exactSlot;
            }
            if (targetEmptySlot == -1) return;
            if (clock < delay.getValueInt()) { clock++; return; }
            mc.interactionManager.clickSlot(inventoryScreen.getScreenHandler().syncId, focusedSlot.id, targetEmptySlot, SlotActionType.SWAP, mc.player);
            clock = 0;
        }

        if (mode.isMode(Mode.Manual)) {
            if (clock < 1) { clock++; return; }
            int syncId = inventoryScreen.getScreenHandler().syncId;
            int swapsThisTick = 0;

            // Health potions
            int emptySlot = findEmptySlotInRange(inventory, healthSlots.getMinInt() - 1, healthSlots.getMaxInt() - 1);
            while (emptySlot != -1 && swapsThisTick < MAX_SWAPS_PER_TICK) {
                int src = findPotionInInventory(inventory, StatusEffects.INSTANT_HEALTH.value());
                if (src == -1) break;
                mc.interactionManager.clickSlot(syncId, src, emptySlot, SlotActionType.SWAP, mc.player);
                swapsThisTick++;
                emptySlot = findEmptySlotInRange(inventory, healthSlots.getMinInt() - 1, healthSlots.getMaxInt() - 1);
            }

            // Speed potions
            if (autoSpeed.getValue() && swapsThisTick < MAX_SWAPS_PER_TICK) {
                int tgt = speedSlot.getValueInt() - 1;
                while (inventory.getStack(tgt).isEmpty() && swapsThisTick < MAX_SWAPS_PER_TICK) {
                    int src = findPotionInInventory(inventory, StatusEffects.SPEED.value());
                    if (src == -1) break;
                    mc.interactionManager.clickSlot(syncId, src, tgt, SlotActionType.SWAP, mc.player);
                    swapsThisTick++;
                }
            }

            // Strength potions
            if (autoStrength.getValue() && swapsThisTick < MAX_SWAPS_PER_TICK) {
                int tgt = strengthSlot.getValueInt() - 1;
                while (inventory.getStack(tgt).isEmpty() && swapsThisTick < MAX_SWAPS_PER_TICK) {
                    int src = findPotionInInventory(inventory, StatusEffects.STRENGTH.value());
                    if (src == -1) break;
                    mc.interactionManager.clickSlot(syncId, src, tgt, SlotActionType.SWAP, mc.player);
                    swapsThisTick++;
                }
            }

            // Fire Resistance potions
            if (autoFireRes.getValue() && swapsThisTick < MAX_SWAPS_PER_TICK) {
                int tgt = fireResSlot.getValueInt() - 1;
                while (inventory.getStack(tgt).isEmpty() && swapsThisTick < MAX_SWAPS_PER_TICK) {
                    int src = findPotionInInventory(inventory, StatusEffects.FIRE_RESISTANCE.value());
                    if (src == -1) break;
                    mc.interactionManager.clickSlot(syncId, src, tgt, SlotActionType.SWAP, mc.player);
                    swapsThisTick++;
                }
            }

            clock = swapsThisTick > 0 ? 0 : 1;
        }
    }

    /** Silent packet-based inventory swap — no GUI opened. Batches up to MAX_SWAPS_PER_TICK. */
    private void tickInstantSwap() {
        PlayerInventory inventory = mc.player.getInventory();
        int syncId = mc.player.playerScreenHandler.syncId;

        // 2-tick cooldown between batches to let server process transactions
        if (clock < 2) { clock++; return; }

        int swapsThisTick = 0;

        // Health potions → empty hotbar slots in range (highest priority)
        int emptySlot = findEmptySlotInRange(inventory, healthSlots.getMinInt() - 1, healthSlots.getMaxInt() - 1);
        while (emptySlot != -1 && swapsThisTick < MAX_SWAPS_PER_TICK) {
            int src = findPotionInInventory(inventory, StatusEffects.INSTANT_HEALTH.value());
            if (src == -1) break;
            mc.interactionManager.clickSlot(syncId, src, emptySlot, SlotActionType.SWAP, mc.player);
            swapsThisTick++;
            emptySlot = findEmptySlotInRange(inventory, healthSlots.getMinInt() - 1, healthSlots.getMaxInt() - 1);
        }

        // Speed potions → speedSlot
        if (autoSpeed.getValue() && swapsThisTick < MAX_SWAPS_PER_TICK) {
            int tgt = speedSlot.getValueInt() - 1;
            while (inventory.getStack(tgt).isEmpty() && swapsThisTick < MAX_SWAPS_PER_TICK) {
                int src = findPotionInInventory(inventory, StatusEffects.SPEED.value());
                if (src == -1) break;
                mc.interactionManager.clickSlot(syncId, src, tgt, SlotActionType.SWAP, mc.player);
                swapsThisTick++;
            }
        }

        // Strength potions → strengthSlot
        if (autoStrength.getValue() && swapsThisTick < MAX_SWAPS_PER_TICK) {
            int tgt = strengthSlot.getValueInt() - 1;
            while (inventory.getStack(tgt).isEmpty() && swapsThisTick < MAX_SWAPS_PER_TICK) {
                int src = findPotionInInventory(inventory, StatusEffects.STRENGTH.value());
                if (src == -1) break;
                mc.interactionManager.clickSlot(syncId, src, tgt, SlotActionType.SWAP, mc.player);
                swapsThisTick++;
            }
        }

        // Fire Resistance potions → fireResSlot
        if (autoFireRes.getValue() && swapsThisTick < MAX_SWAPS_PER_TICK) {
            int tgt = fireResSlot.getValueInt() - 1;
            while (inventory.getStack(tgt).isEmpty() && swapsThisTick < MAX_SWAPS_PER_TICK) {
                int src = findPotionInInventory(inventory, StatusEffects.FIRE_RESISTANCE.value());
                if (src == -1) break;
                mc.interactionManager.clickSlot(syncId, src, tgt, SlotActionType.SWAP, mc.player);
                swapsThisTick++;
            }
        }

        // Reset clock if swaps happened, otherwise 2-tick cooldown
        clock = swapsThisTick > 0 ? 0 : 2;
    }

    /** Check if player is moving (WASD, jumping, or falling). */
    private boolean isPlayerMoving() {
        return mc.options.forwardKey.isPressed() || mc.options.backKey.isPressed()
                || mc.options.leftKey.isPressed() || mc.options.rightKey.isPressed()
                || mc.options.jumpKey.isPressed() || !mc.player.isOnGround();
    }

    /** Find first inventory slot (9-35) containing a potion with the given effect. */
    private int findPotionInInventory(PlayerInventory inventory, net.minecraft.entity.effect.StatusEffect effect) {
        for (int i = 9; i < 36; i++) {
            if (hasStatusEffect(inventory.getStack(i), effect)) return i;
        }
        return -1;
    }

    private int findEmptySlotInRange(PlayerInventory inventory, int min, int max) {
        for (int i = min; i <= max; i++) if (inventory.getStack(i).isEmpty()) return i;
        return -1;
    }

    private boolean hasStatusEffect(ItemStack stack, net.minecraft.entity.effect.StatusEffect effect) {
        if (stack.isEmpty()) return false;
        try {
            PotionContentsComponent potionContents = stack.get(DataComponentTypes.POTION_CONTENTS);
            if (potionContents != null) {
                for (StatusEffectInstance instance : potionContents.getEffects()) if (instance.getEffectType().value() == effect) return true;
            }
        } catch (Throwable ignored) {}
        return InventoryUtils.isThatSplash(effect, 1, 1, stack) || InventoryUtils.isThatSplash(effect, 0, 1, stack);
    }

    private static class BottleTask {
        int inventorySlot, hotbarSlot;
        BottleTask(int inventorySlot, int hotbarSlot) { this.inventorySlot = inventorySlot; this.hotbarSlot = hotbarSlot; }
    }
}
