package com.lambyvals.lumenpulse.tempo;

import com.lambyvals.lumenpulse.sight.SightMath;
import com.lambyvals.lumenpulse.GlideWorkPolicy;
import com.lambyvals.lumenpulse.TimingJitter;
import com.lambyvals.lumenpulse.emit.PulseEmitter;
import com.lambyvals.lumenpulse.profile.AutoProfileConfig;
import com.lambyvals.lumenpulse.arc.ArcSequence;
import com.lambyvals.lumenpulse.arc.ArcSupport;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.decoration.ArmorStandEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.AxeItem;
import net.minecraft.item.Items;
import net.minecraft.item.ShieldItem;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Random;
import java.util.random.RandomGenerator;

/** Owns physical-LMB-gated CPS targeting, aim, and click scheduling. */
public final class TempoController {
    private static final double FIRST_AIM_FRAME_SECONDS = 1.0 / 240.0;

    private final AutoProfileConfig.Cps settings;
    private final PulseEmitter clicks;
    private final TempoRuntimeState runtimeState;
    private final RandomGenerator aimRandom;
    private final TempoSwapState swapState = new TempoSwapState();
    private final ArcSequence spearReach = new ArcSequence();

    private Entity target;
    private Vec3d randomOffset;
    private long lastAimFrameNanos;
    private boolean runtimeActive;
    private Entity spearReachTarget;
    private int stagedSpearSlot = -1;
    private CpsComboStage comboStage = CpsComboStage.NONE;
    private long targetReadyAtNanos;
    private long slotReadyAtNanos;

    public TempoController(AutoProfileConfig.Cps settings, PulseEmitter clicks) {
        this(settings, clicks, new Random(), new Random());
    }

    TempoController(
        AutoProfileConfig.Cps settings,
        PulseEmitter clicks,
        RandomGenerator scheduleRandom,
        RandomGenerator aimRandom
    ) {
        this.settings = Objects.requireNonNull(settings);
        this.clicks = Objects.requireNonNull(clicks);
        this.runtimeState = new TempoRuntimeState(scheduleRandom);
        this.aimRandom = Objects.requireNonNull(aimRandom);
    }

    public void tick(MinecraftClient client) {
        if (!canRun(client)) {
            resetIfActive(client);
            return;
        }

        beginHoldIfNeeded();
        runtimeActive = true;
        cancelDisabledSpearReach(client);
        markPrimarySpearSynced(client.player);
        markFollowupSpearSynced(client.player);
        retainOrSelectClosestTarget(client);
        maintainQuellSelected(client);
    }

    public void renderFrame(MinecraftClient client) {
        if (!canRun(client)) {
            resetIfActive(client);
            return;
        }

        beginHoldIfNeeded();
        runtimeActive = true;
        cancelDisabledSpearReach(client);
        if (!isEligible(client, target)) {
            clearTarget(client);
        }

        long now = System.nanoTime();
        if (target != null) {
            maintainQuellSelected(client);
            focusFrame(client.player, now);
        }
        runClickScheduler(client, now);
    }

    public boolean isAutomationActive() {
        return runtimeActive;
    }

    private void beginHoldIfNeeded() {
        if (!runtimeActive) {
            runtimeState.beginHold(
                System.nanoTime(),
                settings.minimumCps,
                settings.maximumCps
            );
        }
    }

    private void focusFrame(ClientPlayerEntity player, long now) {
        double elapsedSeconds = lastAimFrameNanos == 0L
            ? FIRST_AIM_FRAME_SECONDS
            : (now - lastAimFrameNanos) / 1_000_000_000.0;
        lastAimFrameNanos = now;

        float tickProgress = MinecraftClient.getInstance().getRenderTickCounter().getTickProgress(true);
        SightMath.Rotation desired = SightMath.rotationTo(
            player.getCameraPosVec(tickProgress),
            aimPoint(target, tickProgress)
        );
        SightMath.Rotation step = SightMath.frameStep(
            player.getYaw(),
            player.getPitch(),
            desired,
            settings.speed,
            settings.sensitivity,
            elapsedSeconds,
            settings.verticalAim
        );
        player.setYaw(step.yaw());
        if (runtimeState.shouldApplyPitch(settings.verticalAim)) {
            player.setPitch(MathHelper.clamp(step.pitch(), -90.0F, 90.0F));
        }
    }

    public void reset(MinecraftClient client) {
        try {
            clearRuntimeState(client);
        } finally {
            clicks.reset(client);
        }
    }

    private boolean canRun(MinecraftClient client) {
        return ready(client)
            && client.currentScreen == null
            && physicalLeftHeld(client)
            && GlideWorkPolicy.canWork(settings.workWithElytra, client.player.isGliding())
            && (!settings.onlyWeapon || TempoWeaponClassifier.isWeapon(client.player.getMainHandStack()));
    }

    private boolean ready(MinecraftClient client) {
        return client != null
            && client.player != null
            && client.world != null
            && client.interactionManager != null;
    }

    private boolean physicalLeftHeld(MinecraftClient client) {
        return clicks.isPhysicalLeftHeld(client);
    }

    private void retainOrSelectClosestTarget(MinecraftClient client) {
        List<TempoTargetPolicy.Candidate<Entity>> candidates = new ArrayList<>();
        for (Entity candidate : client.world.getEntities()) {
            candidates.add(targetCandidate(client, candidate));
        }
        setTarget(client, TempoTargetPolicy.retainOrNearest(
            target,
            candidates,
            settings.players,
            settings.mobs,
            settings.distance
        ));
    }

    private boolean isEligible(MinecraftClient client, Entity candidate) {
        return ready(client) && candidate != null && TempoTargetPolicy.isEligible(
            targetCandidate(client, candidate),
            settings.players,
            settings.mobs,
            settings.distance
        );
    }

    private TempoTargetPolicy.Candidate<Entity> targetCandidate(MinecraftClient client, Entity candidate) {
        TempoTargetPolicy.Kind kind;
        if (!(candidate instanceof LivingEntity)) {
            kind = TempoTargetPolicy.Kind.NON_LIVING;
        } else if (candidate instanceof ArmorStandEntity) {
            kind = TempoTargetPolicy.Kind.ARMOR_STAND;
        } else if (candidate instanceof PlayerEntity) {
            kind = TempoTargetPolicy.Kind.PLAYER;
        } else {
            kind = TempoTargetPolicy.Kind.MOB;
        }

        return new TempoTargetPolicy.Candidate<>(
            candidate,
            kind,
            candidate == client.player,
            candidate.isAlive(),
            candidate.isSpectator(),
            candidate.isInvisibleTo(client.player),
            client.player.canSee(candidate),
            client.player.squaredDistanceTo(candidate)
        );
    }

    private void setTarget(MinecraftClient client, Entity selected) {
        if (runtimeState.setTargetIdentity(selected)) {
            restoreSpearReachSlot(client, false);
            restoreOriginalSlot(client);
            comboStage = CpsComboStage.NONE;
            target = selected;
            randomOffset = null;
            lastAimFrameNanos = 0L;
            targetReadyAtNanos = selected == null
                ? 0L
                : System.nanoTime() + millisToNanos(TimingJitter.reactionDelayMillis(aimRandom));
        }
    }

    private Vec3d aimPoint(Entity candidate, float tickProgress) {
        Box currentBox = SightMath.interpolateBox(
            candidate.getBoundingBox(),
            new Vec3d(candidate.getX(), candidate.getY(), candidate.getZ()),
            candidate.getLerpedPos(tickProgress)
        );
        Vec3d currentCenter = currentBox.getCenter();
        Vec3d predictedCenter = SightMath.predict(currentCenter, candidate.getVelocity(), settings.prediction);
        Box predictedBox = currentBox.offset(predictedCenter.subtract(currentCenter));

        if (settings.aimPosition == AutoProfileConfig.AimPosition.CENTER) {
            return SightMath.center(predictedBox);
        }

        if (randomOffset == null || !runtimeState.isRandomPointValid()) {
            Vec3d sampled = SightMath.randomPoint(predictedBox, aimRandom);
            randomOffset = new Vec3d(
                sampled.x - predictedBox.minX,
                sampled.y - predictedBox.minY,
                sampled.z - predictedBox.minZ
            );
            runtimeState.markRandomPointSampled();
        }
        return new Vec3d(
            predictedBox.minX + randomOffset.x,
            predictedBox.minY + randomOffset.y,
            predictedBox.minZ + randomOffset.z
        );
    }

    private void runClickScheduler(MinecraftClient client, long nowNanos) {
        if (comboStage == CpsComboStage.QUELL_FOLLOWUP) {
            continueStunSlam(client);
            return;
        }
        if (comboStage == CpsComboStage.AXE_PENDING
            && !shouldBeginStunSlam(client, classifyCrosshair(client))) {
            cancelStunSlam(client);
            return;
        }

        TempoRuntimeState.Pulse pulse = runtimeState.duePulse(nowNanos);
        if (pulse == TempoRuntimeState.Pulse.NONE) {
            return;
        }
        if (target == null || findRiveSlot(client.player) < 0) {
            return;
        }
        if (nowNanos < targetReadyAtNanos || nowNanos < slotReadyAtNanos) {
            return;
        }

        TempoPolicy.Crosshair crosshair = classifyCrosshair(client);
        TempoPolicy.Route plannedAction = TempoPolicy.choose(
            settings.hitMode,
            target != null,
            crosshair,
            !client.player.isOnGround()
        );
        if (plannedAction == TempoPolicy.Route.NONE) {
            return;
        }

        if (crosshair == TempoPolicy.Crosshair.SELECTED_TARGET
            && shouldUseSpearReach(client)
            && !spearReach.active()) {
            stageSpearReach(client);
            return;
        }

        boolean executed = performClick(client);
        runtimeState.recordPulseResult(
            pulse,
            executed,
            nowNanos,
            settings.minimumCps,
            settings.maximumCps,
            settings.doubleClickChance
        );
        if (executed) {
            randomOffset = null;
        }
    }

    private boolean performClick(MinecraftClient client) {
        TempoPolicy.Crosshair crosshair = classifyCrosshair(client);

        if (shouldBeginStunSlam(client, crosshair)) {
            return beginStunSlam(client);
        }

        if (spearReach.active() && target == spearReachTarget) {
            return performSpearReachClick(client, crosshair);
        }

        TempoPolicy.Route action = TempoPolicy.choose(
            settings.hitMode,
            target != null,
            crosshair,
            !client.player.isOnGround()
        );
        Entity clickTarget = client.crosshairTarget instanceof EntityHitResult hit
            ? hit.getEntity()
            : null;
        maintainQuellSelected(client);
        if (System.nanoTime() < slotReadyAtNanos) {
            return false;
        }
        return switch (action) {
            case NONE -> false;
            case SELECTED_TARGET_ROUTE -> clicks.attackCps(client, target, settings.clickSimulation);
            case ALWAYS_VANILLA -> clicks.attackCps(client, clickTarget, settings.clickSimulation);
            case ALWAYS_BLOCK_SAFE -> false;
        };
    }

    private TempoPolicy.Crosshair classifyCrosshair(MinecraftClient client) {
        if (client.crosshairTarget instanceof BlockHitResult) {
            return TempoPolicy.Crosshair.BLOCK;
        } else if (client.crosshairTarget instanceof EntityHitResult hit) {
            return hit.getEntity() == target
                ? TempoPolicy.Crosshair.SELECTED_TARGET
                : TempoPolicy.Crosshair.OTHER_ENTITY;
        }
        return TempoPolicy.Crosshair.MISS;
    }

    private boolean shouldBeginStunSlam(MinecraftClient client, TempoPolicy.Crosshair crosshair) {
        boolean targetIsPlayer = target instanceof PlayerEntity;
        boolean shielding = targetIsPlayer && isShielding((PlayerEntity) target);
        boolean spearReady = target == spearReachTarget && spearReach.primaryReady();
        return TempoStunPolicy.shouldStart(
            settings.stunSlam,
            crosshair == TempoPolicy.Crosshair.SELECTED_TARGET,
            targetIsPlayer,
            shielding,
            findAxeSlot(client.player) >= 0,
            findRiveSlot(client.player) >= 0,
            spearReach.active(),
            spearReady
        );
    }

    private boolean beginStunSlam(MinecraftClient client) {
        int axeSlot = findAxeSlot(client.player);
        if (axeSlot < 0) {
            return false;
        }

        int selectedSlot = client.player.getInventory().getSelectedSlot();
        if (!spearReach.active()) {
            swapState.remember(selectedSlot);
        }
        comboStage = CpsComboStage.AXE_PENDING;
        if (!selectCombatSlot(client.player, axeSlot)) {
            return false;
        }
        boolean executed = clicks.attackCps(client, target, settings.clickSimulation);
        if (!executed) {
            client.player.getInventory().setSelectedSlot(selectedSlot);
            return false;
        }

        if (spearReach.primaryReady()) {
            spearReach.requireFollowup();
        }
        comboStage = CpsComboStage.QUELL_FOLLOWUP;
        return true;
    }

    private void continueStunSlam(MinecraftClient client) {
        if (!(target instanceof PlayerEntity playerTarget) || !isEligible(client, playerTarget)) {
            cancelStunSlam(client);
            return;
        }

        // Stage the second spear before checking the crosshair again. The axe
        // can have shorter reach, so checking while it is selected could leave
        // the sequence stuck on the axe at spear-only distances.
        if (spearReach.followupNeedsSpear()) {
            int spearSlot = ArcSupport.findSpearSlot(client.player);
            if (spearSlot < 0) {
                cancelStunSlam(client);
                return;
            }
            stagedSpearSlot = spearSlot;
            selectCombatSlot(client.player, spearSlot);
            spearReach.markFollowupSpearStaged();
            return;
        }

        if (spearReach.followupNeedsSync()) {
            return;
        }

        if (!(client.crosshairTarget instanceof EntityHitResult hit)
            || hit.getEntity() != playerTarget) {
            return;
        }

        int quellSlot = findRiveSlot(client.player);
        if (quellSlot < 0) {
            cancelStunSlam(client);
            return;
        }

        int selectedSlot = client.player.getInventory().getSelectedSlot();
        if (!selectCombatSlot(client.player, quellSlot)) {
            return;
        }
        boolean executed = clicks.attackCps(client, target, settings.clickSimulation);
        if (!executed) {
            client.player.getInventory().setSelectedSlot(selectedSlot);
            return;
        }

        comboStage = CpsComboStage.NONE;
        if (spearReach.active()) {
            restoreSpearReachSlot(client, true);
        }
    }

    private void cancelStunSlam(MinecraftClient client) {
        comboStage = CpsComboStage.NONE;
        restoreSpearReachSlot(client, false);
        restoreOriginalSlot(client);
    }

    private boolean isShielding(PlayerEntity candidate) {
        return candidate.isBlocking()
            || (candidate.isUsingItem() && candidate.getActiveItem().getItem() instanceof ShieldItem);
    }

    private void resetIfActive(MinecraftClient client) {
        if (runtimeActive || runtimeState.hasRuntimeState()) {
            reset(client);
        } else {
            clearRuntimeState(client);
        }
    }

    private void clearRuntimeState(MinecraftClient client) {
        runtimeActive = false;
        clearTarget(client);
        runtimeState.reset();
    }

    private void clearTarget(MinecraftClient client) {
        restoreSpearReachSlot(client, false);
        restoreOriginalSlot(client);
        runtimeState.setTargetIdentity(null);
        comboStage = CpsComboStage.NONE;
        target = null;
        randomOffset = null;
        lastAimFrameNanos = 0L;
        targetReadyAtNanos = 0L;
        slotReadyAtNanos = 0L;
    }

    private boolean maintainQuellSelected(MinecraftClient client) {
        if (target == null) {
            return false;
        }
        if (spearReach.active() || comboStage != CpsComboStage.NONE) {
            return true;
        }

        ClientPlayerEntity player = client.player;
        int selectedSlot = player.getInventory().getSelectedSlot();
        if (player.getInventory().getStack(selectedSlot).isOf(Items.MACE)) {
            return true;
        }

        int quellSlot = findRiveSlot(player);
        if (quellSlot < 0) {
            return false;
        }
        swapState.remember(selectedSlot);
        selectCombatSlot(player, quellSlot);
        return true;
    }

    private void restoreOriginalSlot(MinecraftClient client) {
        int slot = swapState.takeRestoreSlot();
        if (slot >= 0 && slot < 9 && client != null && client.player != null) {
            client.player.getInventory().setSelectedSlot(slot);
        }
    }

    private boolean shouldUseSpearReach(MinecraftClient client) {
        return settings.useSpearReach
            && target instanceof PlayerEntity
            && ArcSupport.findSpearSlot(client.player) >= 0
            && findRiveSlot(client.player) >= 0;
    }

    private void stageSpearReach(MinecraftClient client) {
        int spearSlot = ArcSupport.findSpearSlot(client.player);
        if (spearSlot < 0 || findRiveSlot(client.player) < 0) {
            return;
        }

        int selectedSlot = client.player.getInventory().getSelectedSlot();
        if (spearReach.begin(selectedSlot)) {
            spearReachTarget = target;
            stagedSpearSlot = spearSlot;
            selectCombatSlot(client.player, spearSlot);
        }
    }

    private boolean performSpearReachClick(MinecraftClient client, TempoPolicy.Crosshair crosshair) {
        if (!spearReach.primaryReady() || crosshair != TempoPolicy.Crosshair.SELECTED_TARGET) {
            return false;
        }

        int quellSlot = findRiveSlot(client.player);
        if (quellSlot < 0) {
            restoreSpearReachSlot(client, false);
            return false;
        }

        if (!selectCombatSlot(client.player, quellSlot)) {
            return false;
        }
        boolean executed = clicks.attackCps(client, target, settings.clickSimulation);
        if (executed) {
            restoreSpearReachSlot(client, true);
        } else if (stagedSpearSlot >= 0) {
            client.player.getInventory().setSelectedSlot(stagedSpearSlot);
        }
        return executed;
    }

    private int findRiveSlot(ClientPlayerEntity player) {
        for (int slot = 0; slot < 9; slot++) {
            if (player.getInventory().getStack(slot).isOf(Items.MACE)) {
                return slot;
            }
        }
        return -1;
    }

    private boolean selectCombatSlot(ClientPlayerEntity player, int slot) {
        if (player.getInventory().getSelectedSlot() != slot) {
            player.getInventory().setSelectedSlot(slot);
            slotReadyAtNanos = System.nanoTime()
                + millisToNanos(TimingJitter.slotSettleDelayMillis(aimRandom));
            return false;
        }
        return System.nanoTime() >= slotReadyAtNanos;
    }

    private long millisToNanos(long millis) {
        return millis * 1_000_000L;
    }

    private int findAxeSlot(ClientPlayerEntity player) {
        for (int slot = 0; slot < 9; slot++) {
            if (player.getInventory().getStack(slot).getItem() instanceof AxeItem) {
                return slot;
            }
        }
        return -1;
    }

    private void cancelDisabledSpearReach(MinecraftClient client) {
        if (!settings.useSpearReach && spearReach.active()) {
            restoreSpearReachSlot(client, false);
        }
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

    private void restoreSpearReachSlot(MinecraftClient client, boolean completed) {
        if (!spearReach.active()) {
            return;
        }
        int slot = completed ? spearReach.finish() : spearReach.cancel();
        if (slot >= 0 && slot < 9 && client != null && client.player != null) {
            client.player.getInventory().setSelectedSlot(slot);
        }
        spearReachTarget = null;
        stagedSpearSlot = -1;
    }

    private enum CpsComboStage {
        NONE,
        AXE_PENDING,
        QUELL_FOLLOWUP
    }
}

