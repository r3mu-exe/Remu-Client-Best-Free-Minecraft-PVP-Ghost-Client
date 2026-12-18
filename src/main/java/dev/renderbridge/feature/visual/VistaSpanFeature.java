package dev.renderbridge.feature.visual;

import dev.renderbridge.compat.CompatFacade;
import dev.renderbridge.config.NumberSettingEntry;
import dev.renderbridge.event.events.TickListener;
import dev.renderbridge.feature.Feature;
import dev.renderbridge.feature.FeatureCategory;
import dev.renderbridge.util.ProtectedText;

/**
 * Aspect Ratio — a 1:1 port of Releon's module of the same name: one row, and the world's projection
 * stretched to it, so a wider ratio shows more of the world to the sides.
 *
 * <p><b>What came over 1:1 is the arithmetic and the row.</b> The source's own {@code Ratio} row —
 * 1.5 by default, 1.0 to 2.0, in steps of a hundredth — is published as it stands, and the stretch it
 * asks for is the source's own: the field of view's horizontal scale is multiplied by the screen's
 * aspect over the ratio, which is the same figure as the source's
 * {@code currentAspect / targetAspect}. Both live on the loader's side of the client
 * ({@link CompatFacade#aspectRatioProjection}), because that is where the world's projection is
 * built and the only place it can be changed; this class owns the setting and nothing else.
 *
 * <p><b>The bridge is the house protocol.</b> A ratio is written while the module is on — once when it
 * is switched on and once a tick after, so a slider that is being dragged lands within a tick — and
 * {@link CompatFacade#ASPECT_NEUTRAL} is written back on the way out. Nothing on the reader's side ever
 * asks whether the module is enabled: a neutral ratio <i>is</i> \"off\", which is what keeps a client
 * that never touches this row identical to vanilla, byte for byte.
 *
 * <p>Releon resolves its ratio only for a live window with a positive height, and so does the reader:
 * a minimised window, a height of zero or a frame outside the world's own render path all fall
 * straight through to the matrix the game built.
 */
public final class VistaSpanFeature extends Feature implements TickListener {

    /** The one row the source has, its own name and help, from the source's own text. */
    private final NumberSettingEntry ratio = new NumberSettingEntry(
        ProtectedText.fromInts(new int[]{0x4C,0x76,0x78,0x6C,0x6D}), 1.0, 2.0, 1.5, 0.01)
        .setDescription(ProtectedText.fromInts(new int[]{0x4D,0x74,0x7E,0x60,0x67,0x55,0x10,0x48,0x55,
            0x2F,0x31,0x2E,0x3E,0x63,0x0A,0x10,0x1A,0x0E,0xF3,0xBB}));

    public VistaSpanFeature() {
        super(
            ProtectedText.fromInts(new int[]{0x5F,0x64,0x7C,0x60,0x61,0x4F,0x10,0x7B,0x47,0x2B,0x3D,0x22}),
            ProtectedText.fromInts(new int[]{0x5D,0x7F,0x6D,0x6B,0x65,0x5E,0x43,0x09,0x52,0x37,0x31,
                0x6D,0x3D,0x2C,0x0A,0x1D,0x0A,0x47,0xEC,0xE7,0xFD,0xE1,0xE5,0xDA,0xC2,0xC6,0xCB,0xB3,0xFA,
                0xB2,0xBB,0xB1,0x9B,0x94,0x98,0xC5,0x90,0x7A,0x64,0x60,0x69,0x11}),
            -1,
            FeatureCategory.VISUAL
        );
        addSettings(ratio);
    }

    /* ── The bridge ── */

    /**
     * The setting is written before anything else, so the very first frame after the module is switched
     * on is already drawn at the ratio the row holds.
     */
    @Override
    public void onEnable() {
        eventBus.add(TickListener.class, this);
        publishBridge();
        super.onEnable();
    }

    /** And the neutral set on the way out: nothing is left in the loader's hands. */
    @Override
    public void onDisable() {
        eventBus.remove(TickListener.class, this);
        CompatFacade.aspectRatio = CompatFacade.ASPECT_NEUTRAL;
        super.onDisable();
    }

    /**
     * One client tick: the ratio is published.
     *
     * <p>Once a tick is what the loader reads at frame rate, so a slider being dragged and a value
     * loaded from a config both reach the projection within a tick of being true. Nothing here touches
     * the world, the packets or the player's own view — it is a setting being handed to the side of the
     * client that can act on it.
     */
    @Override
    public void onTick() {
        publishBridge();
    }

    private void publishBridge() {
        CompatFacade.aspectRatio = (float) ratio.getValue();
    }
}
