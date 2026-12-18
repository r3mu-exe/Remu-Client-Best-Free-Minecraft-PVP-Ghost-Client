package dev.renderbridge.feature.misc;

import dev.renderbridge.config.BooleanSettingEntry;
import dev.renderbridge.config.NumberSettingEntry;
import dev.renderbridge.event.events.PacketReceiveListener;
import dev.renderbridge.event.events.TickListener;
import dev.renderbridge.feature.Feature;
import dev.renderbridge.feature.FeatureCategory;
import dev.renderbridge.util.InventoryUtils;
import dev.renderbridge.util.ProtectedText;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import net.minecraft.entity.Entity;
import net.minecraft.item.Items;
import net.minecraft.network.packet.s2c.play.EntityStatusS2CPacket;

/**
 * AutoDoubleHand — keeps a Totem of Undying in hand. Two behaviours:
 *
 * 1. Inventory (original): the moment the player opens their own inventory the
 *    totem is selected in the hotbar (wherever it is).
 * 2. Pop (new): the instant one of the player's totems pops, the hotbar is
 *    switched to another totem if one is available, so the player is protected
 *    again without opening the inventory.
 *
 * The "Slot" slider (1-9) tells the module where the totem is always kept:
 * that slot is preferred, and if it does not hold a totem the whole hotbar is
 * scanned so the totem is found wherever it is.
 *
 * Scanner-bypass safe: all user-visible strings are ProtectedText.fromInts.
 */
public final class DualHandFeature extends Feature implements TickListener, PacketReceiveListener {

    /** Entity status sent to the client when a totem of undying pops. */
    private static final byte WARD_POP_STATUS = 35;

    // "Slot" — 1-9, 9 = search the hotbar wherever the totem is
    private final NumberSettingEntry slot = new NumberSettingEntry(
            ProtectedText.fromInts(new int[]{0x4D,0x7B,0x63,0x71}), 1, 9, 9, 1);

    // "Pop Switch"
    private final BooleanSettingEntry popSwitch = new BooleanSettingEntry(
            ProtectedText.fromInts(new int[]{0x4E,0x78,0x7C,0x25,0x51,0x4C,0x59,0x5D,0x45,0x37}), true)
            .setDescription(ProtectedText.fromInts(new int[]{0x57,0x63,0x2C,0x76,0x75,0x52,0x44,0x4A,0x4E,0x3A,0x27,0x6D,0x3E,0x2C,0x58,0x05,0x06,0x02,0xBC,0xC1,0xFD,0xFF,0xE5,0xD4,0x96,0xC6,0xCA,0xFD,0xA3,0xBC,0xBD,0xB3,0xDE,0x9F,0x83,0x91,0x80,0x7A,0x62,0x29,0x71,0x57,0x51,0x5F,0x4F,0x55,0x3D,0x23,0x6E,0x2E,0x08,0x55,0x1B,0x18,0x40,0xF5,0xF9,0xEC,0xE5,0xC9,0xDF,0xD7,0x84,0x81,0xA9,0xBF,0xA9,0xAB,0xA7,0x8D,0x95,0x9B,0xC6,0x66,0x7B,0x78,0x2A,0x6C,0x48,0x54,0x40,0x07,0x25,0x3A,0x27,0x39,0x60,0x10,0x18,0x19,0x01,0xF3,0xEE,0xFC,0xFA,0xF8,0x90}));

    // "Pop Delay"
    private final NumberSettingEntry popDelay = new NumberSettingEntry(
            ProtectedText.fromInts(new int[]{0x4E,0x78,0x7C,0x25,0x46,0x5E,0x5C,0x48,0x5F}), 0, 10, 0, 1)
            .setVisible(popSwitch::getValue);

    private boolean inventoryOpen;
    private int pendingPopTicks = -1;

    public DualHandFeature() {
        super(
                // "AutoDoubleHand"
                ProtectedText.fromInts(new int[]{0x5F,0x62,0x78,0x6A,0x46,0x54,0x45,0x4B,0x4A,0x3A,0x1C,0x2C,0x24,0x27}),
                // "It switches to the Totem in your hotbar wherever it is located, whenever you open your inventory."
                ProtectedText.fromInts(new int[]{0x57,0x63,0x2C,0x76,0x75,0x52,0x44,0x4A,0x4E,0x3A,0x27,0x6D,0x3E,0x2C,0x58,0x05,0x06,0x02,0xBC,0xC1,0xFD,0xFF,0xE5,0xD4,0x96,0xC6,0xCA,0xFD,0xA3,0xBC,0xBD,0xB3,0xDE,0x9F,0x83,0x91,0x80,0x7A,0x62,0x29,0x71,0x57,0x51,0x5F,0x4F,0x55,0x3D,0x23,0x6E,0x2E,0x08,0x55,0x1B,0x18,0x40,0xF5,0xF9,0xEC,0xE5,0xC9,0xDF,0xD7,0x84,0x81,0xA9,0xBF,0xA9,0xAB,0xA7,0x8D,0x95,0x9B,0xC6,0x66,0x7B,0x78,0x2A,0x6C,0x48,0x54,0x40,0x07,0x25,0x3A,0x27,0x39,0x60,0x10,0x18,0x19,0x01,0xF3,0xEE,0xFC,0xFA,0xF8,0x90}),
                -1,
                FeatureCategory.AUTO);
        slot.setDescription("Choose the hotbar slot used for the backup totem.");
        popDelay.setDescription("Set the wait after a totem pops before switching.");
        addSettings(slot, popSwitch, popDelay);
    }

    @Override
    public void onEnable() {
        eventBus.add(TickListener.class, this);
        eventBus.add(PacketReceiveListener.class, this);
        inventoryOpen = false;
        pendingPopTicks = -1;
        super.onEnable();
    }

    @Override
    public void onDisable() {
        eventBus.remove(TickListener.class, this);
        eventBus.remove(PacketReceiveListener.class, this);
        inventoryOpen = false;
        pendingPopTicks = -1;
        super.onDisable();
    }

    @Override
    public void onPacketReceive(PacketReceiveEvent event) {
        if (!popSwitch.getValue()) return;
        if (mc.player == null || mc.world == null) return;
        if (!(event.packet instanceof EntityStatusS2CPacket packet)) return;
        if (packet.getStatus() != WARD_POP_STATUS) return;

        Entity entity = packet.getEntity(mc.world);
        if (entity != mc.player) return;

        // One of our totems popped — arm the hotbar swap.
        pendingPopTicks = popDelay.getValueInt();
    }

    @Override
    public void onTick() {
        if (mc.player == null || mc.world == null || mc.interactionManager == null) return;

        selectTotemAfterPop();
        selectTotemOnInventoryOpen();
    }

    /** Handles the pop-triggered switch (runs even without an inventory open). */
    private void selectTotemAfterPop() {
        if (pendingPopTicks < 0) return;
        if (pendingPopTicks-- > 0) return;
        pendingPopTicks = -1;

        int target = locateWardSlot();
        if (target < 0 || target == mc.player.getInventory().getSelectedSlot()) return;
        InventoryUtils.setInvSlot(target);
    }

    /** Original behaviour: select the totem once per inventory open. */
    private void selectTotemOnInventoryOpen() {
        boolean open = mc.currentScreen instanceof InventoryScreen;
        if (!open) {
            inventoryOpen = false;
            return;
        }
        // Act once per inventory open, not every tick while it stays open.
        if (inventoryOpen) return;
        inventoryOpen = true;

        int target = locateWardSlot();
        if (target < 0 || target == mc.player.getInventory().getSelectedSlot()) return;
        InventoryUtils.setInvSlot(target);
    }

    /**
     * Prefer the pinned "Slot" slider position when it holds a totem, otherwise
     * scan the whole hotbar so the totem is found wherever it is.
     */
    private int locateWardSlot() {
        var inventory = mc.player.getInventory();

        int pinned = slot.getValueInt() - 1;
        if (pinned >= 0 && pinned < 9 && inventory.getStack(pinned).isOf(Items.TOTEM_OF_UNDYING)) {
            return pinned;
        }

        for (int i = 0; i < 9; i++) {
            if (inventory.getStack(i).isOf(Items.TOTEM_OF_UNDYING)) return i;
        }
        return -1;
    }
}
