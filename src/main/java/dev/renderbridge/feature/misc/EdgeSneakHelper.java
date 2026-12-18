package dev.renderbridge.feature.misc;

import dev.renderbridge.compat.Access;
import dev.renderbridge.event.events.TickListener;
import dev.renderbridge.feature.Feature;
import dev.renderbridge.feature.FeatureCategory;
import dev.renderbridge.util.ProtectedText;
import net.minecraft.block.BlockState;
import net.minecraft.item.BlockItem;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;

/** Holds sneak just before a bridging player walks beyond the supporting block. */
public final class EdgeSneakHelper extends Feature implements TickListener {
    private static final double MIN_MOVEMENT_SQUARED = 0.0001D;
    private static final double LEAD_MARGIN = 0.08D;

    private boolean forcingSneak;
    private double lastDirectionX;
    private double lastDirectionZ;

    public EdgeSneakHelper() {
        super(
            ProtectedText.fromInts(new int[]{0x5C,0x65,0x65,0x61,0x65,0x5E,0x10,0x68,0x55,0x2C,0x3D,0x3E,0x3E}),
            ProtectedText.fromInts(new int[]{0x4D,0x79,0x69,0x64,0x69,0x48,0x10,0x48,0x52,0x7F,0x36,0x21,0x25,0x20,0x13,0x51,0x0B,0x03,0xFB,0xF0,0xE1,0xAB,0xF7,0xD1,0xDF,0xC3,0xC1,0xFD,0xB8,0xA1,0xA1,0xA5,0x99,0x9E,0x82,0x82}),
            -1,
            FeatureCategory.CONTROL
        );
    }

    @Override
    public void onEnable() {
        forcingSneak = false;
        lastDirectionX = 0.0D;
        lastDirectionZ = 0.0D;
        eventBus.add(TickListener.class, this);
        super.onEnable();
    }

    @Override
    public void onDisable() {
        eventBus.remove(TickListener.class, this);
        releaseSneak();
        super.onDisable();
    }

    @Override
    public void onTick() {
        if (!runtimeReady() || !isHoldingBlock() || !mc.player.isOnGround()) {
            releaseSneak();
            return;
        }

        Vec3d velocity = mc.player.getVelocity();
        double speedSquared = velocity.x * velocity.x + velocity.z * velocity.z;
        if (speedSquared >= MIN_MOVEMENT_SQUARED) {
            double inverseSpeed = 1.0D / Math.sqrt(speedSquared);
            lastDirectionX = velocity.x * inverseSpeed;
            lastDirectionZ = velocity.z * inverseSpeed;
        } else if (!forcingSneak) {
            return;
        }

        if (isUnsupportedAhead(lastDirectionX, lastDirectionZ)) {
            if (!isSneakPhysicallyHeld()) {
                mc.options.sneakKey.setPressed(true);
                forcingSneak = true;
            }
        } else {
            releaseSneak();
        }
    }

    private boolean isUnsupportedAhead(double directionX, double directionZ) {
        if (directionX == 0.0D && directionZ == 0.0D) return false;

        Box box = mc.player.getBoundingBox();
        double centerX = (box.minX + box.maxX) * 0.5D;
        double centerZ = (box.minZ + box.maxZ) * 0.5D;
        double halfWidth = (box.maxX - box.minX) * 0.5D;
        double leadDistance = halfWidth + LEAD_MARGIN;
        double lateralDistance = Math.max(0.10D, halfWidth * 0.62D);
        double perpendicularX = -directionZ;
        double perpendicularZ = directionX;
        double leadX = centerX + directionX * leadDistance;
        double leadZ = centerZ + directionZ * leadDistance;
        double probeY = box.minY - 0.05D;

        return !hasSupport(leadX + perpendicularX * lateralDistance, probeY, leadZ + perpendicularZ * lateralDistance)
            || !hasSupport(leadX - perpendicularX * lateralDistance, probeY, leadZ - perpendicularZ * lateralDistance);
    }

    private boolean hasSupport(double x, double y, double z) {
        BlockPos pos = BlockPos.ofFloored(x, y, z);
        BlockState state = mc.world.getBlockState(pos);
        return !state.getCollisionShape(mc.world, pos).isEmpty();
    }

    private boolean isHoldingBlock() {
        return mc.player.getMainHandStack().getItem() instanceof BlockItem
            || mc.player.getOffHandStack().getItem() instanceof BlockItem;
    }

    private boolean isSneakPhysicallyHeld() {
        return Access.isActuallyPressed(mc.options.sneakKey);
    }

    private void releaseSneak() {
        if (forcingSneak && mc != null && mc.options != null) {
            Access.resetPressed(mc.options.sneakKey);
        }
        forcingSneak = false;
    }

    private boolean runtimeReady() {
        return mc != null && mc.player != null && mc.world != null
            && mc.options != null && mc.currentScreen == null;
    }
}
