package dev.renderbridge.feature.block;

import com.lambyvals.lumenflare.ItemUseBridge;
import com.lambyvals.lumenpulse.emit.PulseEmitter;
import dev.renderbridge.config.BooleanSettingEntry;
import dev.renderbridge.config.KeybindSettingEntry;
import dev.renderbridge.config.LegacySettingOrder;
import dev.renderbridge.config.ModeSettingEntry;
import dev.renderbridge.config.NumberSettingEntry;
import dev.renderbridge.config.SettingEntry;
import dev.renderbridge.event.events.AttackListener;
import dev.renderbridge.event.events.ItemUseListener;
import dev.renderbridge.event.events.PlayerTickListener;
import dev.renderbridge.event.events.TickListener;
import dev.renderbridge.feature.Feature;
import dev.renderbridge.feature.FeatureCategory;
import dev.renderbridge.util.BlockUtils;
import dev.renderbridge.util.InventoryUtils;
import dev.renderbridge.util.KeyUtils;
import dev.renderbridge.util.LumenUtils;
import dev.renderbridge.util.ProtectedText;
import dev.renderbridge.util.TimerUtils;
import dev.renderbridge.util.WorldUtils;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.entity.decoration.EndCrystalEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import org.lwjgl.glfw.GLFW;

import java.util.List;

/**
 * AutoCrystal — the crystal macro, ported one-to-one from Echo's {@code AutoCrystal}
 * (same delays, same fail roll, same gates), translated to this client's APIs.
 *
 * <p>The module acts itself: placements go through the live crosshair with
 * {@code WorldUtils.placeBlock} and breaks through the pulse emitter's direct path, i.e.
 * the packet a click would have produced is sent without a synthetic click behind it —
 * unless {@code OS Click Sim} is on, which is the default and the only switch that changes
 * this. With it on a real, Windows-visible click goes out for each action before the module
 * performs it (an {@link ItemUseBridge} pulse for the placement, the pulse emitter's
 * synthetic route for the break), so the module is visible to anything that watches input,
 * and the vanilla action the click would otherwise trigger is claimed by the same
 * machinery. With it off the module is exactly the two direct calls above. Echo's Hit
 * Crystal placement burst stays retired: the macro is the place/break loop.
 *
 * <p>Nothing is ever clicked that the crosshair is not on, and a tick makes at most <b>one</b>
 * interaction: the break takes the tick when the crosshair is on a crystal and the placement is
 * what a tick with nothing to hit is for. The two timers are still independent, exactly like
 * Echo's, so once a crystal exists the next tick hits it — but a placement and a hit never share
 * a tick, because that order (a use and an attack in one tick) is what a packet-order check reads
 * as an aura and cancels. Echo's own "instant" placement-plus-break is therefore one tick apart
 * here: place, then hit on the next tick.
 *
 * <p><b>And the hit is the first packet of its tick.</b> Everything above is about the tick the
 * module acts in, and a tick is not a point: the client writes its packets in one order inside it,
 * and the server reads a whole tick as one window (a movement packet or the tick-end packet — which
 * 1.21.2+ sends at the end of every client tick — closes it). The game's own input handling runs
 * <i>before</i> this module's player tick ({@code handleInputEvents} sits in {@code MinecraftClient.tick}
 * in front of {@code world.tickEntities}, which is what fires the player tick), and so does every
 * module implemented on the client tick, so a hit sent from a tick handler is preceded in its own
 * window by the game's own right click and by any placement a sibling module made in that tick —
 * a use, an interact or a placement before an attack is exactly the order the check cancels, and the
 * hit is the packet that pays for it. So the hit is not sent from where a placement could get in
 * front of it: it is decided <i>and</i> sent from {@link #onTick}, the priority-high listener at the
 * very head of the tick — before the game's own input handling and before anything of ours that tick
 * can place, which is the order vanilla produces (its attack loop runs before its use loop), and the
 * head is the one point of the tick a packet can be the first of. (Deciding a tick earlier and only
 * sending here was a whole tick of delay on every hit, for the same packet order.) The crosshair the
 * head reads is the one the last rendered frame left, which is what the player sees and what the
 * game's own attack would read a moment later. The hit is that tick's one interaction: the flag it
 * raises ({@link #hitThisTick}) makes the player tick of a tick the head hit in place nothing.
 *
 * <p><b>And neither does the player's own click.</b> The module's two calls are not the only
 * packets a tick can carry: the game's own right click goes out from {@code doItemUse} in the
 * same tick, and with a crystal in the hand — which is every tick this module can act — that
 * click is either a use (on the base) or an interact (on the crystal under the crosshair), and
 * either one arriving before the hit in the same tick is the "attacked while right-clicking"
 * order the same check cancels. So the vanilla use is stood down while the module is armed with a
 * crystal ({@link #onItemUse}), which is the half of the tick the module cannot see from its own
 * tick handler: a tick that contains a hit then contains no click, and a tick that contains a
 * click contains no hit.
 *
 * <p>The module's action key is its trigger ({@link #activateKey}); with it unbound (the
 * default) the module does nothing, exactly like Echo's.
 */
public final class LumenBlockHelper extends Feature implements PlayerTickListener, ItemUseListener, AttackListener, TickListener {
	private final boolean archiveVariant;

	@Override
	public boolean isHidden() {
		return archiveVariant && !dev.renderbridge.feature.client.GlowOverlayFeature.showOldModules.getValue();
	}

	/** Retired: the module no longer has a Normal/Auto pair. Kept so saved configs resolve. */
	public enum Mode { Normal, Auto }

	private final NumberSettingEntry setDelay = new NumberSettingEntry(ProtectedText.fromInts(new int[]{0x4E,0x7B,0x6D,0x66,0x67,0x1B,0x74,0x4C,0x4A,0x3E,0x2D}), 0, 20, 1, 1);
	// Display name "Break Delay"; the field keeps its in-house name (identifiers are plaintext).
	private final NumberSettingEntry fuseHold = new NumberSettingEntry(ProtectedText.fromInts(new int[]{0x5C,0x65,0x69,0x64,0x69,0x1B,0x74,0x4C,0x4A,0x3E,0x2D}), 0, 20, 1, 1);
	private final BooleanSettingEntry corpseGate = new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x4D,0x63,0x63,0x75,0x22,0x74,0x5E,0x09,0x6D,0x36,0x38,0x21}), false);
	private final NumberSettingEntry missRoll = new NumberSettingEntry(ProtectedText.fromInts(new int[]{0x58,0x76,0x65,0x69,0x22,0x78,0x58,0x48,0x48,0x3C,0x31}), 0, 100, 0, 1);
	private final KeybindSettingEntry activateKey = new KeybindSettingEntry(ProtectedText.fromInts(new int[]{0x5F,0x74,0x78,0x6C,0x74,0x5A,0x44,0x4C,0x06,0x14,0x31,0x34}), -1, false);
	/** The switch every clicking sibling carries: each action is preceded by an OS-visible click. */
	private final BooleanSettingEntry osClickSim = new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x51,0x44,0x2C,0x46,0x6E,0x52,0x53,0x42,0x06,0x0C,0x3D,0x20}), true);

	/* Retired settings below. They are no longer read — the behaviour they configured was
	 * removed (Input Simulation and the Hit Crystal burst) — but the legacy (index-keyed)
	 * config format addresses settings by position, so dropping the entries would shift
	 * every later value onto its neighbour. They stay registered, hidden, and pinned off,
	 * and legacySettingOrder() below keeps old files pointing at what they always were. */

	private final BooleanSettingEntry liveInput = new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x57,0x79,0x7C,0x70,0x76,0x1B,0x63,0x40,0x4B,0x2A,0x38,0x2C,0x3E,0x2A,0x17,0x1F}), false).setVisible(false);
	private final BooleanSettingEntry burstFirst = new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x56,0x7E,0x78,0x25,0x41,0x49,0x49,0x5A,0x52,0x3E,0x38}), false).setVisible(false);
	private final BooleanSettingEntry revertSlot = new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x4D,0x60,0x65,0x71,0x61,0x53,0x10,0x6B,0x47,0x3C,0x3F}), true).setVisible(false);
	private final NumberSettingEntry switchHold = new NumberSettingEntry(ProtectedText.fromInts(new int[]{0x4D,0x60,0x65,0x71,0x61,0x53,0x10,0x7D,0x4F,0x3C,0x3F,0x6D,0x0E,0x26,0x14,0x10,0x17}), 0, 10, 1, 1).setVisible(false);
	private final NumberSettingEntry obsidianHold = new NumberSettingEntry(ProtectedText.fromInts(new int[]{0x4E,0x7B,0x6D,0x66,0x67,0x1B,0x7F,0x4B,0x55,0x36,0x30,0x24,0x2B,0x2D,0x58,0x25,0x07,0x04,0xF7,0xB5,0xD6,0xEE,0xEC,0xD8,0xCF}), 0, 10, 1, 1).setVisible(false);
	private final ModeSettingEntry<Mode> mode = new ModeSettingEntry<>(ProtectedText.fromInts(new int[]{0x53,0x78,0x68,0x60}), Mode.Normal, Mode.class).setVisible(false);
	private final BooleanSettingEntry onRmb = new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x51,0x79,0x2C,0x57,0x4F,0x79}), true).setVisible(false);
	private final BooleanSettingEntry noCountGlitch = new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x50,0x78,0x2C,0x46,0x6D,0x4E,0x5E,0x5D,0x06,0x18,0x38,0x24,0x3E,0x20,0x10}), true).setVisible(false);
	private final BooleanSettingEntry noRebound = new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x50,0x78,0x2C,0x47,0x6D,0x4E,0x5E,0x4A,0x43}), true).setVisible(false);
	private final BooleanSettingEntry woundGate = new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x5A,0x76,0x61,0x64,0x65,0x5E,0x10,0x7D,0x4F,0x3C,0x3F}), false)
			.setDescription(ProtectedText.fromInts(new int[]{0x4A,0x7E,0x61,0x60,0x71,0x1B,0x49,0x46,0x53,0x2D,0x74,0x2E,0x38,0x3A,0x0B,0x05,0x0F,0x0B,0xEF,0xB5,0xF4,0xE4,0xF2,0x99,0xD7,0x8F,0xD4,0xB8,0xA8,0xB5,0xAD,0xA2,0x8A,0xD7,0x88,0xC8,0x96,0x7A,0x60}))
			.setVisible(false);
	private final BooleanSettingEntry fastMode = new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x58,0x76,0x7F,0x71,0x22,0x76,0x5F,0x4D,0x43}), true).setVisible(false);

	private final TimerUtils placeTimer = new TimerUtils();
	private final TimerUtils breakTimer = new TimerUtils();
	/**
	 * Raised by {@link #onTick} when this tick's hit went out and cleared by the player tick — see the
	 * class note. It is that tick's one interaction: the tick it stands for never also places.
	 */
	private boolean hitThisTick;
	/** The game's own attack path. */
	private final PulseEmitter pulses = new PulseEmitter();
	/** The OS-visible right click the placement rides in front of. */
	private final ItemUseBridge rightClicks = new ItemUseBridge("lumen-place-pulse");

	/** The archived constructor keeps the previously shipped module behind Show Old Modules. */
	public LumenBlockHelper() {
		this(true);
	}

	/** Active Echo Auto Crystal implementation. */
	public LumenBlockHelper(boolean archiveVariant) {
		super(ProtectedText.fromInts(new int[]{0x5F,0x62,0x78,0x6A,0x41,0x49,0x49,0x5A,0x52,0x3E,0x38}), ProtectedText.fromInts(new int[]{0x5F,0x62,0x78,0x6A,0x6F,0x5A,0x44,0x40,0x45,0x3E,0x38,0x21,0x33,0x63,0x1B,0x03,0x17,0x14,0xE8,0xF4,0xFE,0xE7,0xE9,0xD7,0xD1}), -1, FeatureCategory.AUTO);
		this.archiveVariant = archiveVariant;
		setDelay.setDescription("Set the minimum wait before placing another crystal.");
		fuseHold.setDescription("Set the minimum wait before breaking a placed crystal.");
		corpseGate.setDescription("Pause the cycle while a defeated player is still nearby.");
		missRoll.setDescription("Set the chance of skipping a crystal action.");
		activateKey.setDescription("Set the key that starts a crystal cycle.");
		revertSlot.setDescription("Return to the original hotbar slot when the cycle ends.");
		switchHold.setDescription("Set how long to wait after switching items.");
		obsidianHold.setDescription("Set how long to wait after placing an obsidian base.");
		addSettings(setDelay, fuseHold, liveInput, corpseGate, burstFirst, revertSlot, switchHold, obsidianHold, missRoll, activateKey,
				mode, onRmb, noCountGlitch, noRebound, woundGate, fastMode, osClickSim);
	}

	/**
	 * Old configs stored the eight settings the module used to have (in this order) plus the
	 * module keybind at index 8, and the format is position-keyed: a value with no slot of
	 * its own lands on its neighbour. So the retired settings keep their slots, and the
	 * settings added later are parked <em>behind</em> the keybind — otherwise an old
	 * AutoCrystal keybind would be read as "Input Simulation" and the module would come back
	 * with its trigger lost.
	 */
	@Override
	public List<SettingEntry<?>> legacySettingOrder() {
		return LegacySettingOrder.build(
				List.of(mode, onRmb, noCountGlitch, noRebound, woundGate, setDelay, fuseHold, fastMode),
				getSettings(),
				List.of(liveInput, corpseGate, burstFirst, revertSlot, switchHold, obsidianHold, missRoll, activateKey, osClickSim));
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
		eventBus.add(AttackListener.class, this, 100);
		hitThisTick = false;
		placeTimer.reset();
		breakTimer.reset();
		// Pinned, not just defaulted: a profile saved while the retired settings were live
		// may still carry them on, and there is no GUI switch left to turn them off.
		liveInput.setValue(false);
		burstFirst.setValue(false);
		super.onEnable();
	}

	@Override
	public void onDisable() {
		eventBus.remove(TickListener.class, this);
		eventBus.remove(PlayerTickListener.class, this);
		eventBus.remove(ItemUseListener.class, this);
		eventBus.remove(AttackListener.class, this);
		// Nothing of ours is in flight once the module is off: the tick a hit stood for is over, and
		// its flag goes with the module.
		hitThisTick = false;
		pulses.reset(mc);
		super.onDisable();
	}

	// ─── Tick ───────────────────────────────────────────────────────────────

	/**
	 * The head of the client tick, before the game's own input handling and before every module that
	 * acts in the player tick — the one place a hit can be the first packet of its tick. The hit is
	 * therefore not decided in the player tick and sent from here a tick later, which cost every hit a
	 * whole tick: it is decided <i>and</i> sent here, in the same moment, from the crosshair the last
	 * rendered frame left — the crosshair the player sees and the game's own attack would read.
	 *
	 * <p>Only a live crystal under the crosshair is hit, and only while the module's own gates hold;
	 * the emitter re-checks the same crosshair and performs the hit-then-swing order itself.
	 */
	@Override
	public void onTick() {
		// A flag stands for the tick it was raised in, and the player tick of that tick is what clears
		// it - a leftover (a tick whose player tick never ran) must not swallow this one.
		hitThisTick = false;
		if (!runtimeReady()) return;
		if (!(mc.crosshairTarget instanceof EntityHitResult hit)) return;
		if (!(hit.getEntity() instanceof EndCrystalEntity lumen)) return;
		if (LumenUtils.isLumenBroken(lumen)) return;
		if (!armed()) return;
		if (!breakTimer.hasReachedTicks(fuseHold.getValueInt())) return;
		if (Math.random() * 100 < missRoll.getValue()) return;

		// The decision and the send are the same moment, at the one point of the tick that precedes
		// everything else: the hit cannot follow a use of this tick because there is nothing in front
		// of it. The fuse is spent only where the hit really goes out - an emitter that refused the
		// call (a synthetic click already in flight) has spent nothing.
		if (!pulses.attackDirect(mc, lumen, osClickSim.getValue())) return;

		breakTimer.reset();
		hitThisTick = true;
	}

	@Override
	public void onPlayerTick() {
		if (hitThisTick) {
			// The head hit: this tick's one interaction is spent, so nothing is placed behind it.
			hitThisTick = false;
			return;
		}
		if (!runtimeReady()) return;
		handleLumenCycle();
	}

	/**
	 * The placement half of the tick. The hit, when there is one, is the tick head's ({@link #onTick})
	 * and a tick its head hit in returns before this runs — so the placement is the only interaction
	 * the player tick can make, and a placement and a hit can never share a tick.
	 *
	 * <p>The trigger is the action key, not the physical use button: the module owns the
	 * sequence, the way Echo's does.
	 */
	private void handleLumenCycle() {
		if (!armed()) return;
		placeLumen();
	}

	/**
	 * The gates both of the module's actions answer to: the module is idle while the player is using
	 * an item and while a kill is still fresh, the trigger is the finger on the action key, and the
	 * main hand is the crystal every action is made with.
	 */
	private boolean armed() {
		if (mc.player.isUsingItem()) return false;
		if (corpseGate.getValue() && deadBodyNearby()) return false;
		if (!activateHeld()) return false;
		return mc.player.getMainHandStack().isOf(Items.END_CRYSTAL);
	}

	/** Places a crystal on the obsidian/bedrock the crosshair is on. */
	private void placeLumen() {
		if (!(mc.crosshairTarget instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) return;

		BlockPos pos = hit.getBlockPos();
		if (!isLumenBase(mc.world.getBlockState(pos))) return;
		if (LumenUtils.hasLumenOn(pos)) return;

		// (Echo carries a "switch to the crystal slot" branch here as well; it never runs,
		// because the hand already holding a crystal is what activated the module.)
		if (!placeTimer.hasReachedTicks(setDelay.getValueInt())) return;
		if (Math.random() * 100 < missRoll.getValue()) return;

		// The click goes out first, so the placement the server reads is the one that click
		// announces; the pulse claims vanilla's own use so the crystal is placed once.
		if (osClickSim.getValue()) rightClicks.pulse(mc);
		WorldUtils.placeBlock(hit, true);
		placeTimer.reset();
	}

	private static boolean isLumenBase(BlockState state) {
		return state.isOf(Blocks.OBSIDIAN) || state.isOf(Blocks.BEDROCK);
	}

	// ─── Gates ──────────────────────────────────────────────────────────────

	/**
	 * Stops the player's own attack from landing on the block the module is about to place
	 * against.
	 */
	@Override
	public void onAttack(AttackListener.AttackEvent event) {
		if (!runtimeReady()) return;
		if (!(mc.crosshairTarget instanceof BlockHitResult hit)) return;
		if (!isLumenBase(mc.world.getBlockState(hit.getBlockPos()))) return;
		if (!activateHeld()) return;
		event.cancel();
	}

	/**
	 * Stops the player's own use from placing a second block of the same kind while the
	 * module is working on the same spot (Echo's {@code EventStartUseItem.Pre} gate).
	 *
	 * <p>This client's item-use event carries no fields, so the stack and the hit result are
	 * read from the game state at the moment the event fires — {@code doItemUse}'s head, the
	 * same point Echo reads them from.
	 */
	@Override
	public void onItemUse(ItemUseListener.ItemUseEvent event) {
		if (!runtimeReady()) return;

		// The module's own activation key, whatever it is bound to. It used to be "only if the key
		// is the right mouse button", which made every other binding - a keyboard key and every
		// side button - silently skip this gate.
		if (!activateHeld()) return;

		// While it is armed with a crystal the module owns the right click, in both of the shapes
		// that click can take - because each of them shares a tick with the module's own hit, which
		// is the flag this gate exists to stop:
		//
		//  * on the crystal the module is about to break, the click is an INTERACT packet (a
		//    right-click on an entity). An interact and an attack in one tick is read as
		//    "attacked while right-clicking" exactly like a use is, and it fires on every tick the
		//    player holds the button over a crystal that is standing under their crosshair;
		//  * on the obsidian or bedrock the module places against, the click is a use - a use and
		//    an attack in one tick is the same order, and the packet it costs is the hit.
		//
		// The module places and hits on its own timers, so nothing is lost by standing the player's
		// click down for as long as the loop is armed with a crystal.
		if (mc.player.getMainHandStack().isOf(Items.END_CRYSTAL)) {
			if (mc.crosshairTarget instanceof EntityHitResult entityHit
					&& entityHit.getEntity() instanceof EndCrystalEntity) {
				event.cancel();
				return;
			}
			if (mc.crosshairTarget instanceof BlockHitResult blockHit
					&& blockHit.getType() == HitResult.Type.BLOCK
					&& isLumenBase(mc.world.getBlockState(blockHit.getBlockPos()))) {
				event.cancel();
				return;
			}
		}

		if (!(mc.crosshairTarget instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) return;

		ItemStack held = mc.player.getMainHandStack();
		if (!isLumenBase(mc.world.getBlockState(hit.getBlockPos()))) return;
		if (!held.isOf(Items.OBSIDIAN) && !held.isOf(Items.BEDROCK)) return;
		if (canPlaceHeldBlockAt(hit)) return;
		if (!activateHeld()) return;
		if (!InventoryUtils.hasItemInHotbar(item -> item == Items.END_CRYSTAL)) return;
		if (held.get(DataComponentTypes.FOOD) != null) return;

		event.cancel();
	}

	/**
	 * Where the held block would go: into the clicked block when it is replaceable,
	 * otherwise against the face the crosshair hit. This is what makes the "could this go
	 * down at all" test above meaningful.
	 */
	private boolean canPlaceHeldBlockAt(BlockHitResult hit) {
		BlockPos target = BlockUtils.placementPos(hit.getBlockPos(), hit.getSide(),
				mc.world.getBlockState(hit.getBlockPos()).isReplaceable());
		BlockState state = mc.world.getBlockState(target);
		return state.isAir() || state.isReplaceable();
	}

	/** True while another player in range is dead or dying — Echo's "Stop On Kill". */
	private boolean deadBodyNearby() {
		for (PlayerEntity player : mc.world.getPlayers()) {
			if (player == mc.player) continue;
			// isDead(), not !isAlive(): Echo tests the death state (dead flag or no health),
			// which is already true while the body is still in the world. isAlive() is only
			// "not removed", so it would miss every normal kill.
			if (player.squaredDistanceTo(mc.player) < 36.0D && player.isDead()) return true;
		}
		return false;
	}

	/**
	 * The trigger is a <b>hold</b>: the module works while the finger is on the key and stops the
	 * moment it lifts. Reading {@link KeyUtils#isActivationHeld(int)} would not be a hold at all -
	 * every placement this module makes pulses the button it is bound to (OS Click Sim), and each
	 * pulse leaves {@code InputState}'s suppression window open on that button, so the module kept
	 * answering its own click as if the player were still pressing. Only the finger is asked here.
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
