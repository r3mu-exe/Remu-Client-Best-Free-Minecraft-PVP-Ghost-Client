package com.lambyvals.lumenflare;

import dev.renderbridge.config.BooleanSettingEntry;
import dev.renderbridge.config.KeybindSettingEntry;
import dev.renderbridge.config.NumberSettingEntry;
import dev.renderbridge.event.events.GameRenderListener;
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
import org.lwjgl.glfw.GLFW;

import java.util.concurrent.TimeUnit;

/** One key press places, charges, and detonates a respawn anchor. */
public final class KeyFlareFeature extends Feature implements PlayerTickListener, GameRenderListener {
	@Override
	public boolean isHidden() {
		return !dev.renderbridge.feature.client.GlowOverlayFeature.showOldModules.getValue();
	}
    private static final int SERVER_WAIT_TICKS = 20;
    private static final int MAX_SEQUENCE_TICKS = 100;
    private static final ProtectedText MODULE_NAME = ProtectedText.fromInts(new int[]{0x55,0x72,0x75,0x25,0x43,0x55,0x53,0x41,0x49,0x2D});

    private final KeybindSettingEntry activateKey = new KeybindSettingEntry(
        ProtectedText.fromInts(new int[]{0x5F,0x74,0x78,0x6C,0x74,0x5A,0x44,0x4C,0x06,0x14,0x31,0x34}), GLFW.GLFW_KEY_UNKNOWN, false);
    private final NumberSettingEntry delay = new NumberSettingEntry(
        ProtectedText.fromInts(new int[]{0x5A,0x72,0x60,0x64,0x7B}), 15.0, 50.0, 25.0, 1.0);
    private final BooleanSettingEntry clickSimulation = new BooleanSettingEntry(
        ProtectedText.fromInts(new int[]{0x5D,0x7B,0x65,0x66,0x69,0x1B,0x63,0x40,0x4B}), true);
    /** Ticks a switched-in slot stays selected so the hotbar really shows the switch. */
    private final NumberSettingEntry switchHold = new NumberSettingEntry(
        ProtectedText.fromInts(new int[]{0x4D,0x60,0x65,0x71,0x61,0x53,0x10,0x61,0x49,0x33,0x30}), 0, 10, 2, 1)
        .setDescription(ProtectedText.fromInts(new int[]{0x4A,0x7E,0x6F,0x6E,0x71,0x1B,0x44,0x41,0x43,0x7F,0x27,0x3A,0x23,0x37,0x1B,0x19,0x0B,0x03,0xBC,0xE6,0xFE,0xE4,0xF4,0x99,0xC5,0xDB,0xC5,0xA4,0xA9,0xF3,0xBB,0xA4,0x92,0x92,0x8F,0x91,0x87,0x7F,0x30,0x7A,0x69,0x1F,0x40,0x45,0x4F,0x03,0x30,0x3E,0x3A,0x25,0x1D,0x07,0x52,0x18,0x08,0xF6,0xE1,0xFC,0xA4,0xD4,0xCE}));
    private final ItemUseBridge rightClicks = new ItemUseBridge("input-pulse-guard");
    private final SlotSwitchHold switchHoldState = new SlotSwitchHold();
    /**
     * The switch-back after the blast, held off the tick the blast's click went out in. A slot
     * packet behind a use in the same tick is the "changed the held slot during a conflicting
     * action" order a packet-order check reads (a setback when that tick also used an item), so it
     * is armed here and sent at the head of the next tick instead.
     */
    private final SlotRestoreHold restoreHold = new SlotRestoreHold();

    private Stage stage = Stage.IDLE;
    private BlockHitResult flareHit;
    private BlockPos flarePos;
    private int flareSlot = -1;
    private int glowstoneSlot = -1;
    private int originalSlot = -1;
    private int waitTicks;
    private int sequenceTicks;
    private long delayUntilNanos;
    private boolean activationWasDown;

    public KeyFlareFeature() {
        super(
            MODULE_NAME,
            ProtectedText.fromInts(new int[]{0x4B,0x64,0x69,0x76,0x22,0x54,0x5E,0x4C,0x06,0x34,0x31,0x34,0x6A,0x33,0x0A,0x14,0x1D,0x14,0xBC,0xE1,0xFD,0xAB,0xF0,0xD5,0xD7,0xCC,0xC1,0xF1,0xFA,0xB0,0xA0,0xA0,0x8C,0x90,0x89,0xC9,0xC2,0x7A,0x7E,0x6D,0x26,0x5D,0x58,0x4C,0x59,0x57,0x78,0x30,0x6E,0x35,0x19,0x06,0x02,0x0A,0x17,0xF7,0xB6,0xEE,0xEA,0xDE,0xD2,0xDC,0xDA,0x8F}),
            -1,
            FeatureCategory.AUTO
        );
        addSettings(activateKey, delay, clickSimulation, switchHold);
    }

    @Override
    public void onEnable() {
        reset(false);
        activationWasDown = false;
        eventBus.add(PlayerTickListener.class, this);
        eventBus.add(GameRenderListener.class, this);
        super.onEnable();
    }

    @Override
    public void onDisable() {
        eventBus.remove(PlayerTickListener.class, this);
        eventBus.remove(GameRenderListener.class, this);
        // Nothing of ours is in flight once the module is off, so a switch-back still waiting for
        // its tick goes out now instead of being dropped with the run.
        restoreHold.flushNow();
        reset(true);
        activationWasDown = false;
        super.onDisable();
    }

    @Override
    public void onPlayerTick() {
        if (!runtimeReady()) {
            reset(true);
            return;
        }
        // The switch-back owed from the last blast goes out first, before this tick can act.
        restoreHold.flush();

        boolean activationDown = activationDown();
        boolean activationPressed = activationDown && !activationWasDown;
        activationWasDown = activationDown;

        if (stage == Stage.COMPLETE || stage == Stage.FAILED) {
            reset(false);
            return;
        }

        if (stage == Stage.IDLE) {
            if (!activationPressed || !beginSequence()) {
                return;
            }
        }

        if (++sequenceTicks > MAX_SEQUENCE_TICKS) {
            fail();
            return;
        }

        switch (stage) {
            case PLACE_FLARE -> placeFlare();
            case WAIT_FLARE -> waitForFlare();
            case DELAY_CHARGE, DELAY_BLAST -> advanceTimedStage();
            case CHARGE_FLARE -> chargeFlare();
            case WAIT_CHARGE -> waitForCharge();
            case BLAST_FLARE -> blastFlare();
            case IDLE, COMPLETE, FAILED -> {
                // One press owns the sequence until it completes or fails.
            }
        }
    }

    @Override
    public void onGameRender(GameRenderEvent event) {
        if (runtimeReady()) {
            advanceTimedStage();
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
        if (!canPlaceAt(proposedFlare)) {
            return false;
        }

        flareHit = hit;
        flarePos = proposedFlare;
        flareSlot = foundFlare;
        glowstoneSlot = foundGlowstone;
        originalSlot = mc.player.getInventory().getSelectedSlot();
        waitTicks = SERVER_WAIT_TICKS;
        sequenceTicks = 0;
        delayUntilNanos = 0L;
        stage = Stage.PLACE_FLARE;
        return true;
    }

    private void placeFlare() {
        if (!canPlaceAt(flarePos) || !selectSlot(flareSlot)) {
            fail();
            return;
        }
        if (interact(flareHit)) {
            waitTicks = SERVER_WAIT_TICKS;
            stage = Stage.WAIT_FLARE;
        }
    }

    private void waitForFlare() {
        if (mc.world.getBlockState(flarePos).isOf(Blocks.RESPAWN_ANCHOR)) {
            beginDelay(Stage.DELAY_CHARGE);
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
            beginDelay(Stage.DELAY_BLAST);
            return;
        }
        if (!selectSlot(glowstoneSlot)) {
            fail();
            return;
        }
        // Wait until the client has actually drawn the glowstone in the hotbar before
        // charging: selecting and interacting in the same tick made the switch invisible.
        if (!switchHoldState.ready(glowstoneSlot, switchHold.getValueInt())) {
            return;
        }
        if (interact(flareClick())) {
            waitTicks = SERVER_WAIT_TICKS;
            stage = Stage.WAIT_CHARGE;
        }
    }

    private void waitForCharge() {
        BlockState state = mc.world.getBlockState(flarePos);
        if (state.isOf(Blocks.RESPAWN_ANCHOR) && state.get(RespawnAnchorBlock.CHARGES) >= 1) {
            beginDelay(Stage.DELAY_BLAST);
            return;
        }
        if (--waitTicks <= 0) {
            fail();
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
            // Armed, not sent: the click above went out in this tick, and the switch-back behind
            // it is exactly the conflicting slot order. It goes out at the head of the next tick.
            armRestore();
            stage = Stage.COMPLETE;
        }
    }

    private void beginDelay(Stage delayStage) {
        stage = delayStage;
        delayUntilNanos = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(delay.getValueLong());
    }

    private void advanceTimedStage() {
        if (delayUntilNanos == 0L || System.nanoTime() < delayUntilNanos) {
            return;
        }
        delayUntilNanos = 0L;
        if (stage == Stage.DELAY_CHARGE) {
            stage = Stage.CHARGE_FLARE;
            chargeFlare();
        } else if (stage == Stage.DELAY_BLAST) {
            stage = Stage.BLAST_FLARE;
            blastFlare();
        }
    }

    private boolean interact(BlockHitResult hit) {
        if (clickSimulation.getValue()) {
            rightClicks.pulse(mc);
        }
        ActionResult result = mc.interactionManager.interactBlock(mc.player, Hand.MAIN_HAND, hit);
        if (!result.isAccepted()) {
            return false;
        }
        mc.player.swingHand(Hand.MAIN_HAND);
        return true;
    }

    private BlockHitResult flareClick() {
        return new BlockHitResult(flarePos.toCenterPos(), Direction.UP, flarePos, false);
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

    private void restoreOriginalSlot() {
        if (originalSlot >= 0 && originalSlot < 9) {
            selectSlot(originalSlot);
        }
        originalSlot = -1;
    }

    /**
     * The switch-back's deferred half: the slot is remembered and goes out on the next tick's
     * {@code flush}, before anything else that tick can act. Same slots, same restore - only the
     * packet's position in the tick changes.
     */
    private void armRestore() {
        if (originalSlot >= 0 && originalSlot < 9) {
            restoreHold.arm(originalSlot);
        }
        originalSlot = -1;
    }

    private void fail() {
        restoreOriginalSlot();
        stage = Stage.FAILED;
    }

    private void reset(boolean restoreSlot) {
        if (restoreSlot && mc != null && mc.player != null) {
            restoreOriginalSlot();
        }
        stage = Stage.IDLE;
        flareHit = null;
        flarePos = null;
        flareSlot = -1;
        glowstoneSlot = -1;
        originalSlot = -1;
        waitTicks = 0;
        sequenceTicks = 0;
        delayUntilNanos = 0L;
        switchHoldState.reset();
    }

    private boolean activationDown() {
        int key = activateKey.getKey();
        if (key == GLFW.GLFW_KEY_UNKNOWN) {
            return false;
        }
        if (rightClicks.isPulseActive()
            && key == GLFW.GLFW_MOUSE_BUTTON_RIGHT
            && stage != Stage.IDLE) {
            return activationWasDown;
        }
        return KeyUtils.isActivationHeld(key);
    }

    private boolean runtimeReady() {
        return mc != null
            && mc.player != null
            && mc.world != null
            && mc.interactionManager != null
            && mc.currentScreen == null
            && mc.getWindow() != null;
    }

    private enum Stage {
        IDLE,
        PLACE_FLARE,
        WAIT_FLARE,
        DELAY_CHARGE,
        CHARGE_FLARE,
        WAIT_CHARGE,
        DELAY_BLAST,
        BLAST_FLARE,
        COMPLETE,
        FAILED
    }
}
