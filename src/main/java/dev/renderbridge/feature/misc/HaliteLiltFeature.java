package dev.renderbridge.feature.misc;

import dev.renderbridge.compat.CompatFacade;
import dev.renderbridge.config.NumberSettingEntry;
import dev.renderbridge.event.events.TickListener;
import dev.renderbridge.feature.Feature;
import dev.renderbridge.feature.FeatureCategory;
import dev.renderbridge.util.ProtectedText;

/**
 * Fast Break — a 1:1 port of Releon's {@code FastBreak} into this client's Misc tab.
 *
 * <p>The whole module is {@link #multiplier}: the source does not speed anything up itself, it adds
 * the <b>extra progress</b> one {@code Multiplier} worth of breaking would have produced to the
 * client's own break meter, at the head of the two calls that drive it. Minecraft breaks the block
 * when that meter reaches 1.0, so {@code 1.5x} means the meter fills a third faster and the server
 * is told the block is finished that much earlier.
 *
 * <p>The two hooks have to be inside {@code ClientPlayerInteractionManager} — the meter is a
 * private float and the per-tick delay a private int, and there is no public API for either — so
 * they live in the loader jar, one {@code @Inject} per call, exactly where the source puts its two
 * {@code @SubscribeEvent} handlers. This class owns the number and publishes it the way every other
 * module/mixin pair in this client does ({@code CompatFacade}); the loader side reads it, adds the
 * extra progress and zeroes the delay. See {@code mixin/BasaltMixin}.
 *
 * <p>Nothing else is a setting, and nothing else is touched: no packet is sent, no rotation is
 * written, no slot moves. With the multiplier at its floor (1.0) or the module off, the published
 * value is {@link CompatFacade#PACE_NEUTRAL} and the hooks return immediately — the vanilla
 * sequence, exactly as it is without the module.
 */
public final class HaliteLiltFeature extends Feature implements TickListener {

    /** The source's own range and step: 1.0-3.0 in 0.05s, 1.5 out of the box. */
    public static final double MIN_MULTIPLIER = 1.0D;
    public static final double MAX_MULTIPLIER = 3.0D;
    public static final double DEFAULT_MULTIPLIER = 1.5D;
    public static final double MULTIPLIER_STEP = 0.05D;

    private final NumberSettingEntry multiplier = new NumberSettingEntry(
        ProtectedText.fromInts(new int[]{0x53, 0x62, 0x60, 0x71, 0x6B, 0x4B, 0x5C, 0x40, 0x43, 0x2D}),
        MIN_MULTIPLIER, MAX_MULTIPLIER, DEFAULT_MULTIPLIER, MULTIPLIER_STEP);

    public HaliteLiltFeature() {
        super(
            ProtectedText.fromInts(new int[]{0x58, 0x76, 0x7F, 0x71, 0x22, 0x79, 0x42, 0x4C, 0x47, 0x34}),
            ProtectedText.fromInts(new int[]{0x4D, 0x67, 0x69, 0x60, 0x66, 0x48, 0x10, 0x5C, 0x56, 0x7F, 0x36,
                0x21, 0x25, 0x20, 0x13, 0x51, 0x0C, 0x15, 0xF9, 0xF4, 0xF9, 0xE2, 0xEE, 0xDE, 0x98}),
            -1,
            FeatureCategory.WORLD
        );
        multiplier.setDescription("Set how quickly block-breaking progress fills.");
        addSettings(multiplier);
    }

    @Override
    public void onEnable() {
        eventBus.add(TickListener.class, this);
        publish();
        super.onEnable();
    }

    @Override
    public void onDisable() {
        eventBus.remove(TickListener.class, this);
        CompatFacade.strataTempo = CompatFacade.PACE_NEUTRAL;
        super.onDisable();
    }

    /**
     * Publishes the multiplier once a tick. The slider is read on every tick rather than only when
     * it moves, so the value the hooks act on is never a stale one — and a config load that enables
     * the module before its rows are applied cannot leave the hooks on the old number.
     */
    @Override
    public void onTick() {
        publish();
    }

    private void publish() {
        CompatFacade.strataTempo = multiplier.getValueFloat();
    }

    /** The published multiplier, for the pinning test. */
    public double multiplier() {
        return multiplier.getValue();
    }
}
