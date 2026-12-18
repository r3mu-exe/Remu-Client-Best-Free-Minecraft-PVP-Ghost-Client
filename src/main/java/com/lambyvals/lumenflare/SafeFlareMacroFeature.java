package com.lambyvals.lumenflare;

import dev.renderbridge.config.BooleanSettingEntry;
import dev.renderbridge.config.KeybindSettingEntry;
import dev.renderbridge.config.ModeSettingEntry;
import dev.renderbridge.config.NumberSettingEntry;
import dev.renderbridge.event.events.GameRenderListener;
import dev.renderbridge.event.events.ItemUseListener;
import dev.renderbridge.event.events.PlayerTickListener;
import dev.renderbridge.feature.Feature;
import dev.renderbridge.feature.FeatureCategory;
import dev.renderbridge.util.InventoryUtils;
import dev.renderbridge.util.KeyUtils;
import dev.renderbridge.util.ProtectedText;
import dev.renderbridge.util.SlotRestoreHold;
import dev.renderbridge.util.SlotSwitchHold;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.RespawnAnchorBlock;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.lwjgl.glfw.GLFW;

import java.util.concurrent.TimeUnit;

/** Places an anchor, gives it one charge, then places a protective glowstone block. */
public final class SafeFlareMacroFeature extends Feature implements PlayerTickListener, ItemUseListener, GameRenderListener {
	@Override
	public boolean isHidden() {
		return !dev.renderbridge.feature.client.GlowOverlayFeature.showOldModules.getValue();
	}
    private static final int MAX_SEQUENCE_TICKS = 240;

    private enum ActivationType { Hold, Toggle }

    private static final ProtectedText MODULE_NAME = ProtectedText.fromInts(new int[]{0x4D,0x76,0x6A,0x60,0x22,0x7A,0x5E,0x4A,0x4E,0x30,0x26});

    private final KeybindSettingEntry activateKey = new KeybindSettingEntry(
        ProtectedText.fromInts(new int[]{0x5F,0x74,0x78,0x6C,0x74,0x5A,0x44,0x4C,0x06,0x14,0x31,0x34}), GLFW.GLFW_MOUSE_BUTTON_RIGHT, false);
    private final ModeSettingEntry<ActivationType> activationType = new ModeSettingEntry<>(
        ProtectedText.fromInts(new int[]{0x4A,0x6E,0x7C,0x60}), ActivationType.Hold, ActivationType.class);
    private final NumberSettingEntry serverWait = new NumberSettingEntry(
        ProtectedText.fromInts(new int[]{0x4D,0x72,0x7E,0x73,0x67,0x49,0x10,0x7E,0x47,0x36,0x20}), 5.0, 60.0, 20.0, 1.0);
    private final BooleanSettingEntry revertSlot = new BooleanSettingEntry(
        ProtectedText.fromInts(new int[]{0x4D,0x60,0x65,0x71,0x61,0x53,0x10,0x6B,0x47,0x3C,0x3F}), true);
    private final BooleanSettingEntry autoBlast = new BooleanSettingEntry(
        ProtectedText.fromInts(new int[]{0x5F,0x62,0x78,0x6A,0x22,0x79,0x5C,0x48,0x55,0x2B}), false);
    private final BooleanSettingEntry aim = new BooleanSettingEntry(
        ProtectedText.fromInts(new int[]{0x5F,0x7E,0x61}), false);
    private final NumberSettingEntry aimDelay = new NumberSettingEntry(
        ProtectedText.fromInts(new int[]{0x5F,0x7E,0x61,0x25,0x46,0x5E,0x5C,0x48,0x5F}), 20.0, 50.0, 30.0, 1.0)
        .setVisible(aim::getValue);
    private final NumberSettingEntry nonAimDelay = new NumberSettingEntry(
        ProtectedText.fromInts(new int[]{0x50,0x78,0x62,0x28,0x43,0x52,0x5D,0x09,0x62,0x3A,0x38,0x2C,0x33}), 15.0, 50.0, 25.0, 1.0)
        .setVisible(() -> !aim.getValue());
    private final BooleanSettingEntry clickSimulation = new BooleanSettingEntry(
        ProtectedText.fromInts(new int[]{0x5D,0x7B,0x65,0x66,0x69,0x1B,0x63,0x40,0x4B}), true);
    /** Ticks a switched-in slot stays selected so the hotbar really shows the switch. */
    private final NumberSettingEntry switchHold = new NumberSettingEntry(
        ProtectedText.fromInts(new int[]{0x4D,0x60,0x65,0x71,0x61,0x53,0x10,0x61,0x49,0x33,0x30}), 0, 10, 2, 1)
        .setDescription(ProtectedText.fromInts(new int[]{0x4A,0x7E,0x6F,0x6E,0x71,0x1B,0x44,0x41,0x43,0x7F,0x27,0x3A,0x23,0x37,0x1B,0x19,0x0B,0x03,0xBC,0xE6,0xFE,0xE4,0xF4,0x99,0xC5,0xDB,0xC5,0xA4,0xA9,0xF3,0xBB,0xA4,0x92,0x92,0x8F,0x91,0x87,0x7F,0x30,0x7A,0x69,0x1F,0x40,0x45,0x4F,0x03,0x30,0x3E,0x3A,0x25,0x1D,0x07,0x52,0x18,0x08,0xF6,0xE1,0xFC,0xA4,0xD4,0xCE}));

    private final ItemUseBridge rightClicks = new ItemUseBridge("input-pulse-hold");
    private final SlotSwitchHold switchHoldState = new SlotSwitchHold();
    /**
     * The switch-back, held off the tick the sequence's last click went out in. A slot packet
     * behind a use in the same tick is the "changed the held slot during a conflicting action"
     * order a packet-order check reads (a setback when that tick also used an item), so the
     * restore is armed here and sent at the head of the next tick instead.
     */
    private final SlotRestoreHold restoreHold = new SlotRestoreHold();

    private Stage stage = Stage.IDLE;
    private BlockHitResult flareHit;
    private BlockPos flarePos;
    private BlockPos glowstonePos;
    private int flareSlot = -1;
    private int glowstoneSlot = -1;
    private int originalSlot = -1;
    private long delayUntilNanos;
    private int waitTicks;
    private int sequenceTicks;
    private boolean activationWasDown;
    private boolean toggleSequenceActive;
    private Vec3d aimTarget;
    private long aimStartedAtNanos;
    private float aimStartYaw;
    private float aimStartPitch;
    private boolean aimAligned;

    public SafeFlareMacroFeature() {
        super(
            MODULE_NAME,
            ProtectedText.fromInts(new int[]{0x4E,0x7B,0x6D,0x66,0x67,0x48,0x10,0x48,0x48,0x7F,0x35,0x23,0x29,0x2B,0x17,0x03,0x42,0x47,0xFF,0xFD,0xF3,0xF9,0xE7,0xDC,0xC5,0x8F,0xCD,0xA9,0xFA,0xBC,0xA6,0xA2,0x9B,0xDB,0xCC,0x84,0x8C,0x7F,0x30,0x79,0x6A,0x5E,0x57,0x48,0x59,0x03,0x3F,0x3D,0x21,0x30,0x0F,0x01,0x1D,0x05,0x05,0xB9,0xF4,0xEA,0xF0,0xCA,0xDF,0xD6,0xC6,0x81,0xAA,0xBF,0xA9,0xE5,0xA3,0x95,0x93,0x81,0x89,0x6D,0x34,0x6C,0x64,0x67,0x18,0x41,0x42,0x46,0x25,0x30,0x20,0x65}),
            -1,
            FeatureCategory.AUTO
        );
        addSettings(
            activateKey,
            activationType,
            serverWait,
            revertSlot,
            autoBlast,
            aim,
            aimDelay,
            nonAimDelay,
            clickSimulation,
            switchHold
        );
    }

    @Override
    public void onEnable() {
        reset(false);
        eventBus.add(PlayerTickListener.class, this);
        eventBus.add(ItemUseListener.class, this, 100);
        eventBus.add(GameRenderListener.class, this);
        super.onEnable();
    }

    @Override
    public void onDisable() {
        eventBus.remove(PlayerTickListener.class, this);
        eventBus.remove(ItemUseListener.class, this);
        eventBus.remove(GameRenderListener.class, this);
        // Nothing of ours is in flight once the module is off, so a switch-back still waiting for
        // its tick goes out now instead of being dropped with the run.
        restoreHold.flushNow();
        reset(true);
        super.onDisable();
    }

    @Override
    public void onItemUse(ItemUseEvent event) {
        if (!usesRightMouseActivation() || !runtimeReady()) {
            return;
        }

        if (isToggleActivation()) {
            boolean activationDown = activationDown();
            boolean activationPressed = activationDown && !activationWasDown;
            activationWasDown = activationDown;
            if (stage != Stage.IDLE) {
                event.cancel();
                return;
            }
            if (!activationPressed) {
                if (activationDown) {
                    event.cancel();
                }
                return;
            }
            if (beginSequence()) {
                toggleSequenceActive = true;
                placeFlare();
                event.cancel();
            }
            return;
        }

        if (!activationDown()) {
            return;
        }
        if (stage != Stage.IDLE) {
            event.cancel();
            return;
        }
        if (beginSequence()) {
            placeFlare();
            event.cancel();
        }
    }

    @Override
    public void onPlayerTick() {
        if (!runtimeReady()) {
            reset(true);
            return;
        }
        // The switch-back owed from the last sequence goes out first, before this tick can act.
        restoreHold.flush();

        boolean activationDown = activationDown();
        boolean activationPressed = activationDown && !activationWasDown;
        activationWasDown = activationDown;

        if (isToggleActivation()) {
            if (stage == Stage.COMPLETE || stage == Stage.FAILED) {
                toggleSequenceActive = false;
                reset(false);
                return;
            }
            if (stage == Stage.IDLE) {
                if (!activationPressed || !beginSequence()) {
                    return;
                }
                toggleSequenceActive = true;
            }
        } else {
            toggleSequenceActive = false;
            if (!activationDown) {
                reset(stage != Stage.IDLE);
                return;
            }
        }

        if (usesRightMouseActivation() && (activationDown || toggleSequenceActive)) {
            mc.options.useKey.setPressed(false);
        }

        if (stage == Stage.IDLE && !beginSequence()) {
            return;
        }

        if (++sequenceTicks > MAX_SEQUENCE_TICKS) {
            fail();
            return;
        }

        switch (stage) {
            case PLACE_FLARE -> placeFlare();
            case WAIT_FLARE -> waitForFlare();
            case DELAY_CHARGE, DELAY_GLOWSTONE, DELAY_BLAST -> advanceTimedStage();
            case CHARGE_FLARE -> chargeFlare();
            case WAIT_CHARGE -> waitForCharge();
            case AIM_GLOWSTONE -> aimForGlowstone();
            case PLACE_GLOWSTONE -> placeGlowstone();
            case WAIT_GLOWSTONE -> waitForGlowstone();
            case AIM_BLAST -> aimForBlast();
            case BLAST_FLARE -> blastFlare();
            case COMPLETE, FAILED, IDLE -> {
                // Keep the sequence latched until the user releases Activate Key.
            }
        }
    }

    @Override
    public void onGameRender(GameRenderEvent event) {
        if (!runtimeReady()) {
            return;
        }
        advanceTimedStage();
        if (!aim.getValue() || !isAimingStage()) {
            return;
        }
        if (aimTarget == null) {
            if (stage == Stage.AIM_GLOWSTONE) {
                requestAim(hitSupportBelow(glowstonePos).getPos());
            } else if (stage == Stage.AIM_BLAST) {
                requestAim(flarePos.toCenterPos());
            }
        }
        if (aimTarget == null) {
            return;
        }
        focusFrame(aimTarget);
        if (!aimAligned) {
            return;
        }
        if (stage == Stage.AIM_GLOWSTONE) {
            stage = Stage.PLACE_GLOWSTONE;
            placeGlowstone();
        } else if (stage == Stage.AIM_BLAST) {
            stage = Stage.BLAST_FLARE;
            blastFlare();
        }
    }

    private boolean beginSequence() {
        if (!(mc.crosshairTarget instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) {
            return false;
        }

        int foundFlare = findHotbarSlot(Items.RESPAWN_ANCHOR);
        int foundGlowstone = findHotbarSlot(Items.GLOWSTONE);
        if (foundFlare < 0 || foundGlowstone < 0) {
            return false;
        }

        BlockPos proposedFlare = placementPosition(hit);
        SafeFlareDirection.GridOffset offset = SafeFlareDirection.glowstoneOffsetFromYaw(mc.player.getYaw());
        BlockPos proposedGlowstone = proposedFlare.add(offset.x(), 0, offset.z());
        if (!canPlaceAt(proposedFlare) || !canPlaceAt(proposedGlowstone) || !hasSolidSupport(proposedGlowstone)) {
            return false;
        }

        flareHit = hit;
        flarePos = proposedFlare;
        glowstonePos = proposedGlowstone;
        flareSlot = foundFlare;
        glowstoneSlot = foundGlowstone;
        originalSlot = mc.player.getInventory().getSelectedSlot();
        delayUntilNanos = 0L;
        waitTicks = serverWait.getValueInt();
        sequenceTicks = 0;
        stage = Stage.PLACE_FLARE;
        return true;
    }

    private void placeFlare() {
        if (!canPlaceAt(flarePos) || !selectSlot(flareSlot)) {
            fail();
            return;
        }

        if (interact(flareHit)) {
            waitTicks = serverWait.getValueInt();
            stage = Stage.WAIT_FLARE;
        }
    }

    private void waitForFlare() {
        if (mc.world.getBlockState(flarePos).isOf(Blocks.RESPAWN_ANCHOR)) {
            if (aim.getValue()) {
                stage = Stage.CHARGE_FLARE;
                chargeFlare();
            } else {
                beginTimedStage(Stage.DELAY_CHARGE);
            }
            return;
        }
        if (--waitTicks <= 0) {
            fail();
        }
    }

    private void chargeFlare() {
        BlockState state = mc.world.getBlockState(flarePos);
        if (!state.isOf(Blocks.RESPAWN_ANCHOR)) {
            fail();
            return;
        }
        if (state.get(RespawnAnchorBlock.CHARGES) >= 1) {
            beginGlowstonePhase();
            return;
        }
        if (!selectSlot(glowstoneSlot)) {
            fail();
            return;
        }
        // Hold the switched-in slot on screen before charging, otherwise the glowstone
        // switch and the placement happen inside one tick and the hotbar never shows it.
        if (!switchHoldState.ready(glowstoneSlot, switchHold.getValueInt())) {
            return;
        }

        if (interact(flareClick())) {
            waitTicks = serverWait.getValueInt();
            stage = Stage.WAIT_CHARGE;
        }
    }

    private void waitForCharge() {
        BlockState state = mc.world.getBlockState(flarePos);
        if (state.isOf(Blocks.RESPAWN_ANCHOR) && state.get(RespawnAnchorBlock.CHARGES) >= 1) {
            beginGlowstonePhase();
            return;
        }
        if (--waitTicks <= 0) {
            fail();
        }
    }

    private void placeGlowstone() {
        if (mc.world.getBlockState(glowstonePos).isOf(Blocks.GLOWSTONE)) {
            finishGlowstonePhase();
            return;
        }
        if (!canPlaceAt(glowstonePos) || !hasSolidSupport(glowstonePos) || !selectSlot(glowstoneSlot)) {
            fail();
            return;
        }

        BlockHitResult placementHit = hitSupportBelow(glowstonePos);
        if (interact(placementHit)) {
            waitTicks = serverWait.getValueInt();
            stage = Stage.WAIT_GLOWSTONE;
        }
    }

    private void waitForGlowstone() {
        if (mc.world.getBlockState(glowstonePos).isOf(Blocks.GLOWSTONE)) {
            finishGlowstonePhase();
            return;
        }
        if (--waitTicks <= 0) {
            fail();
        }
    }

    private void beginGlowstonePhase() {
        switch (SafeFlareFlow.beforeGlowstone(aim.getValue())) {
            case AIM_GLOWSTONE -> stage = Stage.AIM_GLOWSTONE;
            case PLACE_GLOWSTONE -> beginTimedStage(Stage.DELAY_GLOWSTONE);
            default -> throw new IllegalStateException("Unexpected glowstone route");
        }
    }

    private void aimForGlowstone() {
        requestAim(hitSupportBelow(glowstonePos).getPos());
        if (aimAligned) {
            stage = Stage.PLACE_GLOWSTONE;
        }
    }

    private void finishGlowstonePhase() {
        switch (SafeFlareFlow.afterGlowstone(autoBlast.getValue(), aim.getValue())) {
            case COMPLETE -> complete();
            case AIM_BLAST -> stage = Stage.AIM_BLAST;
            case BLAST_FLARE -> beginTimedStage(Stage.DELAY_BLAST);
            default -> throw new IllegalStateException("Unexpected blast route");
        }
    }

    private void beginTimedStage(Stage delayStage) {
        stage = delayStage;
        delayUntilNanos = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(nonAimDelay.getValueLong());
    }

    private void advanceTimedStage() {
        if (delayUntilNanos == 0L || System.nanoTime() < delayUntilNanos) {
            return;
        }
        delayUntilNanos = 0L;
        switch (stage) {
            case DELAY_CHARGE -> {
                stage = Stage.CHARGE_FLARE;
                chargeFlare();
            }
            case DELAY_GLOWSTONE -> {
                stage = Stage.PLACE_GLOWSTONE;
                placeGlowstone();
            }
            case DELAY_BLAST -> {
                stage = Stage.BLAST_FLARE;
                blastFlare();
            }
            default -> {
                // A reset or server update superseded the pending delay.
            }
        }
    }

    private void aimForBlast() {
        requestAim(flarePos.toCenterPos());
        if (aimAligned) {
            stage = Stage.BLAST_FLARE;
        }
    }

    private void blastFlare() {
        BlockState state = mc.world.getBlockState(flarePos);
        if (!state.isOf(Blocks.RESPAWN_ANCHOR) || state.get(RespawnAnchorBlock.CHARGES) < 1) {
            fail();
            return;
        }

        int blastSlot = findBlastSlot();
        if (blastSlot < 0 || !selectSlot(blastSlot)) {
            fail();
            return;
        }
        if (!switchHoldState.ready(blastSlot, switchHold.getValueInt())) {
            return;
        }
        if (interact(flareClick())) {
            complete();
        }
    }

    private void complete() {
        clearAim();
        restoreOriginalSlot(false);
        stage = Stage.COMPLETE;
    }

    private void fail() {
        clearAim();
        restoreOriginalSlot(true);
        stage = Stage.FAILED;
    }

    private boolean interact(BlockHitResult hit) {
        simulateRightClick();
        ActionResult result = mc.interactionManager.interactBlock(mc.player, Hand.MAIN_HAND, hit);
        if (result.isAccepted()) {
            mc.player.swingHand(Hand.MAIN_HAND);
            return true;
        }
        return false;
    }

    private void simulateRightClick() {
        if (!clickSimulation.getValue() || mc == null || mc.getWindow() == null) {
            return;
        }
        rightClicks.pulse(mc);
    }

    private void requestAim(Vec3d target) {
        if (aimTarget == null || aimTarget.squaredDistanceTo(target) > 1.0E-8) {
            aimTarget = target;
            aimAligned = false;
            aimStartedAtNanos = System.nanoTime();
            aimStartYaw = mc.player.getYaw();
            aimStartPitch = mc.player.getPitch();
        }
    }

    private void focusFrame(Vec3d target) {
        long now = System.nanoTime();
        Vec3d eye = mc.player.getEyePos();
        double dx = target.x - eye.x;
        double dy = target.y - eye.y;
        double dz = target.z - eye.z;
        double horizontal = Math.sqrt(dx * dx + dz * dz);
        float desiredYaw = (float) Math.toDegrees(Math.atan2(dz, dx)) - 90.0F;
        float desiredPitch = (float) -Math.toDegrees(Math.atan2(dy, horizontal));
        long durationNanos = TimeUnit.MILLISECONDS.toNanos(aimDelay.getValueLong());
        double progress = MathHelper.clamp((double) (now - aimStartedAtNanos) / durationNanos, 0.0, 1.0);
        double inverse = 1.0 - progress;
        float eased = (float) (1.0 - inverse * inverse * inverse);
        float yawDelta = MathHelper.wrapDegrees(desiredYaw - aimStartYaw);
        float pitchDelta = desiredPitch - aimStartPitch;

        mc.player.setYaw(MathHelper.wrapDegrees(aimStartYaw + yawDelta * eased));
        mc.player.setPitch(MathHelper.clamp(aimStartPitch + pitchDelta * eased, -90.0F, 90.0F));
        aimAligned = progress >= 1.0;
    }

    private boolean isAimingStage() {
        return stage == Stage.AIM_GLOWSTONE
            || stage == Stage.PLACE_GLOWSTONE
            || stage == Stage.AIM_BLAST
            || stage == Stage.BLAST_FLARE;
    }

    private void clearAim() {
        aimTarget = null;
        aimAligned = false;
        aimStartedAtNanos = 0L;
    }

    private BlockHitResult flareClick() {
        return new BlockHitResult(flarePos.toCenterPos(), Direction.UP, flarePos, false);
    }

    private BlockHitResult hitSupportBelow(BlockPos target) {
        BlockPos support = target.down();
        Vec3d hitPos = new Vec3d(target.getX() + 0.5, target.getY(), target.getZ() + 0.5);
        return new BlockHitResult(hitPos, Direction.UP, support, false);
    }

    private BlockPos placementPosition(BlockHitResult hit) {
        BlockPos clicked = hit.getBlockPos();
        return mc.world.getBlockState(clicked).isReplaceable() ? clicked : clicked.offset(hit.getSide());
    }

    private boolean canPlaceAt(BlockPos pos) {
        if (pos == null || !mc.world.getBlockState(pos).isReplaceable()) {
            return false;
        }
        Box box = new Box(
            pos.getX(), pos.getY(), pos.getZ(),
            pos.getX() + 1.0, pos.getY() + 1.0, pos.getZ() + 1.0
        );
        return mc.world.getOtherEntities(null, box, entity -> !entity.isSpectator()).isEmpty();
    }

    private boolean hasSolidSupport(BlockPos pos) {
        BlockState support = mc.world.getBlockState(pos.down());
        return !support.isAir() && !support.isReplaceable();
    }

    private int findHotbarSlot(Item item) {
        for (int slot = 0; slot < 9; slot++) {
            if (mc.player.getInventory().getStack(slot).isOf(item)) {
                return slot;
            }
        }
        return -1;
    }

    private int findBlastSlot() {
        if (isUsableBlastSlot(originalSlot)) {
            return originalSlot;
        }
        for (int slot = 0; slot < 9; slot++) {
            if (mc.player.getInventory().getStack(slot).isEmpty()) {
                return slot;
            }
        }
        for (int slot = 0; slot < 9; slot++) {
            if (isUsableBlastSlot(slot)) {
                return slot;
            }
        }
        return -1;
    }

    private boolean isUsableBlastSlot(int slot) {
        if (slot < 0 || slot > 8) {
            return false;
        }
        ItemStack stack = mc.player.getInventory().getStack(slot);
        return !stack.isOf(Items.GLOWSTONE);
    }

    private boolean selectSlot(int slot) {
        if (slot < 0 || slot > 8) {
            return false;
        }
        if (mc.player.getInventory().getSelectedSlot() != slot) {
            InventoryUtils.setInvSlot(slot);
        }
        return true;
    }

    /**
     * The switch-back's deferred half: the slot is remembered and goes out on the next tick's
     * {@code flush}, before anything else that tick can act. Same slot, same restore - only the
     * packet's position in the tick changes, so it can no longer sit behind a use of its own tick.
     */
    private void restoreOriginalSlot(boolean force) {
        if (originalSlot >= 0 && originalSlot < 9 && (force || revertSlot.getValue())) {
            restoreHold.arm(originalSlot);
        }
        originalSlot = -1;
    }

    private void reset(boolean restoreSlot) {
        if (restoreSlot && mc != null && mc.player != null) {
            restoreOriginalSlot(true);
        }
        stage = Stage.IDLE;
        flareHit = null;
        flarePos = null;
        glowstonePos = null;
        flareSlot = -1;
        glowstoneSlot = -1;
        originalSlot = -1;
        delayUntilNanos = 0L;
        waitTicks = 0;
        sequenceTicks = 0;
        toggleSequenceActive = false;
        switchHoldState.reset();
        clearAim();
    }

    private boolean runtimeReady() {
        return mc != null
            && mc.player != null
            && mc.world != null
            && mc.interactionManager != null
            && mc.currentScreen == null
            && mc.getWindow() != null;
    }

    private boolean usesRightMouseActivation() {
        return activateKey.getKey() == GLFW.GLFW_MOUSE_BUTTON_RIGHT;
    }

    private boolean activationDown() {
        if (rightClicks.isPulseActive() && usesRightMouseActivation() && stage != Stage.IDLE) {
            return true;
        }
        if (usesRightMouseActivation()) {
            return GLFW.glfwGetMouseButton(mc.getWindow().getHandle(), GLFW.GLFW_MOUSE_BUTTON_RIGHT) == GLFW.GLFW_PRESS;
        }
        return KeyUtils.isActivationHeld(activateKey.getKey());
    }

    private boolean isToggleActivation() {
        return activationType.getMode() == ActivationType.Toggle;
    }

    private enum Stage {
        IDLE,
        PLACE_FLARE,
        WAIT_FLARE,
        DELAY_CHARGE,
        CHARGE_FLARE,
        WAIT_CHARGE,
        DELAY_GLOWSTONE,
        AIM_GLOWSTONE,
        PLACE_GLOWSTONE,
        WAIT_GLOWSTONE,
        DELAY_BLAST,
        AIM_BLAST,
        BLAST_FLARE,
        COMPLETE,
        FAILED
    }
}
