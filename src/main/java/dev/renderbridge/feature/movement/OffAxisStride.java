package dev.renderbridge.feature.movement;

import dev.renderbridge.compat.Access;
import dev.renderbridge.config.KeybindSettingEntry;
import dev.renderbridge.config.ModeSettingEntry;
import dev.renderbridge.event.events.PlayerTickListener;
import dev.renderbridge.feature.ActivationOnlyFeature;
import dev.renderbridge.feature.Feature;
import dev.renderbridge.feature.FeatureCategory;
import dev.renderbridge.util.AssistGate;
import dev.renderbridge.util.KeyUtils;
import dev.renderbridge.util.ProtectedText;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.util.math.MathHelper;
import org.lwjgl.glfw.GLFW;

/**
 * 45DegreeRun — the run you already had, with the view leaned 45° off it.
 *
 * <p>The angle is fixed at {@value #ANGLE} degrees: that is what the technique is, so there is
 * nothing to tune, and there is no silent mode either — the lean is your own camera, exactly as
 * if you had moved the mouse there yourself. {@code Direction} picks the side it leans to.
 *
 * <p>How it stays vanilla. Minecraft solves the movement for this tick from the four movement
 * keys and the view yaw: the {@code A} key is sideways +1, the {@code W} key is forward +1, and
 * the world vector is that pair turned by the yaw. Leaning the view by 45° and turning the key
 * pair by the same 45° leaves the solved vector — same direction, same length — exactly where
 * vanilla would have put it, so the line, the speed and the sprint-jump are untouched. Turning
 * the pair of a straight run by 45° is just "and the strafe key on the other side", so the whole
 * compensation is: <em>while you hold W (or S) on your own, hold the matching A or D for you</em>.
 * The game reads that key itself, computes the vector itself and applies the velocity itself.
 * Nothing is written to the velocity, the input struct, the packets or the jump — only a key
 * state, and it is handed back to the real keyboard state the moment the module stops. Because
 * vanilla re-syncs every binding to the physical keyboard on each rendered frame
 * ({@code KeyBinding.updatePressedStates()} from {@code Keyboard.pollDebugCrash()}), the key is
 * re-asserted every tick and then read back: a press the game did not take drops the lean in the
 * same tick instead of running a line nothing carries.
 *
 * <p>It engages for a straight run and nothing else. The lean is only ever on while the run is
 * the player's own straight one — W or S with no strafe key of their own down — because that is
 * the one case the compensation can carry. The moment you hold a strafe key yourself the module
 * is completely off: no lean, no key of yours touched, plain vanilla movement. That is the
 * point of the check: a leaned view with the line <em>not</em> carried would rotate your whole
 * movement frame away from your crosshair, so pressing W would no longer travel where you look.
 * In a fight — where you strafe constantly — the module therefore never touches anything.
 *
 * <p>Earlier this module leaned the view but compensated by putting a view over the player's
 * {@code Input} object. The game does not read the input through {@code getMovementInput()} — it
 * reads {@code Input.playerInput} and the protected {@code movementVector} field straight off the
 * object — so that view was never consulted and the player stood still. Nothing of that is left;
 * no {@code Input} object is ever replaced or written.
 *
 * <p>Active only in a world, with no screen open, not riding, not swimming or submerged, not
 * flying or gliding, not sleeping, not dead, and only while a movement key is actually down, so
 * no lean is left on a standing player. While it is active the aim assist stands aside
 * ({@link AssistGate}) — a rotation the aim assist rewrites every frame would only fight it.
 */
public final class OffAxisStride extends Feature implements PlayerTickListener, ActivationOnlyFeature {

	/** The technique is 45 degrees off the run. Fixed, not a setting. */
	public static final double ANGLE = 45.0D;

	/** Which side of the run the view leans to. */
	public enum Direction {
		Right, Left
	}

	private final KeybindSettingEntry activateKey = new KeybindSettingEntry(
			ProtectedText.fromInts(new int[]{0x5F,0x74,0x78,0x6C,0x74,0x5A,0x44,0x4C,0x06,0x14,0x31,0x34}),
			GLFW.GLFW_KEY_UNKNOWN,
			false
	).setDescription(ProtectedText.fromInts(new int[]{0x56,0x78,0x60,0x61,0x22,0x4F,0x5F,0x09,0x54,0x2A,0x3A}));

	private final ModeSettingEntry<Direction> direction = new ModeSettingEntry<>(
			ProtectedText.fromInts(new int[]{0x5A,0x7E,0x7E,0x60,0x61,0x4F,0x59,0x46,0x48}), Direction.Right, Direction.class)
			.setDescription(ProtectedText.fromInts(new int[]{0x49,0x7F,0x65,0x66,0x6A,0x1B,0x43,0x40,0x42,0x3A,0x74,0x39,0x22,0x26,0x58,0x07,0x07,0x02,0xEB,0xB5,0xFE,0xEE,0xE1,0xD7,0xC5}));

	/** Yaw offset currently written into the player, and whether one is written at all. */
	private boolean offsetApplied;
	private float appliedOffset;

	/** The strafe key this module is holding down for the player, or null while it holds none. */
	private KeyBinding heldStrafe;

	public OffAxisStride() {
		super(
				ProtectedText.fromInts(new int[]{0x2A,0x22,0x48,0x60,0x65,0x49,0x55,0x4C,0x74,0x2A,0x3A}),
				ProtectedText.fromInts(new int[]{0x52,0x72,0x6D,0x6B,0x71,0x1B,0x44,0x41,0x43,0x7F,0x22,0x24,0x2F,0x34,0x58,0x45,0x5B,0x47,0xF8,0xF0,0xF5,0xF9,0xE5,0xDC,0xC5,0x8F,0xCB,0xBB,0xBC,0xF3,0xB1,0xAE,0x8B,0x85,0xCC,0x97,0x97,0x75,0x2B,0x29,0x72,0x57,0x51,0x0D,0x58,0x56,0x36,0x71,0x27,0x33,0x0F,0x10,0x1E,0x0D,0x40,0xEA,0xE2,0xEE,0xFD,0xCE,0x9A,0xC5,0xC9,0xCF,0xB7,0xBB,0xA0,0xA4}),
				-1,
				FeatureCategory.CONTROL
		);
		addSettings(activateKey, direction);
	}

	@Override
	public void onEnable() {
		eventBus.add(PlayerTickListener.class, this);
		super.onEnable();
	}

	@Override
	public void onDisable() {
		eventBus.remove(PlayerTickListener.class, this);
		standDown();
		super.onDisable();
	}

	@Override
	public KeybindSettingEntry getActivationKeySetting() {
		return activateKey;
	}

	/**
	 * Runs before this tick's movement solve, so the view and the keys it reads are the ones
	 * written here. Anything that is not the player's own straight run stands the module down
	 * completely — the lean is never left on a run it cannot carry.
	 */
	@Override
	public void onPlayerTick() {
		try {
			if (!engaged()) {
				standDown();
				return;
			}
			AssistGate.hold(this);
			applyOffset();
			applyLine();
		} catch (Throwable failure) {
			// Never leave a held key or a lean behind: a module must not be able to trap the player.
			standDown();
		}
	}

	/**
	 * Writes the view offset once and then leaves it alone: the offset is a constant lean, not
	 * something added back every tick (adding it every tick would spin the camera). Whatever the
	 * player's mouse did since the last tick lands in {@code getYaw()}, so reading the lean back
	 * out of it gives the mouse's own yaw again and the lean is kept exactly on top of the mouse.
	 */
	private void applyOffset() {
		float want = offset();
		float current = offsetApplied ? appliedOffset : 0.0F;
		if (want == current) {
			return;
		}
		float mouseYaw = mc.player.getYaw() - current;
		mc.player.setYaw(MathHelper.wrapDegrees(mouseYaw + want));
		appliedOffset = want;
		offsetApplied = want != 0.0F;
	}

	/** Takes the view lean back out, leaving the rotation the mouse alone is asking for. */
	private void dropOffset() {
		if (!offsetApplied) {
			return;
		}
		if (mc != null && mc.player != null) {
			mc.player.setYaw(MathHelper.wrapDegrees(mc.player.getYaw() - appliedOffset));
		}
		offsetApplied = false;
		appliedOffset = 0.0F;
	}

	/**
	 * Holds the strafe key that keeps the straight run on its line, and releases it the moment it
	 * is not wanted any more. Only ever a key the player is not holding themselves.
	 *
	 * <p>The press is re-asserted every tick and then <em>read back</em>. Vanilla calls
	 * {@code KeyBinding.updatePressedStates()} from {@code Keyboard.pollDebugCrash()} on every
	 * rendered frame, which force-syncs each binding to the physical keyboard — so a one-shot
	 * {@code setPressed(true)} is gone by the next tick while the module still believes it is
	 * held. That is exactly the state that must never exist here: the lean would stay on with no
	 * line carried, the run would leave its own direction, and the server's movement check would
	 * pull the player back. If the key does not read as pressed after pressing it, the module
	 * stands itself down in the same tick instead of moving the player on a lean nothing carries.
	 */
	private void applyLine() {
		KeyBinding key = lineKey();
		heldStrafe = key;
		if (!key.isPressed()) {
			key.setPressed(true);
		}
		if (!key.isPressed()) {
			standDown();
		}
	}

	/**
	 * Which key carries a straight run across a 45 degree lean: a right lean turns {@code W} into
	 * {@code W+A}, a left lean turns it into {@code W+D}, and the backward run mirrors both.
	 *
	 * @return true for the left key (A), false for the right key (D)
	 */
	static boolean lineKeyIsLeft(boolean forward, boolean backward, float degrees) {
		int sign = forward == backward ? 0 : (forward ? 1 : -1);
		if (sign == 0 || degrees == 0.0F) {
			return false;
		}
		return sign == (degrees > 0.0F ? 1 : -1);
	}

	private KeyBinding lineKey() {
		return lineKeyIsLeft(mc.options.forwardKey.isPressed(), mc.options.backKey.isPressed(), offset())
				? mc.options.leftKey : mc.options.rightKey;
	}

	/**
	 * Hands the strafe key back the way a key-up does. A key the player is holding themselves is
	 * left alone — vanilla's own per-frame sync keeps it down for them, and taking it away for one
	 * tick could drop a strafe they pressed themselves.
	 */
	private void releaseLine() {
		if (heldStrafe == null) {
			return;
		}
		KeyBinding key = heldStrafe;
		heldStrafe = null;
		if (!physicallyDown(key)) {
			Access.resetPressed(key);
		}
	}

	private void standDown() {
		AssistGate.release(this);
		releaseLine();
		dropOffset();
	}

	/** Signed yaw offset for the current setting: right is a clockwise (positive) turn. */
	private float offset() {
		return deltaFor(ANGLE, direction.getMode());
	}

	static float deltaFor(double degrees, Direction side) {
		return (float) (side == Direction.Left ? -degrees : degrees);
	}

	/**
	 * True only while the run is the player's own straight one — W or S with no strafe key of
	 * theirs down. Everything else (their strafe, no key, both directions) is left untouched.
	 */
	static boolean isStraightRun(boolean forward, boolean backward, boolean left, boolean right) {
		return forward != backward && !left && !right;
	}

	/** True while a straight run of the player's own is being driven: W or S, and no strafe key. */
	private boolean straightRun() {
		return isStraightRun(mc.options.forwardKey.isPressed(), mc.options.backKey.isPressed(),
				physicallyDown(mc.options.leftKey), physicallyDown(mc.options.rightKey));
	}

	/** True only while the whole technique applies: their straight run, and nothing in the way. */
	private boolean engaged() {
		return canRun() && activationDown() && straightRun();
	}

	/**
	 * The physical state of a key, with our own held strafe key discounted. Only ever asked about
	 * the strafe keys, which this module is the only writer of — the real keyboard is what the
	 * player's own strafe is read from.
	 */
	private static boolean physicallyDown(KeyBinding key) {
		return Access.isActuallyPressed(key);
	}

	/** Everything that has to hold for the module to touch anything at all. */
	private boolean canRun() {
		if (!runtimeReady()) {
			return false;
		}
		ClientPlayerEntity player = mc.player;
		if (player.isSleeping() || player.isDead()) {
			return false;
		}
		if (player.hasVehicle()) {
			return false;
		}
		if (player.isTouchingWater() || player.isSubmergedInWater() || player.isInLava()) {
			return false;
		}
		return !player.isGliding() && !player.getAbilities().flying;
	}

	/** A bound key must be held; an unbound key means the module works whenever it is on. */
	private boolean activationDown() {
		int key = activateKey.getKey();
		return key == GLFW.GLFW_KEY_UNKNOWN || KeyUtils.isKeyPressed(key);
	}

	private boolean runtimeReady() {
		// No screen open: menus, chat, inventory and the pause menu all pause it.
		return mc != null && mc.player != null && mc.world != null && mc.options != null
				&& mc.currentScreen == null;
	}
}
