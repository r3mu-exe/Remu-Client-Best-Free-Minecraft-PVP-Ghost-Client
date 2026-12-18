package dev.renderbridge.feature.misc;

import dev.renderbridge.compat.CompatFacade;
import dev.renderbridge.feature.Feature;
import dev.renderbridge.feature.FeatureCategory;
import dev.renderbridge.util.ProtectedText;

/**
 * FastGap — the gapple is already at the mouth the moment the bite starts.
 *
 * <p>Vanilla's {@code HeldItemRenderer.applyEatOrDrinkTransformation} builds the pose from the
 * bite progress: {@code h = 1 - g^27} ramps the translate plus the three rotations in, which
 * is the smooth lift up to the mouth, and from about 20% of the bite onwards a small up-down
 * chew bob is added on top. This module replaces that ramp with one lasting about a fifteenth
 * of a second, so the item is at the mouth as the bite starts instead of rising into place
 * over half a second — while the chew and the bite still play exactly as vanilla does. Nothing
 * else about eating changes: the use action runs for the full duration, the sound, the
 * particles and the actual golden apple are untouched, and a dropped/interrupted eat still
 * plays out the same way.
 *
 * <p>Only the state flag is kept here — the mixin that applies the transform runs in the
 * loader jar every frame, so it reads {@link CompatFacade#quaffStill} instead of calling
 * back into this class.
 */
public final class QuaffStillFeature extends Feature {
    public QuaffStillFeature() {
        super(
            // "FastGap"
            ProtectedText.fromInts(new int[]{0x58, 0x76, 0x7F, 0x71, 0x45, 0x5A, 0x40}),
            // "The gapple sits at your mouth the moment you bite: the lift is skipped, the chew stays."
            ProtectedText.fromInts(new int[]{0x4A, 0x7F, 0x69, 0x25, 0x65, 0x5A, 0x40, 0x59, 0x4A, 0x3A, 0x74, 0x3E, 0x23, 0x37, 0x0B, 0x51, 0x0F, 0x13, 0xBC, 0xEC, 0xFD, 0xFE, 0xF2, 0x99, 0xDB, 0xC0, 0xD1, 0xA9, 0xB2, 0xF3, 0xBC, 0xA9, 0x9B, 0xD7, 0x81, 0x8A, 0x8F, 0x7E, 0x7E, 0x7D, 0x26, 0x46, 0x5B, 0x58, 0x0A, 0x41, 0x31, 0x25, 0x2B, 0x7D, 0x5C, 0x01, 0x1A, 0x0E, 0x40, 0xF5, 0xFF, 0xE9, 0xF0, 0x9D, 0xD3, 0xC0, 0x88, 0xD2, 0xB5, 0xBE, 0xBC, 0xB5, 0xA7, 0x9F, 0xDC, 0xC9, 0x92, 0x77, 0x71, 0x2D, 0x69, 0x6B, 0x5D, 0x46, 0x0E, 0x54, 0x28, 0x34, 0x2B, 0x38, 0x6E}),
            -1,
            FeatureCategory.WORLD
        );
    }

    @Override
    public void onEnable() {
        CompatFacade.quaffStill = true;
        super.onEnable();
    }

    @Override
    public void onDisable() {
        CompatFacade.quaffStill = false;
        super.onDisable();
    }
}
