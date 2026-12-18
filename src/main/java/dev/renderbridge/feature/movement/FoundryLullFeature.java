package dev.renderbridge.feature.movement;

import dev.renderbridge.config.ModeSettingEntry;
import dev.renderbridge.config.NumberSettingEntry;
import dev.renderbridge.event.events.PlayerTickListener;
import dev.renderbridge.feature.Feature;
import dev.renderbridge.feature.FeatureCategory;
import dev.renderbridge.util.MoveUtils;
import dev.renderbridge.util.ProtectedText;

/**
 * Fly — a 1:1 port of Releon's {@code Fly} into this client's Movement tab.
 *
 * <p>One tick, one velocity write: the horizontal vector is the player's own movement input turned
 * by the view ({@link MoveUtils#calculateDirection}) at {@code Horizontal}, the vertical is
 * {@code Vertical} up while jump is held and down while sneak is held, and both are zeroed the
 * moment no movement key is down — so the player hovers where they stand instead of drifting. The
 * write is the game's own {@code setVelocity}, so the movement, the packets and the server's view of
 * the player are all vanilla's; nothing else is touched (no packets, no rotation, no slot).
 *
 * <p>{@code Mode} is the source's own row. {@code Vanilla} flies anywhere, which is what a client
 * can do; {@code Dragon} is the source's "only while the game itself says you may fly" mode — it
 * stands down unless the player's abilities already have flight allowed <i>and</i> switched on, so
 * it is a creative/allow-flight server's own flight with this module's speed instead of the
 * vanilla one.
 *
 * <p>The velocity is written at the player tick, i.e. in the same tick the movement is solved from
 * it. The source writes it at the end of the client tick, which means its value is solved one tick
 * later; with the write happening every tick the two are the same motion, one tick apart.
 */
public final class FoundryLullFeature extends Feature implements PlayerTickListener {

    /** The source's own two modes, in its own order (the first is the default). */
    public enum Way {
        Vanilla,
        Dragon
    }

    private final ModeSettingEntry<Way> mode = new ModeSettingEntry<>(
        ProtectedText.fromInts(new int[]{0x53, 0x78, 0x68, 0x60}),
        Way.Vanilla,
        Way.class);

    private final NumberSettingEntry horizontal = new NumberSettingEntry(
        ProtectedText.fromInts(new int[]{0x56, 0x78, 0x7E, 0x6C, 0x78, 0x54, 0x5E, 0x5D, 0x47, 0x33}),
        0.1D, 5.0D, 1.0D, 0.1D);

    private final NumberSettingEntry vertical = new NumberSettingEntry(
        ProtectedText.fromInts(new int[]{0x48, 0x72, 0x7E, 0x71, 0x6B, 0x58, 0x51, 0x45}),
        0.1D, 3.0D, 0.6D, 0.1D);

    public FoundryLullFeature() {
        super(
            ProtectedText.fromInts(new int[]{0x58, 0x7B, 0x75}),
            ProtectedText.fromInts(new int[]{0x58, 0x7B, 0x65, 0x62, 0x6A, 0x4F, 0x10, 0x44, 0x49, 0x29, 0x31,
                0x20, 0x2F, 0x2D, 0x0C, 0x51, 0x03, 0x08, 0xF8, 0xE0, 0xFE, 0xEE, 0xAE}),
            -1,
            FeatureCategory.CONTROL
        );
        mode.setDescription("Choose how flight movement is applied.");
        horizontal.setDescription("Set horizontal flight speed.");
        vertical.setDescription("Set how fast the jump and sneak keys move you up and down in flight.");
        addSettings(mode, horizontal, vertical);
    }

    @Override
    public void onEnable() {
        eventBus.add(PlayerTickListener.class, this);
        super.onEnable();
    }

    @Override
    public void onDisable() {
        eventBus.remove(PlayerTickListener.class, this);
        super.onDisable();
    }

    @Override
    public void onPlayerTick() {
        if (mc.player == null || mc.options == null) {
            return;
        }
        if (mode.isMode(Way.Dragon)
                && (!mc.player.getAbilities().allowFlying || !mc.player.getAbilities().flying)) {
            return;
        }

        double[] direction = MoveUtils.calculateDirection(horizontal.getValue());
        double rise = riseFor(mc.options.jumpKey.isPressed(), mc.options.sneakKey.isPressed(), vertical.getValue());
        // No key down means no drift: the pair is zeroed, never left at its last value.
        if (!MoveUtils.hasPlayerMovement()) {
            direction[0] = 0.0D;
            direction[1] = 0.0D;
        }

        mc.player.setVelocity(direction[0], rise, direction[1]);
    }

    /**
     * The source's own vertical term: {@code Vertical} up while jump is held, the same value down
     * while sneak is held, and the two <b>cancel</b> - the source adds one and subtracts the other,
     * so a player holding both hovers instead of drifting up. Pure, so the pinning test can read
     * the arithmetic without a game window.
     *
     * @param jump     whether the jump key is down
     * @param sneak    whether the sneak key is down
     * @param vertical the {@code Vertical} row's value
     * @return the velocity's y, in blocks per tick
     */
    static double riseFor(boolean jump, boolean sneak, double vertical) {
        double rise = 0.0D;
        if (jump) {
            rise += vertical;
        }
        if (sneak) {
            rise -= vertical;
        }
        return rise;
    }
}
