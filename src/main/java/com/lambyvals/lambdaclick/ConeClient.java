package com.lambyvals.lambdaclick;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.component.type.ItemEnchantmentsComponent;
import net.minecraft.enchantment.Enchantments;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.AxeItem;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.item.ShieldItem;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.lwjgl.glfw.GLFW;

public final class ConeClient implements ClientModInitializer {
    private static final KeyBinding.Category CATEGORY = KeyBinding.Category.create(
        net.minecraft.util.Identifier.of("lambdaclick", "controls")
    );

    private KeyBinding toggleKey;
    private boolean enabled;
    private double highestY;
    private int originalSlot = -1;
    private int resetTicks;
    private long lastComboTime;
    private PlayerEntity target;
    private SlamStage slamStage = SlamStage.NONE;
    private long axeHitTime;
    private long lastAimFrameNanos;

    @Override
    public void onInitializeClient() {
        toggleKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
            "key.lambdaclick.toggle",
            InputUtil.Type.KEYSYM,
            GLFW.GLFW_KEY_J,
            CATEGORY
        ));

        ClientTickEvents.END_CLIENT_TICK.register(this::onEndTick);
        WorldRenderEvents.START_MAIN.register(context -> onRenderFrame(MinecraftClient.getInstance()));
    }

    private void onEndTick(MinecraftClient client) {
        while (toggleKey.wasPressed()) {
            enabled = !enabled;
            reset(client, true);
            if (client.player != null) {
                client.player.sendMessage(
                    Text.literal("Module " + (enabled ? "ON" : "OFF")),
                    true
                );
            }
        }

        if (!enabled || client.player == null || client.world == null || client.interactionManager == null) {
            return;
        }

        ClientPlayerEntity player = client.player;
        if (player.isOnGround()) {
            highestY = player.getY();
        } else {
            highestY = Math.max(highestY, player.getY());
        }

        if (resetTicks > 0) {
            resetTicks--;
            if (resetTicks == 0) {
                restoreOriginalSlot(player);
                clearSequence();
            }
            return;
        }

        if (slamStage == SlamStage.QUELL) {
            continueStunSlam(client, player);
            return;
        }

        if (System.currentTimeMillis() - lastComboTime < ConeDefaults.COOLDOWN_MS) {
            return;
        }

        int quellSlot = findQuellSlot(player);
        if (quellSlot == -1 || player.isUsingItem()) {
            clearTargeting();
            return;
        }

        double fallen = Math.max(Math.max(0.0, highestY - player.getY()), Math.max(0.0, player.fallDistance));
        if (fallen < ConeDefaults.MIN_FALL_DISTANCE) {
            clearTargeting();
            return;
        }

        target = findTarget(client, player);
        if (target == null) {
            clearTargeting();
            return;
        }

        if (!canAttack(client, player, target)) {
            return;
        }

        rememberOriginalSlot(player);
        if (ConeDefaults.STUN_SLAM && isShielding(target)) {
            int axeSlot = findAxeSlot(player);
            if (axeSlot != -1) {
                selectSlot(player, axeSlot);
                attack(client, player, target);
                axeHitTime = System.currentTimeMillis();
                slamStage = SlamStage.QUELL;
                return;
            }
        }

        selectSlot(player, quellSlot);
        attack(client, player, target);
        completeCombo();
    }

    private void continueStunSlam(MinecraftClient client, ClientPlayerEntity player) {
        if (target == null || !target.isAlive() || player.distanceTo(target) > ConeDefaults.AIM_RANGE) {
            reset(client, true);
            return;
        }

        if (System.currentTimeMillis() - axeHitTime < ConeDefaults.QUELL_SWAP_DELAY_MS) {
            return;
        }
        if (!canAttack(client, player, target)) {
            return;
        }

        int quellSlot = findQuellSlot(player);
        if (quellSlot == -1) {
            reset(client, true);
            return;
        }

        selectSlot(player, quellSlot);
        attack(client, player, target);
        completeCombo();
    }

    private PlayerEntity findTarget(MinecraftClient client, ClientPlayerEntity player) {
        PlayerEntity closest = null;
        double closestDistanceSquared = ConeDefaults.AIM_RANGE * ConeDefaults.AIM_RANGE;

        for (AbstractClientPlayerEntity candidate : client.world.getPlayers()) {
            if (candidate == player || !candidate.isAlive()) {
                continue;
            }

            double distanceSquared = player.squaredDistanceTo(candidate);
            if (distanceSquared < closestDistanceSquared && inFov(player, candidate)) {
                closest = candidate;
                closestDistanceSquared = distanceSquared;
            }
        }
        return closest;
    }

    private boolean inFov(ClientPlayerEntity player, PlayerEntity candidate) {
        if (ConeDefaults.QUELL_FOV >= 360.0) {
            return true;
        }

        Vec3d look = player.getRotationVec(1.0F);
        Vec3d toTarget = candidate.getBoundingBox().getCenter().subtract(player.getEyePos()).normalize();
        double minimumDot = Math.cos(Math.toRadians(ConeDefaults.QUELL_FOV * 0.5));
        return look.dotProduct(toTarget) >= minimumDot;
    }

    private void onRenderFrame(MinecraftClient client) {
        if (!enabled
            || client.currentScreen != null
            || client.player == null
            || target == null
            || !target.isAlive()) {
            lastAimFrameNanos = 0L;
            return;
        }

        long now = System.nanoTime();
        double elapsedSeconds = lastAimFrameNanos == 0L
            ? 1.0 / 240.0
            : Math.min((now - lastAimFrameNanos) / 1_000_000_000.0, 0.05);
        lastAimFrameNanos = now;
        focusFrame(client.player, target, elapsedSeconds);
    }

    private void focusFrame(ClientPlayerEntity player, PlayerEntity candidate, double elapsedSeconds) {
        Vec3d eye = player.getEyePos();
        Vec3d center = candidate.getBoundingBox().getCenter();
        double aimY = candidate.getBoundingBox().minY + candidate.getHeight() * 0.65;
        double dx = center.x - eye.x;
        double dy = aimY - eye.y;
        double dz = center.z - eye.z;
        double horizontal = Math.sqrt(dx * dx + dz * dz);

        float desiredYaw = (float) Math.toDegrees(Math.atan2(dz, dx)) - 90.0F;
        float desiredPitch = (float) -Math.toDegrees(Math.atan2(dy, horizontal));
        float yawDelta = MathHelper.wrapDegrees(desiredYaw - player.getYaw());
        float pitchDelta = desiredPitch - player.getPitch();
        double frameScale = Math.max(elapsedSeconds, 1.0 / 1000.0) / 0.05;
        float tickMaxStep = (float) ConeDefaults.AIM_SPEED;
        float maxFrameStep = tickMaxStep * (float) frameScale;
        float distanceFactor = Math.min(
            1.0F,
            (Math.abs(yawDelta) + Math.abs(pitchDelta)) / (tickMaxStep * 2.0F)
        );
        double retainedPerTick = ConeDefaults.AIM_SMOOTHING * Math.max(0.0, 1.0 - distanceFactor);
        float frameResponse = retainedPerTick <= 0.0
            ? 1.0F
            : (float) (1.0 - Math.pow(retainedPerTick, frameScale));
        float yawStep = MathHelper.clamp(yawDelta * frameResponse, -maxFrameStep, maxFrameStep);
        float pitchStep = MathHelper.clamp(pitchDelta * frameResponse, -maxFrameStep, maxFrameStep);

        player.setYaw(player.getYaw() + yawStep);
        player.setPitch(MathHelper.clamp(player.getPitch() + pitchStep, -90.0F, 90.0F));
    }

    private boolean canAttack(MinecraftClient client, ClientPlayerEntity player, PlayerEntity candidate) {
        if (!candidate.isAlive() || !player.canSee(candidate) || player.isUsingItem()) {
            return false;
        }

        Vec3d eye = player.getEyePos();
        Vec3d boxPoint = new Vec3d(
            MathHelper.clamp(eye.x, candidate.getBoundingBox().minX, candidate.getBoundingBox().maxX),
            MathHelper.clamp(eye.y, candidate.getBoundingBox().minY, candidate.getBoundingBox().maxY),
            MathHelper.clamp(eye.z, candidate.getBoundingBox().minZ, candidate.getBoundingBox().maxZ)
        );
        if (eye.squaredDistanceTo(boxPoint) > ConeDefaults.EFFECTIVE_ATTACK_RANGE * ConeDefaults.EFFECTIVE_ATTACK_RANGE) {
            return false;
        }

        return client.crosshairTarget instanceof EntityHitResult hit && hit.getEntity() == candidate;
    }

    private boolean isShielding(PlayerEntity candidate) {
        return candidate.isBlocking()
            || (candidate.isUsingItem() && candidate.getActiveItem().getItem() instanceof ShieldItem);
    }

    private int findQuellSlot(ClientPlayerEntity player) {
        int result = -1;
        int bestDensity = -1;
        for (int slot = 0; slot < 9; slot++) {
            ItemStack stack = player.getInventory().getStack(slot);
            if (!stack.isOf(Items.MACE)) {
                continue;
            }

            int density = densityLevel(stack);
            if (density > bestDensity) {
                result = slot;
                bestDensity = density;
            }
        }
        return result;
    }

    private int densityLevel(ItemStack stack) {
        ItemEnchantmentsComponent enchantments = stack.getEnchantments();
        for (RegistryEntry<net.minecraft.enchantment.Enchantment> enchantment : enchantments.getEnchantments()) {
            if (enchantment.matchesKey(Enchantments.DENSITY)) {
                return enchantments.getLevel(enchantment);
            }
        }
        return 0;
    }

    private int findAxeSlot(ClientPlayerEntity player) {
        for (int slot = 0; slot < 9; slot++) {
            if (player.getInventory().getStack(slot).getItem() instanceof AxeItem) {
                return slot;
            }
        }
        return -1;
    }

    private void attack(MinecraftClient client, ClientPlayerEntity player, PlayerEntity candidate) {
        client.interactionManager.attackEntity(player, candidate);
        player.swingHand(Hand.MAIN_HAND);
    }

    private void selectSlot(ClientPlayerEntity player, int slot) {
        if (ConeDefaults.AUTO_SLOT && slot >= 0 && slot < 9) {
            player.getInventory().setSelectedSlot(slot);
        }
    }

    private void rememberOriginalSlot(ClientPlayerEntity player) {
        if (originalSlot == -1) {
            originalSlot = player.getInventory().getSelectedSlot();
        }
    }

    private void completeCombo() {
        lastComboTime = System.currentTimeMillis();
        slamStage = SlamStage.NONE;
        resetTicks = 5;
    }

    private void restoreOriginalSlot(ClientPlayerEntity player) {
        if (ConeDefaults.SWAP_BACK && originalSlot >= 0 && originalSlot < 9) {
            player.getInventory().setSelectedSlot(originalSlot);
        }
        originalSlot = -1;
    }

    private void reset(MinecraftClient client, boolean restoreSlot) {
        if (restoreSlot && client.player != null) {
            restoreOriginalSlot(client.player);
        }
        clearSequence();
    }

    private void clearSequence() {
        resetTicks = 0;
        slamStage = SlamStage.NONE;
        originalSlot = -1;
        clearTargeting();
    }

    private void clearTargeting() {
        target = null;
        lastAimFrameNanos = 0L;
    }

    private enum SlamStage {
        NONE,
        QUELL
    }
}
