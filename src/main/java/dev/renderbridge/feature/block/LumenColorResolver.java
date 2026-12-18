package dev.renderbridge.feature.block;

import com.lambyvals.lumenflare.ItemUseBridge;
import dev.renderbridge.event.events.ItemUseListener;
import dev.renderbridge.event.events.PlayerTickListener;
import dev.renderbridge.feature.Feature;
import dev.renderbridge.feature.FeatureCategory;
import dev.renderbridge.config.BooleanSettingEntry;
import dev.renderbridge.config.NumberSettingEntry;
import dev.renderbridge.util.BlockUtils;
import dev.renderbridge.util.FlareAimSearch;
import dev.renderbridge.util.InventoryUtils;
import dev.renderbridge.util.KeyUtils;
import dev.renderbridge.util.ProtectedText;
import dev.renderbridge.util.RenderUtils;
import dev.renderbridge.util.SlotRestoreHold;
import dev.renderbridge.util.SlotSwitchHold;
import dev.renderbridge.util.rotation.RotationSettleTracker;
import net.minecraft.block.Blocks;
import net.minecraft.item.Items;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import org.lwjgl.glfw.GLFW;

/**
 * AutoAnchor — charges and detonates a respawn anchor from one held button press.
 *
 * <p>The sequence is unchanged (glowstone in, click, explode slot, click, optional switch
 * back); what changed is <b>when an interaction is allowed to go out</b>. Every rule below
 * is the one Echo's anchor macro uses, and each of them closes a packet an anti-cheat
 * reads as impossible:
 *
 * <ol>
 *   <li><b>The click has to resolve on the anchor.</b> Before anything is sent, the exact
 *       aim point is raycast from the eye and the current rotation's ray is resolved
 *       independently: both have to land on the anchor block, and the point has to be
 *       within block interaction range. A click the server could resolve against a
 *       neighbouring block is never sent ({@link FlareAimSearch}).</li>
 *   <li><b>The rotation has to be settled.</b> Grim's {@code DuplicateRotPlace} reads the
 *       pitch delta of the tick an interaction goes out on, so nothing is sent on a tick
 *       where the view is still moving in a way that repeats the previous interaction's
 *       delta ({@link RotationSettleTracker}).</li>
 *   <li><b>Vanilla's own placement cadence is respected.</b> After a placement the module
 *       waits {@link #PLACE_COOLDOWN_TICKS} ticks — the delay a real client has between two
 *       block placements — before it may place again.</li>
 *   <li><b>A charge this tick's own click produced is never detonated in the same tick.</b>
 *       The charged state is only ever what the server sent (the client does not predict
 *       it), so an anchor that already reads charged is blown up straight away, while a
 *       charge sent this tick waits for the server's state — which is what keeps the
 *       second use from arriving before the first one. Nothing else is allowed to delay
 *       the detonation: the placement cooldown below gates placements, not the blast.</li>
 *   <li><b>The game's own key state is never rewritten.</b> The module used to force
 *       {@code useKey} up and down every tick; now vanilla's duplicate use is cancelled at
 *       {@code doItemUse} through {@link ItemUseListener} instead, which is what Echo's
 *       {@code EventStartUseItem.Pre} does, so the game's view of the mouse stays truthful
 *       and no latch can form.</li>
 *   <li><b>One interaction per tick.</b> The steps are tick-paced and the module never
 *       charges and detonates inside the same tick.</li>
 * </ol>
 *
 * <p>And the whole sequence is a <b>hold</b> on the right button: the run lives while the player's
 * finger is on it and ends the tick it lifts ({@link #isUseHeld()}). The read is the finger alone,
 * because each interaction the module sends pulses that same button - a read that answered its own
 * click (or the suppression window the pulse leaves open) would keep the anchor charging and
 * blowing up after the player let go.
 */
public final class LumenColorResolver extends Feature implements PlayerTickListener, ItemUseListener {
	private final boolean archiveVariant;

	@Override
	public boolean isHidden() {
		return archiveVariant && !dev.renderbridge.feature.client.GlowOverlayFeature.showOldModules.getValue();
	}
	// Fractional, 0.05 steps: the delay is a real-time deadline (see handoffPending),
	// so the slider can be dialled finer than whole ticks.
	private final NumberSettingEntry handoffHold = new NumberSettingEntry(ProtectedText.fromInts(new int[]{0x4D,0x60,0x65,0x71,0x61,0x53,0x10,0x6D,0x43,0x33,0x35,0x34}), 0, 20, 0, 0.05)
			.setDescription(ProtectedText.fromInts(new int[]{0x4A,0x7E,0x6F,0x6E,0x71,0x1B,0x44,0x46,0x06,0x28,0x35,0x24,0x3E,0x63,0x1A,0x14,0x08,0x08,0xEE,0xF0,0xB2,0xEE,0xE1,0xDA,0xDE,0x8F,0xD7,0xB1,0xB5,0xA7,0xE8,0xB2,0x89,0x9E,0x98,0x86,0x8A,0x35,0x30,0x4F,0x74,0x5E,0x57,0x59,0x43,0x4C,0x36,0x22,0x6E,0x26,0x10,0x19,0x1D,0x1C,0x05,0xFD,0xBA,0xAF,0xB4,0x9D,0x87,0x93,0xDB,0xD6,0xB7,0xA3,0xAF,0xAD,0xE2,0x94,0x9E,0xC9,0x92,0x77,0x71,0x2D,0x79,0x62,0x55,0x54,0x0E,0x53,0x35,0x36,0x39,0x65}));
	// Place Delay and Cooldown are hidden (and pinned to 0): the rebuild loop only ever
	// wants "as soon as possible", and a slider nobody can see would just silently slow
	// the loop down. Both stay registered — saved configs resolve settings by index /
	// name, so dropping the entries would shift every later setting's value.
	private final NumberSettingEntry setDelay = new NumberSettingEntry(ProtectedText.fromInts(new int[]{0x4E,0x7B,0x6D,0x66,0x67,0x1B,0x74,0x4C,0x4A,0x3E,0x2D}), 0, 20, 0, 1).setVisible(false);
	private final NumberSettingEntry burstHold = new NumberSettingEntry(ProtectedText.fromInts(new int[]{0x5B,0x6F,0x7C,0x69,0x6D,0x5F,0x55,0x09,0x62,0x3A,0x38,0x2C,0x33}), 0, 20, 0, 1);
	private final NumberSettingEntry cooldown = new NumberSettingEntry(ProtectedText.fromInts(new int[]{0x5D,0x78,0x63,0x69,0x66,0x54,0x47,0x47}), 0, 20, 0, 1).setVisible(false);
	// Renamed to "Explode Slot"; the config key stays the old name so already saved
	// slot numbers keep loading instead of resetting to the default.
	private final NumberSettingEntry itemSwap = new NumberSettingEntry(ProtectedText.fromInts(new int[]{0x5B,0x6F,0x7C,0x69,0x6D,0x5F,0x55,0x09,0x75,0x33,0x3B,0x39}), 1, 9, 1, 1)
			.setConfigKey(ProtectedText.fromInts(new int[]{0x57,0x63,0x69,0x68,0x22,0x68,0x47,0x48,0x56}));
	private final BooleanSettingEntry chargeOnly = new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x5D,0x7F,0x6D,0x77,0x65,0x5E,0x10,0x66,0x48,0x33,0x2D}), false);
	private final BooleanSettingEntry revertSlot = new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x4D,0x60,0x65,0x71,0x61,0x53,0x10,0x6B,0x47,0x3C,0x3F}), false);
	/** The switch every clicking sibling carries: each interaction is preceded by an OS-visible click. */
	private final BooleanSettingEntry osClickSim = new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x51,0x44,0x2C,0x46,0x6E,0x52,0x53,0x42,0x06,0x0C,0x3D,0x20}), true);
	/** Ticks a switched-in slot stays selected so the hotbar really shows the switch. */
	private final NumberSettingEntry switchHold = new NumberSettingEntry(ProtectedText.fromInts(new int[]{0x4D,0x60,0x65,0x71,0x61,0x53,0x10,0x61,0x49,0x33,0x30}), 0, 10, 1, 1)
			.setDescription(ProtectedText.fromInts(new int[]{0x4A,0x7E,0x6F,0x6E,0x71,0x1B,0x44,0x41,0x43,0x7F,0x27,0x3A,0x23,0x37,0x1B,0x19,0x0B,0x03,0xBC,0xE6,0xFE,0xE4,0xF4,0x99,0xC5,0xDB,0xC5,0xA4,0xA9,0xF3,0xBB,0xA4,0x92,0x92,0x8F,0x91,0x87,0x7F,0x30,0x7A,0x69,0x1F,0x40,0x45,0x4F,0x03,0x30,0x3E,0x3A,0x25,0x1D,0x07,0x52,0x18,0x08,0xF6,0xE1,0xFC,0xA4,0xD4,0xCE}));
	private final SlotSwitchHold switchHoldState = new SlotSwitchHold();
	/**
	 * The switch-back after a blast, held off the tick the blast went out in. A slot packet sent
	 * in the same tick as the use before it is the "changed the held slot during a conflicting
	 * action" order a packet-order check reads (and a setback when the tick also carried a use);
	 * arming it here and flushing at the head of the next tick puts the slot packet first, which
	 * is the order vanilla's own tick produces.
	 */
	private final SlotRestoreHold restoreHold = new SlotRestoreHold();
	private final RotationSettleTracker rotationSettle = new RotationSettleTracker();
	/** The OS-visible right click each interaction rides in front of. */
	private final ItemUseBridge rightClicks = new ItemUseBridge("lumen-anchor-use-pulse");

	/** One client tick, the unit the slot-switch delay is expressed in. */
	private static final long NANOS_PER_TICK = 50_000_000L;
	/** Ticks a real client waits between two block placements (vanilla's own cadence). */
	private static final int PLACE_COOLDOWN_TICKS = 4;
	/** Degrees of per-tick view movement still considered "settled". */
	private static final float ROTATION_SETTLE_THRESHOLD = 1.7F;

	private boolean burstFired;
	/** Deadline of the slot switch in flight; 0 = no switch is waiting. */
	private long switchWaitUntilNanos;
	private int placeClock;
	private int explodeClock;
	private int cooldownClock;
	private int placeCooldown;
	private int originalSlot = -1;
	/**
	 * True while a slot switch still owes the hotbar its frames. The wait belongs to the
	 * switch, not to the tick that made it, so a slot the module did not touch costs
	 * nothing — that is what keeps the sequence two ticks long when the right item is
	 * already in hand, instead of one tick lost per step for a switch that never happened.
	 */
	private boolean switchHoldPending;

	/** The archived constructor keeps the previously shipped module behind Show Old Modules. */
	public LumenColorResolver() {
		this(true);
	}

	/** Active Echo classic-anchor implementation. */
	public LumenColorResolver(boolean archiveVariant) {
		super(ProtectedText.fromInts(new int[]{0x5F,0x62,0x78,0x6A,0x43,0x55,0x53,0x41,0x49,0x2D}), ProtectedText.fromInts(new int[]{0x5F,0x62,0x78,0x6A,0x6F,0x5A,0x44,0x40,0x45,0x3E,0x38,0x21,0x33,0x63,0x19,0x1F,0x0D,0x0F,0xF3,0xE7,0xE1}), -1, FeatureCategory.AUTO);
		this.archiveVariant = archiveVariant;
		setDelay.setDescription("Set the wait before placing the next anchor.");
		burstHold.setDescription("Set how long to wait before using a charged anchor.");
		itemSwap.setDescription("Allow the module to pick the hotbar item needed for each step.");
		chargeOnly.setDescription("Stop after charging the anchor.");
		revertSlot.setDescription("Return to the original hotbar slot when the cycle ends.");
		addSettings(handoffHold, setDelay, burstHold, cooldown, itemSwap, chargeOnly, revertSlot, switchHold, osClickSim);
	}

	private void reset() {
		burstFired = false;
		switchWaitUntilNanos = 0L;
		placeClock = 0;
		explodeClock = 0;
		cooldownClock = 0;
		placeCooldown = 0;
		originalSlot = -1;
		switchHoldPending = false;
		switchHoldState.reset();
		rotationSettle.reset();
	}

	@Override
	public void onEnable() {
		eventBus.add(PlayerTickListener.class, this);
		eventBus.add(ItemUseListener.class, this, 100);
		reset();
		// Pinned, not just defaulted: profiles saved before the sliders were hidden may
		// still carry a non-zero value, which would re-introduce the loop delay.
		setDelay.setValue(0.0);
		cooldown.setValue(0.0);
		super.onEnable();
	}

	@Override
	public void onDisable() {
		eventBus.remove(PlayerTickListener.class, this);
		eventBus.remove(ItemUseListener.class, this);
		// Nothing of ours is in flight once the module is off, so a switch-back still waiting for
		// its tick goes out now rather than being dropped with the run.
		restoreHold.flushNow();
		reset();
		super.onDisable();
	}

	/**
	 * Vanilla's own use is cancelled while the module owns an anchor, so the button press
	 * cannot place the glowstone a second time. Cancelling at the source — instead of
	 * forcing {@code useKey} up and down around the interaction, as this used to do — means
	 * the game's key state is never a lie about the mouse, and there is no latch to release.
	 */
	@Override
	public void onItemUse(ItemUseListener.ItemUseEvent event) {
		if (!runtimeReady()) return;
		if (!isUseHeld()) return;
		if (!(mc.crosshairTarget instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) return;
		if (!BlockUtils.isBlock(hit.getBlockPos(), Blocks.RESPAWN_ANCHOR)) return;

		event.cancel();
	}

	@Override
	public void onPlayerTick() {
		if (!runtimeReady()) {
			reset();
			return;
		}
		// The switch-back owed from the last blast is sent first, before this tick can act, so the
		// slot packet is never behind an action of the same tick.
		restoreHold.flush();
		// Sampled before anything acts, so this tick's interaction is judged against the
		// view movement of the tick before it.
		rotationSettle.update();

		boolean held = isUseHeld();

		if (burstFired) {
			if (cooldownClock < cooldown.getValueInt()) {
				cooldownClock++;
				return;
			}
			reset();
			if (!isUseHeld()) return;
		}
		if (!held) {
			reset();
			return;
		}
		if (mc.player.isUsingItem()) return;
		if (!(mc.crosshairTarget instanceof BlockHitResult hit) || hit.getType() == HitResult.Type.MISS) {
			releaseIfReleased();
			return;
		}

		BlockPos pos = hit.getBlockPos();
		if (!BlockUtils.isBlock(pos, Blocks.RESPAWN_ANCHOR)) {
			releaseIfReleased();
			return;
		}
		boolean uncharged = BlockUtils.isFlareUncharged(pos);
		if (uncharged && !InventoryUtils.hasItemInHotbar(item -> item == Items.GLOWSTONE)) {
			// Nothing this press could ever do — drop it instead of holding the key down.
			releaseIfReleased();
			return;
		}
		if (!uncharged && chargeOnly.getValue()) {
			releaseIfReleased();
			return;
		}

		if (originalSlot == -1) originalSlot = mc.player.getInventory().getSelectedSlot();

		boolean chargedThisTick = false;

		if (uncharged) {
			// Only a repeated placement waits out vanilla's own cooldown — the blast below
			// is not behind it, or every anchor would blow up four ticks late.
			if (placeCooldown > 0) {
				placeCooldown--;
				return;
			}
			// Grim's DuplicateRotPlace looks at the pitch delta of the tick a placement
			// goes out on: never place while the view is still moving in a repeat of the
			// last one. The blast is exempt because it is not a placement — it is still
			// held to the raycast check inside sendInteraction.
			if (!rotationSettle.isDuplicateRotPlaceSafe(ROTATION_SETTLE_THRESHOLD)) return;
			// The click has to be a click on the anchor: raycast from the eye onto the aim
			// point, plus the rotation's own ray, both have to resolve against this block.
			if (!clickResolvesOn(pos, hit)) return;

			// Let the hotbar draw the glowstone before the anchor is charged: the slot was
			// selected and used inside one tick, so the switch was never visible. A hand that
			// already holds glowstone has nothing to show, so it waits for nothing.
			if (!readyOnGlowstone()) return;
			if (placeClock < setDelay.getValueInt()) {
				placeClock++;
				return;
			}
			chargedThisTick = sendInteraction(hit, pos);
			if (chargedThisTick) placeCooldown = PLACE_COOLDOWN_TICKS;
			placeClock = 0;
		}

		// An anchor that reads charged has been charged by the server, so the blast may go
		// out on this very tick; only a charge this tick's click produced is left for the
		// next one, so the server never sees the second use before it has the first.
		if (!chargedThisTick && BlockUtils.isFlareCharged(pos) && !chargeOnly.getValue()) {
			// Same Switch Hold as the charge: the blast is an interaction with this slot's
			// item in hand, so the switch has to be on screen before it goes out.
			int slot = itemSwap.getValueInt() - 1;
			if (!readyOnSlot(slot)) return;
			if (explodeClock < burstHold.getValueInt()) {
				explodeClock++;
				return;
			}
			if (sendInteraction(hit, pos)) {
				burstFired = true;
				if (revertSlot.getValue() && rightClickHeld() && originalSlot >= 0 && originalSlot <= 8) {
					// Armed, not sent: the use above went out in this tick, and a slot packet behind it
					// is the conflicting order. It goes out at the head of the next tick instead.
					restoreHold.arm(originalSlot);
				}
			}
			explodeClock = 0;
		}
	}

	/**
	 * True when the module may charge from the hand it is holding: glowstone already in
	 * hand is ready at once, otherwise the glowstone slot is selected and Switch Hold is
	 * waited out before the click goes out.
	 */
	private boolean readyOnGlowstone() {
		if (mc.player.getMainHandStack().isOf(Items.GLOWSTONE)) return true;

		int glowstone = InventoryUtils.findItemWithPredicateInHotbar(stack -> stack.isOf(Items.GLOWSTONE));
		return glowstone >= 0 && readyOnSlot(glowstone);
	}

	/**
	 * Selects {@code slot} and returns whether the module may act from it this tick.
	 *
	 * <p>The switch itself waits for the slot-switch delay (a real-time deadline) and then arms
	 * Switch Hold, which releases after the configured number of ticks so the hotbar really
	 * drew the new item. A slot that is already selected costs neither wait, and the hold
	 * carries over to the next tick instead of being re-armed, so a whole sequence pays it
	 * once.
	 */
	private boolean readyOnSlot(int slot) {
		if (slot < 0 || slot > 8) return false;

		if (mc.player.getInventory().getSelectedSlot() != slot) {
			if (handoffPending()) return false;
			InventoryUtils.setInvSlot(slot);
			completeSwitch();
			switchHoldState.reset();
			switchHoldPending = true;
		}
		if (switchHoldPending && !switchHoldState.ready(slot, switchHold.getValueInt())) return false;
		switchHoldPending = false;
		return true;
	}

	/**
	 * Sends one interaction, but only after re-checking that the click resolves on the
	 * anchor from the rotation the packet will carry.
	 *
	 * <p>"Sent" is what the tick count cares about, not "accepted": the client's prediction of
	 * a charged-anchor click is not an accepted result even though the packet reaches the
	 * server and detonates the anchor, so a placement is charged against vanilla's cooldown
	 * whenever a click went out.
	 *
	 * @return true when the click was sent
	 */
	private boolean sendInteraction(BlockHitResult hit, BlockPos pos) {
		if (!clickResolvesOn(pos, hit)) return false;

		// OS Click Sim: the click the server reads is preceded by one the operating system saw,
		// and vanilla's own use for it is claimed so the anchor is never charged twice. The gates
		// above all ran before this, so nothing exists yet that a cancelled interaction would lose.
		if (osClickSim.getValue()) rightClicks.pulse(mc);
		ActionResult result = mc.interactionManager.interactBlock(mc.player, Hand.MAIN_HAND, hit);
		if (result.isAccepted()) mc.player.swingHand(Hand.MAIN_HAND);
		rotationSettle.markInteraction();
		return true;
	}

	/**
	 * True when this click is a click <em>on the anchor</em>: the aim point raycasts cleanly
	 * from the eye onto the anchor (not onto a neighbour in front of it), the rotation's own
	 * ray resolves against the anchor block, and the point is inside block interaction
	 * range. A click the server could resolve against a different block is never sent.
	 */
	private boolean clickResolvesOn(BlockPos pos, BlockHitResult hit) {
		if (mc.player == null || mc.world == null) return false;
		if (!pos.equals(hit.getBlockPos())) return false;

		Vec3d eye = mc.player.getCameraPosVec(RenderUtils.tickProgress());
		if (eye.distanceTo(hit.getPos()) > mc.player.getBlockInteractionRange()) return false;
		if (!FlareAimSearch.canHitFlare(eye, hit.getPos(), pos)) return false;

		BlockHitResult fromRotation = BlockUtils.raycastFromRotation(mc.player.getYaw(), mc.player.getPitch());
		return fromRotation != null && fromRotation.getBlockPos().equals(pos);
	}

	/**
	 * The slot-switch delay in ticks, honoured in real time: the first tick that wants a slot
	 * switch arms a deadline and the switch fires as soon as it elapses. That makes the
	 * slider fractional (0.05 steps) — anything between 0 and one tick can only land on
	 * the next tick, while values above one tick shift the real waiting time per step.
	 *
	 * @return true while the in-flight switch still has to wait
	 */
	private boolean handoffPending() {
		long now = System.nanoTime();
		if (switchWaitUntilNanos == 0L) {
			switchWaitUntilNanos = now + (long) (handoffHold.getValue() * NANOS_PER_TICK);
		}
		return now < switchWaitUntilNanos;
	}

	/** Releases the switch deadline so the next slot switch waits its own delay again. */
	private void completeSwitch() {
		switchWaitUntilNanos = 0L;
	}

	/**
	 * A latched press only survives while it still has work in front of it: once the
	 * crosshair no longer holds an anchor it can act on, and the button is up, the
	 * sequence is over.
	 */
	private void releaseIfReleased() {
		if (!isUseHeld()) reset();
	}

	/**
	 * The finger on the right button, and nothing else - see the class note. The module's own pulse
	 * in flight is the only thing added: it releases the button before it presses it again, and a
	 * tick inside that gap would abort a run the player never ended.
	 */
	private boolean isUseHeld() {
		return KeyUtils.isActivationPhysicallyHeld(GLFW.GLFW_MOUSE_BUTTON_RIGHT) || rightClicks.isPulseActive();
	}

	private boolean rightClickHeld() {
		return isUseHeld();
	}

	private boolean runtimeReady() {
		return mc != null
				&& mc.player != null
				&& mc.world != null
				&& mc.interactionManager != null
				&& mc.currentScreen == null
				&& mc.getWindow() != null;
	}
}
