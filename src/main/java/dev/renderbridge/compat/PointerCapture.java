package dev.renderbridge.compat;

import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.network.ClientPlayerInteractionManager;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.screen.slot.SlotActionType;

/** Scoped to a single screen on the client thread. */
public final class PointerCapture {
    private static Screen owner;
    private static int permittedSlot = -1;
    private static int permittedSyncId;

    private PointerCapture() {}

    public static void take(Screen screen) {
        owner = screen;
    }

    public static void release(Screen screen) {
        if (owner == screen) {
            owner = null;
            permittedSlot = -1;
        }
    }

    public static boolean owns(Screen screen) {
        return screen != null && screen == owner;
    }

    public static void clickOwnedSlot(Screen screen, ClientPlayerInteractionManager interaction,
                                      PlayerEntity player, int slot) {
        if (!owns(screen) || slot < 0) return;
        permittedSyncId = player.currentScreenHandler.syncId;
        permittedSlot = slot;
        try {
            interaction.clickSlot(permittedSyncId, slot, 0, SlotActionType.PICKUP, player);
        } finally {
            permittedSlot = -1;
        }
    }

    public static boolean allowSlotClick(Screen screen, int syncId, int slot, int button, SlotActionType action) {
        if (!owns(screen)) return true;
        if (permittedSlot < 0 || slot != permittedSlot || syncId != permittedSyncId
                || button != 0 || action != SlotActionType.PICKUP) return false;
        permittedSlot = -1;
        return true;
    }
}
