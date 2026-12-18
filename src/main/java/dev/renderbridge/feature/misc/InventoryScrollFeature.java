package dev.renderbridge.feature.misc;

import dev.renderbridge.feature.FeatureCategory;
import dev.renderbridge.feature.Feature;
import dev.renderbridge.util.ProtectedText;

/**
 * InventoryScrollFeature — toggles MouseTweaks behavior on/off.
 * When enabled: LMB drag (shift-click items), LMB drag (merge items), RMB drag (distribute items).
 * Exact MouseTweaks behavior via HandledScreen mixin + CursorTweaksManager.
 */
public final class InventoryScrollFeature extends Feature {

    public InventoryScrollFeature() {
        super(
            ProtectedText.fromInts(new int[]{0x57,0x79,0x7A,0x60,0x6C,0x4F,0x5F,0x5B,0x5F,0x7F,0x07,0x21,0x23,0x27,0x1D,0x03}),
            ProtectedText.fromInts(new int[]{0x56,0x78,0x60,0x61,0x22,0x48,0x58,0x40,0x40,0x2B,0x74,0x66,0x6A,0x20,0x14,0x18,0x0D,0x0C,0xBC,0xE1,0xFD,0xAB,0xE4,0xCB,0xD7,0xC8,0x84,0xBC,0xB9,0xA1,0xA7,0xB2,0x8D,0xD7,0x85,0x91,0x87,0x76,0x63}),
            -1,
            FeatureCategory.WORLD
        );
    }

    @Override
    public void onEnable() {
        CursorTweaksManager.setEnabled(true);
        super.onEnable();
    }

    @Override
    public void onDisable() {
        CursorTweaksManager.setEnabled(false);
        super.onDisable();
    }
}
