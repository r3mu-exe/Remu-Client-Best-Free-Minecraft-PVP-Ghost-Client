package dev.renderbridge.feature.world;

import dev.renderbridge.event.events.TickListener;
import dev.renderbridge.feature.misc.HoverTotemRefill;
import dev.renderbridge.feature.FeatureCategory;
import dev.renderbridge.feature.Feature;
import dev.renderbridge.config.BooleanSettingEntry;
import dev.renderbridge.config.ModeSettingEntry;
import dev.renderbridge.config.NumberSettingEntry;
import dev.renderbridge.util.ProtectedText;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.Items;
import net.minecraft.screen.slot.SlotActionType;

public final class StackSizeTracker extends Feature implements TickListener {
    // Auto = silent packet-based (no inventory GUI), Hover = inventory + hover, Manual = inventory + auto-swap
    public enum Mode { Auto, Hover, Manual }

    private final ModeSettingEntry<Mode> mode = new ModeSettingEntry<>(ProtectedText.fromInts(new int[]{0x53,0x78,0x68,0x60}), Mode.Auto, Mode.class);
    private final NumberSettingEntry targetSlot = new NumberSettingEntry(ProtectedText.fromInts(new int[]{0x4A,0x76,0x7E,0x62,0x67,0x4F,0x10,0x7A,0x4A,0x30,0x20}), 1, 9, 1, 1);
    private final NumberSettingEntry delay = new NumberSettingEntry(ProtectedText.fromInts(new int[]{0x5A,0x72,0x60,0x64,0x7B}), 0, 10, 0, 1);
    private final BooleanSettingEntry stationaryOnly = new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x4D,0x63,0x6D,0x71,0x6B,0x54,0x5E,0x48,0x54,0x26,0x74,0x02,0x24,0x2F,0x01}), false);
    private final BooleanSettingEntry overrideOccupiedSlot = new BooleanSettingEntry(
            ProtectedText.fromInts(new int[]{0x51,0x61,0x69,0x77,0x70,0x52,0x54,0x4C,0x06,0x10,0x37,0x2E,0x3F,0x33,0x11,0x14,0x0A,0x47,0xCF,0xF9,0xFD,0xFF}), false)
            .setDescription(ProtectedText.fromInts(new int[]{0x4C,0x72,0x6A,0x6C,0x6E,0x57,0x43,0x09,0x52,0x37,0x31,0x6D,0x39,0x26,0x14,0x14,0x0D,0x13,0xF9,0xF1,0xB2,0xF8,0xEC,0xD6,0xC2,0x8F,0xC1,0xAB,0xBF,0xBD,0xE8,0xB6,0x96,0x92,0x82,0xC5,0x8B,0x6F,0x30,0x68,0x6A,0x4D,0x51,0x4C,0x4E,0x5A,0x78,0x32,0x21,0x29,0x08,0x14,0x1B,0x05,0x13,0xB9,0xF7,0xE1,0xEB,0xC9,0xD2,0xD6,0xDA,0x81,0xB7,0xA3,0xA9,0xA8,0xEC}));

    private static final int MAX_SWAPS_PER_TICK = 4;
    private int clock;

    @Override
    public CharSequence getHudInfo() {
        return mode.getMode().toString();
    }

    public StackSizeTracker() {
        super(ProtectedText.fromInts(new int[]{0x5F,0x62,0x78,0x6A,0x22,0x6F,0x5F,0x5D,0x43,0x32,0x74,0x1F,0x2F,0x25,0x11,0x1D,0x02}),
                ProtectedText.fromInts(new int[]{0x5F,0x62,0x78,0x6A,0x6F,0x5A,0x44,0x40,0x45,0x3E,0x38,0x21,0x33,0x63,0x0A,0x14,0x08,0x0E,0xF0,0xF9,0xE1,0xAB,0xF4,0xD6,0xC2,0xCA,0xC9,0xFD,0xB3,0xBD,0xE8,0xA9,0x91,0x83,0x8E,0x84,0x90}),
                -1, FeatureCategory.AUTO);
        // Delay hidden from GUI — kept at default 0 internally
        mode.setDescription("Choose when to refill the totem slot: automatically, on hover, or with the inventory open.");
        targetSlot.setDescription("Choose which hotbar slot receives the totem.");
        stationaryOnly.setDescription("Refill only while the player is standing still.");
        addSettings(mode, targetSlot, stationaryOnly, overrideOccupiedSlot);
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

        if (!needsRefill(inventory, hotbarIdx)) return;

        if (mode.isMode(Mode.Hover)) {
            if (clock < 1) { clock++; return; }
            // Shared with Hover Totem's "Hotbar Refill": one hover-refill routine.
            if (HoverTotemRefill.refillHoveredItem(mc, inventoryScreen, hotbarIdx,
                    Items.TOTEM_OF_UNDYING, overrideOccupiedSlot.getValue())) {
                clock = 0;
            }
        }

        if (mode.isMode(Mode.Manual)) {
            if (clock < 1) { clock++; return; }
            int syncId = inventoryScreen.getScreenHandler().syncId;
            int swapsThisTick = 0;

            while (needsRefill(inventory, hotbarIdx) && swapsThisTick < MAX_SWAPS_PER_TICK) {
                int src = findTotemInInventory(inventory);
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

        if (!needsRefill(inventory, hotbarIdx)) return;

        // 2-tick cooldown between batches to let server process transactions
        if (clock < 2) { clock++; return; }

        int syncId = mc.player.playerScreenHandler.syncId;
        int swapsThisTick = 0;

        while (swapsThisTick < MAX_SWAPS_PER_TICK) {
            if (!needsRefill(inventory, hotbarIdx)) break;
            int src = findTotemInInventory(inventory);
            if (src == -1) break;
            mc.interactionManager.clickSlot(syncId, src, hotbarIdx, SlotActionType.SWAP, mc.player);
            swapsThisTick++;
        }

        clock = swapsThisTick > 0 ? 0 : 2;
    }

    /** Find first inventory slot (9-35) containing a Totem of Undying. */
    private int findTotemInInventory(PlayerInventory inventory) {
        for (int i = 9; i < 36; i++) {
            if (inventory.getStack(i).isOf(Items.TOTEM_OF_UNDYING)) return i;
        }
        return -1;
    }

    private boolean needsRefill(PlayerInventory inventory, int hotbarIdx) {
        if (inventory.getStack(hotbarIdx).isOf(Items.TOTEM_OF_UNDYING)) return false;
        return overrideOccupiedSlot.getValue() || inventory.getStack(hotbarIdx).isEmpty();
    }

    /** Check if player is moving (WASD, jumping, or falling). */
    private boolean isPlayerMoving() {
        return mc.options.forwardKey.isPressed() || mc.options.backKey.isPressed()
                || mc.options.leftKey.isPressed() || mc.options.rightKey.isPressed()
                || mc.options.jumpKey.isPressed() || !mc.player.isOnGround();
    }
}
