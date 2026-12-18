package dev.renderbridge.feature.movement;

import dev.renderbridge.config.ModeSettingEntry;
import dev.renderbridge.event.events.PlayerTickListener;
import dev.renderbridge.feature.Feature;
import dev.renderbridge.feature.FeatureCategory;
import dev.renderbridge.util.MoveUtils;
import dev.renderbridge.util.ProtectedText;
import net.minecraft.block.Blocks;
import net.minecraft.util.math.BlockPos;

/**
 * No Web — a 1:1 port of Releon's {@code NoWeb} into this client's Movement tab.
 *
 * <p>Once a tick, and only while the player's own hitbox is inside a cobweb, the module hands the
 * game a velocity: {@link #WEB_SPEED} in the direction the player is holding, and {@code ±}
 * {@link #WEB_LIFT} on the vertical while jump or sneak is held (and nothing vertical otherwise).
 * The source calls both {@code push} and {@code setDeltaMovement} and this port keeps both calls in
 * the source's own order — the second is what the movement solve actually reads, and the first is
 * kept because it is what marks the entity's velocity dirty, exactly as it does there.
 *
 * <p>The cobweb test is the source's own: the player's box, shrunk by a millimetre so the faces of
 * the blocks they are merely standing against do not count, scanned for a cobweb block. That is a
 * stricter test than the usual "the block I am standing in" — a player whose feet are in the block
 * above a web is not in it — and it is the test the source's Grim mode uses.
 *
 * <p>{@code Mode} is the source's own row, with the source's own single value: {@code Grim} is the
 * mode that exists, and the module does nothing with any other selected. A saved config can only
 * ever hold that one value, so the module is the source's module and not a multi-mode one.
 */
public final class TrellisRopeFeature extends Feature implements PlayerTickListener {

    /** The source's own mode list (one value, and it is the default). */
    public enum WebMode {
        Grim
    }

    /** The source's own horizontal speed, in blocks per tick. */
    public static final double WEB_SPEED = 0.35D;
    /** The source's own vertical speed while jump or sneak is held. */
    public static final double WEB_LIFT = 0.65D;
    /** The source's own shrink of the player's box before it is scanned. */
    public static final double WEB_BOX_SHRINK = 1.0E-3D;

    private final ModeSettingEntry<WebMode> webMode = new ModeSettingEntry<>(
        ProtectedText.fromInts(new int[]{0x53, 0x78, 0x68, 0x60}),
        WebMode.Grim,
        WebMode.class);

    public TrellisRopeFeature() {
        super(
            ProtectedText.fromInts(new int[]{0x50, 0x78, 0x2C, 0x52, 0x67, 0x59}),
            ProtectedText.fromInts(new int[]{0x4C, 0x72, 0x68, 0x70, 0x61, 0x5E, 0x43, 0x09, 0x45, 0x30, 0x36,
                0x3A, 0x2F, 0x21, 0x58, 0x02, 0x02, 0x08, 0xEB, 0xF1, 0xFD, 0xFC, 0xEE, 0x97}),
            -1,
            FeatureCategory.CONTROL
        );
        addSettings(webMode);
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
        if (mc.player == null || mc.world == null || mc.options == null) {
            return;
        }
        if (!webMode.isMode(WebMode.Grim) || !playerIsInCobweb()) {
            return;
        }

        double[] speed = MoveUtils.calculateDirection(WEB_SPEED);
        mc.player.addVelocity(speed[0], 0.0D, speed[1]);
        mc.player.setVelocity(
            speed[0],
            liftFor(mc.options.jumpKey.isPressed(), mc.options.sneakKey.isPressed()),
            speed[1]
        );
    }

    /**
     * The source's own vertical term: {@code +0.65} while jump is held, {@code -0.65} while sneak
     * is held, and nothing otherwise - jump <b>wins</b> when both are down (the source's nested
     * ternary), which is the opposite of the neighbouring Fly port, where the two cancel.
     *
     * @param jump  whether the jump key is down
     * @param sneak whether the sneak key is down
     * @return the velocity's y, in blocks per tick
     */
    static double liftFor(boolean jump, boolean sneak) {
        return jump ? WEB_LIFT : sneak ? -WEB_LIFT : 0.0D;
    }

    /** The source's own in-cobweb test: the shrunk player box, scanned for the block. */
    private boolean playerIsInCobweb() {
        return BlockPos.stream(mc.player.getBoundingBox().expand(-WEB_BOX_SHRINK))
            .anyMatch(pos -> mc.world.getBlockState(pos).isOf(Blocks.COBWEB));
    }
}
