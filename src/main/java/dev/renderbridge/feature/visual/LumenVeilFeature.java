package dev.renderbridge.feature.visual;

import dev.renderbridge.compat.CompatFacade;
import dev.renderbridge.feature.Feature;
import dev.renderbridge.feature.FeatureCategory;
import dev.renderbridge.util.ProtectedText;

/**
 * No Overlay — the first-person screen stays clear.
 *
 * <p>Two passes put things *over* the world in first person, and this module drops both while
 * it is on (see {@code HeronMixin} and {@code HazeMixin}):
 *
 * <ol>
 *   <li>the {@code screenEffects} pass of {@code InGameOverlayRenderer.renderOverlays} — the
 *       fire covering the camera, the block texture when your head is inside a block, the
 *       underwater tint, and the floating item image that a totem pop drops into the middle
 *       of the screen ({@code GameRenderer.showFloatingItem} → {@code renderFloatingItem});</li>
 *   <li>{@code InGameHud.renderMiscOverlays} — the vignette, the camera overlay of a carved
 *       pumpkin or other equipped camera-overlay gear, the powder-snow outline, the portal
 *       swirl and the nausea wave.</li>
 * </ol>
 *
 * <p>Only the local player's own screen is touched: other players' totem pops are particles and
 * sound, both of which stay, and the HUD furniture (hearts, hotbar, chat, crosshair) is a
 * different pass and is left alone. The floating item's timer keeps counting down in
 * {@code GameRenderer.tick}, so nothing is left running or stuck while the module is on — the
 * image is simply never drawn, and it would be finished by the time the module is switched off
 * again.
 *
 * <p>Only the state flag is kept here — the mixins that apply this run in the loader jar every
 * frame, so they read {@link CompatFacade#screenVeil} instead of calling back into this class.
 */
public final class LumenVeilFeature extends Feature {
    public LumenVeilFeature() {
        super(
            // "No Overlay"
            ProtectedText.fromInts(new int[]{0x50,0x78,0x2C,0x4A,0x74,0x5E,0x42,0x45,0x47,0x26}),
            // "Keeps fire, water, wall, vignette and the totem pop off your screen in first person."
            ProtectedText.fromInts(new int[]{0x55,0x72,0x69,0x75,0x71,0x1B,0x56,0x40,0x54,0x3A,0x78,0x6D,0x3D,0x22,0x0C,0x14,0x1C,0x4B,0xBC,0xE2,0xF3,0xE7,0xEC,0x95,0x96,0xD9,0xCD,0xBA,0xB4,0xB6,0xBC,0xB5,0x9B,0xD7,0x8D,0x8B,0x86,0x3B,0x64,0x61,0x63,0x1F,0x40,0x42,0x5E,0x46,0x35,0x71,0x3E,0x28,0x0C,0x55,0x1D,0x0D,0x06,0xB9,0xEF,0xE0,0xF1,0xCF,0x9A,0xC0,0xCB,0xD3,0xBB,0xB2,0xA2,0xE5,0xAB,0x95,0xD0,0x8F,0x8F,0x6D,0x67,0x79,0x2A,0x73,0x5D,0x43,0x5D,0x48,0x32,0x7B}),
            -1,
            FeatureCategory.VISUAL
        );
    }

    @Override
    public void onEnable() {
        CompatFacade.screenVeil = true;
        super.onEnable();
    }

    @Override
    public void onDisable() {
        CompatFacade.screenVeil = false;
        super.onDisable();
    }
}
