package dev.renderbridge.feature.attack.quell.utils.placement;

import dev.renderbridge.feature.attack.quell.MinecraftAccess;
import dev.renderbridge.feature.attack.quell.event.interaction.ItemUseEvent;
import dev.renderbridge.feature.attack.quell.keyboard.KeybindingCache;
import dev.renderbridge.feature.attack.quell.render.bridge.MinecraftRenderState;
import dev.renderbridge.feature.attack.quell.settings.BooleanSetting;
import dev.renderbridge.feature.attack.quell.settings.FloatRangeSetting;
import dev.renderbridge.feature.attack.quell.settings.EchoHotbarSlotsSetting;
import dev.renderbridge.feature.attack.quell.settings.IntSetting;
import dev.renderbridge.feature.attack.quell.settings.EchoItemListSetting;
import dev.renderbridge.feature.attack.quell.settings.Setting;
import dev.renderbridge.feature.attack.quell.utils.MathRng;
import dev.renderbridge.feature.attack.quell.utils.items.InventoryItems;
import dev.renderbridge.util.ProtectedText;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.block.Blocks;
import net.minecraft.block.RespawnAnchorBlock;
import net.minecraft.entity.Entity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.packet.s2c.play.BlockUpdateS2CPacket;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;

public class AnchorController implements MinecraftAccess {
    private static final int PLACEMENT_CONFIRMATION_TICKS = 20;
    private static final int MAX_ANCHOR_CHARGES = 4;
    private static final int EXPLOSION_EFFECT_WINDOW_TICKS = 20;
    private static final int DETONATION_RETRY_TICKS = 20;
    private static final List<Item> DEFAULT_WHITELIST = List.of(
            Items.RESPAWN_ANCHOR, Items.GLOWSTONE, Items.WOODEN_SWORD, Items.STONE_SWORD, Items.IRON_SWORD, Items.GOLDEN_SWORD, Items.DIAMOND_SWORD, Items.NETHERITE_SWORD);

    private final Predicate<Object> visibleWhen;
    public final BooleanSetting autoCharge;
    public final IntSetting chargeChance;
    public final FloatRangeSetting charges;
    public final FloatRangeSetting emberDelay;
    public final IntSetting emberChance;
    public final BooleanSetting autoExplode;
    public final IntSetting explodeSlot;
    public final FloatRangeSetting burstDelay;
    public final IntSetting burstChance;
    public final BooleanSetting safeAnchor;
    public final FloatRangeSetting safeBlockDelay;
    public final EchoItemListSetting itemWhitelist;
    public final EchoHotbarSlotsSetting hotbarWhitelist;
    public final FloatRangeSetting slotDelay;
    public final IntSetting slotChance;

    private int switchTicks;
    private int glowstoneTicks;
    private int explodeTicks;
    private int safetyTicks;
    private boolean interacting;
    private boolean restoreUseKey;
    private int selectedAutomationSlot;
    private BlockPos pendingSafetyAnchor;
    private BlockPos safetyAnchor;
    private boolean safetyBlockPlaced;
    private BlockPos recentExplodedAnchor;
    private int recentDetonationTick;
    private BlockPos chargeTarget;
    private int targetCharges;
    private volatile BlockPos pendingPlacement;
    private volatile BlockPos rejectedPlacement;
    private int placementTick;
    private Vec3d lastExplosionPosition;
    private int lastExplosionTick;

    public AnchorController(Predicate<Object> visibleWhen) {
        autoCharge = new BooleanSetting(ProtectedText.fromInts(new int[]{0x5F,0x62,0x78,0x6A,0x22,0x78,0x58,0x48,0x54,0x38,0x31}), true);
        chargeChance = new IntSetting(ProtectedText.fromInts(new int[]{0x5D,0x7F,0x6D,0x77,0x65,0x5E,0x10,0x6A,0x4E,0x3E,0x3A,0x2E,0x2F}), 100, 0, 100, "%");
        charges = new FloatRangeSetting(ProtectedText.fromInts(new int[]{0x5D,0x7F,0x6D,0x77,0x65,0x5E,0x43}), 1.0F, 1.0F, 1.0F, 4.0F, 1.0F, " charges");
        emberDelay = new FloatRangeSetting(ProtectedText.fromInts(new int[]{0x59,0x7B,0x63,0x72,0x71,0x4F,0x5F,0x47,0x43,0x7F,0x10,0x28,0x26,0x22,0x01}), 0.0F, 1.0F, 0.0F, 20.0F, 1.0F, " ticks");
        emberChance = new IntSetting(ProtectedText.fromInts(new int[]{0x59,0x7B,0x63,0x72,0x71,0x4F,0x5F,0x47,0x43,0x7F,0x17,0x25,0x2B,0x2D,0x1B,0x14}), 100, 0, 100, "%");
        autoExplode = new BooleanSetting(ProtectedText.fromInts(new int[]{0x5F,0x62,0x78,0x6A,0x22,0x7E,0x48,0x59,0x4A,0x30,0x30,0x28}), true);
        explodeSlot = new IntSetting(ProtectedText.fromInts(new int[]{0x5B,0x6F,0x7C,0x69,0x6D,0x5F,0x55,0x09,0x75,0x33,0x3B,0x39}), 1, 1, 9);
        burstDelay = new FloatRangeSetting(ProtectedText.fromInts(new int[]{0x5B,0x6F,0x7C,0x69,0x6D,0x5F,0x55,0x09,0x62,0x3A,0x38,0x2C,0x33}), 0.0F, 1.0F, 0.0F, 20.0F, 1.0F, " ticks");
        burstChance = new IntSetting(ProtectedText.fromInts(new int[]{0x5B,0x6F,0x7C,0x69,0x6D,0x5F,0x55,0x09,0x65,0x37,0x35,0x23,0x29,0x26}), 100, 0, 100, "%");
        safeAnchor = new BooleanSetting(ProtectedText.fromInts(new int[]{0x4D,0x76,0x6A,0x60,0x22,0x7A,0x5E,0x4A,0x4E,0x30,0x26}), false);
        safeBlockDelay = new FloatRangeSetting(ProtectedText.fromInts(new int[]{0x4D,0x76,0x6A,0x60,0x22,0x79,0x5C,0x46,0x45,0x34,0x74,0x09,0x2F,0x2F,0x19,0x08}), 0.0F, 1.0F, 0.0F, 20.0F, 1.0F, " ticks");
        // This is intentionally the same single searchable image picker that Piercing uses for
        // its Interact blocks.  The backing per-item values remain hidden so selections still
        // persist in existing configs without turning the module page into a long checkbox list.
        itemWhitelist = new EchoItemListSetting(ProtectedText.fromInts(new int[]{0x57,0x79,0x78,0x60,0x70,0x5A,0x53,0x5D,0x06,0x16,0x20,0x28,0x27,0x30}));
        hotbarWhitelist = new EchoHotbarSlotsSetting(ProtectedText.fromInts(new int[]{0x56,0x78,0x78,0x67,0x63,0x49,0x10,0x7E,0x4E,0x36,0x20,0x28,0x26,0x2A,0x0B,0x05}));
        slotDelay = new FloatRangeSetting(ProtectedText.fromInts(new int[]{0x4D,0x60,0x65,0x71,0x61,0x53,0x10,0x6D,0x43,0x33,0x35,0x34}), 0.0F, 1.0F, 0.0F, 20.0F, 1.0F, " ticks");
        slotChance = new IntSetting(ProtectedText.fromInts(new int[]{0x4D,0x60,0x65,0x71,0x61,0x53,0x10,0x6A,0x4E,0x3E,0x3A,0x2E,0x2F}), 100, 0, 100, "%");
        selectedAutomationSlot = -1;
        this.visibleWhen = visibleWhen;
        for (Item item : DEFAULT_WHITELIST) {
            itemWhitelist.setEntrySelected(item, true);
        }
        autoCharge.setVisibilityPredicate(this.visibleWhen);
        chargeChance.setVisibilityPredicate(this::showChargeChance);
        charges.setVisibilityPredicate(this::showCharges);
        emberDelay.setVisibilityPredicate(this::showEmberDelay);
        emberChance.setVisibilityPredicate(this::showEmberChance);
        autoExplode.setVisibilityPredicate(this.visibleWhen);
        explodeSlot.setVisibilityPredicate(this.visibleWhen);
        burstDelay.setVisibilityPredicate(this::showBurstDelay);
        burstChance.setVisibilityPredicate(this::showBurstChance);
        slotDelay.setVisibilityPredicate(this.visibleWhen);
        slotChance.setVisibilityPredicate(this.visibleWhen);
        itemWhitelist.setVisibilityPredicate(this.visibleWhen);
        // Auto Anchor's independent slot filter remains part of the controller's source logic,
        // but it is not useful in Remu's compact UI. With no slots selected it permits every
        // hotbar slot, which is the source default behaviour.
        hotbarWhitelist.setVisibilityPredicate(ignored -> false);
    }

    public List<Setting> getSettings() {
        return List.of(autoCharge, chargeChance, charges, emberDelay, emberChance, autoExplode, explodeSlot, burstDelay, burstChance, slotDelay, slotChance, itemWhitelist, hotbarWhitelist);
    }

    public void reset() {
        switchTicks = 0;
        glowstoneTicks = 0;
        explodeTicks = 0;
        safetyTicks = 0;
        interacting = false;
        selectedAutomationSlot = -1;
        chargeTarget = null;
        pendingPlacement = null;
        rejectedPlacement = null;
        lastExplosionPosition = null;
        resetSafety();
    }

    
    public boolean onItemUse(ItemUseEvent.Pre event) {
        if (event.getPlayer() != CLIENT.player || event.getHand() != Hand.MAIN_HAND) {
            return false;
        }
        if (interacting || !isAllowedHeldItem()) {
            return false;
        }
        BlockHitResult hit = event.getBlockHit();
        if (hit == null || hit.getType() != HitResult.Type.BLOCK) {
            return false;
        }
        if (safetyAnchor != null && !hasUnchargedSafetyAnchor()) {
            resetSafety();
        }
        if (hasUnchargedSafetyAnchor() && !PlacementWorldQueries.isBlock(hit.getBlockPos(), Blocks.RESPAWN_ANCHOR)) {
            event.cancel();
            return true;
        }
        if (event.getStack().isOf(Items.RESPAWN_ANCHOR)
                && !PlacementWorldQueries.isBlock(hit.getBlockPos(), Blocks.RESPAWN_ANCHOR)) {
            resetDelays();
            pendingPlacement = placementPosition(hit).toImmutable();
            rejectedPlacement = null;
            placementTick = CLIENT.player.age;
            pendingSafetyAnchor = safeAnchor.getValue() ? placementPosition(hit) : null;
            safetyAnchor = null;
            safetyBlockPlaced = false;
            return false;
        }
        if (!PlacementWorldQueries.isBlock(hit.getBlockPos(), Blocks.RESPAWN_ANCHOR)) {
            return false;
        }
        boolean needsCharge = needsMoreCharges(hit.getBlockPos());
        if (needsCharge && !autoCharge.getValue()) {
            return false;
        }
        if (!needsCharge && !autoExplode.getValue()) {
            return false;
        }
        event.cancel();
        return true;
    }

    public void onItemUseComplete(ItemUseEvent.Post event) {
        if (event.getPlayer() != CLIENT.player || event.getHand() != Hand.MAIN_HAND || pendingSafetyAnchor == null) {
            return;
        }
        safetyAnchor = pendingSafetyAnchor;
        if (!safeAnchor.getValue() || !PlacementWorldQueries.isUnchargedRespawnAnchor(safetyAnchor)) {
            safetyAnchor = null;
        }
        pendingSafetyAnchor = null;
    }

    public void onBlockUpdate(BlockUpdateS2CPacket packet) {
        BlockPos position = packet.getPos();
        if (!position.equals(pendingPlacement) && !position.equals(rejectedPlacement)) {
            return;
        }
        boolean anchorPresent = packet.getState().isOf(Blocks.RESPAWN_ANCHOR);
        CLIENT.execute(() -> applyBlockUpdate(position, anchorPresent));
    }

    public void onExplosion(Vec3d position) {
        CLIENT.execute(() -> rememberExplosion(position));
    }

    private boolean shouldDelayCharging(BlockPos position) {
        if (CLIENT.player.age - placementTick > PLACEMENT_CONFIRMATION_TICKS) {
            pendingPlacement = null;
            rejectedPlacement = null;
            return false;
        }
        if (position.equals(rejectedPlacement)) {
            return true;
        }
        return position.equals(pendingPlacement)
                && (isNearRecentExplosion(position) || wouldIntersectMovingEntity(position));
    }

    private boolean isNearRecentExplosion(BlockPos position) {
        return lastExplosionPosition != null
                && CLIENT.player.age - lastExplosionTick <= EXPLOSION_EFFECT_WINDOW_TICKS
                && lastExplosionPosition.squaredDistanceTo(Vec3d.ofCenter(position)) <= 36.0;
    }

    static boolean wouldIntersectMovingEntity(BlockPos position) {
        Box placement = new Box(position);
        for (Entity entity : CLIENT.world.getOtherEntities(CLIENT.player, placement.expand(3.0))) {
            if (!entity.isAlive() || entity.isSpectator()) {
                continue;
            }
            Vec3d displacement = entity.getEntityPos().subtract(entity.lastX, entity.lastY, entity.lastZ);
            if (entity.getBoundingBox().expand(1.0 + displacement.length() * 5.0).intersects(placement)) {
                return true;
            }
        }
        return false;
    }

    private void resetDelays() {
        switchTicks = 0;
        glowstoneTicks = 0;
        explodeTicks = 0;
        safetyTicks = 0;
    }

    public void onInputPre() {
        if (MinecraftRenderState.getScreen() != null || CLIENT.player == null || CLIENT.world == null) {
            return;
        }
        if (recentExplodedAnchor != null && !PlacementWorldQueries.isBlock(recentExplodedAnchor, Blocks.RESPAWN_ANCHOR)) {
            recentExplodedAnchor = null;
        }
        if (!KeybindingCache.isPressed(CLIENT.options.useKey)) {
            selectedAutomationSlot = -1;
            resetSafety();
        } else if (safetyAnchor != null && !hasUnchargedSafetyAnchor()) {
            resetSafety();
        }
        if (hasUnchargedSafetyAnchor() && !safetyBlockPlaced
                && CLIENT.crosshairTarget instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK
                && !PlacementWorldQueries.isBlock(hit.getBlockPos(), Blocks.RESPAWN_ANCHOR)) {
            if (safetyTicks++ >= sampleDelay(safeBlockDelay)) {
                placeSafetyBlock(hit);
            }
            return;
        }
        switchTicks++;
        glowstoneTicks++;
        explodeTicks++;
        if (!(CLIENT.crosshairTarget instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) {
            return;
        }
        if (!KeybindingCache.isPressed(CLIENT.options.useKey) || !isAllowedHeldItem()) {
            return;
        }
        if (!PlacementWorldQueries.isBlock(hit.getBlockPos(), Blocks.RESPAWN_ANCHOR)) {
            if (isHoldingSelectedGlowstone()) {
                suppressUseKey();
            }
            return;
        }
        if (hit.getBlockPos().equals(recentExplodedAnchor) && CLIENT.player.age - recentDetonationTick <= DETONATION_RETRY_TICKS) {
            suppressUseKey();
            return;
        }
        suppressUseKey();
        if (needsMoreCharges(hit.getBlockPos())) {
            chargeAnchor(hit);
        } else {
            explodeAnchor(hit);
        }
    }

    private void chargeAnchor(BlockHitResult hit) {
        if (!passesChance(chargeChance.getValue())) {
            return;
        }
        if (switchTicks < sampleDelay(slotDelay)) {
            return;
        }
        if (!CLIENT.player.getMainHandStack().isOf(Items.GLOWSTONE)) {
            if (!passesChance(slotChance.getValue())) {
                return;
            }
            switchTicks = 0;
            InventoryItems.selectItemFromHotbar(Items.GLOWSTONE);
            selectedAutomationSlot = CLIENT.player.getInventory().getSelectedSlot();
        }
        if (!autoCharge.getValue() || !CLIENT.player.getMainHandStack().isOf(Items.GLOWSTONE)) {
            return;
        }
        if (glowstoneTicks < sampleDelay(emberDelay) || shouldDelayCharging(hit.getBlockPos())) {
            return;
        }
        if (!passesChance(emberChance.getValue())) {
            return;
        }
        glowstoneTicks = 0;
        explodeTicks = 0;
        switchTicks = 0;
        interact(hit);
    }

    private void explodeAnchor(BlockHitResult hit) {
        int slot = explodeSlot.getValue() - 1;
        if (CLIENT.player.getInventory().getSelectedSlot() != slot) {
            if (switchTicks < sampleDelay(slotDelay) || !passesChance(slotChance.getValue())) {
                return;
            }
            switchTicks = 0;
            InventoryItems.selectHotbarSlot(slot);
            selectedAutomationSlot = slot;
        }
        if (CLIENT.player.getInventory().getSelectedSlot() != slot || !autoExplode.getValue()) {
            return;
        }
        if (explodeTicks < sampleDelay(burstDelay) || !passesChance(burstChance.getValue())) {
            return;
        }
        explodeTicks = 0;
        interact(hit);
        recentExplodedAnchor = hit.getBlockPos();
        recentDetonationTick = CLIENT.player.age;
    }

    public void onInputPost() {
        if (!restoreUseKey) {
            return;
        }
        restoreUseKey = false;
        if (MinecraftRenderState.getScreen() == null && KeybindingCache.isPressed(CLIENT.options.useKey)) {
            CLIENT.options.useKey.setPressed(true);
        }
    }

    private void suppressUseKey() {
        restoreUseKey = true;
        CLIENT.options.useKey.setPressed(false);
    }

    private void interact(BlockHitResult hit) {
        interacting = true;
        suppressUseKey();
        PlacementWorldQueries.interactMainHand(hit, true);
        interacting = false;
    }

    private void placeSafetyBlock(BlockHitResult hit) {
        int slot = InventoryItems.findStackInHotbar(AnchorController::isSafetyBlock);
        if (slot == -1) {
            return;
        }
        InventoryItems.selectHotbarSlot(slot);
        selectedAutomationSlot = slot;
        if (!CLIENT.player.getMainHandStack().isOf(Items.GLOWSTONE)) {
            return;
        }
        interacting = true;
        suppressUseKey();
        ActionResult result = PlacementWorldQueries.interactMainHand(hit, true);
        interacting = false;
        safetyBlockPlaced = result.isAccepted();
    }

    public boolean isInteracting() {
        return interacting;
    }

    private boolean hasUnchargedSafetyAnchor() {
        return safetyAnchor != null && PlacementWorldQueries.isUnchargedRespawnAnchor(safetyAnchor);
    }

    private void resetSafety() {
        pendingSafetyAnchor = null;
        safetyAnchor = null;
        safetyBlockPlaced = false;
        safetyTicks = 0;
    }

    static BlockPos placementPosition(BlockHitResult hit) {
        return new ItemPlacementContext(CLIENT.player, Hand.MAIN_HAND, CLIENT.player.getMainHandStack(), hit).getBlockPos();
    }

    private boolean needsMoreCharges(BlockPos position) {
        int currentCharges = CLIENT.world.getBlockState(position).get(RespawnAnchorBlock.CHARGES);
        if (currentCharges == 0) {
            chargeTarget = null;
            return true;
        }
        if (!autoCharge.getValue()) {
            return false;
        }
        if (!position.equals(chargeTarget)) {
            chargeTarget = position.toImmutable();
            int minimum = Math.round(charges.getLower());
            int maximum = Math.round(charges.getUpper());
            targetCharges = Math.clamp((long) MathRng.randomInt(minimum, maximum + 1), 1, MAX_ANCHOR_CHARGES);
        }
        return currentCharges < targetCharges;
    }

    private boolean isHoldingSelectedGlowstone() {
        return selectedAutomationSlot != -1
                && CLIENT.player.getInventory().getSelectedSlot() == selectedAutomationSlot
                && CLIENT.player.getMainHandStack().isOf(Items.GLOWSTONE);
    }

    private boolean isAllowedHeldItem() {
        if (selectedAutomationSlot != -1 && CLIENT.player.getInventory().getSelectedSlot() == selectedAutomationSlot) {
            return true;
        }
        return itemWhitelist.acceptsHeldItem() && hotbarWhitelist.permitsCurrentSlot();
    }

    private static int sampleDelay(FloatRangeSetting setting) {
        return Math.max(0, Math.round(setting.sampleGaussian()));
    }

    private static boolean passesChance(int percent) {
        return percent >= 100 || MathRng.randomInt(1, 100) <= percent;
    }

    static boolean isSafetyBlock(ItemStack stack) {
        return stack.isOf(Items.GLOWSTONE);
    }

    private void rememberExplosion(Vec3d position) {
        if (CLIENT.player == null) {
            return;
        }
        lastExplosionPosition = position;
        lastExplosionTick = CLIENT.player.age;
    }

    private void applyBlockUpdate(BlockPos position, boolean anchorPresent) {
        if (!position.equals(pendingPlacement) && !position.equals(rejectedPlacement)) {
            return;
        }
        pendingPlacement = null;
        rejectedPlacement = anchorPresent ? null : position;
    }

    private boolean showSafeBlockDelay(Object context) { return visibleWhen.test(context) && safeAnchor.getValue(); }
    private boolean showBurstChance(Object context) { return visibleWhen.test(context) && autoExplode.getValue(); }
    private boolean showBurstDelay(Object context) { return visibleWhen.test(context) && autoExplode.getValue(); }
    private boolean showEmberChance(Object context) { return visibleWhen.test(context) && autoCharge.getValue(); }
    private boolean showEmberDelay(Object context) { return visibleWhen.test(context) && autoCharge.getValue(); }
    private boolean showCharges(Object context) { return visibleWhen.test(context) && autoCharge.getValue(); }
    private boolean showChargeChance(Object context) { return visibleWhen.test(context) && autoCharge.getValue(); }
}

