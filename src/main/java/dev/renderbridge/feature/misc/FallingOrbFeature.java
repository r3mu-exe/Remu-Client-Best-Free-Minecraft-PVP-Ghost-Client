package dev.renderbridge.feature.misc;

import dev.renderbridge.config.NumberSettingEntry;
import dev.renderbridge.event.events.TickListener;
import dev.renderbridge.feature.Feature;
import dev.renderbridge.feature.FeatureCategory;
import dev.renderbridge.util.ProtectedText;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.shape.VoxelShape;

import java.util.Comparator;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/** Throws a pearl toward the feet of a nearby airborne, falling player. */
public final class FallingOrbFeature extends Feature implements TickListener {
    private static final int NO_PEARL_MESSAGE_COOLDOWN = 40;

    private final NumberSettingEntry fov = new NumberSettingEntry(
        ProtectedText.fromInts(new int[]{0x58,0x58,0x5A}), 1.0, 180.0, 45.0, 1.0);

    private final Set<UUID> attemptedFalls = new HashSet<>();
    private final RemoteDescentTracker fallTracker = new RemoteDescentTracker();
    private final OrbThrowSequence throwSequence = new OrbThrowSequence();
    private UUID targetPlayerId;
    private int pearlSlot = -1;
    private int slotToRestore = -1;
    private int noPearlMessageTicks;

    public FallingOrbFeature() {
        super(
            ProtectedText.fromInts(new int[]{0x4E,0x7B,0x6D,0x7C,0x67,0x49,0x10,0x79,0x43,0x3E,0x26,0x21,0x6A,0x00,0x19,0x05,0x0D,0x0F}),
            ProtectedText.fromInts(new int[]{0x4A,0x7F,0x7E,0x6A,0x75,0x48,0x10,0x48,0x48,0x7F,0x31,0x23,0x2E,0x26,0x0A,0x51,0x1E,0x02,0xFD,0xE7,0xFE,0xAB,0xF4,0xD6,0xC1,0xCE,0xD6,0xB9,0xFA,0xA7,0xA0,0xA4,0xDE,0x91,0x89,0x80,0x96,0x3B,0x7F,0x6F,0x26,0x5E,0x14,0x43,0x4F,0x42,0x2A,0x33,0x37,0x67,0x1A,0x14,0x1E,0x07,0x09,0xF7,0xF1,0xAF,0xF4,0xD1,0xDB,0xCA,0xCD,0xD3,0xF0}),
            -1,
            FeatureCategory.WORLD
        );
        addSetting(fov);
    }

    @Override
    public void onEnable() {
        resetTransientState(false);
        attemptedFalls.clear();
        fallTracker.clear();
        noPearlMessageTicks = 0;
        eventBus.add(TickListener.class, this);
        super.onEnable();
    }

    @Override
    public void onDisable() {
        eventBus.remove(TickListener.class, this);
        resetTransientState(true);
        attemptedFalls.clear();
        fallTracker.clear();
        super.onDisable();
    }

    @Override
    public void onTick() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || client.world == null || client.interactionManager == null) {
            resetTransientState(false);
            attemptedFalls.clear();
            fallTracker.clear();
            return;
        }

        updateRemoteFallTracking(client);
        updateAttemptedFalls(client);

        if (noPearlMessageTicks > 0) {
            noPearlMessageTicks--;
        }
        if (client.currentScreen != null) {
            return;
        }

        switch (throwSequence.action()) {
            case FIND_AND_AIM -> findAndAim(client);
            case FIRE -> firePreparedPearl(client);
            case RESTORE -> restorePreviousSlot(client.player);
        }
    }

    private void updateRemoteFallTracking(MinecraftClient client) {
        Set<UUID> visiblePlayers = new HashSet<>();
        for (PlayerEntity player : client.world.getPlayers()) {
            if (player != client.player) {
                visiblePlayers.add(player.getUuid());
                fallTracker.observe(player.getUuid(), player.getEntityPos(), player.isOnGround());
            }
        }
        fallTracker.retainOnly(visiblePlayers);
    }

    private void updateAttemptedFalls(MinecraftClient client) {
        Set<UUID> playersStillFalling = new HashSet<>();
        for (PlayerEntity player : client.world.getPlayers()) {
            RemoteDescentTracker.FallSnapshot fall = fallTracker.get(player.getUuid());
            if (player != client.player && fall != null && fall.isFallingAtLeast(0.5)) {
                playersStillFalling.add(player.getUuid());
            }
        }
        attemptedFalls.retainAll(playersStillFalling);
    }

    private PlayerEntity findBestFallingPlayer(MinecraftClient client) {
        Vec3d eyePosition = client.player.getEyePos();
        Vec3d lookDirection = client.player.getRotationVec(1.0F).normalize();

        return client.world.getPlayers().stream()
            .filter(player -> player != client.player)
            .filter(player -> !player.isRemoved() && !player.isSpectator())
            .filter(player -> {
                RemoteDescentTracker.FallSnapshot fall = fallTracker.get(player.getUuid());
                double landingY = findLandingY(client, player);
                return fall != null && DescentRules.isEligible(
                    fall.falling(),
                    !player.isOnGround(),
                    player.getY() - landingY,
                    player.squaredDistanceTo(client.player)
                );
            })
            .filter(player -> !attemptedFalls.contains(player.getUuid()))
            .filter(player -> angleFromCrosshair(
                lookDirection,
                player.getEyePos().subtract(eyePosition)
            ) <= fov.getValue())
            .min(Comparator
                .comparingDouble((PlayerEntity player) -> angleFromCrosshair(
                    lookDirection,
                    player.getEyePos().subtract(eyePosition)
                ))
                .thenComparingDouble(player -> player.squaredDistanceTo(client.player)))
            .orElse(null);
    }

    private void findAndAim(MinecraftClient client) {
        PlayerEntity target = findBestFallingPlayer(client);
        if (target == null) {
            return;
        }

        PlayerInventory inventory = client.player.getInventory();
        pearlSlot = findPearlSlot(inventory);
        if (pearlSlot < 0) {
            showNoPearlMessage(client.player);
            return;
        }

        ItemStack pearlStack = inventory.getStack(pearlSlot);
        if (client.player.getItemCooldownManager().getCooldownProgress(pearlStack, 1.0F) > 0.0F) {
            return;
        }

        RemoteDescentTracker.FallSnapshot fall = fallTracker.get(target.getUuid());
        if (fall == null) {
            return;
        }

        Vec3d aimDirection = FallingOrbSolver.findLaunchDirection(
            client.player.getEyePos().subtract(0.0, 0.1, 0.0),
            getInheritedProjectileVelocity(client.player),
            target.getEntityPos().add(0.0, 0.1, 0.0),
            fall.velocity(),
            1,
            findLandingY(client, target)
        );
        if (aimDirection == null) {
            return;
        }

        rotatePlayer(client.player, aimDirection);
        slotToRestore = inventory.getSelectedSlot();
        inventory.setSelectedSlot(pearlSlot);
        targetPlayerId = target.getUuid();
        throwSequence.aimPrepared();
    }

    private void firePreparedPearl(MinecraftClient client) {
        PlayerInventory inventory = client.player.getInventory();
        if (pearlSlot < 0
            || pearlSlot >= PlayerInventory.HOTBAR_SIZE
            || !inventory.getStack(pearlSlot).isOf(Items.ENDER_PEARL)) {
            restorePreviousSlot(client.player);
            return;
        }

        inventory.setSelectedSlot(pearlSlot);
        // A thrown pearl animates with the use (vanilla swings on an accepted use with a client
        // swing source); a bare USE_ITEM with no animation is what the checks call "hitting
        // without swinging".
        if (client.interactionManager.interactItem(client.player, Hand.MAIN_HAND).isAccepted()) {
            client.player.swingHand(Hand.MAIN_HAND);
        }
        if (targetPlayerId != null) {
            attemptedFalls.add(targetPlayerId);
        }
        throwSequence.fired();
    }

    private void showNoPearlMessage(ClientPlayerEntity player) {
        if (noPearlMessageTicks == 0) {
            player.sendMessage(
                Text.literal("No ender pearl in hotbar.").formatted(Formatting.RED),
                true
            );
            noPearlMessageTicks = NO_PEARL_MESSAGE_COOLDOWN;
        }
    }

    private static int findPearlSlot(PlayerInventory inventory) {
        for (int slot = 0; slot < PlayerInventory.HOTBAR_SIZE; slot++) {
            if (inventory.getStack(slot).isOf(Items.ENDER_PEARL)) {
                return slot;
            }
        }
        return -1;
    }

    private static double angleFromCrosshair(Vec3d lookDirection, Vec3d toTarget) {
        if (toTarget.lengthSquared() < 1.0E-8) {
            return 0.0;
        }
        double dot = MathHelper.clamp(
            lookDirection.dotProduct(toTarget.normalize()),
            -1.0,
            1.0
        );
        return Math.toDegrees(Math.acos(dot));
    }

    private static Vec3d getInheritedProjectileVelocity(ClientPlayerEntity player) {
        Vec3d velocity = player.getVelocity();
        return new Vec3d(velocity.x, player.isOnGround() ? 0.0 : velocity.y, velocity.z);
    }

    private static double findLandingY(MinecraftClient client, PlayerEntity target) {
        int blockX = MathHelper.floor(target.getX());
        int blockZ = MathHelper.floor(target.getZ());
        int startY = MathHelper.floor(target.getY() - 0.01);
        int minimumY = startY - 32;

        for (int blockY = startY; blockY >= minimumY; blockY--) {
            BlockPos blockPos = new BlockPos(blockX, blockY, blockZ);
            VoxelShape collisionShape = client.world
                .getBlockState(blockPos)
                .getCollisionShape(client.world, blockPos);
            if (!collisionShape.isEmpty()) {
                return blockY + collisionShape.getMax(Direction.Axis.Y);
            }
        }
        return Double.NEGATIVE_INFINITY;
    }

    private static void rotatePlayer(ClientPlayerEntity player, Vec3d direction) {
        Vec3d normalized = direction.normalize();
        double horizontalLength = Math.hypot(normalized.x, normalized.z);
        if (horizontalLength > 1.0E-6) {
            player.setYaw((float) Math.toDegrees(Math.atan2(-normalized.x, normalized.z)));
        }
        player.setPitch((float) Math.toDegrees(-Math.atan2(normalized.y, horizontalLength)));
    }

    private void restorePreviousSlot(ClientPlayerEntity player) {
        if (slotToRestore >= 0 && slotToRestore < PlayerInventory.HOTBAR_SIZE) {
            player.getInventory().setSelectedSlot(slotToRestore);
        }
        targetPlayerId = null;
        pearlSlot = -1;
        slotToRestore = -1;
        throwSequence.restored();
    }

    private void resetTransientState(boolean restoreSlot) {
        ClientPlayerEntity player = MinecraftClient.getInstance().player;
        if (restoreSlot && player != null
            && slotToRestore >= 0 && slotToRestore < PlayerInventory.HOTBAR_SIZE) {
            player.getInventory().setSelectedSlot(slotToRestore);
        }
        targetPlayerId = null;
        pearlSlot = -1;
        slotToRestore = -1;
        throwSequence.reset();
    }
}
