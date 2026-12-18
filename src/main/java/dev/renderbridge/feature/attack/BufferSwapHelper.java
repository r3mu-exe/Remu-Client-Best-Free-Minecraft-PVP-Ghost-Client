package dev.renderbridge.feature.attack;

import dev.renderbridge.feature.attack.quell.init.CatalogSettings;
import dev.renderbridge.config.SettingEntry;
import dev.renderbridge.feature.attack.quell.event.EventPriority;
import dev.renderbridge.feature.attack.quell.event.EventBus;
import dev.renderbridge.feature.attack.quell.event.Subscribe;
import dev.renderbridge.feature.attack.quell.event.input.AttackKeyEvent;
import dev.renderbridge.feature.attack.quell.event.input.HandleInputEvent;
import dev.renderbridge.feature.attack.quell.event.input.HotbarKeyEvent;
import dev.renderbridge.feature.attack.quell.event.interaction.EntityAttackEvent;
import dev.renderbridge.feature.attack.quell.event.network.PacketReceiveEvent;
import dev.renderbridge.feature.attack.quell.modules.ModuleCategory;
import dev.renderbridge.feature.attack.quell.modules.Module;
import dev.renderbridge.feature.attack.quell.modules.ModuleInfo;
import dev.renderbridge.feature.attack.quell.modules.internals.Targets;
import dev.renderbridge.feature.attack.quell.handlers.DeferredActionQueue;
import dev.renderbridge.feature.attack.quell.handlers.ServerFallDistanceTracker;
import dev.renderbridge.feature.attack.quell.keyboard.InputKey;
import dev.renderbridge.feature.attack.quell.keyboard.KeybindingCache;
import dev.renderbridge.compat.Access;
import dev.renderbridge.feature.attack.quell.render.bridge.MinecraftRenderState;
import dev.renderbridge.feature.attack.quell.settings.BooleanSetting;
import dev.renderbridge.feature.attack.quell.settings.ChoiceSetting;
import dev.renderbridge.feature.attack.quell.settings.FloatRangeSetting;
import dev.renderbridge.feature.attack.quell.settings.FloatSetting;
import dev.renderbridge.feature.attack.quell.settings.HotbarSlotsSetting;
import dev.renderbridge.feature.attack.quell.settings.ItemListSetting;
import dev.renderbridge.feature.attack.quell.settings.NamedRangeGroupSetting;
import dev.renderbridge.feature.attack.quell.settings.range.NamedRange;
import dev.renderbridge.feature.attack.quell.utils.interaction.EntityInteractions;
import dev.renderbridge.feature.attack.quell.utils.items.InventoryItems;
import dev.renderbridge.feature.attack.quell.utils.items.ItemGroups;
import dev.renderbridge.feature.attack.quell.utils.targeting.EntityPredicates;
import dev.renderbridge.feature.attack.quell.utils.targeting.TargetSelection;
import dev.renderbridge.util.WorldUtils;
import net.minecraft.client.util.InputUtil;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.Enchantments;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.item.MaceItem;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.s2c.play.PlayerPositionLookS2CPacket;
import net.minecraft.network.packet.s2c.play.PlayerRespawnS2CPacket;
import net.minecraft.registry.Registries;
import net.minecraft.registry.RegistryKey;
import net.minecraft.util.hit.EntityHitResult;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;

import dev.renderbridge.feature.attack.BufferSwapHelper;
import dev.renderbridge.feature.attack.ShieldCleanLighting;

public class BufferSwapHelper extends Module {
    private static final CharSequence RETURN_SLOT = dev.renderbridge.util.ProtectedText.fromInts(new int[]{0x4d,0x7b,0x63,0x71});
    private static final CharSequence RETURN_ITEM = dev.renderbridge.util.ProtectedText.fromInts(new int[]{0x57,0x63,0x69,0x68});
    private static final CharSequence RETURN_ORIGINAL = dev.renderbridge.util.ProtectedText.fromInts(new int[]{0x51,0x65,0x65,0x62,0x6b,0x55,0x51,0x45});
    public static FloatRangeSetting delay;
    public static ItemListSetting itemWhitelist;
    public static HotbarSlotsSetting hotbarWhitelist;
    /** Internal, fixed Breach window. It is deliberately not exposed as a GUI/config row. */
    private static final float BREACH_FALL_LIMIT = 1.5f;
    private static final float SMASH_THRESHOLD = BREACH_FALL_LIMIT;
    private static final float BREACH_UPPER_BOUND = 7.0f;
    private static final float MAXIMUM_FALL_DISTANCE = 20.0f;
    private static final NamedRange breachRange = new NamedRange(dev.renderbridge.util.ProtectedText.fromInts(new int[]{0x5c,0x65,0x69,0x64,0x61,0x53}), SMASH_THRESHOLD, BREACH_UPPER_BOUND);
    private static final NamedRange windBurstRange = new NamedRange(dev.renderbridge.util.ProtectedText.fromInts(new int[]{0x49,0x7e,0x62,0x61,0x22,0x79,0x45,0x5b,0x55,0x2b}), SMASH_THRESHOLD, MAXIMUM_FALL_DISTANCE);
    private static final NamedRange densityRange = new NamedRange(dev.renderbridge.util.ProtectedText.fromInts(new int[]{0x5a,0x72,0x62,0x76,0x6b,0x4f,0x49}), SMASH_THRESHOLD, MAXIMUM_FALL_DISTANCE);
    private static final NamedRange fallbackRange = new NamedRange(dev.renderbridge.util.ProtectedText.fromInts(new int[]{0x58,0x76,0x60,0x69,0x60,0x5a,0x53,0x42}));
    public static NamedRangeGroupSetting maceSwapRanges = new NamedRangeGroupSetting(dev.renderbridge.util.ProtectedText.fromInts(new int[]{0x4e,0x65,0x65,0x6a,0x70,0x52,0x44,0x50,0x6,0x10,0x26,0x29,0x2f,0x31}), breachRange, windBurstRange, densityRange, fallbackRange)
        .bounds(dev.renderbridge.util.ProtectedText.fromInts(new int[]{0x58,0x76,0x60,0x69,0x22,0x7f,0x59,0x5a,0x52,0x3e,0x3a,0x2e,0x2f}), 0.0f, MAXIMUM_FALL_DISTANCE, 0.1f, dev.renderbridge.util.ProtectedText.fromInts(new int[]{0x3e,0x55,0x60,0x6a,0x61,0x50,0x43}))
        .band(dev.renderbridge.util.ProtectedText.fromInts(new int[]{0x5f,0x79,0x75}), 0.0f, MAXIMUM_FALL_DISTANCE)
        .band(dev.renderbridge.util.ProtectedText.fromInts(new int[]{0x4d,0x7a,0x6d,0x76,0x6a}), SMASH_THRESHOLD, MAXIMUM_FALL_DISTANCE)
        .band(dev.renderbridge.util.ProtectedText.fromInts(new int[]{0x59,0x65,0x63,0x70,0x6c,0x5f}), 0.0f, SMASH_THRESHOLD);
    public static BooleanSetting stunSlam;
    public static BooleanSetting onlyWeapon;
    public static BooleanSetting useAnyMace;
    public static FloatRangeSetting stunSlotDelay;
    public static BooleanSetting spearDTap;
    public static FloatSetting minimumDamage;
    public static ChoiceSetting returnTo;
    public static HotbarSlotsSetting returnSlots;
    public static ItemListSetting returnItems;
    private static boolean restoreUseKey = false;
    private static int scheduledMaceSlot = -1;
    private static int scheduledTargetId = -1;
    private static long scheduledSwapTick = -1L;
    private int pendingMaceSlot;
    private int pendingTargetId;
    private boolean requireSameTarget;
    private boolean attackPending;
    private long lastSwapTick;
    private final Set<Object> backgroundOwners = Collections.newSetFromMap(new IdentityHashMap<>());
    private boolean enabledByOwner;

    /** A dependency enables the same module state both interfaces and keybinds use. */
    public synchronized void acquireBackground(Object owner) {
        if (owner == null || !backgroundOwners.add(owner)) return;
        if (backgroundOwners.size() == 1) {
            enabledByOwner = !isEnabled();
            if (enabledByOwner) super.setEnabled(true);
        }
    }

    public synchronized void releaseBackground(Object owner) {
        if (owner == null || !backgroundOwners.remove(owner)) return;
        if (backgroundOwners.isEmpty() && enabledByOwner) {
            enabledByOwner = false;
            super.setEnabled(false);
        }
    }

    public synchronized boolean isOperational() {
        return isEnabled();
    }

    @Override
    public synchronized void toggle() {
        if (backgroundOwners.isEmpty()) super.toggle();
    }

    @Override
    public synchronized void setEnabled(boolean enabled) {
        if (!enabled && !backgroundOwners.isEmpty()) return;
        if (enabled && !backgroundOwners.isEmpty()) enabledByOwner = false;
        super.setEnabled(enabled);
    }

    @Override
    public synchronized void setEnabledStatus(boolean enabled) {
        if (!backgroundOwners.isEmpty()) enabledByOwner = !enabled;
        super.setEnabledStatus(enabled || !backgroundOwners.isEmpty());
    }

    @Override
    public synchronized boolean isEnabledForConfig() {
        return isEnabled() && !enabledByOwner;
    }

    public BufferSwapHelper() {
        this(new ModuleInfo(dev.renderbridge.util.ProtectedText.fromInts(new int[]{0x53,0x76,0x6f,0x60,0x22,0x68,0x47,0x48,0x56}), dev.renderbridge.util.ProtectedText.fromInts(new int[]{0x4d,0x60,0x6d,0x75,0x71,0x1b,0x44,0x46,0x6,0x32,0x35,0x2e,0x2f,0x63,0x1e,0x1e,0x1c,0x47,0xfd,0xe1,0xe6,0xea,0xe3,0xd2,0xc5}), ModuleCategory.COMBAT));
    }

    public BufferSwapHelper(ModuleInfo info) {
        super(info);
        dev.renderbridge.feature.attack.quell.init.FeatureDefaults.initialize(this);
        finishSettings();
        List<SettingEntry<?>> ordered = new ArrayList<>(List.of(onlyWeapon.row,
            breachRange.enabled, windBurstRange.enabled, densityRange.enabled, fallbackRange.enabled,
            stunSlam.row, delay.row, stunSlotDelay.row));
        getSettings().removeAll(ordered);
        getSettings().removeAll(List.of(useAnyMace.row, minimumDamage.row, returnTo.row, returnSlots.row, returnItems.row, spearDTap.row));
        getSettings().addAll(0, ordered);
    }

    @Override
    public void postInitialize() {
        resetPendingAttack();
        onlyWeapon.description(dev.renderbridge.util.ProtectedText.fromInts(new int[]{0x51,0x79,0x60,0x7C,0x22,0x5A,0x59,0x44,0x06,0x28,0x3C,0x24,0x26,0x26,0x58,0x19,0x01,0x0B,0xF8,0xFC,0xFC,0xEC,0xA0,0xD8,0x96,0xDC,0xD3,0xB2,0xA8,0xB7,0xE4,0xE1,0x9F,0x8F,0x89,0xC9,0xC2,0x74,0x62,0x29,0x6B,0x5E,0x57,0x48,0x04}));
        delay.description(dev.renderbridge.util.ProtectedText.fromInts(new int[]{90,114,96,100,123,27,82,76,64,48,38,40,106,48,15,24,26,4,244,252,252,236,160,205,217,143,208,181,191,243,165,160,157,146,194}));
        stunSlam.description(dev.renderbridge.util.ProtectedText.fromInts(new int[]{95,115,104,118,34,90,16,90,82,42,58,96,62,43,29,31,67,10,253,246,247,171,230,214,218,195,203,170,247,166,184,239}));
        spearDTap.description(dev.renderbridge.util.ProtectedText.fromInts(new int[]{93,127,105,102,105,72,16,89,84,58,48,36,41,55,29,21,78,20,236,240,243,249,160,221,215,194,197,186,191,243,170,164,152,152,158,128,194,104,103,104,118,79,93,67,77,13}));
        minimumDamage.description(dev.renderbridge.util.ProtectedText.fromInts(new int[]{83,126,98,108,111,78,93,9,86,45,49,41,35,32,12,20,10,71,248,244,255,234,231,220,150,221,193,172,175,186,186,164,154,215,138,138,144,59,113,41,117,72,85,93,4}));
        returnTo.description(dev.renderbridge.util.ProtectedText.fromInts(new int[]{73,127,105,119,103,27,68,70,6,45,49,57,63,49,22,81,15,1,232,240,224,171,244,209,211,143,215,170,187,163,230}));
        returnSlots.description(dev.renderbridge.util.ProtectedText.fromInts(new int[]{86,120,120,103,99,73,16,89,73,44,61,57,35,44,22,81,27,20,249,241,178,252,232,220,216,143,214,184,174,166,186,175,151,153,139,203}));
        returnItems.description(dev.renderbridge.util.ProtectedText.fromInts(new int[]{87,99,105,104,34,78,67,76,66,127,35,37,47,45,88,3,11,19,233,231,252,226,238,222,152}));
        stunSlotDelay.setVisibilityPredicate(ignored -> stunSlam.getValue());
        stunSlotDelay.description(dev.renderbridge.util.ProtectedText.fromInts(new int[]{0x4a,0x78,0x78,0x64,0x6e,0x1b,0x44,0x40,0x45,0x34,0x27,0x6d,0x2c,0x31,0x17,0x1c,0x4e,0x13,0xf4,0xf0,0xb2,0xf8,0xe8,0xd0,0xd3,0xc3,0xc0,0xfd,0xbe,0xba,0xbb,0xa0,0x9c,0x9b,0x89,0xc5,0x96,0x74,0x30,0x68,0x72,0x4b,0x55,0x4e,0x41,0x3,0x2f,0x38,0x3a,0x2f,0x5c,0x1,0x1a,0xe,0x40,0xf4,0xf7,0xec,0xe1}));
        returnSlots.setVisibilityPredicate(ignored -> returnTo.isSelected(RETURN_SLOT));
        returnItems.setVisibilityPredicate(ignored -> returnTo.isSelected(RETURN_ITEM));
        maceSwapRanges.description(dev.renderbridge.util.ProtectedText.fromInts(new int[]{0x4a,0x78,0x7c,0x25,0x76,0x54,0x10,0x4b,0x49,0x2b,0x20,0x22,0x27,0x6f,0x58,0x5,0x6,0x2,0xbc,0xf3,0xfb,0xf9,0xf3,0xcd,0x96,0xca,0xca,0xa9,0xa8,0xaa,0xe8,0xb6,0x97,0x83,0x84,0xc5,0x83,0x3b,0x65,0x7a,0x67,0x5d,0x58,0x48,0xa,0x4e,0x39,0x32,0x2b,0x67,0x15,0x1b,0x1,0x2,0x4,0xfc,0xb6,0xe6,0xf0,0xce,0x9a,0xd5,0xc9,0xcd,0xb2,0xf7,0xa8,0xac,0xb1,0x8f,0x91,0x87,0x85,0x7a,0x34,0x7a,0x63,0x6d,0x4b,0x1f,0xe,0x63,0x35,0x26,0x33,0x29,0x2c,0x1c,0x12,0x4f,0x1,0xf3,0xee,0xe1,0xe1,0xe4,0xcd,0x97,0xce,0xc9,0xcd,0xb8,0xbb,0xe9,0xab,0x9e,0x97,0x88,0x99,0xc3,0x7b,0x70,0x7c,0x75,0x45,0x5c,0x5c,0x4c,0x0,0x2d,0x3e,0x2a,0x29}));
    }

    @Override
    public void onEnable() {
        DeferredActionQueue.finish(this, true);
        resetSharedState();
        resetPendingAttack();
        initializeLivingEntityClass();
        Targets.currentTarget = null;
        super.onEnable();
    }

    @Override
    public void onDisable() {
        synchronized (this) {
            if (!backgroundOwners.isEmpty()) return;
        }
        DeferredActionQueue.finish(this, true);
        resetSharedState();
        resetPendingAttack();
        initializeLivingEntityClass();
        Targets.currentTarget = null;
        super.onDisable();
    }

    private static void initializeLivingEntityClass() {
        try {
            Class.forName(LivingEntity.class.getName(), true, LivingEntity.class.getClassLoader());
        } catch (ClassNotFoundException failure) {
            throw new IllegalStateException("Resolved class initialization failed", failure);
        }
    }

    @Subscribe
    private void onHotbarKey(HotbarKeyEvent event) {
        if (pendingMaceSlot == -1 || event.slot != pendingMaceSlot) return;
        if (client.player == null || (long) client.player.age - lastSwapTick > 2L) {
            resetPendingAttack();
            return;
        }
        pendingMaceSlot = -1;
        if (client.player.getInventory().getSelectedSlot() != event.slot) {
            int ticks = Math.max(0, (int) delay.sampleGaussian());
            if (!DeferredActionQueue.select(this, event.slot, ticks, true, this::onSwapEnded)) {
                resetPendingAttack();
                return;
            }
        }
        event.addClick();
    }

    @Subscribe(priority = EventPriority.LOW)
    private void onAttackKey(AttackKeyEvent event) {
        if (isOutsideWorld() || MinecraftRenderState.getScreen() != null) return;
        if (attackPending) {
            boolean recent = (long) client.player.age - lastSwapTick <= 2L;
            int targetId = pendingTargetId;
            boolean checkTarget = requireSameTarget;
            resetPendingAttack();
            boolean holdingMace = InventoryItems.mainHandStack().getItem() == Items.MACE;
            boolean validTarget = !checkTarget || isCrosshairTargetValid(targetId);
            if (recent && holdingMace && validTarget && !event.hasClicks()) event.addClick();
            return;
        }
        if (!event.hasClicks()) return;
        if (!(client.crosshairTarget instanceof EntityHitResult hit)
                || !(hit.getEntity() instanceof LivingEntity target)) return;
        int slot = findEligibleQuell(target);
        if (slot == -1) return;
        suspendItemUse();
        DeferredActionQueue.select(this, slot, Math.max(0, (int) delay.sampleGaussian()), true, this::onSwapEnded);
    }

    @Subscribe
    private void beforeInput(HandleInputEvent.Pre event) {
        if (isOutsideWorld() || MinecraftRenderState.getScreen() != null) return;
        if (client.options.attackKey == null || Access.getTimesPressed(client.options.attackKey) <= 0) return;
        if (client.crosshairTarget instanceof EntityHitResult hit && hit.getEntity() instanceof LivingEntity target) {
            requestQuellSwap(target);
        }
    }

    
    public boolean requestQuellSwap(LivingEntity target) {
        int slot = findEligibleQuell(target);
        if (slot == -1) return false;
        suspendItemUse();
        pendingMaceSlot = slot;
        pendingTargetId = target.getId();
        requireSameTarget = true;
        attackPending = true;
        lastSwapTick = client.player.age;
        return true;
    }

    /**
     * Called by the Triggerbot after its own hit lands on {@code target}: a hit this client made
     * is the one moment the fall distance is certain, so it is where the mace swap is armed from.
     * The swap itself is queued, never forced - the next tick's click is the one that lands with
     * the mace in hand, which is the source's own shape.
     */
    public void onAttackSwing(Entity target) {
        if (!(target instanceof LivingEntity living)) return;
        if (isOutsideWorld() || attackPending || hasPendingSwap()) return;
        if (Targets.shieldBreakActive) return;
        requestQuellSwap(living);
    }

    private int findEligibleQuell(LivingEntity target) {
        if (isOutsideWorld() || attackPending || pendingMaceSlot != -1) return -1;
        if (EntityInteractions.isUsingOffhand() || onlyWeapon.getValue() && !WorldUtils.isWeapon(InventoryItems.mainHandStack())
                || !itemWhitelist.acceptsHeldItem()
                || !hotbarWhitelist.permitsCurrentSlot()) return -1;
        if (DeferredActionQueue.hasPendingActions() && !DeferredActionQueue.contains(this)) return -1;
        if (!TargetSelection.isValidTarget(target)) return -1;
        if (target instanceof PlayerEntity player && EntityPredicates.isBlocking(player)
                && !EntityPredicates.isOutsideBlockingArc(player)) return -1;
        int slot = findPriorityQuell();
        if (slot == -1 || DeferredActionQueue.contains(this)
                || client.player.getInventory().getSelectedSlot() == slot) return -1;
        return slot;
    }

    @Subscribe(priority = EventPriority.HIGH)
    private void processStunSwap(HandleInputEvent.Pre event) {
        if (isOutsideWorld()) return;
        if (MinecraftRenderState.getScreen() != null || !stunSlam.getValue()) {
            Targets.currentTarget = null;
            clearScheduledSwap();
            return;
        }
        Targets.currentTarget = null;
        if (scheduledMaceSlot == -1 || (long) client.player.age < scheduledSwapTick) return;
        if (DeferredActionQueue.hasPendingActions() && !DeferredActionQueue.contains(this)
                && !DeferredActionQueue.contains(ShieldCleanLighting.class)) {
            clearScheduledSwap();
            return;
        }
        int slot = scheduledMaceSlot;
        int targetId = scheduledTargetId;
        clearScheduledSwap();
        prepareStunAttack(slot, targetId);
    }

    @Subscribe(priority = EventPriority.HIGH)
    private void afterShieldAttack(EntityAttackEvent.Post event) {
        if (isOutsideWorld() || !stunSlam.getValue() || event.getPlayer() != client.player) return;
        if (!(event.getTarget() instanceof LivingEntity target)) return;
        LivingEntity tracked = Targets.currentTarget;
        Targets.currentTarget = null;
        if (tracked == null || tracked.getId() != target.getId()) return;
        if (!InventoryItems.holdsAxe() || !TargetSelection.isValidTarget(target)) return;
        int slot = findPriorityQuell();
        if (slot == -1) return;
        int ticks = Math.max(1, Math.round(stunSlotDelay.sampleGaussian()));
        scheduledMaceSlot = slot;
        scheduledTargetId = target.getId();
        scheduledSwapTick = client.player.age + ticks;
        Targets.shieldBreakActive = true;
    }

    private void prepareStunAttack(int slot, int targetId) {
        suspendItemUse();
        pendingMaceSlot = client.player.getInventory().getSelectedSlot() == slot ? -1 : slot;
        pendingTargetId = targetId;
        requireSameTarget = false;
        attackPending = true;
        lastSwapTick = client.player.age;
        Targets.shieldBreakActive = true;
    }

    private int findPriorityQuell() {
        // Use the larger client/server value so the short airborne window is not lost between
        // movement packets. The ground/collision checks below keep standing hits out.
        float fallDistance = (float) Math.max(
                client.player.fallDistance,
                (float) ServerFallDistanceTracker.fallDistance(client.player));
        for (NamedRange range : maceSwapRanges.getRanges()) {
            if (!range.isEnabled()) continue;
            // Breach has its own fixed short-fall window. Do not use the range group's lower
            // bound here: that bound is 1.5 for the high-fall bands, while Breach must work
            // during any real downward fall up to and including 1.5 blocks.
            if (range == breachRange) {
                if (!isBreachImpactWindow(fallDistance)) continue;
            } else if (!maceSwapRanges.contains(range, fallDistance)) {
                continue;
            }
            int slot = findBestQuell(enchantmentFor(range));
            if (slot != -1) return slot;
        }
        return -1;
    }

    private static boolean isBreachImpactWindow(float effectiveFallDistance) {
        if (client.player == null || client.player.isOnGround()
                || client.player.verticalCollision || client.player.isGliding()) return false;
        double velocityY = client.player.getVelocity().y;
        double yDelta = client.player.getY() - client.player.lastY;
        boolean airborneMotion = Math.abs(velocityY) > 0.001D || Math.abs(yDelta) > 0.0001D;
        return effectiveFallDistance >= 0.0F
                && effectiveFallDistance <= BREACH_FALL_LIMIT
                && client.player.fallDistance <= BREACH_FALL_LIMIT
                && airborneMotion;
    }

    private static int findBestQuell(RegistryKey<Enchantment> enchantment) {
        int bestSlot = -1;
        int bestLevel = 0;
        for (int slot = 0; slot < 9; slot++) {
            ItemStack stack = client.player.getInventory().getStack(slot);
            if (!(stack.getItem() instanceof MaceItem) || hasDisabledEnchantment(stack)) continue;
            int level = enchantment == null ? (hasNoConfiguredEnchantment(stack) ? 1 : 0)
                : InventoryItems.getEnchantmentLevel(stack, enchantment);
            if (level > bestLevel) { bestSlot = slot; bestLevel = level; }
        }
        return bestSlot;
    }

    private static boolean hasDisabledEnchantment(ItemStack stack) {
        for (NamedRange range : maceSwapRanges.getRanges()) {
            RegistryKey<Enchantment> enchantment = enchantmentFor(range);
            if (enchantment != null && !range.isEnabled()
                    && InventoryItems.getEnchantmentLevel(stack, enchantment) > 0) return true;
        }
        return false;
    }

    private static boolean hasNoConfiguredEnchantment(ItemStack stack) {
        for (NamedRange range : maceSwapRanges.getRanges()) {
            RegistryKey<Enchantment> enchantment = enchantmentFor(range);
            if (enchantment != null && InventoryItems.getEnchantmentLevel(stack, enchantment) > 0) return false;
        }
        return true;
    }

    private static RegistryKey<Enchantment> enchantmentFor(NamedRange range) {
        if (range == densityRange) return Enchantments.DENSITY;
        if (range == breachRange) return Enchantments.BREACH;
        if (range == windBurstRange) return Enchantments.WIND_BURST;
        return null;
    }

    public int getStunDelayTicks(LivingEntity target) {
        if (!isOperational() || !stunSlam.getValue() || !(target instanceof PlayerEntity player)) return 0;
        if (!EntityPredicates.isBlocking(player) || EntityPredicates.isOutsideBlockingArc(player)) return 0;
        return Math.max(1, Math.round(stunSlotDelay.getUpper()));
    }

    public static boolean allowsAxes() {
        if (itemWhitelist.getSelectedCount() == 0) return true;
        for (Item item : Registries.ITEM) {
            if (ItemGroups.axes().matches(item) && itemWhitelist.isEntrySelected(item)) return true;
        }
        return false;
    }

    public static boolean hasPendingSwap() { return DeferredActionQueue.contains(BufferSwapHelper.class); }


    @Subscribe
    private void onPacketReceived(PacketReceiveEvent event) {
        if (isOutsideWorld()) return;
        Packet<?> packet = event.getPacket();
        if (packet instanceof PlayerRespawnS2CPacket || packet instanceof PlayerPositionLookS2CPacket) {
            resetSharedState();
            resetPendingAttack();
            Targets.currentTarget = null;
        }
    }

    private static void resetSharedState() { restoreUseKey = false; clearScheduledSwap(); }
    private static void clearScheduledSwap() { scheduledMaceSlot = -1; scheduledTargetId = -1; scheduledSwapTick = -1L; }
    private void resetPendingAttack() {
        pendingMaceSlot = -1;
        pendingTargetId = -1;
        requireSameTarget = true;
        attackPending = false;
        lastSwapTick = -1L;
    }

    private boolean isCrosshairTargetValid(int targetId) {
        if (targetId < 0 || !(client.crosshairTarget instanceof EntityHitResult hit)) return false;
        return hit.getEntity().getId() == targetId && hit.getEntity() instanceof LivingEntity target
            && target.isAlive() && !target.isRemoved() && TargetSelection.isValidTarget(target);
    }

    private void suspendItemUse() {
        if (client.player != null && (client.player.isUsingItem() || client.options.useKey.isPressed())) {
            client.options.useKey.setPressed(false);
            EntityInteractions.stopUsingItem();
        }
        if (!restoreUseKey && KeybindingCache.isPressed(client.options.useKey)) restoreUseKey = true;
    }

    private void onSwapEnded() {
        // The cleaned UI always restores the original slot. The legacy selectors remain only
        // as retired config carriers and are deliberately not consulted here.
        restoreItemUse();
    }

    private void restoreItemUse() {
        if (!restoreUseKey) return;
        restoreUseKey = false;
        if (client.options.useKey == null) return;
        InputUtil.Key key = Access.boundKey(client.options.useKey);
        if (key == null) return;
        InputKey input = key.getCategory() == InputUtil.Type.MOUSE
            ? InputKey.fromMouseCode(key.getCode()) : InputKey.fromCode(key.getCode());
        if (input.isPressed()) client.options.useKey.setPressed(true);
    }

    public static void appendBootstrapSettings(BufferSwapHelper Module) {
        CatalogSettings.append(Module, onlyWeapon);
        CatalogSettings.append(Module, breachRange.enabled);
        CatalogSettings.append(Module, windBurstRange.enabled);
        CatalogSettings.append(Module, densityRange.enabled);
        CatalogSettings.append(Module, fallbackRange.enabled);
        CatalogSettings.append(Module, delay);
        CatalogSettings.append(Module, stunSlam);
        CatalogSettings.append(Module, stunSlotDelay);
        CatalogSettings.append(Module, spearDTap);
    }

    public static void assignBootstrapSettings(BufferSwapHelper Module, BooleanSetting preparedSpearDTap, HotbarSlotsSetting preparedHotbarWhitelist, FloatRangeSetting preparedStunSlotDelay, ItemListSetting preparedReturnItems, FloatSetting preparedMinimumDamage, ChoiceSetting preparedReturnTo, HotbarSlotsSetting preparedReturnSlots, ItemListSetting preparedItemWhitelist, BooleanSetting preparedStunSlam, FloatRangeSetting preparedDelay, BooleanSetting preparedOnlyWeapon, BooleanSetting preparedUseAnyMace) {
        spearDTap = preparedSpearDTap;
        hotbarWhitelist = preparedHotbarWhitelist;
        stunSlotDelay = preparedStunSlotDelay;
        returnItems = preparedReturnItems;
        minimumDamage = preparedMinimumDamage;
        returnTo = preparedReturnTo;
        returnSlots = preparedReturnSlots;
        itemWhitelist = preparedItemWhitelist;
        stunSlam = preparedStunSlam;
        delay = preparedDelay;
        onlyWeapon = preparedOnlyWeapon;
        useAnyMace = preparedUseAnyMace;
    }
}
