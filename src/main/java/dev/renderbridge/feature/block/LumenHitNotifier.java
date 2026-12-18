package dev.renderbridge.feature.block;

import com.lambyvals.lumenflare.ItemUseBridge;
import com.lambyvals.lumenpulse.emit.PulseEmitter;
import dev.renderbridge.event.events.ItemUseListener;
import dev.renderbridge.event.events.PlayerTickListener;
import dev.renderbridge.event.events.TickListener;
import dev.renderbridge.feature.FeatureCategory;
import dev.renderbridge.feature.Feature;
import dev.renderbridge.config.BooleanSettingEntry;
import dev.renderbridge.config.KeybindSettingEntry;
import dev.renderbridge.config.NumberSettingEntry;
import dev.renderbridge.config.LegacySettingOrder;
import dev.renderbridge.config.SettingEntry;
import dev.renderbridge.util.BlockUtils;
import dev.renderbridge.util.LumenUtils;
import dev.renderbridge.util.SlotRestoreHold;
import dev.renderbridge.util.ProtectedText;
import dev.renderbridge.util.InventoryUtils;
import dev.renderbridge.util.KeyUtils;
import dev.renderbridge.util.WorldUtils;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.entity.decoration.EndCrystalEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Items;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import org.lwjgl.glfw.GLFW;

import java.util.List;

/**
 * AutoHitCrystal — one press, one crystal: obsidian, the crystal on it, the hit.
 *
 * <p>The module is a <b>single cycle</b>, not a loop. A press of the activation key places the
 * obsidian the crystal needs (when the crosshair is not already on a base), puts <b>one</b> crystal
 * on that base and hits it once; the run is then over and the key has to be let go before another
 * one can start. The endless place-and-pop is AutoCrystal's ({@link LumenBlockHelper}) - a player
 * who wants the loop runs that module, and a player who wants one deliberate crystal in the spot
 * they are looking at runs this one. Two modules both looping was also two modules reaching for the
 * same placement in the same ticks.
 *
 * <p>Every step is vanilla's own shape, which is what a packet-order check compares against:
 *
 * <ul>
 *   <li><b>A slot is announced before it is used.</b> Each step selects its item through
 *       {@code selectItemFromHotbarSynced}, so the slot packet is on the wire before the use that
 *       resolves against it, and the step acts in the tick that announced it - exactly what one of
 *       the game's own right clicks does.</li>
 *   <li><b>One interaction per tick.</b> The obsidian, the crystal and the hit are three separate
 *       ticks: a tick that placed a block places nothing else, and the hit's own tick places
 *       nothing at all. A use and an attack inside one tick is the order a packet-order check reads
 *       as an aura - and the packet it cancels is the hit.</li>
 *   <li><b>The hit is the first packet of its tick.</b> A server reads one tick as one window
 *       (closed by a movement packet or by the tick-end packet, which 1.21.2+ sends at the end of
 *       every client tick), and the game's own right click goes out from {@code doItemUse} inside
 *       that window - before every module implemented on the client tick. So the hit is not sent
 *       where it is decided: the player tick only <b>banks</b> it ({@link #hitPending}) and
 *       {@link #onTick} sends it at the head of the next tick, where nothing of ours and nothing of
 *       the game's can precede it.</li>
 * </ul>
 *
 * <p>Nothing is ever clicked that the crosshair is not on: the obsidian goes where vanilla's own
 * rule puts it ({@link BlockUtils#placementPos}, against the face or into a replaceable block), the
 * crystal goes on the base under the crosshair, and the hit is the crystal under the crosshair. A
 * crosshair that is not on a usable spot simply means the step waits for the next tick.
 *
 * <p>The trigger is a <b>hold</b>: letting the key go ends the run on the spot and gives the slot
 * back. The read is {@link KeyUtils#isActivationPhysicallyHeld(int)} - the player's finger, never
 * the client's own synthetic state - so the module's own OS-visible click can never be mistaken for
 * the finger.
 *
 * <p>The slot the run borrowed is put back the tick <i>after</i> its last action
 * ({@link SlotRestoreHold}): a slot packet behind the interaction it belongs to is the "changed the
 * held slot during a conflicting action" order, and with a use in that tick it is a setback.
 */
public final class LumenHitNotifier extends Feature implements PlayerTickListener, ItemUseListener, TickListener {
	@Override
	public boolean isHidden() {
		return !dev.renderbridge.feature.client.GlowOverlayFeature.showOldModules.getValue();
	}

	/* Retired gates — the list of tools the module runs with is fixed (sword in the main hand, or
	 * an end crystal in either hand) and "Work With Totem" only adds a totem to it. The three
	 * toggles are not read any more, but the fields stay because the legacy index-keyed config
	 * format addresses settings by position — legacySettingOrder() below still points old files at
	 * the right slots. */
	private final BooleanSettingEntry onlyWithSword = new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x51,0x79,0x60,0x7C,0x22,0x6C,0x59,0x5D,0x4E,0x7F,0x07,0x3A,0x25,0x31,0x1C}), false);
	private final BooleanSettingEntry onlyWithWard = new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x51,0x79,0x60,0x7C,0x22,0x6C,0x59,0x5D,0x4E,0x7F,0x00,0x22,0x3E,0x26,0x15}), false);
	private final BooleanSettingEntry onlyWithCrystal = new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x51,0x79,0x60,0x7C,0x22,0x6C,0x59,0x5D,0x4E,0x7F,0x17,0x3F,0x33,0x30,0x0C,0x10,0x02}), false);
	private final BooleanSettingEntry workWithTotem = new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x49,0x78,0x7E,0x6E,0x22,0x6C,0x59,0x5D,0x4E,0x7F,0x00,0x22,0x3E,0x26,0x15}), false)
			.setDescription(ProtectedText.fromInts(new int[]{0x5F,0x7B,0x7F,0x6A,0x22,0x49,0x45,0x47,0x55,0x7F,0x23,0x24,0x3E,0x2B,0x58,0x10,0x4E,0x13,0xF3,0xE1,0xF7,0xE6,0xA0,0xD0,0xD8,0x8F,0xC1,0xB4,0xAE,0xBB,0xAD,0xB3,0xDE,0x9F,0x8D,0x8B,0x86}));
	private final BooleanSettingEntry revertSlot = new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x4D,0x60,0x65,0x71,0x61,0x53,0x10,0x6B,0x47,0x3C,0x3F}), false);
	private final BooleanSettingEntry woundGate = new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x5A,0x76,0x61,0x64,0x65,0x5E,0x10,0x7D,0x4F,0x3C,0x3F}), false)
			.setDescription(ProtectedText.fromInts(new int[]{0x4A,0x7E,0x61,0x60,0x71,0x1B,0x49,0x46,0x53,0x2D,0x74,0x2E,0x38,0x3A,0x0B,0x05,0x0F,0x0B,0xEF,0xB5,0xF4,0xE4,0xF2,0x99,0xD7,0x8F,0xD4,0xB8,0xA8,0xB5,0xAD,0xA2,0x8A,0xD7,0x88,0xC8,0x96,0x7A,0x60}));
	/**
	 * How long the hold waits before the run's first action. It was the obsidian placement's delay
	 * and its name said so; it is a start delay for the whole cycle now - the obsidian, the crystal
	 * and the hit all come after it - and it is saved under the name it shipped with.
	 */
	private final NumberSettingEntry setDelay = new NumberSettingEntry(ProtectedText.fromInts(new int[]{0x4D,0x63,0x6D,0x77,0x76,0x1B,0x74,0x4C,0x4A,0x3E,0x2D}), 0, 10, 0, 1)
			.setConfigKey(ProtectedText.fromInts(new int[]{0x51,0x75,0x7F,0x6C,0x66,0x52,0x51,0x47,0x06,0x0F,0x38,0x2C,0x29,0x26,0x58,0x35,0x0B,0x0B,0xFD,0xEC}))
			.setDescription(ProtectedText.fromInts(new int[]{0x56,0x78,0x7B,0x25,0x6F,0x5A,0x5E,0x50,0x06,0x2B,0x3D,0x2E,0x21,0x30,0x58,0x05,0x01,0x47,0xEB,0xF4,0xFB,0xFF,0xA0,0xD8,0xD0,0xDB,0xC1,0xAF,0xFA,0xA7,0xA0,0xA4,0xDE,0x9C,0x89,0x9C,0xC2,0x7C,0x7F,0x6C,0x75,0x1F,0x50,0x42,0x5D,0x4D,0x78,0x33,0x2B,0x21,0x13,0x07,0x17,0x4B,0x14,0xF1,0xF3,0xAF,0xEC,0xD4,0xCE,0x93,0xC5,0xC0,0xA7,0xF7,0xAB,0xAA,0xE2,0x94,0x85,0x9D,0xC8}));
	/**
	 * Ticks between the crystal going down and the hit, so the server has the new crystal before
	 * anything attacks it. It was the wait between the crystal being selected and the hit; the
	 * selection and the placement are now one step, so the wait starts where the crystal lands.
	 */
	private final NumberSettingEntry handoffHold = new NumberSettingEntry(ProtectedText.fromInts(new int[]{0x4D,0x60,0x65,0x71,0x61,0x53,0x10,0x6D,0x43,0x33,0x35,0x34}), 0, 10, 0, 1);
	private final KeybindSettingEntry activateKey = new KeybindSettingEntry(ProtectedText.fromInts(new int[]{0x5F,0x74,0x78,0x6C,0x74,0x5A,0x44,0x4C,0x06,0x14,0x31,0x34}), GLFW.GLFW_MOUSE_BUTTON_RIGHT, false);
	/** The switch every clicking sibling carries: each action is preceded by an OS-visible click. */
	private final BooleanSettingEntry osClickSim = new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x51,0x44,0x2C,0x46,0x6E,0x52,0x53,0x42,0x06,0x0C,0x3D,0x20}), true);
	/** The game's own attack path, for the hit. */
	private final PulseEmitter pulses = new PulseEmitter();
	/** The OS-visible right click the two placements ride in front of. */
	private final ItemUseBridge rightClicks = new ItemUseBridge("lumen-hit-use-pulse");
	/**
	 * The switch-back after a run, held off the tick the run's last click went out in. A slot packet
	 * behind an action in the same tick is the "changed the held slot during a conflicting action"
	 * order a packet-order check reads (a setback when that tick also used an item), so the restore
	 * is armed here and sent at the head of a later tick instead.
	 */
	private final SlotRestoreHold restoreHold = new SlotRestoreHold();
	/**
	 * The hit, decided by the sequence in one tick and sent at the head of the next one — see the
	 * class note. It is that tick's interaction until it goes out.
	 */
	private boolean hitPending;
	/** The run's steps, in the order they happen: the obsidian, the crystal, the hit. */
	private enum Step { WAIT, BASE, LUMEN, HIT, DONE }
	private Step step = Step.WAIT;
	private int startClock;
	private int switchClock;
	private boolean activated;
	private int originalSlot = -1;

	public LumenHitNotifier() {
		super(ProtectedText.fromInts(new int[]{0x5F,0x62,0x78,0x6A,0x4A,0x52,0x44,0x6A,0x54,0x26,0x27,0x39,0x2B,0x2F}), ProtectedText.fromInts(new int[]{0x5F,0x62,0x78,0x6A,0x4A,0x52,0x44,0x6A,0x54,0x26,0x27,0x39,0x2B,0x2F,0x58,0x19,0x07,0x13,0xEF,0xB5,0xE6,0xE3,0xE5,0x99,0xD3,0xC1,0xC0,0xFD,0xB9,0xA1,0xB1,0xB2,0x8A,0x96,0x80,0xC5,0x97,0x75,0x74,0x6C,0x74,0x1F,0x40,0x45,0x4F,0x03,0x3B,0x23,0x21,0x34,0x0F,0x1D,0x13,0x02,0x12,0xB9,0xE1,0xE7,0xED,0xD1,0xDF,0x93,0xDC,0xC9,0xBB,0xF7,0xAD,0xA6,0xB6,0x92,0x86,0x88,0x92,0x76,0x7B,0x63,0x2A,0x68,0x5D,0x48,0x0E,0x4E,0x2F,0x75,0x3A,0x2E,0x2C,0x1D,0x58,0x4F,0x30,0xF5,0xFF,0xB3,0xE7,0xE3,0xCD,0xDE,0xC8,0xCC,0xC3,0xB5,0xF0,0xA8,0xA8,0x9B,0xD4,0x99,0x82,0x86,0x38,0x72,0x7C,0x7E,0x4F,0x41,0x53,0x47,0x00,0x30,0x22,0x3C,0x21,0x11,0x1C,0x53,0x0A,0x04,0xF2,0xF8,0xE2,0xE2,0xA2,0xCF,0xDF,0x89,0xE7,0xAA,0xA0,0xA2,0x89,0xB1,0x81,0x82,0x9A,0x86,0x70,0x39,0x32,0x78,0x6F,0x19,0x42,0x47,0x4D,0x2E,0x7A,0x3E,0x27,0x25,0x0B,0x1B,0x09,0x45,0x12,0xF7,0xF1,0xEA,0xE3,0xCC,0x94,0xC3,0xC5,0xD7,0xB0,0xB8,0xA0,0xA0,0xDC,0x94,0x86,0xCB,0x81,0x75,0x7A,0x2F,0x29,0x1D,0x53,0x47,0x08,0x4E,0x30,0x3B,0x35,0x65,0x27,0x0D,0x15,0x1B,0x46,0xFE,0xE0,0xF9,0xEB,0xE0,0xD3,0xC2,0x82,0x87,0xBD,0xBB,0xB6,0xEB,0xB4,0x91,0x93,0xCF,0x8C,0x74,0x6E,0x33,0x6F,0x6E,0x5B,0x44,0x0C,0x4A,0x57,0x2F,0x70,0x28,0x32,0x5F,0x00,0x05,0x0F,0x43,0xF0,0xF4,0xEF,0xE3,0x9C,0xDA,0xD4,0x8B,0xC9,0xAD,0xA5,0xEF,0xB0,0x94,0x99,0x98,0xC6}), -1, FeatureCategory.AUTO);
		revertSlot.setDescription("Return to the slot you were holding when the cycle ends.");
		handoffHold.setDescription("Set the wait after changing items before the next step.");
		activateKey.setDescription("Hold this key to start the placement and hit cycle.");
		addSettings(workWithTotem, revertSlot, woundGate, setDelay, handoffHold, activateKey, osClickSim);
	}

	/**
	 * "Only With Sword / Totem / Crystal" are gone and "Work With Totem" is new, so a
	 * saved legacy (index-keyed) config is told where its slots used to be: the three
	 * retired toggles keep indices 0-2, the new toggle goes after the module keybind so
	 * that keybind keeps the slot it has always had. Every row that stayed kept its slot,
	 * so nothing a later round added moves anything in an old file.
	 */
	@Override
	public List<SettingEntry<?>> legacySettingOrder() {
		return LegacySettingOrder.build(
				List.of(onlyWithSword, onlyWithWard, onlyWithCrystal,
						revertSlot, woundGate, setDelay, handoffHold, activateKey),
				getSettings(),
				List.of(workWithTotem, osClickSim));
	}

	private void reset() {
		startClock = setDelay.getValueInt();
		switchClock = handoffHold.getValueInt();
		step = Step.WAIT;
		activated = false;
		originalSlot = -1;
		// A banked hit belongs to the run that made it, so a run going away takes it with it. The one
		// caller that must not lose it is the branch that banks it, and that branch sets the flag
		// after its own run bookkeeping - see the order in the player tick.
		hitPending = false;
	}

	@Override
	public void onEnable() {
		// Priority-high on the tick head, because the hit it may carry has to be the first packet of
		// its tick: the dispatcher runs the higher priority first, so the hit goes out before every
		// other module's tick action - including the ones that place a block or use an item from
		// there, which would otherwise sit in front of it in the same tick.
		eventBus.add(TickListener.class, this, 100);
		eventBus.add(PlayerTickListener.class, this);
		eventBus.add(ItemUseListener.class, this, 100);
		reset();
		super.onEnable();
	}

	@Override
	public void onDisable() {
		eventBus.remove(TickListener.class, this);
		eventBus.remove(PlayerTickListener.class, this);
		eventBus.remove(ItemUseListener.class, this);
		pulses.reset(mc);
		// Nothing of ours is in flight once the module is off, so a switch-back still waiting for
		// its tick goes out now instead of being dropped with the run.
		restoreHold.flushNow();
		reset();
		super.onDisable();
	}

	/**
	 * The head of the client tick, before the game's own input handling and before every module that
	 * acts in the player tick: the one place the hit can be the first packet of its tick.
	 *
	 * <p>The hit is re-resolved against the crosshair as it stands now rather than the crystal the
	 * decision was made on — a tick has passed, and a crystal that is gone or a crosshair that moved
	 * off it means there is nothing to hit any more. The bank is spent either way: the decision
	 * belonged to the tick that made it. The emitter re-checks the same crosshair, so the attack is
	 * always resolved against the entity it names.
	 */
	@Override
	public void onTick() {
		if (!hitPending) return;
		hitPending = false;
		if (!runtimeReady()) return;
		if (!(mc.crosshairTarget instanceof EntityHitResult hit)) return;
		if (!(hit.getEntity() instanceof EndCrystalEntity lumen)) return;
		if (LumenUtils.isLumenBroken(lumen)) return;

		pulses.attackDirect(mc, lumen, osClickSim.getValue());
	}

	/**
	 * The player's own click, stood down while the run is working.
	 *
	 * <p>The run places from its own tick and hits the crystal under the crosshair itself, and the
	 * game's own right click goes out from {@code doItemUse} in the same tick: on the base or on the
	 * spot the obsidian is going that click is a <b>use</b>, and on the crystal it is an
	 * <b>interact</b> — and either one in a tick that also carried one of the run's own actions (and,
	 * for the hit's tick, a click arriving before the hit) is the "attacked while right-clicking"
	 * order a packet-order check cancels. So both shapes are stood down for as long as the run owns
	 * the button, and the module's own calls are not this path at all: they go straight to
	 * {@code interactBlock}, which never passes through {@code doItemUse}.
	 */
	@Override
	public void onItemUse(ItemUseListener.ItemUseEvent event) {
		if (!runtimeReady()) return;
		if (!runLive()) return;

		if (mc.crosshairTarget instanceof EntityHitResult hit && hit.getEntity() instanceof EndCrystalEntity) {
			event.cancel();
			return;
		}
		if (mc.crosshairTarget instanceof BlockHitResult blockHit && blockHit.getType() == HitResult.Type.BLOCK) {
			event.cancel();
		}
	}

	@Override
	public void onPlayerTick() {
		if (!runtimeReady()) return;
		// The switch-back owed from the last run goes out first, before this tick can act: a slot
		// packet is never behind an action of the same tick.
		restoreHold.flush();
		if (!activateHeld()) {
			// A run the player ended early still owes its slot back; a run that ended by itself
			// already armed it.
			if (step != Step.DONE) revertSlotIfNeeded();
			reset();
			return;
		}
		if (!activated) {
			if (!holdsAllowedWeapon()) return;
			originalSlot = mc.player.getInventory().getSelectedSlot();
		}
		// One cycle per press: a finished run waits for the key to be let go before another starts.
		if (step == Step.DONE) return;
		if (woundGate.getValue() && woundGateHolds()) return;
		activated = true;

		// One step per tick, in the order the run is made of. Each step acts at most once and the
		// next one waits for the following tick, which is what keeps a placement and the hit out of
		// each other's tick.
		switch (step) {
			case WAIT -> open();
			case BASE -> beginBase();
			case LUMEN -> placeLumen();
			case HIT -> finishRun();
			case DONE -> { }
		}
	}

	/** The start delay, and nothing else: the first tick that may act is the one after it. */
	private void open() {
		if (startClock > 0) {
			startClock--;
			return;
		}
		step = Step.BASE;
	}

	/**
	 * The run's first step: a crystal that already stands under the crosshair needs neither the
	 * obsidian nor the placement, so the hit has the rest of the cycle — an enemy's crystal, or one
	 * left standing from an earlier press, is exactly what this module is for.
	 */
	private void beginBase() {
		if (standingLumen()) {
			step = Step.HIT;
			return;
		}
		placeObsidian();
	}

	/** True while a live crystal stands under the crosshair. */
	private boolean standingLumen() {
		return mc.crosshairTarget instanceof EntityHitResult hit
				&& hit.getEntity() instanceof EndCrystalEntity lumen
				&& !LumenUtils.isLumenBroken(lumen);
	}

	/**
	 * The obsidian the crystal needs, when the crosshair is not already on a base.
	 *
	 * <p>The click is the game's own block interaction ({@code interactBlock}) aimed at the crosshair
	 * as it stands, so the placement is resolved by the server exactly like the player's own right
	 * click — the same call vanilla's {@code doItemUse} makes — and the block goes where vanilla
	 * would put it ({@link BlockUtils#placementPos}: into a replaceable block, else against the face
	 * the crosshair hit). The spot has to be able to carry a crystal afterwards, or the obsidian
	 * would be a block the run cannot use.
	 *
	 * <p>A crosshair already on a base has nothing to place here: the step hands the tick to the
	 * crystal as soon as that base has room for one, and waits otherwise.
	 */
	private void placeObsidian() {
		if (!(mc.crosshairTarget instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) return;

		BlockPos clicked = hit.getBlockPos();
		BlockState clickedState = mc.world.getBlockState(clicked);
		if (isBase(clickedState)) {
			if (LumenUtils.canPlaceLumenServer(clicked)) step = Step.LUMEN;
			return;
		}

		BlockPos target = BlockUtils.placementPos(clicked, hit.getSide(), clickedState.isReplaceable());
		if (!mc.world.getBlockState(target).isReplaceable()) return;
		if (!LumenUtils.canPlaceLumenClientAssumeObsidian(target)) return;

		if (!selectObsidian()) {
			// No obsidian to place with: the crystal step still has a base to work with when the
			// crosshair moves onto one, so the run carries on instead of dying here.
			step = Step.LUMEN;
			return;
		}

		placeAt(hit);
		step = Step.LUMEN;
	}

	/**
	 * The one crystal the run places, on the base under the crosshair. A spot that already holds a
	 * crystal, or a face that is not a base, is not a placement: the step waits for the next tick
	 * rather than clicking a block the server would refuse.
	 *
	 * <p>The slot is announced and the crystal is placed in the same tick, which is vanilla's own
	 * shape for a click from a slot the player just switched to — the run does not need a second
	 * tick for it, and the crystal is what the hit a few ticks later is aimed at.
	 */
	private void placeLumen() {
		if (!(mc.crosshairTarget instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) return;

		BlockPos base = hit.getBlockPos();
		if (!LumenUtils.canPlaceLumenServer(base)) return;
		if (LumenUtils.hasLumenOn(base)) return;

		if (!selectLumen()) {
			// Nothing to place with: the cycle ends here instead of holding the run open forever.
			finish();
			return;
		}

		placeAt(hit);
		// The crystal is not attacked in its own tick: the server has to know it exists first, and
		// this is the row's own gap between the crystal and the hit that follows it.
		switchClock = handoffHold.getValueInt();
		step = Step.HIT;
	}

	/**
	 * The hit, banked and not sent: {@link #onTick} sends it at the head of the next tick, where it
	 * is the first packet of its tick and can be preceded by neither the game's own right click nor
	 * a sibling module's placement (see the class note). The emitter owns both halves of it there:
	 * it sends the hit down the direct route and, with OS Click Sim on, emits the synthetic click
	 * for it with the vanilla duplicate suppressed around it.
	 */
	private void finishRun() {
		if (switchClock > 0) {
			switchClock--;
			return;
		}
		if (!standingLumen()) return;

		hitPending = true;
		finish();
	}

	/**
	 * The run is over. The slot it borrowed goes back through the deferred hold — armed here, sent
	 * on a later tick — and the step is DONE, so a key that is still held starts nothing new: one
	 * press, one crystal.
	 */
	private void finish() {
		step = Step.DONE;
		revertSlotIfNeeded();
	}

	/**
	 * Places through the game's own block interaction, preceded by the OS-visible click the switch
	 * asks for. The bridge claims vanilla's own right click for the pulse, so the block goes down
	 * once: with the pulse the placement is the one that click announced, without it the module is
	 * the plain interaction vanilla's {@code doItemUse} would have made.
	 */
	private void placeAt(BlockHitResult hit) {
		if (osClickSim.getValue()) rightClicks.pulse(mc);
		WorldUtils.placeBlock(hit, true);
	}

	/**
	 * Puts obsidian in the main hand, through the synced selection: the slot packet goes out now, at
	 * the head of the tick, so the placement below is resolved by the server against the slot the
	 * player has just been told about - and the slot packet is never behind an action of its own
	 * tick. A hand that already holds some is already announced.
	 */
	private boolean selectObsidian() {
		if (mc.player.getMainHandStack().isOf(Items.OBSIDIAN)) return true;
		return InventoryUtils.selectItemFromHotbarSynced(item -> item == Items.OBSIDIAN);
	}

	/** The crystal, selected and announced the same way — see {@link #selectObsidian()}. */
	private boolean selectLumen() {
		if (mc.player.getMainHandStack().isOf(Items.END_CRYSTAL)) return true;
		return InventoryUtils.selectItemFromHotbarSynced(item -> item == Items.END_CRYSTAL);
	}

	/** True while the run is on the button: armed, working, and not finished. */
	private boolean runLive() {
		return activated && activateHeld() && step != Step.DONE;
	}

	/** The blocks a crystal can stand on. */
	private static boolean isBase(BlockState state) {
		return state.isOf(Blocks.OBSIDIAN) || state.isOf(Blocks.BEDROCK);
	}

	/**
	 * Runs with a sword in the main hand or an end crystal in either hand. With "Work
	 * With Totem" on, a totem in either hand joins that same list and nothing else
	 * changes.
	 *
	 * <p>Obsidian in the main hand counts too, and only because the run places obsidian itself: a
	 * player set up for a crystal fight holds the crystal, but one holding the obsidian they are
	 * about to put down is holding this module's own material, and a key that answers nothing there
	 * would be a module that looks broken.
	 */
	private boolean holdsAllowedWeapon() {
		if (WorldUtils.isSword(mc.player.getMainHandStack())) return true;
		if (mc.player.getMainHandStack().isOf(Items.OBSIDIAN)) return true;
		if (mc.player.getMainHandStack().isOf(Items.END_CRYSTAL) || mc.player.getOffHandStack().isOf(Items.END_CRYSTAL)) return true;
		return workWithTotem.getValue()
				&& (mc.player.getMainHandStack().isOf(Items.TOTEM_OF_UNDYING)
						|| mc.player.getOffHandStack().isOf(Items.TOTEM_OF_UNDYING));
	}

	private void revertSlotIfNeeded() {
		if (revertSlot.getValue() && originalSlot >= 0 && originalSlot <= 8 && mc.player != null) {
			restoreHold.arm(originalSlot);
		}
		// The selection was only borrowed for this one-shot sequence.  Never let the
		// next activation inherit it: after the deferred restore has been armed the
		// recorded source slot is no longer part of a live run.
		originalSlot = -1;
	}

	/** True while a nearby player is on their hurt tick and we are not mid-attack. */
	private boolean woundGateHolds() {
		return mc.world.getPlayers().parallelStream()
				.filter(e -> e != mc.player)
				.filter(e -> e.squaredDistanceTo(mc.player) < 36)
				.anyMatch(e -> e.hurtTime >= 2 || e.timeUntilRegen > 0)
				&& !(mc.player.getAttacking() instanceof PlayerEntity);
	}

	/**
	 * The trigger is a <b>hold</b>: the run works while the player's finger is on the key and ends
	 * the tick it lifts, with the slot given back.
	 *
	 * <p>The read is {@link KeyUtils#isActivationPhysicallyHeld(int)} - the finger only - because the
	 * client's own synthetic state is not the player's: each placement this module makes pulses the
	 * button it is bound to (OS Click Sim), the bridge attributes that click to itself, and a read
	 * that answered it would see the module working after the key was released.
	 */
	private boolean activateHeld() {
		return KeyUtils.isActivationPhysicallyHeld(activateKey.getKey());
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
