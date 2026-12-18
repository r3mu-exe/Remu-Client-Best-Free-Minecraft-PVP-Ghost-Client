package com.lambyvals.lumenpulse.adaptive;

import com.lambyvals.lumenpulse.AutoProfileDefaults;
import com.lambyvals.lumenpulse.GlideWorkPolicy;
import com.lambyvals.lumenpulse.sight.SightMath;
import com.lambyvals.lumenpulse.emit.PulseEmitter;
import com.lambyvals.lumenpulse.profile.AutoProfileConfig;
import com.lambyvals.lumenpulse.arc.ArcSequence;
import com.lambyvals.lumenpulse.arc.ArcSupport;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.component.type.ItemEnchantmentsComponent;
import net.minecraft.enchantment.Enchantments;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.AxeItem;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.item.ShieldItem;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

import java.util.Objects;
import java.util.Random;
import java.util.random.RandomGenerator;

/** Owns automatic impact targeting, attack, swap, and aim state. */
public final class AdaptiveController {
    private final AutoProfileConfig.Smart settings;
    private final PulseEmitter clicks;
    private final ArcSequence spearReach = new ArcSequence();
    private final RandomGenerator timingRandom = new Random();

    private double highestY;
    private int originalSlot = -1;
    private int resetTicks;
    private long lastComboTime;
    private PlayerEntity target;
    private SlamStage slamStage = SlamStage.NONE;
    private long axeHitTime;
    private long lastAimFrameNanos;
    private PlayerEntity spearReachTarget;
    private int stagedSpearSlot = -1;
    private double stagedSpearRange = AutoProfileDefaults.EFFECTIVE_ATTACK_RANGE;
    private boolean glidePaused;
    private long targetReadyAt;
    private long slotReadyAt;
    private long stunFollowupReadyAt;
    private double currentFallen;

    public AdaptiveController(AutoProfileConfig.Smart settings, PulseEmitter clicks) {
        this.settings = Objects.requireNonNull(settings);
        this.clicks = Objects.requireNonNull(clicks);
    }

    public void tick(MinecraftClient client) {
        tickStateMachine(client);
    }

    public void renderFrame(MinecraftClient client) {
        if (client == null
            || client.currentScreen != null
            || client.player == null
            || client.world == null
            || client.interactionManager == null
            || !GlideWorkPolicy.canWork(settings.workWithElytra, client.player.isGliding())) {
            lastAimFrameNanos = 0L;
            return;
        }
        processCombatFrame(client);
    }

    public void reset(MinecraftClient client, boolean restoreSlot) {
        try {
            resetSequence(client, restoreSlot);
        } finally {
            clicks.reset(client);
        }
    }

    private boolean tickStateMachine(MinecraftClient client) {
        if (client == null || client.player == null || client.world == null || client.interactionManager == null) {
            return false;
        }

        ClientPlayerEntity player = client.player;
        if (pauseForGliding(client, player)) {
            return false;
        }
        if (!cancelDisabledSpearReach(player)) {
            return false;
        }
        markPrimarySpearSynced(player);
        markFollowupSpearSynced(player);
        if (player.isOnGround()) {
            highestY = player.getY();
        } else {
            highestY = Math.max(highestY, player.getY());
        }

        if (resetTicks > 0) {
            resetTicks--;
            if (resetTicks == 0) {
                if (restoreOriginalSlot(player)) {
                    clearSequence();
                } else {
                    resetTicks = 1;
                }
            }
            return false;
        }
        return true;
    }

    private void processCombatFrame(MinecraftClient client) {
        if (client == null
            || client.currentScreen != null
            || client.player == null
            || client.world == null
            || client.interactionManager == null) {
            lastAimFrameNanos = 0L;
            return;
        }

        ClientPlayerEntity player = client.player;
        if (pauseForGliding(client, player)) {
            return;
        }
        if (!cancelDisabledSpearReach(player)) {
            return;
        }
        if (resetTicks > 0) {
            updateSmartAim(client);
            return;
        }

        if (slamStage == SlamStage.QUELL) {
            updateSmartAim(client);
            continueStunSlam(client, player);
            return;
        }

        if (System.currentTimeMillis() - lastComboTime < AutoProfileDefaults.COOLDOWN_MS) {
            updateSmartAim(client);
            return;
        }

        int quellSlot = findQuellSlot(player);
        double fallen = Math.max(
            Math.max(0.0, highestY - player.getY()),
            Math.max(0.0, player.fallDistance)
        );
        currentFallen = fallen;
        if (!AdaptiveFramePolicy.canAcquireTarget(
            quellSlot >= 0,
            player.isUsingItem(),
            fallen,
            AutoProfileDefaults.MIN_FALL_DISTANCE
        )) {
            clearTargeting(player);
            return;
        }

        if (!setTarget(player, findTarget(client, player))) {
            return;
        }
        if (target == null) {
            clearTargeting(player);
            return;
        }

        if (stagePrimarySpearReach(player, quellSlot)) {
            updateSmartAim(client);
            return;
        }
        if (spearReach.active() && !spearReach.primaryReady()) {
            updateSmartAim(client);
            return;
        }
        boolean wantsStunSlam = shouldAttemptStunSlam(target, fallen);
        if (!spearReach.active() && !wantsStunSlam) {
            prepareQuell(player, quellSlot);
        }
        updateSmartAim(client);
        long now = System.currentTimeMillis();
        if (now < targetReadyAt || now < slotReadyAt) {
            return;
        }
        if (!canAttack(client, player, target)) {
            return;
        }

        if (wantsStunSlam) {
            beginStunSlam(client, player, quellSlot);
        } else {
            performQuellHit(client, player, quellSlot);
        }
    }

    private void beginStunSlam(MinecraftClient client, ClientPlayerEntity player, int quellSlot) {
        int axeSlot = findAxeSlot(player);
        if (axeSlot == -1) {
            performQuellHit(client, player, quellSlot);
            return;
        }

        if (performAttackFromSlot(client, player, target, axeSlot)) {
            if (spearReach.primaryReady()) {
                spearReach.requireFollowup();
            }
            axeHitTime = System.currentTimeMillis();
            stunFollowupReadyAt = axeHitTime + AdaptiveTiming.stunFollowupDelayMillis(timingRandom);
            slamStage = SlamStage.QUELL;
        }
    }

    private void continueStunSlam(MinecraftClient client, ClientPlayerEntity player) {
        if (target == null || !target.isAlive() || player.distanceTo(target) > acquisitionRange(player)) {
            reset(client, true);
            return;
        }

        if (spearReach.followupNeedsSpear()) {
            int spearSlot = ArcSupport.findSpearSlot(player);
            if (spearSlot < 0) {
                reset(client, true);
                return;
            }
            stagedSpearSlot = spearSlot;
            selectSlot(player, spearSlot);
            stagedSpearRange = ArcSupport.maximumRange(
                player.getInventory().getStack(spearSlot),
                player,
                AutoProfileDefaults.EFFECTIVE_ATTACK_RANGE
            );
            spearReach.markFollowupSpearStaged();
            return;
        }

        if (System.currentTimeMillis() < stunFollowupReadyAt) {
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

        if (performAttackFromSlot(client, player, target, quellSlot)) {
            completeCombo(player);
        }
    }

    private void performQuellHit(MinecraftClient client, ClientPlayerEntity player, int quellSlot) {
        if (performAttackFromSlot(client, player, target, quellSlot)) {
            completeCombo(player);
        }
    }

    private boolean performAttackFromSlot(
        MinecraftClient client,
        ClientPlayerEntity player,
        PlayerEntity candidate,
        int slot
    ) {
        int selectedSlot = player.getInventory().getSelectedSlot();
        if (selectedSlot != slot) {
            rememberOriginalSlot(selectedSlot);
            selectSlot(player, slot);
            return false;
        }
        if (System.currentTimeMillis() < slotReadyAt) {
            return false;
        }
        boolean executed = false;
        try {
            executed = clicks.attackDirect(client, candidate, settings.clickSimulation);
            if (executed) {
                rememberOriginalSlot(selectedSlot);
            }
            return executed;
        } finally {
            if (!executed) {
                clicks.releaseUnheldPulse(client);
                selectSlot(player, selectedSlot);
            }
        }
    }

    private PlayerEntity findTarget(MinecraftClient client, ClientPlayerEntity player) {
        PlayerEntity closest = null;
        double acquisitionRange = acquisitionRange(player);
        double closestDistanceSquared = acquisitionRange * acquisitionRange;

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

    private double acquisitionRange(ClientPlayerEntity player) {
        return AdaptiveSightProfile.acquisitionRange(
            AutoProfileDefaults.AIM_RANGE,
            player.getVelocity().length(),
            player.isGliding()
        );
    }

    private boolean inFov(ClientPlayerEntity player, PlayerEntity candidate) {
        if (AutoProfileDefaults.QUELL_FOV >= 360.0) {
            return true;
        }

        Vec3d look = player.getRotationVec(1.0F);
        Vec3d toTarget = candidate.getBoundingBox().getCenter().subtract(player.getEyePos()).normalize();
        double minimumDot = Math.cos(Math.toRadians(AutoProfileDefaults.QUELL_FOV * 0.5));
        return look.dotProduct(toTarget) >= minimumDot;
    }

    private void updateSmartAim(MinecraftClient client) {
        if (!settings.autoAim
            || client == null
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
        float tickProgress = client.getRenderTickCounter().getTickProgress(true);
        focusFrame(client.player, target, elapsedSeconds, tickProgress);
        // START_MAIN runs after the vanilla target calculation. Re-run the normal
        // client raycast after changing rotation so this frame's strike validates
        // against the new crosshair direction rather than the previous one.
        client.gameRenderer.updateCrosshairTarget(tickProgress);
    }

    private void focusFrame(
        ClientPlayerEntity player,
        PlayerEntity candidate,
        double elapsedSeconds,
        float tickProgress
    ) {
        Vec3d eye = player.getCameraPosVec(tickProgress);
        Box targetBox = SightMath.interpolateBox(
            candidate.getBoundingBox(),
            new Vec3d(candidate.getX(), candidate.getY(), candidate.getZ()),
            candidate.getLerpedPos(tickProgress)
        );
        Vec3d center = targetBox.getCenter();
        double aimY = targetBox.minY + targetBox.getLengthY() * 0.65;
        Vec3d aimPoint = new Vec3d(center.x, aimY, center.z);
        double flightSpeed = player.getVelocity().length();
        if (player.isGliding() && flightSpeed > 0.0) {
            double leadTicks = MathHelper.clamp(
                (eye.distanceTo(aimPoint) - AutoProfileDefaults.EFFECTIVE_ATTACK_RANGE)
                    / Math.max(0.05, flightSpeed),
                0.0,
                1.25
            );
            aimPoint = SightMath.relativeLeadPoint(
                eye,
                aimPoint,
                player.getVelocity(),
                candidate.getVelocity(),
                leadTicks
            );
        }
        SightMath.Rotation desired = SightMath.rotationTo(eye, aimPoint);
        float desiredYaw = desired.yaw();
        float desiredPitch = desired.pitch();
        float yawDelta = MathHelper.wrapDegrees(desiredYaw - player.getYaw());
        float pitchDelta = desiredPitch - player.getPitch();
        double frameScale = Math.max(elapsedSeconds, 1.0 / 1000.0) / 0.05;
        float tickMaxStep = (float) (AdaptiveSightProfile.maximumDegreesPerSecond(
            player.getVelocity().length(),
            currentFallen
        ) * 0.05);
        float maxFrameStep = tickMaxStep * (float) frameScale;
        float distanceFactor = Math.min(
            1.0F,
            (Math.abs(yawDelta) + Math.abs(pitchDelta)) / (tickMaxStep * 2.0F)
        );
        double retainedPerTick = AutoProfileDefaults.AIM_SMOOTHING * Math.max(0.0, 1.0 - distanceFactor);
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
        double attackRange = spearReach.active()
            ? Math.max(AutoProfileDefaults.EFFECTIVE_ATTACK_RANGE, stagedSpearRange)
            : AutoProfileDefaults.EFFECTIVE_ATTACK_RANGE;
        if (eye.squaredDistanceTo(boxPoint) > attackRange * attackRange) {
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

    private boolean selectSlot(ClientPlayerEntity player, int slot) {
        if (AutoProfileDefaults.AUTO_SLOT
            && slot >= 0
            && slot < 9
            && player.getInventory().getSelectedSlot() != slot) {
            player.getInventory().setSelectedSlot(slot);
            slotReadyAt = System.currentTimeMillis() + AdaptiveTiming.slotSettleDelayMillis(timingRandom);
        }
        return player.getInventory().getSelectedSlot() == slot;
    }

    private void prepareQuell(ClientPlayerEntity player, int quellSlot) {
        int selectedSlot = player.getInventory().getSelectedSlot();
        if (selectedSlot == quellSlot) {
            return;
        }
        rememberOriginalSlot(selectedSlot);
        selectSlot(player, quellSlot);
    }

    private void rememberOriginalSlot(int selectedSlot) {
        if (originalSlot == -1) {
            originalSlot = selectedSlot;
        }
    }

    private void completeCombo(ClientPlayerEntity player) {
        lastComboTime = System.currentTimeMillis();
        slamStage = SlamStage.NONE;
        resetTicks = spearReach.active() ? 2 : 5;
    }

    private boolean restoreOriginalSlot(ClientPlayerEntity player) {
        int slot = originalSlot;
        if (AutoProfileDefaults.SWAP_BACK && slot >= 0 && slot < 9) {
            if (!selectSlot(player, slot)) {
                return false;
            }
        }
        spearReach.cancel();
        originalSlot = -1;
        spearReachTarget = null;
        stagedSpearSlot = -1;
        stagedSpearRange = AutoProfileDefaults.EFFECTIVE_ATTACK_RANGE;
        return true;
    }

    private void resetSequence(MinecraftClient client, boolean restoreSlot) {
        try {
            if (restoreSlot && client != null && client.player != null) {
                restoreOriginalSlot(client.player);
            }
        } finally {
            clearSequence();
        }
    }

    private void clearSequence() {
        resetTicks = 0;
        slamStage = SlamStage.NONE;
        originalSlot = -1;
        spearReach.cancel();
        spearReachTarget = null;
        stagedSpearSlot = -1;
        stagedSpearRange = AutoProfileDefaults.EFFECTIVE_ATTACK_RANGE;
        targetReadyAt = 0L;
        slotReadyAt = 0L;
        stunFollowupReadyAt = 0L;
        currentFallen = 0.0;
        clearTargetingState();
    }

    private void clearTargeting(ClientPlayerEntity player) {
        if (spearReach.active() || originalSlot >= 0) {
            if (!restoreOriginalSlot(player)) {
                target = null;
                lastAimFrameNanos = 0L;
                return;
            }
        }
        clearTargetingState();
    }

    private void clearTargetingState() {
        target = null;
        lastAimFrameNanos = 0L;
        targetReadyAt = 0L;
        slotReadyAt = 0L;
    }

    private boolean setTarget(ClientPlayerEntity player, PlayerEntity selected) {
        if (target != selected && spearReach.active()) {
            if (!restoreOriginalSlot(player)) {
                target = null;
                lastAimFrameNanos = 0L;
                return false;
            }
        }
        if (target != selected) {
            targetReadyAt = selected == null
                ? 0L
                : System.currentTimeMillis() + AdaptiveTiming.reactionDelayMillis(timingRandom);
        }
        target = selected;
        return true;
    }

    private boolean shouldAttemptStunSlam(PlayerEntity candidate, double fallen) {
        return AdaptiveStunPolicy.shouldAttempt(settings.stunSlam, isShielding(candidate), fallen);
    }

    private boolean stagePrimarySpearReach(ClientPlayerEntity player, int quellSlot) {
        if (!settings.useSpearReach || spearReach.active()) {
            return false;
        }
        int spearSlot = ArcSupport.findSpearSlot(player);
        if (spearSlot < 0 || quellSlot < 0) {
            return false;
        }

        int selectedSlot = player.getInventory().getSelectedSlot();
        rememberOriginalSlot(selectedSlot);
        spearReach.begin(selectedSlot);
        spearReachTarget = target;
        stagedSpearSlot = spearSlot;
        if (!selectSlot(player, spearSlot)) {
            spearReach.cancel();
            spearReachTarget = null;
            stagedSpearSlot = -1;
            return true;
        }
        stagedSpearRange = ArcSupport.maximumRange(
            player.getInventory().getStack(spearSlot),
            player,
            AutoProfileDefaults.EFFECTIVE_ATTACK_RANGE
        );
        return true;
    }

    private boolean cancelDisabledSpearReach(ClientPlayerEntity player) {
        if (!settings.useSpearReach && spearReach.active()) {
            return restoreOriginalSlot(player);
        }
        return true;
    }

    private void markPrimarySpearSynced(ClientPlayerEntity player) {
        if (spearReach.primaryNeedsSync()
            && stagedSpearSlot >= 0
            && player.getInventory().getSelectedSlot() == stagedSpearSlot) {
            spearReach.markPrimarySynced();
        }
    }

    private void markFollowupSpearSynced(ClientPlayerEntity player) {
        if (spearReach.followupNeedsSync()
            && stagedSpearSlot >= 0
            && player.getInventory().getSelectedSlot() == stagedSpearSlot) {
            spearReach.markFollowupSynced();
        }
    }

    private boolean pauseForGliding(MinecraftClient client, ClientPlayerEntity player) {
        boolean shouldPause = !GlideWorkPolicy.canWork(settings.workWithElytra, player.isGliding());
        if (!shouldPause) {
            glidePaused = false;
            return false;
        }
        if (!glidePaused) {
            glidePaused = true;
            reset(client, true);
        }
        return true;
    }

    private enum SlamStage {
        NONE,
        QUELL
    }
}

