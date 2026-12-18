package com.lambyvals.lambdaclick;

import dev.renderbridge.config.SettingEntry;
import dev.renderbridge.feature.attack.BufferSwapHelper;
import dev.renderbridge.feature.attack.quell.event.EventPriority;
import dev.renderbridge.feature.attack.quell.event.Subscribe;
import dev.renderbridge.feature.attack.quell.event.input.AttackKeyEvent;
import dev.renderbridge.feature.attack.quell.event.input.HandleInputEvent;
import dev.renderbridge.feature.attack.quell.event.input.HotbarKeyEvent;
import dev.renderbridge.feature.attack.quell.event.input.MouseMovementEvent;
import dev.renderbridge.feature.attack.quell.event.input.UseKeyEvent;
import dev.renderbridge.feature.attack.quell.handlers.DeferredActionQueue;
import dev.renderbridge.feature.attack.quell.handlers.ServerFallDistanceTracker;
import dev.renderbridge.feature.attack.quell.handlers.rotation.AimTransition;
import dev.renderbridge.feature.attack.quell.handlers.rotation.RotationPriority;
import dev.renderbridge.feature.attack.quell.handlers.rotation.RotationSettings;
import dev.renderbridge.feature.attack.quell.handlers.rotation.RotationVisibility;
import dev.renderbridge.feature.attack.quell.modules.Module;
import dev.renderbridge.feature.attack.quell.modules.ModuleCategory;
import dev.renderbridge.feature.attack.quell.modules.ModuleInfo;
import dev.renderbridge.feature.attack.quell.render.bridge.MinecraftRenderState;
import dev.renderbridge.feature.attack.quell.settings.BooleanSetting;
import dev.renderbridge.feature.attack.quell.settings.ChoiceSetting;
import dev.renderbridge.feature.attack.quell.settings.FloatRangeSetting;
import dev.renderbridge.feature.attack.quell.settings.FloatSetting;
import dev.renderbridge.feature.attack.quell.utils.CooldownTimer;
import dev.renderbridge.feature.attack.quell.utils.interaction.ActionReadiness;
import dev.renderbridge.feature.attack.quell.utils.items.InventoryItems;
import dev.renderbridge.feature.attack.quell.utils.simulation.FallSample;
import dev.renderbridge.feature.attack.quell.utils.simulation.MovementSimulation;
import dev.renderbridge.feature.attack.quell.utils.simulation.TickWindow;
import dev.renderbridge.feature.attack.quell.utils.targeting.AimPointMode;
import dev.renderbridge.feature.attack.quell.utils.targeting.AimPointSettings;
import dev.renderbridge.feature.attack.quell.utils.targeting.EntityRaycasts;
import dev.renderbridge.feature.attack.quell.utils.targeting.TargetSelection;
import dev.renderbridge.engine.DynamicLightingEngine;
import dev.renderbridge.feature.FeatureCategory;
import dev.renderbridge.util.ProtectedText;
import dev.renderbridge.util.WorldUtils;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Items;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.List;

/** Echo's mace flight controller hosted in Remu's Quell event runtime. */
public final class ConeHelper extends Module {
    private static final CharSequence LEGIT = ProtectedText.fromInts(new int[]{82,114,107,108,118});
    private static final CharSequence NORMAL = ProtectedText.fromInts(new int[]{80,120,126,104,99,87});
    private static final CharSequence SILENT = ProtectedText.fromInts(new int[]{77,126,96,96,108,79});
    private static final CharSequence STRAIGHT = ProtectedText.fromInts(new int[]{77,99,126,100,107,92,88,93});
    private static final CharSequence CLOSEST = ProtectedText.fromInts(new int[]{93,123,99,118,103,72,68});
    private static final CharSequence LATE = ProtectedText.fromInts(new int[]{82,118,120,96});
    private static final CharSequence NORMAL_TIMING = ProtectedText.fromInts(new int[]{80,120,126,104,99,87});

    private static final int EQUIPMENT_USE_TICK = 2;
    private static final int EQUIPMENT_FINISH_TICK = 4;
    private static final int MINIMUM_PREDICTED_HIT_TICK = 3;
    private static final int AIM_PREDICTION_TICKS = 6;
    private static final int GLIDE_END_TIMEOUT_TICKS = 8;
    private static final double MINIMUM_SMASH_DISTANCE = 1.5;

    private final FloatRangeSetting cps = new FloatRangeSetting(ProtectedText.fromInts(new int[]{93,71,95}), 6.0F, 12.0F, 1.0F, 20.0F, 0.5F);
    private final BooleanSetting autoAim = new BooleanSetting(ProtectedText.fromInts(new int[]{95,98,120,106,34,122,89,68}), false);
    private final ChoiceSetting aimMode = new ChoiceSetting(ProtectedText.fromInts(new int[]{95,126,97,37,79,84,84,76}), LEGIT, new CharSequence[]{LEGIT, NORMAL, SILENT});
    private final ChoiceSetting aimVector = new ChoiceSetting(ProtectedText.fromInts(new int[]{95,126,97,37,84,94,83,93,73,45}), STRAIGHT, new CharSequence[]{STRAIGHT, CLOSEST});
    private final BooleanSetting throughWalls = new BooleanSetting(ProtectedText.fromInts(new int[]{74,127,126,106,119,92,88,9,113,62,56,33,57}), false);
    private final FloatSetting lateralSpeed = new FloatSetting(ProtectedText.fromInts(new int[]{86,120,126,108,120,84,94,93,71,51,116,30,58,38,29,21}), 2.0F, 0.0F, 10.0F, 0.1F);
    private final FloatSetting riseSpeed = new FloatSetting(ProtectedText.fromInts(new int[]{72,114,126,113,107,88,81,69,6,12,36,40,47,39}), 2.0F, 0.0F, 10.0F, 0.1F);
    private final FloatSetting range = new FloatSetting(ProtectedText.fromInts(new int[]{76,118,98,98,103}), 6.0F, 1.0F, 50.0F, 0.1F);
    private final FloatSetting yawFov = new FloatSetting(ProtectedText.fromInts(new int[]{71,118,123,37,68,116,102}), 90.0F, 0.0F, 360.0F, 1.0F);
    private final FloatSetting pitchFov = new FloatSetting(ProtectedText.fromInts(new int[]{78,126,120,102,106,27,118,102,112}), 90.0F, 0.0F, 180.0F, 1.0F);
    private final FloatSetting multipoint = new FloatSetting(ProtectedText.fromInts(new int[]{83,98,96,113,107,75,95,64,72,43}), 50.0F, 0.0F, 100.0F, 1.0F);
    private static final double FALL_DISTANCE = 1.5D;
    private final BooleanSetting automaticallyUnequipElytra = new BooleanSetting(ProtectedText.fromInts(new int[]{95,98,120,106,111,90,68,64,69,62,56,33,51,99,45,31,11,22,233,252,226,171,197,213,207,219,214,188}), false);
    private final ChoiceSetting unequipTiming = new ChoiceSetting(ProtectedText.fromInts(new int[]{75,121,105,116,119,82,64,9,114,54,57,36,36,36}), LATE, new CharSequence[]{NORMAL_TIMING, LATE});
    private final FloatSetting lateWindow = new FloatSetting(ProtectedText.fromInts(new int[]{82,118,120,96,34,108,89,71,66,48,35}), 6.0F, 5.0F, 12.0F, 1.0F);
    private final BooleanSetting reEquipElytra = new BooleanSetting(ProtectedText.fromInts(new int[]{76,114,33,64,115,78,89,89,6,26,56,52,62,49,25}), false);

    private final CooldownTimer attackTimer = new CooldownTimer();
    private final ActionReadiness actionReadiness = new ActionReadiness();
    private long strikeDelayMillis;
    private int originalSlot = -1;
    private int equipmentSlot = -1;
    private int equipmentStageTicks;
    private boolean reEquippingElytra;
    private boolean equipmentUseIssued;
    private boolean chestplateSwapObserved;
    private ClientPlayerEntity trackedPlayer;
    private MaceFlightState flightState = MaceFlightState.IDLE;
    private int glideEndWaitTicks;

    public ConeHelper() {
        super(new ModuleInfo(ProtectedText.fromInts(new int[]{0x5F,0x62,0x78,0x6A,0x22,0x76,0x51,0x4A,0x43}), ProtectedText.fromInts(new int[]{0x5F,0x7E,0x7E,0x28,0x6D,0x55,0x5C,0x50,0x06,0x2B,0x26,0x24,0x2D,0x24,0x1D,0x03,0x0C,0x08,0xE8,0xB5,0xF4,0xE4,0xF2,0x99,0xDB,0xCE,0xC7,0xB8,0xFA,0xBB,0xA1,0xB5,0x8D}), ModuleCategory.COMBAT));
        // The shared swap pipeline is a required impact dependency. It stays internal
        // so the feature cannot be enabled without its swap path.
        settings.add(cps); settings.add(autoAim); settings.add(aimMode); settings.add(aimVector); settings.add(throughWalls);
        settings.add(lateralSpeed); settings.add(riseSpeed); settings.add(range); settings.add(yawFov); settings.add(pitchFov); settings.add(multipoint);
        settings.add(automaticallyUnequipElytra); settings.add(unequipTiming); settings.add(lateWindow); settings.add(reEquipElytra);
        describeSettings();
        finishSettings();
        List<SettingEntry<?>> ordered = new ArrayList<>(List.of(autoAim.row, aimMode.row, aimVector.row, throughWalls.row, cps.row, lateralSpeed.row, riseSpeed.row, range.row, yawFov.row, pitchFov.row, multipoint.row));
        getSettings().removeAll(ordered); getSettings().addAll(0, ordered);
        getSettings().removeAll(List.of(automaticallyUnequipElytra.row, unequipTiming.row, lateWindow.row, reEquipElytra.row));
        postInitialize();
    }

    @Override public void postInitialize() {
        aimMode.row.setVisible(() -> autoAim.getValue()); aimVector.row.setVisible(false); throughWalls.row.setVisible(() -> autoAim.getValue());
        lateralSpeed.row.setVisible(() -> autoAim.getValue()); riseSpeed.row.setVisible(() -> autoAim.getValue()); range.row.setVisible(() -> autoAim.getValue());
        yawFov.row.setVisible(() -> autoAim.getValue()); pitchFov.row.setVisible(() -> autoAim.getValue()); multipoint.row.setVisible(() -> autoAim.getValue());
        unequipTiming.row.setVisible(() -> automaticallyUnequipElytra.getValue()); lateWindow.row.setVisible(() -> automaticallyUnequipElytra.getValue() && unequipTiming.isSelected(LATE)); reEquipElytra.row.setVisible(() -> automaticallyUnequipElytra.getValue());
    }

    private void describeSettings() {
        cps.description(ProtectedText.fromInts(new int[]{95,99,120,100,97,80,16,93,79,50,61,35,45,99,10,16,0,0,249,181,251,229,160,218,218,198,199,182,169,243,184,164,140,215,159,128,129,116,126,109,40}));
        autoAim.description(ProtectedText.fromInts(new int[]{95,126,97,118,34,90,68,9,71,127,34,44,38,42,28,81,26,6,238,242,247,255,160,221,195,221,205,179,189,243,188,169,155,215,138,132,142,119,121,103,97,31,85,89,94,66,59,58,110,48,21,27,22,4,23,183}));
        aimMode.description(ProtectedText.fromInts(new int[]{93,127,99,106,113,94,16,95,79,44,61,47,38,38,88,20,15,20,249,241,178,234,233,212,154,143,210,180,169,186,170,173,155,215,130,132,150,110,98,104,106,31,85,68,71,15,120,62,60,103,15,28,30,14,14,237,182,234,229,206,223,215,136,192,183,186,226}));
        aimVector.description(ProtectedText.fromInts(new int[]{93,127,99,106,113,94,67,9,82,55,49,109,57,55,10,16,7,0,244,225,178,233,239,221,207,143,212,178,179,189,188,225,145,133,204,145,138,126,48,103,99,94,70,72,89,87,120,39,39,52,21,23,30,14,64,233,249,230,234,201,148}));
        throughWalls.description(ProtectedText.fromInts(new int[]{95,123,96,106,117,72,16,93,71,45,51,40,62,99,8,30,7,9,232,230,178,255,232,216,194,143,197,175,191,243,166,174,138,215,136,140,144,126,115,125,106,70,20,91,67,80,49,51,34,34,82}));
        lateralSpeed.description(ProtectedText.fromInts(new int[]{83,118,116,108,111,78,93,9,78,48,38,36,48,44,22,5,15,11,188,231,253,255,225,205,223,192,202,253,185,187,169,175,153,146,204,149,135,105,48,125,111,92,95,3}));
        riseSpeed.description(ProtectedText.fromInts(new int[]{83,118,116,108,111,78,93,9,80,58,38,57,35,32,25,29,78,21,243,225,243,255,233,214,216,143,199,181,187,189,175,164,222,135,137,151,194,111,121,106,109,17}));
        range.description(ProtectedText.fromInts(new int[]{83,118,116,108,111,78,93,9,82,62,38,42,47,55,88,16,0,3,188,229,224,238,228,208,213,219,205,178,180,243,172,168,141,131,141,139,129,126,48,96,104,31,86,65,69,64,51,34,96}));
        yawFov.description(ProtectedText.fromInts(new int[]{86,120,126,108,120,84,94,93,71,51,116,43,35,38,20,21,78,8,250,181,228,226,229,206,150,218,215,184,190,243,174,174,140,215,152,132,144,124,117,125,38,76,81,65,79,64,44,56,33,41,82}));
        pitchFov.description(ProtectedText.fromInts(new int[]{72,114,126,113,107,88,81,69,6,57,61,40,38,39,88,30,8,71,234,252,247,252,160,204,197,202,192,253,188,188,186,225,138,150,158,130,135,111,48,122,99,83,81,78,94,74,55,63,96}));
        multipoint.description(ProtectedText.fromInts(new int[]{92,123,105,107,102,72,16,93,78,58,116,44,35,46,88,1,1,14,242,225,178,255,239,206,215,221,192,253,174,187,173,225,157,155,131,150,135,104,100,41,118,80,93,67,94,3,55,63,110,51,20,16,82,31,1,235,241,234,240,157,210,218,220,195,177,175,226}));
        automaticallyUnequipElytra.description(ProtectedText.fromInts(new int[]{74,114,97,117,109,73,81,91,79,51,45,109,47,50,13,24,30,20,188,244,178,232,232,220,197,219,212,177,187,167,173,225,137,159,137,139,194,122,48,121,116,90,80,68,73,87,61,53,110,42,29,22,23,75,9,244,230,238,231,201,154,218,219,129,174,184,191,182,171,153,156,140,200}));
        unequipTiming.description(ProtectedText.fromInts(new int[]{93,127,99,106,113,94,16,64,75,50,49,41,35,34,12,20,78,23,238,240,226,234,242,216,194,198,203,179,250,188,186,225,137,150,133,145,194,110,126,125,111,83,20,89,66,70,120,61,47,51,25,85,27,6,16,248,245,251,164,202,211,221,204,206,169,249}));
        lateWindow.description(ProtectedText.fromInts(new int[]{83,118,116,108,111,78,93,9,86,45,49,41,35,32,12,20,10,71,232,252,241,224,243,153,212,202,208,170,191,182,166,225,138,159,137,197,131,105,125,102,116,31,71,90,75,83,120,48,32,35,92,28,31,27,1,250,226,161}));
        reEquipElytra.description(ProtectedText.fromInts(new int[]{76,114,127,113,109,73,85,90,6,43,60,40,106,38,20,8,26,21,253,181,243,237,244,220,196,143,208,181,191,243,172,168,136,146,204,128,140,127,99,41,117,94,82,72,70,90,118}));
    }

    @Override public void onEnable() {
        resetFlightState(true);
        BufferSwapHelper swap = DynamicLightingEngine.INSTANCE.getFeatureRegistry().getModule(BufferSwapHelper.class);
        if (swap != null) swap.acquireBackground(this);
        super.onEnable();
    }

    @Override public void onDisable() {
        if (!isOutsideWorld()) restoreEquipmentSlot();
        BufferSwapHelper swap = DynamicLightingEngine.INSTANCE.getFeatureRegistry().getModule(BufferSwapHelper.class);
        if (swap != null) swap.releaseBackground(this);
        resetFlightState(true);
        releaseOrCancelRotation();
        super.onDisable();
    }

    @Subscribe
    private void onMouseMovement(MouseMovementEvent.Post event) {
        if (!autoAim.getValue()) { if (rotations().isOwnedBy(this)) releaseOrCancelRotation(); return; }
        if (isOutsideWorld() || MinecraftRenderState.getScreen() != null) { rotations().beginReturn(this); return; }
        if (client.player.isGliding() || client.player.isOnGround() || !(client.player.getVelocity().y < 0.0) || hasEquipmentSwap()) { releaseOrCancelRotation(); return; }
        if (!canUseMace()) { if (isSilentMode() && rotations().isOwnedBy(this) && BufferSwapHelper.hasPendingSwap()) return; releaseOrCancelRotation(); return; }
        boolean ready = isSmashReady(); MaceImpactPrediction prediction = ready ? null : predictImpact(AIM_PREDICTION_TICKS);
        if (!ready && prediction == null) { releaseOrCancelRotation(); return; }
        LivingEntity target = prediction == null ? null : TargetSelection.resolveTarget(prediction.target());
        if (target == null) target = selectAimTarget();
        if (target == null) { releaseOrCancelRotation(); return; }
        boolean accepted = prediction != null && prediction.target() == target
                ? rotations().aim(this, RotationPriority.HIGH, MovementSimulation.predictedAimPoint(target, prediction.impactTick()), rotationSettings())
                : target instanceof PlayerEntity
                    ? rotations().aim(this, RotationPriority.HIGH, legacyAimPoint(target), rotationSettings())
                    : rotations().aim(this, RotationPriority.HIGH, target, aimPointSettings(), rotationSettings());
        if (!accepted) releaseOrCancelRotation();
    }

    @Subscribe(priority = EventPriority.HIGH)
    private void onHandleInput(HandleInputEvent.Pre event) {
        if (trackedPlayer != client.player) { resetFlightState(true); trackedPlayer = client.player; }
        BufferSwapHelper swap = DynamicLightingEngine.INSTANCE.getFeatureRegistry().getModule(BufferSwapHelper.class);
        if (swap != null) {
            swap.acquireBackground(this);
        }
        if (isOutsideWorld() || MinecraftRenderState.getScreen() != null) return;
        if (!client.player.isAlive()) { resetFlightState(true); return; }
        // Equipment automation is retired; impact prediction continues from native fall state.
    }

    @Subscribe
    private void onHotbarKey(HotbarKeyEvent event) {
        if (event.slot != 0 || isOutsideWorld() || MinecraftRenderState.getScreen() != null) return;
        if (InventoryItems.mainHandStack().isOf(Items.MACE) || hasEquipmentSwap() || DeferredActionQueue.hasPendingActions()) return;
        if (client.player.isUsingItem() && InventoryItems.isSpear(client.player.getActiveItem().getItem())) return;
        if (!isSmashReady() || !attackTimer.hasElapsedMillis((double) strikeDelayMillis)) return;
        LivingEntity target = attackTarget(); if (target == null) return;
        BufferSwapHelper swap = DynamicLightingEngine.INSTANCE.getFeatureRegistry().getModule(BufferSwapHelper.class);
        if (swap == null || !swap.isOperational() || !swap.requestQuellSwap(target)) return;
        resetAttackTimer();
    }

    @Subscribe
    private void onAttackKey(AttackKeyEvent event) {
        if (isOutsideWorld() || MinecraftRenderState.getScreen() != null || hasEquipmentSwap() || DeferredActionQueue.hasPendingActions() || !isSmashReady()) return;
        if (attackTarget() == null || !canUseMace() || !attackTimer.hasElapsedMillis((double) strikeDelayMillis)) return;
        event.addClick(); resetAttackTimer();
    }

    @Subscribe
    private void onUseKey(UseKeyEvent event) {
        if (!hasEquipmentSwap() || isOutsideWorld() || equipmentStageTicks != EQUIPMENT_USE_TICK || equipmentUseIssued || client.player.getInventory().getSelectedSlot() != equipmentSlot) return;
        boolean matches = reEquippingElytra ? InventoryItems.mainHandStack().isOf(Items.ELYTRA) : InventoryItems.holdsChestplateInMainHand();
        if (!matches) return;
        if (!event.hasClicks()) event.addClick(); equipmentUseIssued = true;
    }

    private void updateDive() {
        if (!automaticallyUnequipElytra.getValue()) { restoreEquipmentSlot(); resetFlightState(true); return; }
        updateReequipReadiness();
        if (hasEquipmentSwap(false)) { updateUnequip(); return; }
        if (hasEquipmentSwap(true)) { updateReequip(); return; }
        if (!client.player.isGliding()) { tryReequip(); resetFlightState(false); return; }
        if (flightState == MaceFlightState.WAITING_FOR_GLIDE_END) { if (++glideEndWaitTicks > GLIDE_END_TIMEOUT_TICKS) flightState = MaceFlightState.ABORTED_THIS_FLIGHT; return; }
        if (flightState == MaceFlightState.ABORTED_THIS_FLIGHT) return;
        if (DeferredActionQueue.hasPendingActions() || client.player.isUsingItem() || client.player.isTouchingWater() || client.player.isInLava()) return;
        if (InventoryItems.findMaceWithEnchantmentInHotbar(null, true) == -1) return;
        int chestplate = InventoryItems.findChestplateInHotbar(); if (chestplate == -1 || !shouldStartUnequip()) return;
        startEquipmentSwap(chestplate, false); if (!hasEquipmentSwap()) flightState = MaceFlightState.ABORTED_THIS_FLIGHT;
    }

    private void updateUnequip() {
        if (client.player.getInventory().getSelectedSlot() != equipmentSlot) { boolean observed = observeChestplateSwap(); clearEquipmentSwapState(); finishUnequip(observed); return; }
        observeChestplateSwap();
        if (!client.player.isGliding() && !chestplateSwapObserved && equipmentStageTicks < EQUIPMENT_USE_TICK) { restoreEquipmentSlot(); resetFlightState(false); return; }
        if (++equipmentStageTicks < EQUIPMENT_FINISH_TICK) return;
        boolean observed = chestplateSwapObserved; restoreEquipmentSlot(); finishUnequip(observed);
    }

    private boolean observeChestplateSwap() {
        if (chestplateSwapObserved || equipmentSlot < 0) return chestplateSwapObserved;
        chestplateSwapObserved = !InventoryItems.wearsElytra() && client.player.getInventory().getStack(equipmentSlot).isOf(Items.ELYTRA);
        if (chestplateSwapObserved && reEquipElytra.getValue()) { actionReadiness.beginWaiting(); updateReequipReadiness(); }
        return chestplateSwapObserved;
    }

    private void finishUnequip(boolean observed) {
        flightState = observed ? MaceFlightState.WAITING_FOR_GLIDE_END : MaceFlightState.ABORTED_THIS_FLIGHT; glideEndWaitTicks = 0;
        if (!observed) actionReadiness.reset(); if (!client.player.isGliding()) resetFlightState(false);
    }

    private void updateReequip() {
        if (client.player.getInventory().getSelectedSlot() != equipmentSlot) { clearEquipmentSwapState(); actionReadiness.reset(); return; }
        if (++equipmentStageTicks < EQUIPMENT_FINISH_TICK) return; restoreEquipmentSlot(); actionReadiness.reset();
    }

    private void updateReequipReadiness() {
        if (!reEquipElytra.getValue() || InventoryItems.wearsElytra()) { actionReadiness.reset(); return; }
        if (client.player.isGliding()) return;
        boolean supported = client.player.isOnGround() || client.player.isTouchingWater() || client.player.isInLava() || client.player.isClimbing();
        actionReadiness.update(client.player.getY() - client.player.lastY, supported);
    }

    private void tryReequip() {
        if (!actionReadiness.isReady() || DeferredActionQueue.hasPendingActions() || client.player.isUsingItem()) return;
        int elytra = InventoryItems.findStackInHotbar(stack -> stack.isOf(Items.ELYTRA));
        if (elytra == -1) { actionReadiness.reset(); return; }
        startEquipmentSwap(elytra, true);
    }

    private void startEquipmentSwap(int slot, boolean reEquip) {
        if (hasEquipmentSwap() || DeferredActionQueue.hasPendingActions()) return;
        int currentSlot = client.player.getInventory().getSelectedSlot();
        if (currentSlot != slot && !DeferredActionQueue.select(this, slot, -1, false)) return;
        originalSlot = currentSlot; equipmentSlot = slot; equipmentStageTicks = 0; reEquippingElytra = reEquip; equipmentUseIssued = false; chestplateSwapObserved = false;
    }

    private boolean shouldStartUnequip() {
        if (unequipTiming.isSelected(LATE)) return shouldStartLateUnequip();
        List<FallSample> immediate = MovementSimulation.fallSamples(0), delayed = MovementSimulation.fallSamples(1);
        if (immediate.size() <= 1 || delayed.size() <= 1) return false;
        Box bounds = MovementSimulation.sampleBounds(immediate).union(MovementSimulation.sampleBounds(delayed)); double minimumFall = MINIMUM_SMASH_DISTANCE; double targetRange = range.getValue();
        for (LivingEntity target : predictionTargets(bounds)) {
            if (!MovementSimulation.isHorizontallyReachable(immediate, target, targetRange) && !MovementSimulation.isHorizontallyReachable(delayed, target, targetRange)) continue;
            if (MovementSimulation.firstImpactTick(immediate, target, minimumFall) >= MINIMUM_PREDICTED_HIT_TICK && MovementSimulation.firstImpactTick(delayed, target, minimumFall) >= MINIMUM_PREDICTED_HIT_TICK) return true;
        }
        return false;
    }

    private boolean shouldStartLateUnequip() {
        List<FallSample> first = MovementSimulation.fallSamples(2), second = MovementSimulation.fallSamples(3);
        if (first.size() <= 1 || second.size() <= 1) return false;
        Box bounds = MovementSimulation.sampleBounds(first).union(MovementSimulation.sampleBounds(second)); double minimumFall = MINIMUM_SMASH_DISTANCE; int lastTick = Math.round(lateWindow.getValue());
        BufferSwapHelper swap = DynamicLightingEngine.INSTANCE.getFeatureRegistry().getModule(BufferSwapHelper.class);
        for (LivingEntity target : predictionTargets(bounds)) {
            int followupTicks = swap == null ? 0 : swap.getStunDelayTicks(target); TickWindow window = new TickWindow(EQUIPMENT_FINISH_TICK, lastTick, followupTicks);
            if (MovementSimulation.canHitWithinWindow(first, target, minimumFall, range.getValue(), window) && MovementSimulation.canHitWithinWindow(second, target, minimumFall, range.getValue(), window)) return true;
        }
        return false;
    }

    private MaceImpactPrediction predictImpact(int latestTick) {
        List<FallSample> samples = MovementSimulation.fallSamples(0); if (samples.size() <= 1) return null;
        double minimumFall = FALL_DISTANCE; MaceImpactPrediction best = null;
        for (LivingEntity target : predictionTargets(MovementSimulation.sampleBounds(samples))) {
            int tick = MovementSimulation.firstImpactTick(samples, target, minimumFall); if (tick < 0 || tick > latestTick) continue;
            if (best == null || tick < best.impactTick()) best = new MaceImpactPrediction(target, tick);
        }
        return best;
    }

    private List<LivingEntity> predictionTargets(Box bounds) { return client.world.getEntitiesByClass(LivingEntity.class, bounds.expand(MovementSimulation.attackRange() + 1.0), this::isPredictionTarget); }

    private boolean isPredictionTarget(LivingEntity entity) { return entity != client.player && entity.isAlive() && !entity.isRemoved() && !entity.isInvulnerable() && TargetSelection.isValidTarget(entity) && entity.getY() <= client.player.getY() + 1.0; }

    private boolean hasEquipmentSwap() { return equipmentSlot >= 0; }
    private boolean hasEquipmentSwap(boolean reEquip) { return hasEquipmentSwap() && reEquippingElytra == reEquip; }

    private void restoreEquipmentSlot() {
        if (!hasEquipmentSwap()) return;
        if (originalSlot >= 0 && client.player.getInventory().getSelectedSlot() == equipmentSlot) InventoryItems.selectHotbarSlot(originalSlot);
        clearEquipmentSwapState();
    }

    private void clearEquipmentSwapState() {
        DeferredActionQueue.finish(this, false); originalSlot = -1; equipmentSlot = -1; equipmentStageTicks = 0; reEquippingElytra = false; equipmentUseIssued = false; chestplateSwapObserved = false;
    }

    private void resetFlightState(boolean clearEquipmentState) {
        flightState = MaceFlightState.IDLE; glideEndWaitTicks = 0; chestplateSwapObserved = false;
        if (!clearEquipmentState) return; actionReadiness.reset(); clearEquipmentSwapState();
    }

    private LivingEntity selectAimTarget() {
        double targetRange = range.getValue(); double rangeSquared = targetRange * targetRange; Vec3d eye = client.player.getCameraPosVec(1.0F);
        // Auto-aim follows the retained AimAssist acquisition path: nearest valid player first,
        // then the ported entity sweep only when no player is available.
        PlayerEntity legacyTarget = WorldUtils.findNearestPlayer(client.player, (float) targetRange,
                !throughWalls.getValue(), true);
        if (legacyTarget != null && eye.squaredDistanceTo(legacyTarget.getEntityPos()) <= rangeSquared
                && isWithinFov(legacyTarget)) return legacyTarget;
        List<LivingEntity> candidates = client.world.getEntitiesByClass(LivingEntity.class, client.player.getBoundingBox().expand(targetRange), entity -> isAimCandidate(eye, rangeSquared, entity));
        LivingEntity target = TargetSelection.resolveTarget(EntityRaycasts.selectFovTarget(client.player, candidates, eye));
        if (target == null || eye.squaredDistanceTo(target.getEntityPos()) > rangeSquared) return null;
        return isWithinFov(target) ? target : null;
    }

    private static Vec3d legacyAimPoint(LivingEntity target) {
        return target.getLerpedPos(1.0F).add(0.0, target.getStandingEyeHeight(), 0.0);
    }

    private AimPointSettings aimPointSettings() { return new AimPointSettings(AimPointMode.STRAIGHT, multipoint.getValue(), false, throughWalls.getValue()); }

    private RotationSettings rotationSettings() { return new RotationSettings(isSilentMode() ? RotationVisibility.SILENT : RotationVisibility.VISIBLE, aimTransition(), lateralSpeed.getValue() * 20.0F, riseSpeed.getValue() * 20.0F); }

    private LivingEntity attackTarget() {
        if (!(client.crosshairTarget instanceof EntityHitResult hit) || !(hit.getEntity() instanceof LivingEntity target)) return null;
        LivingEntity resolved = TargetSelection.resolveTarget(target);
        return resolved == target && !target.isInvulnerable() && !target.isDead() && target.isAlive()
                && !target.isRemoved() && TargetSelection.isValidTarget(target) ? target : null;
    }

    private void resetAttackTimer() { float sampledCps = cps.sampleGaussian(); strikeDelayMillis = sampledCps <= 0.0F ? 0L : (long) (1000.0F / sampledCps); attackTimer.reset(); }
    private boolean isSmashReady() { return !client.player.isGliding() && ServerFallDistanceTracker.fallDistance(client.player) > FALL_DISTANCE; }

    private boolean canUseMace() {
        if (InventoryItems.mainHandStack().isOf(Items.MACE)) return true;
        BufferSwapHelper swap = DynamicLightingEngine.INSTANCE.getFeatureRegistry().getModule(BufferSwapHelper.class);
        return swap != null && swap.isOperational()
                && BufferSwapHelper.itemWhitelist.acceptsHeldItem()
                && BufferSwapHelper.hotbarWhitelist.permitsCurrentSlot()
                && InventoryItems.findMaceWithEnchantmentInHotbar(null, true) != -1;
    }

    private void releaseOrCancelRotation() { if (isSilentMode()) rotations().beginReturn(this); else rotations().cancel(this); }
    private AimTransition aimTransition() { return aimMode.isSelected(NORMAL) ? AimTransition.NATURAL : AimTransition.EASED; }
    private boolean isSilentMode() { return aimMode.isSelected(SILENT); }
    private boolean isWithinFov(LivingEntity entity) { return EntityRaycasts.isWithinFov(client.player, entity, yawFov.getValue(), pitchFov.getValue()); }
    private boolean isAimCandidate(Vec3d eye, double rangeSquared, LivingEntity entity) { return entity != client.player && !entity.isDead() && entity.isAlive() && TargetSelection.isValidTarget(entity) && eye.squaredDistanceTo(entity.getEntityPos()) <= rangeSquared && isWithinFov(entity); }

    /** Compatibility hook used by Remu's existing hand-motion and impact integrations. */
    public boolean slamActive() { return false; }

    private enum MaceFlightState { IDLE, WAITING_FOR_GLIDE_END, ABORTED_THIS_FLIGHT }
    private record MaceImpactPrediction(LivingEntity target, int impactTick) { }
}
