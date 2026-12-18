package dev.renderbridge.feature.misc;

import dev.renderbridge.config.BooleanSettingEntry;
import dev.renderbridge.config.NumberSettingEntry;
import dev.renderbridge.event.events.TickListener;
import dev.renderbridge.feature.Feature;
import dev.renderbridge.feature.FeatureCategory;
import dev.renderbridge.util.InventoryUtils;
import dev.renderbridge.util.ProtectedText;
import net.minecraft.client.gui.screen.ingame.CreativeInventoryScreen;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.Items;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.Slot;
import net.minecraft.screen.slot.SlotActionType;

public final class HoverShiftFeature extends Feature implements TickListener {
    private static final int COOLDOWN_TICKS = 5;
    private int cooldownTicks;

    // "Hotbar Refill" — the Auto Totem Refill hover action: hovering a totem puts
    // it straight into an empty hotbar slot.
    private final BooleanSettingEntry hotbarRefill = new BooleanSettingEntry(
        ProtectedText.fromInts(new int[]{0x56,0x78,0x78,0x67,0x63,0x49,0x10,0x7B,0x43,0x39,0x3D,0x21,0x26}), true)
        .setDescription(ProtectedText.fromInts(new int[]{0x4C,0x72,0x6A,0x6C,0x6E,0x57,0x43,0x09,0x52,0x37,0x31,0x6D,0x3E,0x2C,0x0C,0x14,0x03,0x47,0xF5,0xFB,0xB2,0xF2,0xEF,0xCC,0xC4,0x8F,0xCC,0xB2,0xAE,0xB1,0xA9,0xB3,0xDE,0x80,0x84,0x8C,0x8E,0x7E,0x30,0x70,0x69,0x4A,0x14,0x45,0x45,0x55,0x3D,0x23,0x6E,0x2E,0x08}));

    // "Slot" — Hotbar Refill fills this one hotbar slot (1-9) instead of taking
    // the first empty one. Appended after Hotbar Refill so the index-based legacy
    // config format keeps mapping the existing setting to its saved value.
    private final NumberSettingEntry refillSlot = new NumberSettingEntry(
        ProtectedText.fromInts(new int[]{0x4D,0x7B,0x63,0x71}), 1, 9, 1, 1)
        .setDescription(ProtectedText.fromInts(new int[]{0x56,0x78,0x78,0x67,0x63,0x49,0x10,0x7B,0x43,0x39,0x3D,0x21,0x26,0x63,0x17,0x1F,0x02,0x1E,0xBC,0xE7,0xF7,0xED,0xE9,0xD5,0xDA,0xDC,0x84,0xA9,0xB2,0xBA,0xBB,0xE1,0x8D,0x9B,0x83,0x91}))
        .setVisible(() -> hotbarRefill.getValue());

    public HoverShiftFeature() {
        super(
            ProtectedText.fromInts(new int[]{0x56,0x78,0x7A,0x60,0x70,0x1B,0x64,0x46,0x52,0x3A,0x39}),
            ProtectedText.fromInts(new int[]{0x53,0x78,0x7A,0x60,0x71,0x1B,0x51,0x09,0x4E,0x30,0x22,0x28,0x38,0x26,0x1C,0x51,0x1A,0x08,0xE8,0xF0,0xFF,0xAB,0xE9,0xD7,0xC2,0xC0,0x84,0xA9,0xB2,0xB6,0xE8,0xA4,0x93,0x87,0x98,0x9C,0xC2,0x74,0x76,0x6F,0x6E,0x5E,0x5A,0x49,0x0A,0x4C,0x2A,0x71,0x28,0x2E,0x0E,0x06,0x06,0x4B,0x05,0xF4,0xE6,0xFB,0xFD,0x9D,0xD2,0xDC,0xDC,0xC3,0xBF,0xA5,0xEC,0xB6,0xAE,0x94,0x84,0xC7}),
            -1,
            FeatureCategory.AUTO
        );
        addSettings(hotbarRefill, refillSlot);
    }

    @Override
    public void onEnable() {
        cooldownTicks = 0;
        eventBus.add(TickListener.class, this);
        super.onEnable();
    }

    @Override
    public void onDisable() {
        eventBus.remove(TickListener.class, this);
        cooldownTicks = 0;
        super.onDisable();
    }

    @Override
    public void onTick() {
        if (cooldownTicks > 0) cooldownTicks--;
        if (mc.player == null || mc.interactionManager == null) return;
        if (!(mc.currentScreen instanceof HandledScreen<?> handledScreen)
            || mc.currentScreen instanceof CreativeInventoryScreen) return;

        ScreenHandler screenHandler = handledScreen.getScreenHandler();
        if (!screenHandler.getCursorStack().isEmpty()) return;

        Slot focusedSlot = InventoryUtils.hoveredSlot(handledScreen);
        if (focusedSlot == null || !focusedSlot.hasStack()
            || !focusedSlot.getStack().isOf(Items.TOTEM_OF_UNDYING)
            || cooldownTicks > 0) return;

        PlayerInventory inventory = mc.player.getInventory();
        boolean offhandEmpty = inventory.getStack(HoverShiftPolicy.OFFHAND_SWAP_BUTTON).isEmpty();

        // Offhand first. A hovered totem is always claimed for the offhand while
        // that slot is free — only the next hover (with the offhand already
        // armed) is allowed to refill the hotbar.
        if (offhandEmpty) {
            mc.interactionManager.clickSlot(
                screenHandler.syncId, focusedSlot.id, HoverShiftPolicy.OFFHAND_SWAP_BUTTON,
                SlotActionType.SWAP, mc.player);
            cooldownTicks = COOLDOWN_TICKS;
            return;
        }

        // Hotbar Refill — Auto Totem Refill's hover action, sharing its routine,
        // confined to the slot picked in the "Slot" setting instead of taking
        // over every empty hotbar slot one hover at a time.
        if (hotbarRefill.getValue()) {
            int hotbarSlot = refillSlot.getValueInt() - 1;
            if (hotbarSlot >= 0 && hotbarSlot < PlayerInventory.HOTBAR_SIZE
                && HoverTotemRefill.refillHoveredTotem(mc, handledScreen, hotbarSlot)) {
                cooldownTicks = COOLDOWN_TICKS;
            }
            return;
        }

        // Hotbar Refill off — the plain hover action: first empty hotbar slot.
        boolean[] hotbarEmpty = new boolean[PlayerInventory.HOTBAR_SIZE];
        for (int slot = 0; slot < hotbarEmpty.length; slot++) {
            hotbarEmpty[slot] = inventory.getStack(slot).isEmpty();
        }
        int swapButton = HoverShiftPolicy.chooseSwapButton(false, hotbarEmpty);
        if (swapButton < 0) return;

        mc.interactionManager.clickSlot(
            screenHandler.syncId, focusedSlot.id, swapButton,
            SlotActionType.SWAP, mc.player);
        cooldownTicks = COOLDOWN_TICKS;
    }
}
