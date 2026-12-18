package dev.renderbridge.feature.misc;

import dev.renderbridge.config.NumberSettingEntry;
import dev.renderbridge.event.events.TickListener;
import dev.renderbridge.feature.Feature;
import dev.renderbridge.feature.FeatureCategory;
import dev.renderbridge.util.ProtectedText;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.entity.projectile.thrown.EnderPearlEntity;
import net.minecraft.item.Items;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** Intercepts another player's active ender pearl with a wind charge. */
public final class OrbInterceptFeature extends Feature implements TickListener {
    private static final double SEARCH_RANGE = 96.0;
    private static final int PEARL_LEAD_TICKS = 1;
    private static final int NO_CHARGE_MESSAGE_COOLDOWN = 40;

    private final NumberSettingEntry fov = new NumberSettingEntry(
        ProtectedText.fromInts(new int[]{0x58,0x58,0x5A}), 1.0, 180.0, 30.0, 1.0);

    private State state = State.IDLE;
    private int targetPearlId = -1;
    private final Set<UUID> attemptedPearls = new HashSet<>();
    private int originalHotbarSlot = -1;
    private int noChargeMessageTicks;

    public OrbInterceptFeature() {
        super(
            ProtectedText.fromInts(new int[]{0x4E,0x72,0x6D,0x77,0x6E,0x1B,0x79,0x47,0x52,0x3A,0x26,0x2E,0x2F,0x33,0x0C,0x1E,0x1C}),
            ProtectedText.fromInts(new int[]{0x57,0x79,0x78,0x60,0x70,0x58,0x55,0x59,0x52,0x2C,0x74,0x2C,0x24,0x2C,0x0C,0x19,0x0B,0x15,0xBC,0xE5,0xFE,0xEA,0xF9,0xDC,0xC4,0x88,0xD7,0xFD,0xBB,0xB0,0xBC,0xA8,0x88,0x92,0xCC,0x80,0x8C,0x7F,0x75,0x7B,0x26,0x4F,0x51,0x4C,0x58,0x4F,0x78,0x26,0x27,0x33,0x14,0x55,0x13,0x4B,0x17,0xF0,0xF8,0xEB,0xA4,0xDE,0xD2,0xD2,0xDA,0xC6,0xBB,0xF9}),
            -1,
            FeatureCategory.WORLD
        );
        addSetting(fov);
    }

    @Override
    public void onEnable() {
        resetState(false);
        attemptedPearls.clear();
        noChargeMessageTicks = 0;
        eventBus.add(TickListener.class, this);
        super.onEnable();
    }

    @Override
    public void onDisable() {
        eventBus.remove(TickListener.class, this);
        resetState(true);
        attemptedPearls.clear();
        super.onDisable();
    }

    @Override
    public void onTick() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (noChargeMessageTicks > 0) {
            noChargeMessageTicks--;
        }

        if (client.player == null || client.world == null || client.interactionManager == null) {
            resetState(false);
            return;
        }
        if (client.currentScreen != null) {
            return;
        }

        switch (state) {
            case FIRE_NEXT_TICK -> fireWindCharge(client);
            case RESTORE_SLOT_NEXT_TICK -> restoreSlot(client.player);
            case IDLE -> findAndTrackPearl(client);
        }
    }

    private void findAndTrackPearl(MinecraftClient client) {
        EnderPearlEntity pearl = findBestPearlInFov(client);
        if (pearl == null) {
            return;
        }

        Vec3d aimDirection = OrbInterceptSolver.findInterceptDirection(
            client.player.getEyePos(),
            getInheritedProjectileVelocity(client.player),
            pearl.getEntityPos(),
            pearl.getVelocity(),
            PEARL_LEAD_TICKS
        );
        if (aimDirection == null) {
            return;
        }

        rotatePlayer(client.player, aimDirection);
        targetPearlId = pearl.getId();
        state = State.FIRE_NEXT_TICK;
    }

    private EnderPearlEntity findBestPearlInFov(MinecraftClient client) {
        Vec3d eyePosition = client.player.getEyePos();
        Vec3d lookDirection = client.player.getRotationVec(1.0F).normalize();
        double maximumAngle = fov.getValue();

        List<EnderPearlEntity> pearls = client.world.getEntitiesByClass(
            EnderPearlEntity.class,
            client.player.getBoundingBox().expand(SEARCH_RANGE),
            pearl -> isOtherPlayersActivePearl(pearl, client.player)
                && !attemptedPearls.contains(pearl.getUuid())
        );

        return pearls.stream()
            .filter(pearl -> angleFromCrosshair(
                lookDirection,
                pearl.getEntityPos().subtract(eyePosition)
            ) <= maximumAngle)
            .min(Comparator
                .comparingDouble((EnderPearlEntity pearl) -> angleFromCrosshair(
                    lookDirection,
                    pearl.getEntityPos().subtract(eyePosition)
                ))
                .thenComparingDouble(pearl -> pearl.getEntityPos().squaredDistanceTo(eyePosition)))
            .orElse(null);
    }

    private static boolean isOtherPlayersActivePearl(
        EnderPearlEntity pearl,
        ClientPlayerEntity player
    ) {
        Entity owner = pearl.getOwner();
        return !pearl.isRemoved()
            && owner instanceof PlayerEntity
            && !owner.getUuid().equals(player.getUuid());
    }

    private static double angleFromCrosshair(Vec3d lookDirection, Vec3d toPearl) {
        if (toPearl.lengthSquared() < 1.0E-8) {
            return 0.0;
        }
        double dot = MathHelper.clamp(
            lookDirection.dotProduct(toPearl.normalize()),
            -1.0,
            1.0
        );
        return Math.toDegrees(Math.acos(dot));
    }

    private void fireWindCharge(MinecraftClient client) {
        Entity entity = client.world.getEntityById(targetPearlId);
        if (!(entity instanceof EnderPearlEntity pearl)
            || !isOtherPlayersActivePearl(pearl, client.player)) {
            resetState(false);
            return;
        }

        PlayerInventory inventory = client.player.getInventory();
        originalHotbarSlot = inventory.getSelectedSlot();
        if (!selectWindCharge(inventory)) {
            if (noChargeMessageTicks == 0) {
                client.player.sendMessage(
                    Text.literal("No wind charge in hotbar.").formatted(Formatting.RED),
                    true
                );
                noChargeMessageTicks = NO_CHARGE_MESSAGE_COOLDOWN;
            }
            resetState(false);
            return;
        }

        // The throw animates with the use: vanilla swings when the use came back accepted with a
        // client swing source. Sent bare it was a USE_ITEM with no arm animation on the wire.
        if (client.interactionManager.interactItem(client.player, Hand.MAIN_HAND).isAccepted()) {
            client.player.swingHand(Hand.MAIN_HAND);
        }
        attemptedPearls.add(pearl.getUuid());
        state = State.RESTORE_SLOT_NEXT_TICK;
    }

    private void restoreSlot(ClientPlayerEntity player) {
        if (originalHotbarSlot >= 0 && originalHotbarSlot < PlayerInventory.HOTBAR_SIZE) {
            player.getInventory().setSelectedSlot(originalHotbarSlot);
        }
        resetState(false);
    }

    private static void rotatePlayer(ClientPlayerEntity player, Vec3d direction) {
        Vec3d normalized = direction.normalize();
        double horizontalLength = Math.hypot(normalized.x, normalized.z);
        if (horizontalLength > 1.0E-6) {
            player.setYaw((float) Math.toDegrees(Math.atan2(-normalized.x, normalized.z)));
        }
        player.setPitch((float) Math.toDegrees(-Math.atan2(normalized.y, horizontalLength)));
    }

    private static Vec3d getInheritedProjectileVelocity(ClientPlayerEntity player) {
        Vec3d movement = player.getVelocity();
        return new Vec3d(movement.x, player.isOnGround() ? 0.0 : movement.y, movement.z);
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

    private void resetState(boolean restoreSlot) {
        ClientPlayerEntity player = MinecraftClient.getInstance().player;
        if (restoreSlot && player != null
            && originalHotbarSlot >= 0 && originalHotbarSlot < PlayerInventory.HOTBAR_SIZE) {
            player.getInventory().setSelectedSlot(originalHotbarSlot);
        }
        state = State.IDLE;
        targetPearlId = -1;
        originalHotbarSlot = -1;
    }

    private enum State {
        IDLE,
        FIRE_NEXT_TICK,
        RESTORE_SLOT_NEXT_TICK
    }
}
