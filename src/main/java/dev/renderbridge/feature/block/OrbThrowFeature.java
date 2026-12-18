package dev.renderbridge.feature.block;

import com.lambyvals.lumenflare.ItemUseBridge;
import dev.renderbridge.config.BooleanSettingEntry;
import dev.renderbridge.config.KeybindSettingEntry;
import dev.renderbridge.config.ModeSettingEntry;
import dev.renderbridge.event.events.TickListener;
import dev.renderbridge.feature.Feature;
import dev.renderbridge.feature.FeatureCategory;
import dev.renderbridge.util.InventoryUtils;
import dev.renderbridge.util.KeyUtils;
import dev.renderbridge.util.ProtectedText;
import dev.renderbridge.util.SlotRestoreHold;
import net.minecraft.item.Items;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import org.lwjgl.glfw.GLFW;

/** Throws one ender pearl for each activation-key press. */
public final class OrbThrowFeature extends Feature implements TickListener {
    private enum SwapStyle { Silent, Legit }

    private final KeybindSettingEntry activateKey = new KeybindSettingEntry(
        ProtectedText.fromInts(new int[]{0x5F,0x74,0x78,0x6C,0x74,0x5A,0x44,0x4C,0x06,0x14,0x31,0x34}),
        GLFW.GLFW_KEY_UNKNOWN,
        false
    );
    private final BooleanSettingEntry osClickSim = new BooleanSettingEntry(
        ProtectedText.fromInts(new int[]{0x51,0x44,0x2C,0x46,0x6E,0x52,0x53,0x42,0x06,0x0C,0x3D,0x20}), true);
    private final ModeSettingEntry<SwapStyle> swapStyle = new ModeSettingEntry<>(
        ProtectedText.fromInts(new int[]{0x4D,0x60,0x6D,0x75,0x22,0x76,0x5F,0x4D,0x43}),
        SwapStyle.Silent, SwapStyle.class)
        .setDescription(ProtectedText.fromInts(new int[]{0x5D,0x7F,0x63,0x6A,0x71,0x5E,0x10,0x5E,0x4E,0x3A,0x20,0x25,0x2F,0x31,0x58,0x05,0x06,0x02,0xBC,0xE5,0xF7,0xEA,0xF2,0xD5,0x96,0xDC,0xD3,0xBC,0xAA,0xF3,0xA1,0xB2,0xDE,0x81,0x85,0x96,0x8B,0x79,0x7C,0x6C,0x26,0x56,0x5A,0x0D,0x5E,0x4B,0x3D,0x71,0x26,0x28,0x08,0x17,0x13,0x19,0x4E}));
    private final ItemUseBridge rightClicks = new ItemUseBridge("input-pulse-guard");
    private final SlotRestoreHold visibleRestore = new SlotRestoreHold();
    private boolean activationWasDown;

    public OrbThrowFeature() {
        super(
            ProtectedText.fromInts(new int[]{0x55,0x72,0x75,0x55,0x67,0x5A,0x42,0x45}),
            ProtectedText.fromInts(new int[]{0x4A,0x7F,0x7E,0x6A,0x75,0x48,0x10,0x48,0x48,0x7F,0x31,0x23,0x2E,0x26,0x0A,0x51,0x1E,0x02,0xFD,0xE7,0xFE,0xAB,0xEF,0xD7,0x96,0xDB,0xCC,0xB8,0xFA,0xB2,0xAB,0xB5,0x97,0x81,0x8D,0x91,0x8B,0x74,0x7E,0x29,0x64,0x56,0x5A,0x49}),
            -1,
            FeatureCategory.AUTO
        );
        activateKey.setDescription("Set the key used to throw an ender pearl.");
        addSettings(activateKey, osClickSim, swapStyle);
    }

    @Override
    public void onEnable() {
        activationWasDown = false;
        eventBus.add(TickListener.class, this);
        super.onEnable();
    }

    @Override
    public void onDisable() {
		visibleRestore.flushNow();
        eventBus.remove(TickListener.class, this);
        activationWasDown = false;
        super.onDisable();
    }

    @Override
    public void onTick() {
		visibleRestore.flush();
        if (!runtimeReady()) {
            activationWasDown = false;
            return;
        }

        boolean activationDown = activationDown();
        boolean activationPressed = activationDown && !activationWasDown;
        activationWasDown = activationDown;
        if (!activationPressed) return;

        int pearlSlot = findPearlSlot();
        if (pearlSlot < 0) return;

        int originalSlot = mc.player.getInventory().getSelectedSlot();
        boolean silent = swapStyle.getMode() == SwapStyle.Silent;
        try {
            if (originalSlot != pearlSlot) {
                if (silent) InventoryUtils.quietSwapTo(pearlSlot);
                else InventoryUtils.setInvSlot(pearlSlot);
            }
            if (osClickSim.getValue()) rightClicks.pulse(mc);
            ActionResult result = mc.interactionManager.interactItem(mc.player, Hand.MAIN_HAND);
            if (result.isAccepted()) mc.player.swingHand(Hand.MAIN_HAND);
        } finally {
            if (mc.player != null && originalSlot >= 0 && originalSlot < 9) {
                if (silent && originalSlot != pearlSlot) {
                    InventoryUtils.quietSwapBack();
				} else if (!silent && mc.player.getInventory().getSelectedSlot() != originalSlot) {
					visibleRestore.arm(originalSlot);
                }
            }
        }
    }

    private int findPearlSlot() {
        for (int slot = 0; slot < 9; slot++) {
            if (mc.player.getInventory().getStack(slot).isOf(Items.ENDER_PEARL)) return slot;
        }
        return -1;
    }

    private boolean activationDown() {
        int key = activateKey.getKey();
        if (key == GLFW.GLFW_KEY_UNKNOWN) return false;
        if (key == GLFW.GLFW_MOUSE_BUTTON_RIGHT && rightClicks.isPulseActive()) {
            return activationWasDown;
        }
        return KeyUtils.isActivationHeld(key);
    }

    private boolean runtimeReady() {
        return mc != null && mc.player != null && mc.world != null
            && mc.interactionManager != null && mc.currentScreen == null && mc.getWindow() != null;
    }
}
