package dev.renderbridge.feature.attack;

import dev.renderbridge.feature.attack.quell.init.CatalogSettings;
import dev.renderbridge.config.SettingEntry;
import dev.renderbridge.feature.attack.quell.event.EventPriority;
import dev.renderbridge.feature.attack.quell.event.Subscribe;
import dev.renderbridge.feature.attack.quell.event.input.AttackKeyEvent;
import dev.renderbridge.feature.attack.quell.event.input.HandleInputEvent;
import dev.renderbridge.feature.attack.quell.event.input.HotbarKeyEvent;
import dev.renderbridge.feature.attack.quell.event.input.UseKeyEvent;
import dev.renderbridge.feature.attack.quell.modules.ModuleCategory;
import dev.renderbridge.feature.attack.quell.modules.Module;
import dev.renderbridge.feature.attack.quell.modules.ModuleInfo;
import dev.renderbridge.feature.attack.quell.modules.internals.Targets;
import dev.renderbridge.feature.attack.quell.handlers.AttackCooldownTracker;
import dev.renderbridge.feature.attack.quell.handlers.DeferredActionQueue;
import dev.renderbridge.feature.attack.quell.keyboard.KeybindingCache;
import dev.renderbridge.feature.attack.quell.render.bridge.MinecraftRenderState;
import dev.renderbridge.feature.attack.quell.settings.BooleanSetting;
import dev.renderbridge.feature.attack.quell.settings.ChoiceSetting;
import dev.renderbridge.feature.attack.quell.settings.FloatRangeSetting;
import dev.renderbridge.feature.attack.quell.settings.HotbarSlotsSetting;
import dev.renderbridge.feature.attack.quell.settings.ItemListSetting;
import dev.renderbridge.feature.attack.quell.utils.CooldownTimer;
import dev.renderbridge.feature.attack.quell.utils.interaction.EntityInteractions;
import dev.renderbridge.feature.attack.quell.utils.items.InventoryItems;
import dev.renderbridge.feature.attack.quell.utils.targeting.EntityPredicates;
import dev.renderbridge.feature.attack.quell.utils.targeting.TargetSelection;
import dev.renderbridge.util.WorldUtils;
import dev.renderbridge.util.InventoryUtils;
import dev.renderbridge.util.SlotRestoreHold;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.hit.EntityHitResult;
import java.util.List;

import dev.renderbridge.feature.attack.BufferSwapHelper;
import dev.renderbridge.feature.attack.ShieldCleanLighting;

public class ShieldCleanLighting extends Module {
    private static final CharSequence modeOption = dev.renderbridge.util.ProtectedText.fromInts(new int[]{0x5d,0x7b,0x65,0x66,0x69});
    private static final CharSequence modeOption2 = dev.renderbridge.util.ProtectedText.fromInts(new int[]{0x50,0x78,0x7e,0x68,0x63,0x57});
    private static final CharSequence returnToOption = dev.renderbridge.util.ProtectedText.fromInts(new int[]{0x51,0x65,0x65,0x62,0x6b,0x55,0x51,0x45});
    private static final CharSequence returnToOption2 = dev.renderbridge.util.ProtectedText.fromInts(new int[]{0x4d,0x7b,0x63,0x71});
    private static final CharSequence returnToOption3 = dev.renderbridge.util.ProtectedText.fromInts(new int[]{0x57,0x63,0x69,0x68});
    public static ChoiceSetting mode;
    public static FloatRangeSetting reactionDelay;
    public static FloatRangeSetting strikeDelay;
    public static BooleanSetting autoSwap;
    public static BooleanSetting swapBack;
    public static FloatRangeSetting swapBackDelay;
    public static ChoiceSetting returnTo;
    public static HotbarSlotsSetting returnSlots;
    public static ItemListSetting returnItems;
    public static BooleanSetting unblockOwnShield;
    public static BooleanSetting stun;
    public static BooleanSetting onlyWeapon;
    public static ItemListSetting itemWhitelist;
    public static HotbarSlotsSetting hotbarWhitelist;
    private CooldownTimer attackTimer;
    private CooldownTimer switchTimer;
    private int selectedAxeSlot;
    private PlayerEntity shieldTarget;
    private PlayerEntity previousShieldTarget;
    private PlayerEntity timedAttackTarget;
    private boolean strikeDelayActive;
    private boolean slotDelayActive;
    private boolean ownShieldReleased;
    private boolean restoreShieldRequested;
    private boolean unblockTickPending;
    private final SlotRestoreHold externalRestoreHold = new SlotRestoreHold();
    private boolean externalShieldAttack;

    public ShieldCleanLighting() {
        this(new ModuleInfo(dev.renderbridge.util.ProtectedText.fromInts(new int[]{0x4d,0x7f,0x65,0x60,0x6e,0x5f,0x72,0x5b,0x43,0x3e,0x3f,0x28,0x38}), dev.renderbridge.util.ProtectedText.fromInts(new int[]{0x5c,0x65,0x69,0x64,0x69,0x48,0x10,0x4c,0x48,0x3a,0x39,0x34,0x6a,0x30,0x10,0x18,0xb,0xb,0xf8,0xe6}), ModuleCategory.COMBAT));
    }

    public ShieldCleanLighting(ModuleInfo info) {
        super(info);
        dev.renderbridge.feature.attack.quell.init.FeatureDefaults.initialize(this);
        finishSettings();
        List<SettingEntry<?>> ordered = List.of(onlyWeapon.row, mode.row, autoSwap.row,
            swapBack.row, stun.row, reactionDelay.row, strikeDelay.row, swapBackDelay.row);
        getSettings().removeAll(ordered);
        getSettings().addAll(0, ordered);
        getSettings().removeAll(List.of(returnTo.row, returnSlots.row, returnItems.row, unblockOwnShield.row));
    }

    @Override
    public void postInitialize() {
        attackTimer = new CooldownTimer();
        switchTimer = new CooldownTimer();
        selectedAxeSlot = -1;
        onlyWeapon.description(dev.renderbridge.util.ProtectedText.fromInts(new int[]{0x51,0x79,0x60,0x7C,0x22,0x5A,0x59,0x44,0x06,0x28,0x3C,0x24,0x26,0x26,0x58,0x19,0x01,0x0B,0xF8,0xFC,0xFC,0xEC,0xA0,0xD8,0x96,0xDC,0xD3,0xB2,0xA8,0xB7,0xE4,0xE1,0x9F,0x8F,0x89,0xC9,0xC2,0x74,0x62,0x29,0x6B,0x5E,0x57,0x48,0x04}));
        mode.description(dev.renderbridge.util.ProtectedText.fromInts(new int[]{93,127,99,106,113,94,16,65,73,40,116,57,34,38,88,16,22,2,188,244,230,255,225,218,221,143,205,174,250,167,186,168,153,144,137,151,135,127,62}));
        reactionDelay.description(dev.renderbridge.util.ProtectedText.fromInts(new int[]{73,118,101,113,34,89,85,79,73,45,49,109,56,38,25,18,26,14,242,242,178,255,239,153,215,143,214,188,179,160,173,165,222,132,132,140,135,119,116,39}));
        strikeDelay.description(dev.renderbridge.util.ProtectedText.fromInts(new int[]{73,118,101,113,34,89,85,79,73,45,49,109,62,43,29,81,15,31,249,181,243,255,244,216,213,196,138}));
        autoSwap.description(dev.renderbridge.util.ProtectedText.fromInts(new int[]{95,98,120,106,111,90,68,64,69,62,56,33,51,99,11,6,7,19,255,253,247,248,160,205,217,143,197,179,250,178,176,164,208}));
        swapBack.description(dev.renderbridge.util.ProtectedText.fromInts(new int[]{76,114,120,112,112,85,67,9,82,48,116,57,34,38,88,1,28,2,234,252,253,254,243,153,223,219,193,176,250,178,174,181,155,133,204,132,150,111,113,106,109,86,90,74,4}));
        swapBackDelay.description(dev.renderbridge.util.ProtectedText.fromInts(new int[]{74,126,111,110,113,27,82,76,64,48,38,40,106,49,29,5,27,21,242,252,252,236,160,205,217,143,208,181,191,243,184,179,155,129,133,138,151,104,48,96,114,90,89,3}));
        returnTo.description(dev.renderbridge.util.ProtectedText.fromInts(new int[]{73,127,105,119,103,27,68,70,6,45,49,57,63,49,22,81,15,1,232,240,224,171,244,209,211,143,215,170,187,163,230}));
        returnSlots.description(dev.renderbridge.util.ProtectedText.fromInts(new int[]{86,120,120,103,99,73,16,89,73,44,61,57,35,44,22,81,27,20,249,241,178,252,232,220,216,143,214,184,174,166,186,175,151,153,139,203}));
        returnItems.description(dev.renderbridge.util.ProtectedText.fromInts(new int[]{87,99,105,104,34,78,67,76,66,127,35,37,47,45,88,3,11,19,233,231,252,226,238,222,152}));
        unblockOwnShield.description(dev.renderbridge.util.ProtectedText.fromInts(new int[]{76,114,96,96,99,72,85,90,6,38,59,56,56,99,23,6,0,71,239,253,251,238,236,221,150,205,193,187,181,161,173,225,159,131,152,132,129,112,121,103,97,17}));
        stun.description(dev.renderbridge.util.ProtectedText.fromInts(new int[]{79,98,105,112,103,72,16,72,6,50,53,46,47,99,30,30,2,11,243,226,191,254,240,153,215,201,208,184,168,243,188,169,155,215,159,141,139,126,124,109,38,93,70,72,75,72,118}));
        reactionDelay.setVisibilityPredicate(ignored -> mode.isSelected(modeOption2));
        strikeDelay.setVisibilityPredicate(ignored -> mode.isSelected(modeOption2));
        autoSwap.setVisibilityPredicate(ignored -> mode.isSelected(modeOption2));
        unblockOwnShield.setVisibilityPredicate(ignored -> mode.isSelected(modeOption2));
        swapBack.setVisibilityPredicate(ignored -> mode.isSelected(modeOption)
            || mode.isSelected(modeOption2) && autoSwap.getValue());
        swapBackDelay.setVisibilityPredicate(ignored -> swapBack.getValue()
            && (mode.isSelected(modeOption) || mode.isSelected(modeOption2) && autoSwap.getValue()));
        returnTo.setVisibilityPredicate(ignored -> usesReturnSelection());
        returnSlots.setVisibilityPredicate(ignored -> usesReturnSelection() && returnTo.isSelected(returnToOption2));
        returnItems.setVisibilityPredicate(ignored -> usesReturnSelection() && returnTo.isSelected(returnToOption3));
    }

    private static boolean usesReturnSelection() {
        return swapBack.getValue() && (mode.isSelected(modeOption)
            || mode.isSelected(modeOption2) && autoSwap.getValue());
    }

    @Override
    public void onEnable() {
        resetShieldBreakState();
        super.onEnable();
    }

    @Override
    public void onDisable() {
        DeferredActionQueue.finish(this, true);
        resetShieldBreakState();
        super.onDisable();
    }

    @Subscribe
    private void onHotbarKey(HotbarKeyEvent event) {
        if (event.slot == 0) {
            releaseOwnShield();
            prepareAxeSwap();
        }
        if (unblockTickPending) {
            event.setClickCount(0);
            return;
        }
        if (event.slot != selectedAxeSlot) return;
        selectedAxeSlot = -1;
        int ticks = Math.max(0, Math.round(swapBackDelay.sampleGaussian()));
        boolean restoreAll = swapBack.getValue();
        if (!DeferredActionQueue.select(this, event.slot, ticks, restoreAll, this::onSwapEnded)) {
            shieldTarget = null;
            return;
        }
        event.addClick();
    }

    @Subscribe(priority = EventPriority.HIGHEST)
    private void flushExternalRestore(HandleInputEvent.Pre event) {
        externalRestoreHold.flush();
    }

    @Subscribe(priority = EventPriority.LOWEST)
    private void onAttackKey(AttackKeyEvent event) {
        if (isOutsideWorld() || MinecraftRenderState.getScreen() != null) return;
        if (unblockTickPending) {
            unblockTickPending = false;
            Targets.shieldBreakActive = false;
            // A TriggerBot/other combat emitter may already have queued its attack in this
            // event. Only consume an empty vanilla click for the unblock phase; never erase a
            // real attack that another module has deliberately scheduled.
            if (!event.hasClicks()) event.setClickCount(0);
            return;
        }
        if (previousShieldTarget != null) {
            previousShieldTarget = null;
            if (!Targets.shieldBreakActive && !event.hasClicks()) event.addClick();
            Targets.shieldBreakActive = false;
            return;
        }
        Targets.shieldBreakActive = false;
        if (shieldTarget != null) {
            PlayerEntity target = shieldTarget;
            shieldTarget = null;
            if (InventoryItems.holdsAxe()) addShieldAttack(event, target);
            return;
        }
        if (mode.isSelected(modeOption)) handleClickAttack(event);
        else handleNormalAttack(event);
    }

    @Subscribe
    private void onUseKey(UseKeyEvent event) {
        if (!ownShieldReleased) return;
        if (restoreShieldRequested) {
            restoreShieldRequested = false;
            ownShieldReleased = false;
            if (KeybindingCache.isPressed(client.options.useKey) && EntityInteractions.holdsShield()) {
                client.options.useKey.setPressed(true);
                if (!event.hasClicks()) event.addClick();
            }
            return;
        }
        if (KeybindingCache.isPressed(client.options.useKey)) {
            client.options.useKey.setPressed(false);
            event.setClickCount(0);
        } else {
            ownShieldReleased = false;
        }
    }

    private void handleClickAttack(AttackKeyEvent event) {
        if (!event.hasClicks() || !passesItemConditions()) return;
        if (DeferredActionQueue.hasPendingActions() && !DeferredActionQueue.contains(this)) return;
        if (EntityInteractions.isUsingOffhand()) return;
        PlayerEntity target = findShieldTarget();
        if (target == null || dev.renderbridge.compat.CompatFacade.quellPace > 0 || AttackCooldownTracker.hasNonFireHurtWindow(target)) return;
        if (InventoryItems.holdsAxe()) {
            addShieldAttack(event, target);
            return;
        }
        int slot = findAxeSlot();
        if (slot == -1 || DeferredActionQueue.contains(this)) return;
        int ticks = Math.max(0, Math.round(swapBackDelay.sampleGaussian()));
        boolean restoreAll = swapBack.getValue();
        if (!DeferredActionQueue.select(this, slot, ticks, restoreAll, this::onSwapEnded)) return;
        addShieldAttack(event, target);
    }

    private void handleNormalAttack(AttackKeyEvent event) {
        if (!passesItemConditions()) return;
        if (DeferredActionQueue.hasPendingActions() && !DeferredActionQueue.contains(this)) return;
        PlayerEntity target = findShieldTarget();
        if (target == null) { resetShieldAttackTiming(); return; }
        if (EntityInteractions.isBlocking() || dev.renderbridge.compat.CompatFacade.quellPace > 0
                || AttackCooldownTracker.hasNonFireHurtWindow(target)) return;
        if (!InventoryItems.holdsAxe() || strikeDelayActive) return;
        if (!switchTimer.hasElapsedMillis((double) strikeDelay.sampleGaussian())) return;
        addShieldAttack(event, target);
    }

    private void prepareAxeSwap() {
        if (!mode.isSelected(modeOption2) || isOutsideWorld()) return;
        if (MinecraftRenderState.getScreen() != null || !passesItemConditions()) return;
        if (DeferredActionQueue.hasPendingActions() && !DeferredActionQueue.contains(this)) return;
        PlayerEntity target = findShieldTarget();
        if (target == null) { resetShieldAttackTiming(); return; }
        if (target != timedAttackTarget) {
            timedAttackTarget = target;
            attackTimer.reset();
            switchTimer.reset();
        }
        if (unblockTickPending || EntityInteractions.isBlocking() || InventoryItems.holdsAxe()) return;
        if (dev.renderbridge.compat.CompatFacade.quellPace > 0 || AttackCooldownTracker.hasNonFireHurtWindow(target)) return;
        if (!autoSwap.getValue() || slotDelayActive) return;
        if (!attackTimer.hasElapsedMillis((double) reactionDelay.sampleGaussian())) return;
        int slot = findAxeSlot();
        if (slot == -1 || DeferredActionQueue.contains(this)) return;
        selectedAxeSlot = slot;
        shieldTarget = target;
        slotDelayActive = true;
        switchTimer.reset();
    }

    private void addShieldAttack(AttackKeyEvent event, PlayerEntity target) {
        if (!event.hasClicks()) event.addClick();
        Targets.currentTarget = target;
        if (stun.getValue()) previousShieldTarget = target;
        strikeDelayActive = true;
        switchTimer.reset();
    }

    /**
     * Prepares a direct combat emitter for a shield hit. Click mode normally gets its attack from
     * AttackKeyEvent; direct emitters do not pass through that event, so the axe is selected here
     * before the attack packet is sent.
     *
     * @return false only when an incompatible swap is already in flight
     */
    public boolean prepareExternalAttack(LivingEntity target) {
        if (!(target instanceof PlayerEntity player)
                || !EntityPredicates.isBlocking(player)
                || !TargetSelection.isValidTarget(player)) return true;
        if (!mode.isSelected(modeOption)) {
            coordinateExternalAttack(player);
            return true;
        }
        if (!passesItemConditions() || EntityPredicates.isOutsideBlockingArc(player)) return true;
        if (!InventoryItems.holdsAxe()) {
            int axeSlot = findAxeSlot();
            if (axeSlot == -1) return true;
            // A queued action owned by another combat module must never cancel the direct hit. If
            // the slot is already owned, leave the current item alone and let the emitter continue.
            if (DeferredActionQueue.hasPendingActions() && !DeferredActionQueue.contains(this)) return true;
            if (externalRestoreHold.isArmed()) return true;
            int originalSlot = client.player.getInventory().getSelectedSlot();
            InventoryUtils.setInvSlot(axeSlot);
            if (swapBack.getValue()) externalRestoreHold.arm(originalSlot);
        }
        externalShieldAttack = true;
        Targets.shieldBreakActive = true;
        Targets.currentTarget = player;
        if (stun.getValue()) previousShieldTarget = player;
        return true;
    }

    /** Called by direct combat emitters after their interaction packet is sent. */
    public void finishExternalAttack() {
        if (!externalShieldAttack) return;
        externalShieldAttack = false;
        Targets.shieldBreakActive = false;
    }

    /** Compatibility entry point for older direct emitters. */
    public void coordinateExternalAttack(LivingEntity target) {
        if (!(target instanceof PlayerEntity player) || !InventoryItems.holdsAxe()
                || !EntityPredicates.isBlocking(player) || !TargetSelection.isValidTarget(player)) return;
        Targets.currentTarget = player;
        if (stun.getValue()) previousShieldTarget = player;
    }

    private PlayerEntity findShieldTarget() {
        if (!(client.crosshairTarget instanceof EntityHitResult hit)
                || !(hit.getEntity() instanceof PlayerEntity target)) return null;
        if (!EntityPredicates.isBlocking(target) || EntityPredicates.isOutsideBlockingArc(target)) return null;
        if (!TargetSelection.isValidTarget(target) || TargetSelection.resolveTarget(target) != target) return null;
        return target;
    }

    private boolean passesItemConditions() {
        return ownShieldReleased || DeferredActionQueue.contains(this)
            || (!onlyWeapon.getValue() || WorldUtils.isWeapon(InventoryItems.mainHandStack()))
                && itemWhitelist.acceptsHeldItem() && hotbarWhitelist.permitsCurrentSlot();
    }

    private int findAxeSlot() {
        return InventoryItems.findStackInHotbar(InventoryItems::isAxe);
    }

    private void releaseOwnShield() {
        if (!mode.isSelected(modeOption2) || !unblockOwnShield.getValue() || ownShieldReleased) return;
        if (isOutsideWorld() || MinecraftRenderState.getScreen() != null || !passesItemConditions()) return;
        if (DeferredActionQueue.hasPendingActions() && !DeferredActionQueue.contains(this)) return;
        PlayerEntity target = findShieldTarget();
        if (target == null || !EntityInteractions.isBlocking() || AttackCooldownTracker.hasNonFireHurtWindow(target)) return;
        client.options.useKey.setPressed(false);
        EntityInteractions.stopUsingItem();
        ownShieldReleased = true;
        unblockTickPending = true;
    }

    private void onSwapEnded() {
        // The cleaned module always returns to the original slot.
        if (!mode.isSelected(modeOption2) || !ownShieldReleased) return;
        if (swapBack.getValue()) restoreShieldRequested = true;
        else ownShieldReleased = false;
    }

    private void resetShieldAttackTiming() {
        initializePlayerEntityClass();
        timedAttackTarget = null;
        strikeDelayActive = false;
        slotDelayActive = false;
        initializeActionTimerClass();
        CooldownTimer firstTimer = attackTimer;
        initializeActionTimerClass();
        firstTimer.reset();
        initializeActionTimerClass();
        CooldownTimer secondTimer = switchTimer;
        initializeActionTimerClass();
        secondTimer.reset();
    }

    private void resetShieldBreakState() {
        selectedAxeSlot = -1;
        initializePlayerEntityClass();
        shieldTarget = null;
        initializePlayerEntityClass();
        previousShieldTarget = null;
        ownShieldReleased = false;
        restoreShieldRequested = false;
        unblockTickPending = false;
        Targets.shieldBreakActive = false;
        resetShieldAttackTiming();
    }

    private static void initializePlayerEntityClass() {
        try {
            Class.forName(PlayerEntity.class.getName(), true, PlayerEntity.class.getClassLoader());
        } catch (ClassNotFoundException failure) {
            throw new IllegalStateException("Resolved class initialization failed", failure);
        }
    }

    private static void initializeActionTimerClass() {
        try {
            Class.forName(CooldownTimer.class.getName(), true, CooldownTimer.class.getClassLoader());
        } catch (ClassNotFoundException failure) {
            throw new IllegalStateException("Resolved class initialization failed", failure);
        }
    }

    public static void appendBootstrapSettings(ShieldCleanLighting Module) {
        CatalogSettings.append(Module, onlyWeapon);
        CatalogSettings.append(Module, mode);
        CatalogSettings.append(Module, reactionDelay);
        CatalogSettings.append(Module, strikeDelay);
        CatalogSettings.append(Module, autoSwap);
        CatalogSettings.append(Module, swapBack);
        CatalogSettings.append(Module, swapBackDelay);
        CatalogSettings.append(Module, stun);
    }

    public static CharSequence bootstrapReturnToOption3() { return returnToOption3; }
    public static CharSequence bootstrapReturnToOption2() { return returnToOption2; }
    public static CharSequence bootstrapReturnToOption() { return returnToOption; }
    public static CharSequence bootstrapModeOption2() { return modeOption2; }
    public static CharSequence bootstrapModeOption() { return modeOption; }

    public static void assignBootstrapSettings(ShieldCleanLighting Module, BooleanSetting preparedUnblockOwnShield, HotbarSlotsSetting preparedHotbarWhitelist, HotbarSlotsSetting preparedReturnSlots, BooleanSetting preparedSwapBack, ChoiceSetting preparedReturnTo, ChoiceSetting preparedMode, FloatRangeSetting preparedStrikeDelay, BooleanSetting preparedAutoSwap, FloatRangeSetting preparedReactionDelay, ItemListSetting preparedReturnItems, BooleanSetting preparedStun, FloatRangeSetting preparedSwapBackDelay, ItemListSetting preparedItemWhitelist, BooleanSetting preparedOnlyWeapon) {
        unblockOwnShield = preparedUnblockOwnShield;
        hotbarWhitelist = preparedHotbarWhitelist;
        returnSlots = preparedReturnSlots;
        swapBack = preparedSwapBack;
        returnTo = preparedReturnTo;
        mode = preparedMode;
        strikeDelay = preparedStrikeDelay;
        autoSwap = preparedAutoSwap;
        reactionDelay = preparedReactionDelay;
        returnItems = preparedReturnItems;
        stun = preparedStun;
        swapBackDelay = preparedSwapBackDelay;
        itemWhitelist = preparedItemWhitelist;
        onlyWeapon = preparedOnlyWeapon;
    }
}
