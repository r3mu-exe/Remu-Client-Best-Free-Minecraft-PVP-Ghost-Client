package dev.renderbridge.feature.visual;

import dev.renderbridge.compat.CompatFacade;
import dev.renderbridge.feature.Feature;
import dev.renderbridge.feature.FeatureCategory;
import dev.renderbridge.util.ProtectedText;

/**
 * Fullbright — night, caves and the darkness effect stop being dark.
 *
 * <p>In 1.21.11 the lightmap colour is built on the GPU: {@code LightmapTextureManager.update}
 * uploads a small uniform block (gamma, ambient, sky/block factors, night vision, darkness
 * scale) and {@code lightmap.fsh} turns that into the per-texel colour terrain, entities and
 * the held item sample. Fullbright pushes two of those uniforms (see
 * {@code JuniperMixin}): the night-vision strength, whose normalisation step
 * makes the brightest channel of every texel exactly 1.0 — the same maths the vanilla effect
 * uses, so caves and night end up genuinely white rather than merely less dark — and the
 * brightness factor fed by the gamma option, which additionally cancels the darkness scale
 * so the Warden's Darkness effect cannot dim the picture again.
 *
 * <p>Nothing is written to {@code options.txt}: the option object keeps the user's own gamma,
 * only the value the lightmap reads is overridden.
 */
public final class LumenSightFeature extends Feature {
    public LumenSightFeature() {
        super(
            // "Fullbright"
            ProtectedText.fromInts(new int[]{0x58, 0x62, 0x60, 0x69, 0x60, 0x49, 0x59, 0x4E, 0x4E, 0x2B}),
            // "Lights up night, caves and the darkness effect so nothing is ever hidden."
            ProtectedText.fromInts(new int[]{0x52, 0x7E, 0x6B, 0x6D, 0x76, 0x48, 0x10, 0x5C, 0x56, 0x7F, 0x3A, 0x24, 0x2D, 0x2B, 0x0C, 0x5D, 0x4E, 0x04, 0xFD, 0xE3, 0xF7, 0xF8, 0xA0, 0xD8, 0xD8, 0xCB, 0x84, 0xA9, 0xB2, 0xB6, 0xE8, 0xA5, 0x9F, 0x85, 0x87, 0x8B, 0x87, 0x68, 0x63, 0x29, 0x63, 0x59, 0x52, 0x48, 0x49, 0x57, 0x78, 0x22, 0x21, 0x67, 0x12, 0x1A, 0x06, 0x03, 0x09, 0xF7, 0xF1, 0xAF, 0xED, 0xCE, 0x9A, 0xD6, 0xDE, 0xC4, 0xAC, 0xF7, 0xA4, 0xAC, 0xA6, 0x9F, 0x95, 0x87, 0xC8}),
            -1,
            FeatureCategory.VISUAL
        );
    }

    @Override
    public void onEnable() {
        CompatFacade.sightBoost = true;
        super.onEnable();
    }

    @Override
    public void onDisable() {
        CompatFacade.sightBoost = false;
        super.onDisable();
    }
}
