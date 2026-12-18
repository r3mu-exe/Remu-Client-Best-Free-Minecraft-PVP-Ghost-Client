package dev.renderbridge.feature.attack.quell.modules.impl.combat;

import dev.renderbridge.feature.attack.quell.init.CatalogText;
import dev.renderbridge.feature.attack.quell.event.Subscribe;
import dev.renderbridge.feature.attack.quell.event.input.AttackKeyEvent;
import dev.renderbridge.feature.attack.quell.event.input.UseKeyEvent;
import dev.renderbridge.event.events.BlockBreakingListener;
import dev.renderbridge.feature.attack.quell.modules.Module;
import dev.renderbridge.feature.attack.quell.handlers.DeferredActionQueue;
import dev.renderbridge.feature.attack.quell.render.bridge.MinecraftRenderState;
import dev.renderbridge.feature.attack.quell.settings.BooleanSetting;
import dev.renderbridge.feature.attack.quell.settings.ChoiceSetting;
import dev.renderbridge.feature.attack.quell.settings.FloatRangeSetting;
import dev.renderbridge.feature.attack.quell.settings.EchoHotbarSlotsSetting;
import dev.renderbridge.feature.attack.quell.settings.IntSetting;
import dev.renderbridge.feature.attack.quell.settings.EchoItemListSetting;
import dev.renderbridge.feature.attack.quell.settings.KeybindSetting;
import dev.renderbridge.feature.attack.quell.utils.CooldownTimer;
import dev.renderbridge.feature.attack.quell.utils.items.InventoryItems;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.entity.decoration.EndCrystalEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.item.Items;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;

public final class QuellCrystalModule extends Module implements BlockBreakingListener {
    private static final double NEARBY_DEATH_RADIUS = 6.0;
    private static final CharSequence returnToOption3 = CatalogText.literal("Original");
    private static final CharSequence returnToOption = CatalogText.literal("Slot");
    private static final CharSequence returnToOption2 = CatalogText.literal("Item");
    private static FloatRangeSetting setDelay;
    private static FloatRangeSetting breakDelay;
    private static IntSetting failChance;
    private static BooleanSetting stopOnKill;
    private static BooleanSetting feint;
    private static BooleanSetting placeObsidian;
    private static FloatRangeSetting slotDelay;
    private static FloatRangeSetting placeObsidianDelay;
    private static BooleanSetting revertSlot;
    private static ChoiceSetting returnTo;
    private static EchoHotbarSlotsSetting returnSlots;
    private static EchoItemListSetting returnItems;
    private static EchoItemListSetting itemWhitelist;
    private static EchoHotbarSlotsSetting hotbarWhitelist;
    private static KeybindSetting activateKey;
    private CooldownTimer placeTimer;
    private CooldownTimer breakTimer;
    private CrystalPlacementStage stage;
    private long stageReadyAtTick;
    private BlockPos pendingObsidianPosition;
    private boolean obsidianPlacementPending;
    private boolean lastActionWasPlacement;
    private boolean actionSentThisTick;
    private static String setDelayTooltip;
    private static String breakDelayTooltip;
    private static String placeObsidianTooltip;
    private static String obsidianOptionsTooltip;

    public QuellCrystalModule() {
        super(new dev.renderbridge.feature.attack.quell.modules.ModuleInfo(dev.renderbridge.util.ProtectedText.fromInts(new int[]{0x5F,0x62,0x78,0x6A,0x22,0x78,0x42,0x50,0x55,0x2B,0x35,0x21}), dev.renderbridge.feature.attack.quell.init.CatalogText.literal("Automatically places and detonates crystals"), dev.renderbridge.feature.attack.quell.modules.ModuleCategory.COMBAT));
        setCategory(dev.renderbridge.feature.FeatureCategory.AUTO);
    }

    @Override
    public void postInitialize() {
        placeTimer = new CooldownTimer();
        breakTimer = new CooldownTimer();
        stage = CrystalPlacementStage.NONE;
        lastActionWasPlacement = true;
        itemWhitelist.setEntrySelected(Items.END_CRYSTAL, true);
        placeObsidian.description(CatalogText.literal("Hit Crystal, places obsidian and switches to crystal when you press the activate key"));
        feint.description(CatalogText.literal("Spam attack and use clicks while holding a crystal, without checking for crystals"));
        itemWhitelist.description(CatalogText.literal("Items you can hold to start the Hit Crystal sequence"));
        slotDelay.setVisibilityPredicate(ignored -> placeObsidian.getValue());
        placeObsidianDelay.setVisibilityPredicate(ignored -> placeObsidian.getValue());
        revertSlot.setVisibilityPredicate(ignored -> placeObsidian.getValue());
        returnTo.setVisibilityPredicate(ignored -> placeObsidian.getValue() && revertSlot.getValue());
        returnSlots.setVisibilityPredicate(ignored -> placeObsidian.getValue() && revertSlot.getValue() && returnTo.isSelected(returnToOption));
        returnItems.setVisibilityPredicate(ignored -> placeObsidian.getValue() && revertSlot.getValue() && returnTo.isSelected(returnToOption2));
        itemWhitelist.setVisibilityPredicate(ignored -> placeObsidian.getValue());
        // Remu exposes the held-item picker, not Echo's nine independent hotbar booleans.
        // An empty source whitelist already means every slot is permitted, so hiding this
        // unsupported editor preserves the source default without the corrupted 1-9 rows.
        hotbarWhitelist.setVisibilityPredicate(ignored -> false);
        returnSlots.setVisibilityPredicate(ignored -> false);
        if (setDelayTooltip == null) setDelayTooltip = "Timing";
        setDelay.tooltip(setDelayTooltip);
        if (breakDelayTooltip == null) breakDelayTooltip = "Timing";
        breakDelay.tooltip(breakDelayTooltip);
        if (placeObsidianTooltip == null) placeObsidianTooltip = "Hit Crystal";
        placeObsidian.tooltip(placeObsidianTooltip);
        if (obsidianOptionsTooltip == null) obsidianOptionsTooltip = "Hit Crystal";
        slotDelay.tooltip(obsidianOptionsTooltip);
        placeObsidianDelay.tooltip(obsidianOptionsTooltip);
        revertSlot.tooltip(obsidianOptionsTooltip);
        returnTo.tooltip(obsidianOptionsTooltip);
        returnSlots.tooltip(obsidianOptionsTooltip);
        returnItems.tooltip(obsidianOptionsTooltip);
        itemWhitelist.tooltip(obsidianOptionsTooltip);
        hotbarWhitelist.tooltip(obsidianOptionsTooltip);
        // FeatureDefaults supplies the source settings through the wrapper list above.  Finish
        // them only after the visibility predicates have been installed, otherwise Remu never
        // materialises the rows for either GUI.
        finishSettings();
    }

    @Override
    public void onEnable() {
        dev.renderbridge.engine.DynamicLightingEngine.INSTANCE.eventBus
                .add(BlockBreakingListener.class, this);
        super.onEnable();
        placeTimer.reset();
        breakTimer.reset();
        lastActionWasPlacement = true;
        actionSentThisTick = false;
        resetSequence(false);
    }

    @Override
    public void onDisable() {
        dev.renderbridge.engine.DynamicLightingEngine.INSTANCE.eventBus
                .remove(BlockBreakingListener.class, this);
        resetSequence(false);
        lastActionWasPlacement = true;
        actionSentThisTick = false;
        super.onDisable();
    }

    @Subscribe
    private void onAttackKey(AttackKeyEvent event) {
        actionSentThisTick = false;
        if (isOutsideWorld() || MinecraftRenderState.getScreen() != null || activateKey.isListeningForKey()) return;
        if (!activateKey.getKey().isPressed()) {
            if (stage != CrystalPlacementStage.NONE) resetSequence(revertSlot.getValue());
            lastActionWasPlacement = true;
            return;
        }
        if (stopOnKill.getValue() && hasNearbyDeadPlayer(NEARBY_DEATH_RADIUS)) {
            if (stage != CrystalPlacementStage.NONE) resetSequence(revertSlot.getValue());
            return;
        }
        updateSequence();
        if (shouldFeint()) {
            if (!breakTimer.hasElapsedTicks(sampleDelayTicks(breakDelay))) return;
            if (!lastActionWasPlacement && placeTimer.hasElapsedTicks(sampleDelayTicks(setDelay))) return;
            if (!rollFailure()) addAttackClick(event);
            breakTimer.reset();
            lastActionWasPlacement = false;
            actionSentThisTick = true;
            return;
        }
        if (event.hasClicks() && shouldSuppressMining()) event.setClickCount(0);
        if (stage != CrystalPlacementStage.NONE && stage != CrystalPlacementStage.CRYSTAL) return;
        if (!InventoryItems.holdsInEitherHand(Items.END_CRYSTAL)) return;
        if (!(client.crosshairTarget instanceof EntityHitResult hit)
                || !(hit.getEntity() instanceof EndCrystalEntity crystal)
                || crystal.isRemoved() || !crystal.isAlive()) return;
        if (!breakTimer.hasElapsedTicks(sampleDelayTicks(breakDelay))) return;
        if (!event.hasClicks() && !rollFailure()) addAttackClick(event);
        breakTimer.reset();
    }

    @Subscribe
    private void onUseKey(UseKeyEvent event) {
        if (isOutsideWorld() || MinecraftRenderState.getScreen() != null || activateKey.isListeningForKey()) return;
        if (!activateKey.getKey().isPressed()) return;
        if (stopOnKill.getValue() && hasNearbyDeadPlayer(NEARBY_DEATH_RADIUS)) return;
        switch (stage) {
            case SWITCH_OBSIDIAN, SWITCH_CRYSTAL -> event.setClickCount(0);
            case PLACE_OBSIDIAN -> handleObsidianUse(event);
            case NONE, CRYSTAL -> handleCrystalUse(event);
        }
    }

    @Override
    public void onBlockBreak(BlockBreakingListener.BlockBreakingEvent event) {
        if (isOutsideWorld() || MinecraftRenderState.getScreen() != null || activateKey.isListeningForKey()) return;
        if (!activateKey.getKey().isPressed() || !shouldSuppressMining()) return;
        if (client.interactionManager.isBreakingBlock()) client.interactionManager.cancelBlockBreaking();
        event.cancel();
    }

    private void updateSequence() {
        BlockState pointedState = getCrosshairBlockState();
        if (pointedState != null && pointedState.isOf(Blocks.RESPAWN_ANCHOR)) {
            if (stage != CrystalPlacementStage.NONE) resetSequence(revertSlot.getValue());
            return;
        }
        if (stage == CrystalPlacementStage.NONE) {
            tryStartSequence();
            if (stage == CrystalPlacementStage.NONE) return;
        }
        CrystalPlacementStage previousStage = null;
        while (stage != previousStage) {
            previousStage = stage;
            switch (stage) {
                case SWITCH_OBSIDIAN -> {
                    if (client.player.age < stageReadyAtTick) return;
                    int slot = findObsidianSlot();
                    if (slot == -1 || !DeferredActionQueue.ensureSelected(this, slot, -1, false)) {
                        resetSequence(false);
                        return;
                    }
                    enterStage(CrystalPlacementStage.PLACE_OBSIDIAN, sampleDelayTicks(placeObsidianDelay));
                }
                case SWITCH_CRYSTAL -> {
                    if (client.player.age < stageReadyAtTick) return;
                    int slot = InventoryItems.findStackInHotbar(stack -> stack.getItem() == Items.END_CRYSTAL);
                    if (slot == -1 || !DeferredActionQueue.ensureSelected(this, slot, -1, false)) {
                        resetSequence(false);
                        return;
                    }
                    stage = CrystalPlacementStage.CRYSTAL;
                    placeTimer.reset();
                }
                default -> { }
            }
        }
    }

    private void tryStartSequence() {
        if (!placeObsidian.getValue()) return;
        if (itemWhitelist.getSelectedCount() != 0
                && !itemWhitelist.isEntrySelected(client.player.getMainHandStack().getItem())) return;
        if (!hotbarWhitelist.permitsCurrentSlot()) return;
        if (!(client.crosshairTarget instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) return;
        BlockPos position = hit.getBlockPos();
        BlockState state = client.world.getBlockState(position);
        boolean hasCrystal = InventoryItems.containsItemInHotbar(item -> item == Items.END_CRYSTAL);
        if (isCrystalBase(state)) {
            if (hasCrystal) enterStage(CrystalPlacementStage.SWITCH_CRYSTAL, sampleDelayTicks(slotDelay));
            return;
        }
        if (state.isAir() || !hasCrystal || findObsidianSlot() == -1) return;
        BlockPos placement = state.isReplaceable() ? position : position.offset(hit.getSide());
        BlockState placementState = client.world.getBlockState(placement);
        if (!placementState.isAir() && !placementState.isReplaceable()) return;
        enterStage(CrystalPlacementStage.SWITCH_OBSIDIAN, sampleDelayTicks(slotDelay));
    }

    private void handleObsidianUse(UseKeyEvent event) {
        if (event.getClickCount() > 1) event.setClickCount(1);
        if (client.player.age < stageReadyAtTick) {
            event.setClickCount(0);
            return;
        }
        if (!(client.crosshairTarget instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) {
            event.setClickCount(0);
            return;
        }
        if (isCrystalBase(client.world.getBlockState(hit.getBlockPos()))) {
            enterStage(CrystalPlacementStage.SWITCH_CRYSTAL, sampleDelayTicks(slotDelay));
            event.setClickCount(0);
            return;
        }
        if (obsidianPlacementPending) {
            if (pendingObsidianPosition != null && isCrystalBase(client.world.getBlockState(pendingObsidianPosition))) {
                enterStage(CrystalPlacementStage.SWITCH_CRYSTAL, sampleDelayTicks(slotDelay));
                event.setClickCount(0);
                return;
            }
            obsidianPlacementPending = false;
            stageReadyAtTick = client.player.age + Math.max(1, sampleDelayTicks(placeObsidianDelay));
            event.setClickCount(0);
            return;
        }
        Item held = client.player.getMainHandStack().getItem();
        if (held != Items.OBSIDIAN && held != Items.BEDROCK) {
            event.setClickCount(0);
            return;
        }
        BlockPos position = new ItemPlacementContext(client.player, Hand.MAIN_HAND, client.player.getMainHandStack(), hit).getBlockPos();
        if (isCrystalBase(client.world.getBlockState(position))) {
            enterStage(CrystalPlacementStage.SWITCH_CRYSTAL, sampleDelayTicks(slotDelay));
            event.setClickCount(0);
            return;
        }
        pendingObsidianPosition = position;
        obsidianPlacementPending = true;
        if (!event.hasClicks()) event.addClick();
    }

    private void handleCrystalUse(UseKeyEvent event) {
        if (shouldFeint()) {
            if (actionSentThisTick) return;
            if (!placeTimer.hasElapsedTicks(sampleDelayTicks(setDelay))) return;
            if (!rollFailure()) event.addClick();
            placeTimer.reset();
            lastActionWasPlacement = true;
            actionSentThisTick = true;
            return;
        }
        if (!InventoryItems.holdsInEitherHand(Items.END_CRYSTAL)) return;
        if (!(client.crosshairTarget instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) return;
        BlockPos position = hit.getBlockPos();
        if (!isCrystalBase(client.world.getBlockState(position)) || hasCrystalEntityCollision(position)) return;
        if (!placeTimer.hasElapsedTicks(sampleDelayTicks(setDelay))) return;
        if (!event.hasClicks() && !rollFailure()) event.addClick();
        placeTimer.reset();
    }

    private void enterStage(CrystalPlacementStage next, int ticks) {
        stage = next;
        stageReadyAtTick = client.player.age + ticks;
        pendingObsidianPosition = null;
        obsidianPlacementPending = false;
    }

    private void resetSequence(boolean restore) {
        int slot = restore ? resolveReturnSlot() : -1;
        if (slot == -1) {
            DeferredActionQueue.finish(this, restore);
        } else {
            DeferredActionQueue.finish(this, false);
            InventoryItems.selectHotbarSlot(slot);
        }
        stage = CrystalPlacementStage.NONE;
        stageReadyAtTick = 0L;
        pendingObsidianPosition = null;
        obsidianPlacementPending = false;
    }

    private int resolveReturnSlot() {
        if (returnTo.isSelected(returnToOption)) return returnSlots.chooseSelectedSlot();
        if (returnTo.isSelected(returnToOption2)) {
            return InventoryItems.findStackInHotbar(stack -> returnItems.isEntrySelected(stack.getItem()));
        }
        return -1;
    }

    private boolean shouldFeint() {
        return feint.getValue() && InventoryItems.holdsInEitherHand(Items.END_CRYSTAL)
                && (stage == CrystalPlacementStage.NONE || stage == CrystalPlacementStage.CRYSTAL);
    }

    private boolean rollFailure() {
        if (failChance.getValue() <= 0) return false;
        return Math.random() * 100.0 < failChance.getValue();
    }

    private static int sampleDelayTicks(FloatRangeSetting setting) {
        return Math.max(0, Math.round(setting.sampleGaussian()));
    }

    private BlockState getCrosshairBlockState() {
        if (client.crosshairTarget instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK) {
            return client.world.getBlockState(hit.getBlockPos());
        }
        return null;
    }

    private boolean shouldSuppressMining() {
        BlockState state = getCrosshairBlockState();
        return state != null && (stage != CrystalPlacementStage.NONE || isCrystalBase(state));
    }

    private int findObsidianSlot() {
        int obsidian = InventoryItems.findStackInHotbar(stack -> stack.getItem() == Items.OBSIDIAN);
        return obsidian != -1 ? obsidian : InventoryItems.findStackInHotbar(stack -> stack.getItem() == Items.BEDROCK);
    }

    private static boolean isCrystalBase(BlockState state) {
        return state != null && (state.isOf(Blocks.OBSIDIAN) || state.isOf(Blocks.BEDROCK));
    }

    private static boolean hasCrystalEntityCollision(BlockPos base) {
        if (client.world == null) return false;
        BlockPos above = base.up();
        if (!client.world.isAir(above)) return false;
        double x = above.getX(), y = above.getY(), z = above.getZ();
        return !client.world.getOtherEntities(null, new Box(x, y, z, x + 1.0, y + 2.0, z + 1.0)).isEmpty();
    }

    private static boolean hasNearbyDeadPlayer(double range) {
        if (client.player == null || client.world == null) return false;
        double squaredRange = range * range;
        for (PlayerEntity player : client.world.getPlayers()) {
            if (player != client.player && player.isDead() && client.player.squaredDistanceTo(player) < squaredRange) return true;
        }
        return false;
    }

    
    public static void appendBootstrapSettings(QuellCrystalModule Module) {
        dev.renderbridge.feature.attack.quell.init.CatalogSettings.append(Module, QuellCrystalModule.setDelay);
        dev.renderbridge.feature.attack.quell.init.CatalogSettings.append(Module, QuellCrystalModule.breakDelay);
        dev.renderbridge.feature.attack.quell.init.CatalogSettings.append(Module, QuellCrystalModule.failChance);
        dev.renderbridge.feature.attack.quell.init.CatalogSettings.append(Module, QuellCrystalModule.stopOnKill);
        dev.renderbridge.feature.attack.quell.init.CatalogSettings.append(Module, QuellCrystalModule.feint);
        dev.renderbridge.feature.attack.quell.init.CatalogSettings.append(Module, QuellCrystalModule.placeObsidian);
        dev.renderbridge.feature.attack.quell.init.CatalogSettings.append(Module, QuellCrystalModule.slotDelay);
        dev.renderbridge.feature.attack.quell.init.CatalogSettings.append(Module, QuellCrystalModule.placeObsidianDelay);
        dev.renderbridge.feature.attack.quell.init.CatalogSettings.append(Module, QuellCrystalModule.revertSlot);
        dev.renderbridge.feature.attack.quell.init.CatalogSettings.append(Module, QuellCrystalModule.returnTo);
        dev.renderbridge.feature.attack.quell.init.CatalogSettings.append(Module, QuellCrystalModule.returnSlots);
        dev.renderbridge.feature.attack.quell.init.CatalogSettings.append(Module, QuellCrystalModule.returnItems);
        dev.renderbridge.feature.attack.quell.init.CatalogSettings.append(Module, QuellCrystalModule.itemWhitelist);
        dev.renderbridge.feature.attack.quell.init.CatalogSettings.append(Module, QuellCrystalModule.activateKey);
    }

    public static java.lang.CharSequence bootstrapReturnToOption3() { return returnToOption3; }
    public static java.lang.CharSequence bootstrapReturnToOption() { return returnToOption; }
    public static java.lang.CharSequence bootstrapReturnToOption2() { return returnToOption2; }

    
    public static void assignBootstrapSettings(QuellCrystalModule Module, dev.renderbridge.feature.attack.quell.settings.FloatRangeSetting preparedSetDelay, dev.renderbridge.feature.attack.quell.settings.FloatRangeSetting preparedPlaceObsidianDelay, dev.renderbridge.feature.attack.quell.settings.BooleanSetting preparedRevertSlot, dev.renderbridge.feature.attack.quell.settings.BooleanSetting preparedFeint, dev.renderbridge.feature.attack.quell.settings.FloatRangeSetting preparedBreakDelay, dev.renderbridge.feature.attack.quell.settings.FloatRangeSetting preparedSlotDelay, dev.renderbridge.feature.attack.quell.settings.BooleanSetting preparedPlaceObsidian, dev.renderbridge.feature.attack.quell.settings.EchoHotbarSlotsSetting preparedHotbarWhitelist, dev.renderbridge.feature.attack.quell.settings.EchoItemListSetting preparedItemWhitelist, dev.renderbridge.feature.attack.quell.settings.EchoHotbarSlotsSetting preparedReturnSlots, dev.renderbridge.feature.attack.quell.settings.IntSetting preparedFailChance, dev.renderbridge.feature.attack.quell.settings.ChoiceSetting preparedReturnTo, dev.renderbridge.feature.attack.quell.settings.KeybindSetting preparedActivateKey, dev.renderbridge.feature.attack.quell.settings.EchoItemListSetting preparedReturnItems, dev.renderbridge.feature.attack.quell.settings.BooleanSetting preparedStopOnKill) {
        QuellCrystalModule.setDelay = preparedSetDelay;
        QuellCrystalModule.placeObsidianDelay = preparedPlaceObsidianDelay;
        QuellCrystalModule.revertSlot = preparedRevertSlot;
        QuellCrystalModule.feint = preparedFeint;
        QuellCrystalModule.breakDelay = preparedBreakDelay;
        QuellCrystalModule.slotDelay = preparedSlotDelay;
        QuellCrystalModule.placeObsidian = preparedPlaceObsidian;
        QuellCrystalModule.hotbarWhitelist = preparedHotbarWhitelist;
        QuellCrystalModule.itemWhitelist = preparedItemWhitelist;
        QuellCrystalModule.returnSlots = preparedReturnSlots;
        QuellCrystalModule.failChance = preparedFailChance;
        QuellCrystalModule.returnTo = preparedReturnTo;
        QuellCrystalModule.activateKey = preparedActivateKey;
        QuellCrystalModule.returnItems = preparedReturnItems;
        QuellCrystalModule.stopOnKill = preparedStopOnKill;
    }

    private static void addAttackClick(AttackKeyEvent event) {
        event.addClick();
    }
}

