package dev.renderbridge.feature.attack.quell.modules.impl.utility;

import dev.renderbridge.util.ProtectedText;

import dev.renderbridge.feature.attack.quell.config.NameRegistry;
import dev.renderbridge.feature.attack.quell.event.EventBus;
import dev.renderbridge.feature.attack.quell.event.Subscribe;
import dev.renderbridge.feature.attack.quell.event.lifecycle.ClientTickEvent;
import dev.renderbridge.feature.attack.quell.event.lifecycle.WorldTickContextEvent;
import dev.renderbridge.feature.attack.quell.modules.Module;
import dev.renderbridge.feature.attack.quell.settings.BooleanSetting;
import dev.renderbridge.feature.attack.quell.settings.ChoiceSetting;
import dev.renderbridge.feature.attack.quell.settings.IntSetting;
import dev.renderbridge.feature.attack.quell.utils.WeakRefSet;
import dev.renderbridge.feature.attack.quell.utils.inventory.InventoryActionScheduler;
import dev.renderbridge.feature.attack.quell.utils.inventory.TemporaryItemUse;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.Hand;

public class WardRelayModule extends Module {
    private static final CharSequence HEALTH_GROUP = ProtectedText.fromInts(new int[]{0x56,0x72,0x6d,0x69,0x76,0x53,0x10,0x7a,0x51,0x3e,0x24});
    private static final CharSequence restoreItemOption = ProtectedText.fromInts(new int[]{0x4e,0x65,0x69,0x73,0x6b,0x54,0x45,0x5a});
    private static final CharSequence restoreItemOption2 = ProtectedText.fromInts(new int[]{0x4d,0x7f,0x65,0x60,0x6e,0x5f});
    private static final int OFFHAND_SLOT = 40;
    private static final Item TOTEM = Items.TOTEM_OF_UNDYING;
    private final BooleanSetting healthSwap = new BooleanSetting(ProtectedText.fromInts(new int[]{0x56,0x72,0x6d,0x69,0x76,0x53,0x10,0x7a,0x51,0x3e,0x24}), false);
    private final IntSetting equipBelow = new IntSetting(ProtectedText.fromInts(new int[]{0x5b,0x66,0x79,0x6c,0x72,0x1b,0x72,0x4c,0x4a,0x30,0x23}), 8, 1, 19);
    private final IntSetting restoreAbove = new IntSetting(ProtectedText.fromInts(new int[]{0x4c,0x72,0x7f,0x71,0x6d,0x49,0x55,0x9,0x67,0x3d,0x3b,0x3b,0x2f}), 12, 1, 20);
    private final ChoiceSetting restoreItem = new ChoiceSetting(ProtectedText.fromInts(new int[]{0x4c,0x72,0x7f,0x71,0x6d,0x49,0x55,0x9,0x6f,0x2b,0x31,0x20}), restoreItemOption, new CharSequence[]{restoreItemOption, restoreItemOption2});
    private InventoryActionScheduler inventoryActions;
    private TemporaryItemUse temporaryItemUse;
    private Item replacedOffhandItem;
    private Item cachedDesiredItem;
    private long desiredItemTick;

    public WardRelayModule() {
        super(new dev.renderbridge.feature.attack.quell.modules.ModuleInfo(ProtectedText.fromInts(new int[]{0x5f,0x62,0x78,0x6a,0x22,0x6f,0x5f,0x5d,0x43,0x32}), ProtectedText.fromInts(new int[]{0x5f,0x62,0x78,0x6a,0x6f,0x5a,0x44,0x40,0x45,0x3e,0x38,0x21,0x33,0x63,0x1d,0x0,0x1b,0xe,0xec,0xe6,0xb2,0xea,0xa0,0xcd,0xd9,0xdb,0xc1,0xb0,0xfa,0xba,0xa6,0xe1,0x87,0x98,0x99,0x97,0xc2,0x74,0x76,0x6f,0x6e,0x5e,0x5a,0x49}), dev.renderbridge.feature.attack.quell.modules.ModuleCategory.COMBAT));
        setCategory(dev.renderbridge.feature.FeatureCategory.AUTO);
        settings.addAll(java.util.List.of(healthSwap, equipBelow, restoreAbove, restoreItem));
        postInitialize();
        finishSettings();
    }

    @Override
    public void postInitialize() {
        inventoryActions = new InventoryActionScheduler(ProtectedText.fromInts(new int[]{0x53,0x78,0x68,0x60}), this::getTransferItem, this::getDestinationSlot, this::canRunInventoryAction, () -> true, true).withSlotPredicate(this::isSourceSlotAllowed).onTransfer(this::onInventoryTransfer);
        temporaryItemUse = new TemporaryItemUse(this, this::isSwapStillNeeded, this::onHandSwap);
        desiredItemTick = -1L;
        equipBelow.setVisibilityPredicate(ignored -> healthSwap.getValue());
        restoreAbove.setVisibilityPredicate(ignored -> healthSwap.getValue());
        restoreItem.setVisibilityPredicate(ignored -> healthSwap.getValue());
        healthSwap.description(ProtectedText.fromInts(new int[]{0x56,0x78,0x60,0x61,0x22,0x5a,0x10,0x5d,0x49,0x2b,0x31,0x20,0x6a,0x2c,0x16,0x1d,0x17,0x47,0xeb,0xfd,0xfb,0xe7,0xe5,0x99,0xcf,0xc0,0xd1,0xaf,0xfa,0xbb,0xad,0xa0,0x92,0x83,0x84,0xc5,0x8b,0x68,0x30,0x65,0x69,0x48,0x14,0x4c,0x44,0x47,0x78,0x21,0x3b,0x33,0x5c,0xc,0x1d,0x1e,0x12,0xb9,0xf9,0xe9,0xe2,0xd5,0xdb,0xdd,0xcc,0x81,0xb7,0xa3,0xa9,0xa8,0xe2,0x99,0x91,0x8a,0x8d,0x3f,0x7b,0x63,0x69,0x66,0x18,0x48,0x41,0x52,0x7c,0x3d,0x37,0x2a,0x2c}));
        equipBelow.description(ProtectedText.fromInts(new int[]{0x4d,0x60,0x6d,0x75,0x22,0x5a,0x10,0x5d,0x49,0x2b,0x31,0x20,0x6a,0x2a,0x16,0x5,0x1,0x47,0xe5,0xfa,0xe7,0xf9,0xa0,0xd6,0xd0,0xc9,0xcc,0xbc,0xb4,0xb7,0xe8,0xa0,0x8a,0xd7,0x83,0x97,0xc2,0x79,0x75,0x65,0x69,0x48,0x14,0x59,0x42,0x4a,0x2b,0x71,0x26,0x22,0x1d,0x19,0x6,0x3,0x4e,0xb9,0xd7,0xed,0xf7,0xd2,0xc8,0xc3,0xdc,0xc8,0xb1,0xb9,0xec,0xac,0xb1,0xdb,0x9e,0x86,0x92,0x3f,0x77,0x62,0x7f,0x6d,0x4c,0x54,0x4a}));
        restoreAbove.description(ProtectedText.fromInts(new int[]{0x4e,0x62,0x78,0x25,0x76,0x53,0x55,0x9,0x54,0x3a,0x27,0x39,0x25,0x31,0x1d,0x51,0x7,0x13,0xf9,0xf8,0xb2,0xe9,0xe1,0xda,0xdd,0x8f,0xcb,0xb3,0xb9,0xb6,0xe8,0xb8,0x91,0x82,0x9e,0xc5,0x8a,0x7e,0x71,0x65,0x72,0x57,0x14,0x44,0x59,0x3,0x39,0x33,0x21,0x31,0x19,0x55,0x6,0x3,0x9,0xea,0xb8,0xaf,0xc6,0xd8,0xce,0xc4,0xcd,0xc4,0xb0,0xf7,0xb8,0xad,0xa7,0xdb,0x84,0x9e,0x89,0x3f,0x62,0x6c,0x66,0x76,0x5d,0x42,0xe,0x53,0x34,0x30,0x72,0x24,0x26,0x1f,0x1e,0xe,0xa,0xf9,0xba,0xfa,0xfb,0xa1,0xd2,0xd2,0xca,0xd1,0x82,0xba,0xbc,0xa6,0xa8,0x9a}));
        restoreItem.description(ProtectedText.fromInts(new int[]{0x4e,0x65,0x69,0x73,0x6b,0x54,0x45,0x5a,0x6,0x2f,0x21,0x39,0x39,0x63,0x1a,0x10,0xd,0xc,0xbc,0xe2,0xfa,0xea,0xf4,0xdc,0xc0,0xca,0xd6,0xfd,0xae,0xbb,0xad,0xe1,0x8a,0x98,0x98,0x80,0x8f,0x3b,0x62,0x6c,0x76,0x53,0x55,0x4e,0x4f,0x47,0x74,0x71,0x1d,0x2f,0x15,0x10,0x1e,0xf,0x40,0xf8,0xfa,0xf8,0xe5,0xc4,0xc9,0x93,0xd8,0xd4,0xaa,0xa4,0xec,0xa4,0xe2,0x88,0x98,0x80,0x83,0x73,0x70,0x2d,0x68,0x62,0x5b,0x5a}));
        if (!settings.contains(inventoryActions.getSettings().get(0))) {
            settings.addAll(0, inventoryActions.getSettings());
        }
    }

    @Override
    public void onEnable() {
        resetState();
        inventoryActions.reset();
        EventBus.subscribe(inventoryActions);
        EventBus.subscribe(temporaryItemUse);
        super.onEnable();
    }

    @Override
    public void onDisable() {
        EventBus.unsubscribe(inventoryActions);
        EventBus.unsubscribe(temporaryItemUse);
        inventoryActions.reset();
        temporaryItemUse.cancelAndRestore();
        resetState();
        super.onDisable();
    }

    
    public boolean shouldAllowTotemRemoval() {
        return temporaryItemUse.isSwapKeyActive();
    }

    @Subscribe
    private void onWorldContext(WorldTickContextEvent event) {
        resetState();
    }

    @Subscribe
    private void onTick(ClientTickEvent event) {
        if (isOutsideWorld() || client.interactionManager == null) return;
        if (client.player.isDead()) {
            resetState();
            return;
        }
        if (!healthSwap.getValue() || temporaryItemUse.isBusy()) return;
        if (WeakRefSet.hasOwners() || inventoryActions.isActive()) return;
        Item desired = getDesiredOffhandItem();
        if (desired == null) return;
        int slot = findSwapSlot(desired);
        if (slot != -1) temporaryItemUse.beginSwap(slot, desired);
    }

    private boolean canRunInventoryAction() {
        return !temporaryItemUse.isBusy() && !WeakRefSet.hasOwners();
    }

    private int getDestinationSlot() {
        if (temporaryItemUse.isBusy()) return -1;
        Item desired = getDesiredOffhandItem();
        if (desired != null) return shouldUseInventory(desired) ? OFFHAND_SLOT : -1;
        return -1;
    }

    private boolean shouldUseInventory(Item item) {
        return inventoryActions.isActive() || findSwapSlot(item) == -1;
    }

    private Item getTransferItem() {
        if (isOutsideWorld()) return TOTEM;
        Item desired = getDesiredOffhandItem();
        return desired != null ? desired : TOTEM;
    }

    private boolean isSourceSlotAllowed(int slot) {
        if (!healthSwap.getValue() || getTransferItem() != TOTEM) return true;
        return slot != selectedSlot();
    }

    private Item getDesiredOffhandItem() {
        if (desiredItemTick == client.player.age) return cachedDesiredItem;
        desiredItemTick = client.player.age;
        cachedDesiredItem = chooseOffhandItem();
        return cachedDesiredItem;
    }

    private void onHandSwap(Item item) {
        desiredItemTick = -1L;
        announceTransfer(item);
    }

    private void onInventoryTransfer(int slot, Item item) {
        if (slot == OFFHAND_SLOT && healthSwap.getValue()) announceTransfer(item);
    }

    private void announceTransfer(Item item) {
        if (item == TOTEM) {
            NameRegistry.postNotification(this, ProtectedText.fromInts(new int[]{0x4d,0x60,0x6d,0x75,0x72,0x5e,0x54,0x9,0x47,0x7f,0x20,0x22,0x3e,0x26,0x15,0x51,0x7,0x9,0xe8,0xfa,0xb2,0xf2,0xef,0xcc,0xc4,0x8f,0xcb,0xbb,0xbc,0xbb,0xa9,0xaf,0x9a}));
            return;
        }
        String name = new ItemStack(item).getName().getString();
        NameRegistry.postNotification(this, dev.renderbridge.util.CharSequences.concat(ProtectedText.fromInts(new int[]{0x4e,0x62,0x78,0x25,0x7b,0x54,0x45,0x5b,0x6}), name, ProtectedText.fromInts(new int[]{0x3e,0x75,0x6d,0x66,0x69})));
    }

    private Item chooseOffhandItem() {
        ItemStack offhand = client.player.getOffHandStack();
        if (!healthSwap.getValue()) return offhand.isOf(TOTEM) ? null : TOTEM;
        if (shouldEquipForHealth()) return chooseEmergencyTotem(offhand);
        if (shouldRestoreForHealth() && replacedOffhandItem != null && offhand.isOf(replacedOffhandItem)) {
            replacedOffhandItem = null;
        }
        Item restore = chooseRestoreItem(offhand);
        if (restore != null) return restore;
        return shouldFillOffhand(offhand) && hasUnselectedTotem() ? TOTEM : null;
    }

    private Item chooseEmergencyTotem(ItemStack offhand) {
        if (offhand.isOf(TOTEM) || !hasUnselectedTotem()) return null;
        if (!offhand.isEmpty()) replacedOffhandItem = offhand.getItem();
        return TOTEM;
    }

    private Item chooseRestoreItem(ItemStack offhand) {
        if (!shouldRestoreForHealth()) return null;
        if (!offhand.isEmpty() && !offhand.isOf(TOTEM)) return null;
        Item item = restoreItem.isSelected(restoreItemOption2) ? Items.SHIELD : replacedOffhandItem;
        if (item == null || !containsItem(item)) return null;
        return item;
    }

    private boolean shouldFillOffhand(ItemStack offhand) {
        if (offhand.isOf(TOTEM)) return false;
        return shouldEquipForHealth() || offhand.isEmpty() && chooseRestoreItem(offhand) == null;
    }

    private boolean isSwapStillNeeded(Item desired) {
        if (!healthSwap.getValue() || WeakRefSet.hasOwners()) return false;
        ItemStack offhand = client.player.getOffHandStack();
        if (desired == TOTEM) return shouldFillOffhand(offhand);
        return chooseRestoreItem(offhand) == desired;
    }

    private int findSwapSlot(Item item) {
        if (!healthSwap.getValue() || client.currentScreen != null) return -1;
        if (isUsingMainHand()) return -1;
        if (item != TOTEM && client.player.getMainHandStack().isOf(item)) return selectedSlot();
        for (int slot = 0; slot < 9; ++slot) {
            if (slot == selectedSlot()) continue;
            if (client.player.getInventory().getStack(slot).isOf(item)) return slot;
        }
        return -1;
    }

    private boolean shouldEquipForHealth() {
        return client.player.getHealth() <= equipBelow.getValue();
    }

    private boolean shouldRestoreForHealth() {
        return client.player.getHealth() > Math.max(restoreAbove.getValue(), equipBelow.getValue());
    }

    private boolean hasUnselectedTotem() {
        for (int slot = 0; slot < 36; ++slot) {
            if (slot == selectedSlot()) continue;
            if (client.player.getInventory().getStack(slot).isOf(TOTEM)) return true;
        }
        return false;
    }

    private boolean containsItem(Item item) {
        for (int slot = 0; slot < 36; ++slot) {
            if (client.player.getInventory().getStack(slot).isOf(item)) return true;
        }
        return false;
    }

    private boolean isUsingMainHand() {
        return client.player.isUsingItem() && client.player.getActiveHand() == Hand.MAIN_HAND;
    }

    private int selectedSlot() {
        return client.player.getInventory().getSelectedSlot();
    }

    private void resetState() {
        temporaryItemUse.reset();
        replacedOffhandItem = null;
        cachedDesiredItem = null;
        desiredItemTick = -1L;
    }

    
}
