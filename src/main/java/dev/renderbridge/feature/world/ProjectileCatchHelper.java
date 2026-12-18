package dev.renderbridge.feature.world;

import dev.renderbridge.feature.Feature;
import dev.renderbridge.feature.FeatureCategory;
import dev.renderbridge.util.ProtectedText;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.math.Vec3d;

/** Catches the player's newly thrown ender pearl with a wind charge. */
public final class ProjectileCatchHelper extends Feature {
    private static final double PEARL_SPEED = 1.5;
    private static final double WIND_CHARGE_SPEED = 1.5;
    private static final double PEARL_DRAG = 0.99;
    private static final double PEARL_GRAVITY = 0.03;
    private static final int PEARL_LEAD_TICKS = 1;
    private static final int MAX_INTERCEPT_TICKS = 30;

    private State state = State.IDLE;
    private Vec3d spawnPosition;
    private Vec3d initialVelocity;
    private float throwPitch;
    private boolean throwWasOnGround;

    public ProjectileCatchHelper() {
        super(
            ProtectedText.fromInts(new int[]{0x4E,0x72,0x6D,0x77,0x6E,0x1B,0x73,0x48,0x52,0x3C,0x3C}),
            ProtectedText.fromInts(new int[]{0x5D,0x76,0x78,0x66,0x6A,0x5E,0x43,0x09,0x5F,0x30,0x21,0x3F,0x6A,0x37,0x10,0x03,0x01,0x10,0xF2,0xB5,0xF7,0xE5,0xE4,0xDC,0xC4,0x8F,0xD4,0xB8,0xBB,0xA1,0xA4,0xE1,0x8B,0x84,0x85,0x8B,0x85,0x3B,0x64,0x61,0x63,0x1F,0x58,0x4C,0x5E,0x46,0x2B,0x25,0x6E,0x33,0x0E,0x14,0x18,0x0E,0x03,0xED,0xF9,0xFD,0xFD,0x9D,0xC9,0xDC,0xC4,0xD7,0xBB,0xA5,0xE2}),
            -1,
            FeatureCategory.AUTO
        );

        // This callback identifies the exact hand/item vanilla accepted.
        UseItemCallback.EVENT.register((player, world, hand) -> {
            ItemStack stack = player.getStackInHand(hand);
            if (!world.isClient() || !isEnabled() || !stack.isOf(Items.ENDER_PEARL)) {
                return ActionResult.PASS;
            }
            if (player.getItemCooldownManager().getCooldownProgress(stack, 1.0F) > 0.0F) {
                return ActionResult.PASS;
            }

            MinecraftClient client = MinecraftClient.getInstance();
            if (client.player == null || player != client.player) {
                return ActionResult.PASS;
            }

            spawnPosition = client.player.getEyePos().subtract(0.0, 0.1, 0.0);
            initialVelocity = client.player.getRotationVec(1.0F)
                .multiply(PEARL_SPEED)
                .add(getInheritedProjectileVelocity(client.player));
            throwPitch = client.player.getPitch();
            throwWasOnGround = client.player.isOnGround();
            state = State.ROTATE_NEXT_TICK;
            return ActionResult.PASS;
        });
        ClientTickEvents.END_CLIENT_TICK.register(this::onEndClientTick);
    }

    @Override
    public void onEnable() {
        resetState();
        super.onEnable();
    }

    @Override
    public void onDisable() {
        resetState();
        super.onDisable();
    }

    private void onEndClientTick(MinecraftClient client) {
        if (!isEnabled()) {
            return;
        }
        if (client.player == null || client.world == null || client.interactionManager == null) {
            resetState();
            return;
        }
        if (client.currentScreen != null) {
            return;
        }

        switch (state) {
            case ROTATE_NEXT_TICK -> {
                Vec3d catchPosition = findCatchPosition(client);
                if (catchPosition == null) {
                    resetState();
                    return;
                }
                rotatePlayerToward(client.player, catchPosition);
                state = State.FIRE_NEXT_TICK;
            }
            case FIRE_NEXT_TICK -> {
                if (!selectWindCharge(client.player.getInventory())) {
                    client.player.sendMessage(
                        Text.literal("No wind charge in hotbar.").formatted(Formatting.RED),
                        true
                    );
                    resetState();
                    return;
                }
                // Vanilla animates a use whose result came back accepted with a client swing
                // source, and a wind charge's use is exactly that: the arm swings with the throw.
                // Sent bare, the USE_ITEM goes out with no animation at all in its tick, which
                // is the shape the packet checks read as "hitting without swinging".
                if (client.interactionManager.interactItem(client.player, Hand.MAIN_HAND).isAccepted()) {
                    client.player.swingHand(Hand.MAIN_HAND);
                }
                resetState();
            }
            case IDLE -> {
            }
        }
    }

    private Vec3d findCatchPosition(MinecraftClient client) {
        if (spawnPosition == null || initialVelocity == null || client.player == null) {
            return null;
        }

        Vec3d windChargeOrigin = client.player.getEyePos();
        Vec3d inheritedWindVelocity = getInheritedProjectileVelocity(client.player);
        Vec3d bestAimDirection = null;
        double smallestSpeedError = Double.MAX_VALUE;

        for (int windFlightTicks = 1; windFlightTicks <= MAX_INTERCEPT_TICKS; windFlightTicks++) {
            int pearlFlightTicks = PEARL_LEAD_TICKS + windFlightTicks;
            Vec3d predictedPearlPosition = simulatePearlPosition(
                spawnPosition,
                initialVelocity,
                pearlFlightTicks
            );
            Vec3d requiredLaunchVelocity = predictedPearlPosition
                .subtract(windChargeOrigin)
                .multiply(1.0 / windFlightTicks)
                .subtract(inheritedWindVelocity);
            double speedError = Math.abs(requiredLaunchVelocity.length() - WIND_CHARGE_SPEED);

            if (speedError < smallestSpeedError) {
                smallestSpeedError = speedError;
                bestAimDirection = requiredLaunchVelocity.normalize();
            }
        }

        return bestAimDirection == null
            ? simulatePearlPosition(spawnPosition, initialVelocity, PEARL_LEAD_TICKS)
            : windChargeOrigin.add(bestAimDirection);
    }

    static Vec3d simulatePearlPosition(Vec3d start, Vec3d velocity, int ticksAfterSpawn) {
        Vec3d position = start;
        Vec3d currentVelocity = velocity;
        for (int tick = 0; tick < ticksAfterSpawn; tick++) {
            position = position.add(currentVelocity);
            currentVelocity = currentVelocity
                .subtract(0.0, PEARL_GRAVITY, 0.0)
                .multiply(PEARL_DRAG);
        }
        return position;
    }

    private static Vec3d getInheritedProjectileVelocity(ClientPlayerEntity player) {
        Vec3d velocity = player.getVelocity();
        return new Vec3d(velocity.x, player.isOnGround() ? 0.0 : velocity.y, velocity.z);
    }

    private void rotatePlayerToward(ClientPlayerEntity player, Vec3d target) {
        Vec3d direction = target.subtract(player.getEyePos()).normalize();
        double horizontalLength = Math.hypot(direction.x, direction.z);
        if (horizontalLength > 1.0E-6) {
            player.setYaw((float) Math.toDegrees(Math.atan2(-direction.x, direction.z)));
        }
        float solvedPitch = (float) Math.toDegrees(-Math.atan2(direction.y, horizontalLength));
        player.setPitch(selectInterceptPitch(solvedPitch, throwPitch, throwWasOnGround));
    }

    /**
     * The original catcher intentionally preserves a steep grounded throw's
     * pitch. The wind charge then follows the pearl's launch line and catches
     * it as drag slows the pearl. Airborne throws keep the solved pitch.
     */
    static float selectInterceptPitch(float solvedPitch, float originalPitch, boolean onGround) {
        return onGround && originalPitch < -75.0F ? originalPitch : solvedPitch;
    }

    private static boolean selectWindCharge(PlayerInventory inventory) {
        for (int slot = 0; slot < PlayerInventory.HOTBAR_SIZE; slot++) {
            if (inventory.getStack(slot).isOf(Items.WIND_CHARGE)) {
                inventory.setSelectedSlot(slot);
                return true;
            }
        }
        return false;
    }

    private void resetState() {
        state = State.IDLE;
        spawnPosition = null;
        initialVelocity = null;
        throwPitch = 0.0F;
        throwWasOnGround = false;
    }

    private enum State {
        IDLE,
        ROTATE_NEXT_TICK,
        FIRE_NEXT_TICK
    }
}
