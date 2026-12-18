package dev.renderbridge.feature.visual;

import dev.renderbridge.feature.Feature;
import dev.renderbridge.feature.FeatureCategory;
import dev.renderbridge.util.ProtectedText;

/**
 * Retired hit-effect module — its behaviour now lives in {@link ImpactEffectFeature},
 * together with the shockwave, so the client shows one hit-effect module instead of two.
 *
 * <p>The class is deliberately kept in the registry: configs address modules by their
 * position in the module list (the legacy format outright, the current one by class
 * hash), so removing the entry would shift every later module's saved values onto its
 * neighbour. It is {@link #setHidden(boolean) hidden} from the GUI / arraylist /
 * keybinds and its enable paths are no-ops, so it can never run or be seen.
 */
public final class ImpactEffectRenderer extends Feature {

    public ImpactEffectRenderer() {
        super(
                ProtectedText.fromInts(new int[]{0x56,0x7E,0x78,0x40,0x64,0x5D,0x55,0x4A,0x52,0x2C}),
                ProtectedText.fromInts(new int[]{0x56,0x7E,0x78,0x25,0x6F,0x5A,0x42,0x42,0x43,0x2D,0x27,0x6D,0x2B,0x2D,0x1C,0x51,0x0A,0x06,0xF1,0xF4,0xF5,0xEE,0xA0,0xD7,0xC3,0xC2,0xC6,0xB8,0xA8,0xA0}),
                -1,
                FeatureCategory.VISUAL
        );
        setHidden(true);
    }

    @Override
    public void toggle() {
        // Retired: nothing to toggle, and the module must never end up enabled.
    }

    @Override
    public void setEnabled(boolean enabled) {
        // Retired: enable calls from configs or keybinds are ignored.
    }

    @Override
    public void setEnabledStatus(boolean enabled) {
        // Retired: enable calls from configs or keybinds are ignored.
    }
}
