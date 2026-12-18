package dev.renderbridge.feature.misc;

import com.lambyvals.lumenflare.ItemUseBridge;
import dev.renderbridge.config.BooleanSettingEntry;
import dev.renderbridge.config.KeybindSettingEntry;
import dev.renderbridge.config.ModeSettingEntry;
import dev.renderbridge.event.events.TickListener;
import dev.renderbridge.feature.ActivationOnlyFeature;
import dev.renderbridge.feature.Feature;
import dev.renderbridge.feature.FeatureCategory;
import dev.renderbridge.util.InventoryUtils;
import dev.renderbridge.util.KeyUtils;
import dev.renderbridge.util.ProtectedText;
import dev.renderbridge.util.WorldUtils;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.registry.Registries;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.lwjgl.glfw.GLFW;

import java.util.LinkedHashSet;
import java.util.Set;

abstract class FootingPlacementFeature extends Feature implements TickListener, ActivationOnlyFeature {
    private static final int ATTEMPT_COOLDOWN_TICKS = 3;

    private enum SwapMode { Silent, Legit }
    private enum LegitStage { IDLE, PLACE, RESTORE }

    private final ModeSettingEntry<SwapMode> swapMode = new ModeSettingEntry<>(
        ProtectedText.fromInts(new int[]{0x53,0x78,0x68,0x60}), SwapMode.Silent, SwapMode.class);
    private final KeybindSettingEntry activateKey = new KeybindSettingEntry(
        ProtectedText.fromInts(new int[]{0x5F,0x74,0x78,0x6C,0x74,0x5A,0x44,0x4C,0x06,0x14,0x31,0x34}),
        GLFW.GLFW_KEY_UNKNOWN,
        false
    );
    private final BooleanSettingEntry osClickSim = new BooleanSettingEntry(
        ProtectedText.fromInts(new int[]{0x51,0x44,0x2C,0x46,0x6E,0x52,0x53,0x42,0x06,0x0C,0x3D,0x20}), true);

    private final Identifier placementItemId;
    private final boolean usesItemRaycast;
    private final ItemUseBridge rightClicks;
    private int cooldownTicks;
    private int originalSlot = -1;
    private int pendingItemSlot = -1;
    private Placement pendingPlacement;
    private LegitStage legitStage = LegitStage.IDLE;
    private boolean activationWasDown;

    FootingPlacementFeature(
        CharSequence name,
        CharSequence description,
        Identifier placementItemId,
        boolean usesItemRaycast,
        String threadName
    ) {
        super(name, description, -1, FeatureCategory.WORLD);
        this.placementItemId = placementItemId;
        this.usesItemRaycast = usesItemRaycast;
        this.rightClicks = new ItemUseBridge(threadName);
        activateKey.setDescription("Set the key that activates the placement.");
        swapMode.setDescription("Choose how the module selects the item it uses.");
        addSettings(swapMode, activateKey, osClickSim);
    }

    @Override
    public void onEnable() {
        reset(false);
        activationWasDown = false;
        eventBus.add(TickListener.class, this);
        super.onEnable();
    }

    @Override
    public void onDisable() {
        eventBus.remove(TickListener.class, this);
        reset(true);
        activationWasDown = false;
        super.onDisable();
    }

    @Override
    public KeybindSettingEntry getActivationKeySetting() {
        return activateKey;
    }

    @Override
    public void onTick() {
        if (!runtimeReady()) {
            reset(true);
            activationWasDown = false;
            return;
        }

        boolean activationDown = activationDown();
        boolean activationPressed = activationDown && !activationWasDown;
        activationWasDown = activationDown;

        if (cooldownTicks > 0) {
            cooldownTicks--;
            return;
        }

        if (swapMode.getMode() == SwapMode.Silent) {
            if (legitStage != LegitStage.IDLE) reset(true);
            if (activationPressed) attemptSilentPlacement();
        } else {
            if (legitStage != LegitStage.IDLE || activationPressed) {
                advanceLegitPlacement();
            }
        }
    }

    private void attemptSilentPlacement() {
        Placement placement = findPlacement();
        int itemSlot = findHotbarSlot();
        if (placement == null || itemSlot < 0) return;

        int selectedSlot = mc.player.getInventory().getSelectedSlot();
        try {
            if (selectedSlot != itemSlot) InventoryUtils.setInvSlot(itemSlot);
            performPlacement(placement);
            cooldownTicks = ATTEMPT_COOLDOWN_TICKS;
        } finally {
            if (mc.player != null && selectedSlot >= 0 && selectedSlot < 9
                && mc.player.getInventory().getSelectedSlot() != selectedSlot) {
                InventoryUtils.setInvSlot(selectedSlot);
            }
        }
    }

    private void advanceLegitPlacement() {
        switch (legitStage) {
            case IDLE -> {
                Placement placement = findPlacement();
                int itemSlot = findHotbarSlot();
                if (placement == null || itemSlot < 0) return;

                originalSlot = mc.player.getInventory().getSelectedSlot();
                pendingItemSlot = itemSlot;
                pendingPlacement = placement;
                if (originalSlot != itemSlot) InventoryUtils.setInvSlot(itemSlot);
                legitStage = LegitStage.PLACE;
            }
            case PLACE -> {
                if (pendingPlacement == null || pendingItemSlot < 0
                    || !isPlacementItem(mc.player.getInventory().getStack(pendingItemSlot).getItem())
                    || !isPlacementItem(mc.player.getMainHandStack().getItem())) {
                    reset(true);
                    return;
                }
                Placement currentPlacement = findPlacement();
                if (currentPlacement == null) {
                    reset(true);
                    return;
                }
                pendingPlacement = currentPlacement;
                performPlacement(currentPlacement);
                legitStage = LegitStage.RESTORE;
            }
            case RESTORE -> {
                restoreOriginalSlot();
                clearLegitState();
                cooldownTicks = ATTEMPT_COOLDOWN_TICKS;
            }
        }
    }

    private boolean performPlacement(Placement placement) {
        if (osClickSim.getValue()) rightClicks.pulse(mc);

        ActionResult result = usesItemRaycast
            ? useItemToward(placement.hit().getPos())
            : mc.interactionManager.interactBlock(mc.player, Hand.MAIN_HAND, placement.hit());
        if (result.isAccepted()) mc.player.swingHand(Hand.MAIN_HAND);
        return result.isAccepted();
    }

    /** BucketItem places fluid from a view raycast, so aim only the outgoing use action at the target. */
    private ActionResult useItemToward(Vec3d target) {
        float originalYaw = mc.player.getYaw();
        float originalPitch = mc.player.getPitch();
        Vec3d delta = target.subtract(mc.player.getEyePos());
        double horizontal = Math.hypot(delta.x, delta.z);
        float targetYaw = horizontal < 1.0E-6D
            ? originalYaw
            : (float) Math.toDegrees(Math.atan2(-delta.x, delta.z));
        float targetPitch = (float) Math.toDegrees(-Math.atan2(delta.y, horizontal));

        mc.player.setYaw(MathHelper.wrapDegrees(targetYaw));
        mc.player.setPitch(MathHelper.clamp(targetPitch, -90.0F, 90.0F));
        try {
            return mc.interactionManager.interactItem(mc.player, Hand.MAIN_HAND);
        } finally {
            mc.player.setYaw(originalYaw);
            mc.player.setPitch(originalPitch);
        }
    }

    private Placement findPlacement() {
        BlockHitResult bestHit = null;
        double bestDistanceSquared = Double.MAX_VALUE;
        double interactionRange = mc.player.getBlockInteractionRange();
        double maxDistanceSquared = interactionRange * interactionRange;

        for (PlayerEntity target : mc.world.getPlayers()) {
            if (target == mc.player || !target.isAlive() || target.isSpectator()
                || WorldUtils.isIgnoredFriend(target) || !mc.player.canSee(target)) continue;

            for (BlockPos feet : feetCandidates(target)) {
                if (!mc.world.getBlockState(feet).isReplaceable()) continue;

                BlockPos support = feet.down();
                if (mc.world.getBlockState(support).getCollisionShape(mc.world, support).isEmpty()) continue;

                Vec3d hitPos = new Vec3d(feet.getX() + 0.5D, feet.getY(), feet.getZ() + 0.5D);
                double distanceSquared = mc.player.getEyePos().squaredDistanceTo(hitPos);
                if (distanceSquared > maxDistanceSquared || distanceSquared >= bestDistanceSquared) continue;

                bestDistanceSquared = distanceSquared;
                bestHit = new BlockHitResult(hitPos, Direction.UP, support, false);
            }
        }

        return bestHit == null ? null : new Placement(bestHit);
    }

    private Set<BlockPos> feetCandidates(PlayerEntity target) {
        double y = target.getBoundingBox().minY + 0.01D;
        double inset = 0.06D;
        Set<BlockPos> candidates = new LinkedHashSet<>();
        candidates.add(BlockPos.ofFloored(target.getX(), y, target.getZ()));
        candidates.add(BlockPos.ofFloored(target.getBoundingBox().minX + inset, y, target.getBoundingBox().minZ + inset));
        candidates.add(BlockPos.ofFloored(target.getBoundingBox().maxX - inset, y, target.getBoundingBox().minZ + inset));
        candidates.add(BlockPos.ofFloored(target.getBoundingBox().minX + inset, y, target.getBoundingBox().maxZ - inset));
        candidates.add(BlockPos.ofFloored(target.getBoundingBox().maxX - inset, y, target.getBoundingBox().maxZ - inset));
        return candidates;
    }

    private int findHotbarSlot() {
        for (int slot = 0; slot < 9; slot++) {
            if (isPlacementItem(mc.player.getInventory().getStack(slot).getItem())) return slot;
        }
        return -1;
    }

    private boolean isPlacementItem(Item item) {
        return placementItemId.equals(Registries.ITEM.getId(item));
    }

    private boolean activationDown() {
        int key = activateKey.getKey();
        if (key == GLFW.GLFW_KEY_UNKNOWN) return false;
        if (key == GLFW.GLFW_MOUSE_BUTTON_RIGHT && rightClicks.isPulseActive()) {
            return activationWasDown;
        }
        return KeyUtils.isActivationHeld(key);
    }

    private void restoreOriginalSlot() {
        if (originalSlot >= 0 && originalSlot < 9
            && mc.player != null && mc.player.getInventory().getSelectedSlot() != originalSlot) {
            InventoryUtils.setInvSlot(originalSlot);
        }
        originalSlot = -1;
    }

    private void clearLegitState() {
        pendingPlacement = null;
        pendingItemSlot = -1;
        legitStage = LegitStage.IDLE;
    }

    private void reset(boolean restoreSlot) {
        if (restoreSlot && mc != null && mc.player != null) restoreOriginalSlot();
        clearLegitState();
        cooldownTicks = 0;
    }

    private boolean runtimeReady() {
        return mc != null && mc.player != null && mc.world != null
            && mc.interactionManager != null && mc.currentScreen == null && mc.getWindow() != null;
    }

    private record Placement(BlockHitResult hit) {
    }
}
