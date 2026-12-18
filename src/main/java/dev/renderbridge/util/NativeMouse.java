package dev.renderbridge.util;

import dev.renderbridge.event.EventDispatcher;
import dev.renderbridge.event.events.ButtonListener;
import dev.renderbridge.event.events.MouseMoveListener;
import com.lambyvals.lumenpulse.emit.PulseGuard;
import dev.renderbridge.compat.Access;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import org.lwjgl.glfw.GLFW;

import java.awt.MouseInfo;
import java.awt.Point;
import java.awt.Robot;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class NativeMouse {
	public static ExecutorService clickExecutor = Executors.newSingleThreadExecutor();
	private static Robot inputDevice;
	private static boolean inputDeviceFailed;
	private static boolean runningVanillaClickAttack;
	private static long lastClickTime;
	private static long lastKeyTime;

	public static boolean hasOsInput() {
		return InputApi.isAvailable() || getInputDevice() != null;
	}

	private static synchronized Robot getInputDevice() {
		if (inputDevice == null && !inputDeviceFailed) {
			try {
				inputDevice = new Robot();
				inputDevice.setAutoDelay(0);
			} catch (Throwable t) {
				inputDeviceFailed = true;
			}
		}
		return inputDevice;
	}

	private NativeMouse() {
	}

	public static boolean isMouseButtonPressed(int keyCode) {
		return InputState.isPressed(keyCode);
	}

	public static long getLastClickTime() {
		return lastClickTime;
	}

	public static void pressButton(int keyCode) {
		lastClickTime = System.currentTimeMillis();
		InputState.setPressed(keyCode, true);
		MinecraftClient mc = MinecraftClient.getInstance();
		// A direct fire bypasses GLFW, so nothing would ever attribute it: announce and match it
		// here, or the edge would sit in the expectation queue and eat the player's next real press.
		SyntheticInput.expect(keyCode, GLFW.GLFW_PRESS);
		EventDispatcher.fire(new ButtonListener.ButtonEvent(keyCode, mc.getWindow().getHandle(), GLFW.GLFW_PRESS));
		SyntheticInput.onButtonEvent(keyCode, GLFW.GLFW_PRESS);
	}

	public static void releaseButton(int keyCode) {
		InputState.setPressed(keyCode, false);
		MinecraftClient mc = MinecraftClient.getInstance();
		SyntheticInput.expect(keyCode, GLFW.GLFW_RELEASE);
		EventDispatcher.fire(new ButtonListener.ButtonEvent(keyCode, mc.getWindow().getHandle(), GLFW.GLFW_RELEASE));
		SyntheticInput.onButtonEvent(keyCode, GLFW.GLFW_RELEASE);
	}

	public static void mouseClick(int keyCode, int millis) {
		if (isMouseButton(keyCode)) {
			emitClick(keyCode, millis);
			return;
		}
		clickExecutor.execute(() -> {
			try {
				pressButton(keyCode);
				Thread.sleep(millis);
				releaseButton(keyCode);
			} catch (InterruptedException ignored) {
			}
		});
	}

	public static void mouseClick(int keyCode) {
		mouseClick(keyCode, 35);
	}

	public static void gameMouseClick(int keyCode) {
		MinecraftClient mc = MinecraftClient.getInstance();
		mouseClick(keyCode);
		if (!isMouseButton(keyCode) || mc == null) {
			return;
		}
		InputUtil.Key key = InputUtil.Type.MOUSE.createFromCode(keyCode);
		KeyBinding.setKeyPressed(key, true);
		KeyBinding.onKeyPressed(key);
		mc.execute(() -> KeyBinding.setKeyPressed(key, false));
		runningVanillaClickAttack = true;
		try {
			Access.attack(mc);
		} finally {
			runningVanillaClickAttack = false;
		}
	}

	public static boolean isRunningVanillaClickAttack() {
		return runningVanillaClickAttack;
	}

	/**
	 * Asks for the game's own attack to be swallowed for {@code millis}, because the caller is about
	 * to perform the hit itself.
	 *
	 * <p><b>This arms {@link PulseGuard}, the one window the client actually reads.</b> It used to
	 * keep a private {@code suppressVanillaAttackUntil} field that <i>nothing</i> consulted - not the
	 * mixin, not any module - so a Spark OS Click Sim click did two things at once: it injected a real
	 * OS click, whose press the game turned into its own {@code doAttack} on the crosshair target, and
	 * then it attacked the target itself. Two hits, one swing ("os click sim me double hit karra hai").
	 * {@code LarchMixin.onAttack} already cancels the vanilla attack while PulseGuard's
	 * window is open - that is the mechanism every pulse emitter uses - so this call site only had to
	 * stop talking to itself.
	 *
	 * <p>Arming is opt-in on purpose: an emitter that <i>wants</i> the game's own swing (a plain auto
	 * clicker) must not call this, or its own hit would be the one that disappears.
	 */
	public static void suppressNextVanillaAttack(long millis) {
		PulseGuard.arm(millis);
	}

	/** True while a {@link #suppressNextVanillaAttack(long)} window is still open. */
	public static boolean shouldSuppressVanillaAttack() {
		return PulseGuard.shouldSuppressVanillaAction();
	}

	public static void emitClick(int holdTime) {
		emitClick(GLFW.GLFW_MOUSE_BUTTON_LEFT, holdTime);
	}

	public static void emitClick() {
		emitClick(35);
	}

    /** A pair is a press and a release; the OS will not register a click shorter than this. */
    private static final long MIN_HOLD_MILLIS = 35L;
    /** The gap between the two halves of a pair when the player already holds the button. */
    private static final long EDGE_GAP_MILLIS = 8L;
    /**
     * How long a suppression window outlives its own pair.
     *
     * <p>The injected press is turned into a vanilla attack by the game's <i>next</i> input pass, so
     * the window has to survive the release and that pass. Only ever applied when the caller already
     * armed one - see {@link #emitClick(int, int)}.
     */
    private static final long PAIR_TAIL_MILLIS = 40L;
    /** One queue per button, so a click on one button never blocks a click on another. */
    private static final Map<Integer, ClickPulseQueue> clickQueues = new ConcurrentHashMap<>();

    /**
     * Offers one pulse of {@code keyCode} to the lane every OS emitter shares.
     *
     * <p><b>This queue is the only one between any module and the OS.</b> Triggerbot, the crystal
     * macros, Auto Mace and every right-click macro used to each own a private queue and a private
     * worker, so two emitters firing inside the same ~35 ms window (every crystal fight: AutoCrystal
     * hitting while Triggerbot hits) put two pairs on the wire as {@code DOWN, DOWN, up, up} - and
     * Windows delivers no second DOWN while the button is already down, so the pairs collapse into
     * one click. Both modules landed their in-game hits; one of the two OS clicks simply never
     * happened ("os level click sim kabhi kabhi nahi karti"). One lane per button makes a second
     * pair wait behind the first instead of interleaving with it.
     *
     * @return {@code false} when the backlog is full; the caller keeps its own fallback
     */
    public static boolean requestPulse(int keyCode) {
        return clickQueues.computeIfAbsent(keyCode, ignored -> new ClickPulseQueue()).request();
    }

    /**
     * Runs one accepted pair on the shared worker, holding the lane for exactly its duration.
     *
     * <p>Must only be called after {@link #requestPulse(int)} answered {@code true}: the slot taken
     * here is the one that request reserved.
     */
    public static void submitPulse(int keyCode, Runnable pair) {
        clickExecutor.execute(() -> {
            ClickPulseQueue queue = clickQueues.computeIfAbsent(keyCode, ignored -> new ClickPulseQueue());
            if (!queue.take()) return;
            try {
                pair.run();
            } finally {
                queue.finish();
            }
        });
    }

    /**
     * Runs one pair on the shared worker without taking a queue slot.
     *
     * <p>For a caller that has no fallback to hand its click to and therefore must not be refused
     * (this class's own full-backlog path, and the right-click bridges, whose pulses are gated by
     * their own per-module latch instead of by the queue). It still walks the same single worker,
     * so it is serialized with every other pair - that is the property that matters.
     */
    public static void submitPulseNow(Runnable pair) {
        clickExecutor.execute(pair);
    }

    /**
     * Emits one OS-visible click pulse.
     *
     * <p>Three things here are deliberate, and each one used to be the reason a click vanished:
     *
     * <ul>
     *   <li><b>The physical state is sampled now, not in the worker.</b> A pulse that ran a moment
     *       ago has already pressed the button, so asking inside the worker whether the player
     *       holds it answered "yes" for our own click and dropped the next one.</li>
     *   <li><b>A request is never discarded.</b> A click that arrives while a pair is being emitted
     *       is queued ({@link ClickPulseQueue}) and goes out as its own pair, instead of the worker
     *       noticing it is busy and returning - which is how the OS ended up seeing fewer clicks
     *       than the client performed ("OS Click Sim not working every time"). If the backlog is
     *       full the pair is emitted <b>here and now</b> rather than queued, because this method has
     *       no in-game fallback to hand the click to.</li>
     *   <li><b>A held button still produces a click, and is still held afterwards.</b> The pair
     *       becomes release-then-press, which is the only way the OS can see an edge while the
     *       player's finger is already down - and it must <b>end</b> pressed, or the release it
     *       emitted leaves Windows and GLFW reporting the button up while the finger is on it. That
     *       is not a cosmetic detail: {@code KeyBinding.isPressed}, the game's own use/attack keys
     *       and every module that reads its own held state answer from that state, so a pulse that
     *       ends released does not just lose its own click - it makes the module that emitted it
     *       read itself as switched off. A button the player let go of mid-pair is always released,
     *       so a synthetic press can never end up stuck down.</li>
     * </ul>
     *
     * <p><b>The button is ours for the pair, and not one millisecond longer.</b> A pair brackets
     * itself with {@code InputState.setPressed}: while it runs, {@code InputState.isPressed} reports
     * the button down, which is what stops the vanilla press from being read as a second attack, and
     * the release clears that state again. A claim that lives <i>past</i> the pair cannot help - the
     * state is already clear by then - and it does very visible harm, because
     * {@code InputState.isPressed} is not a private flag of this class: {@code InkMixin.isPressed}
     * answers the game with it, {@code LarchMixin} cancels vanilla attacks and block
     * breaking while it is true, {@code KeyUtils.isActivationHeld} reads it, and a module's own
     * "pause while the player is attacking" guard reads it too. A 140 ms tail refreshed by every
     * click therefore held the button down <i>continuously</i> at any real CPS and froze everything
     * that answers to left click - the player's own attacks, block breaking, and the clicking
     * module's own guard, which saw our click as the player's finger and paused itself. Never
     * extend the press here: emit the pair and let the bracket close.
     */
    public static void emitClick(int keyCode, int holdTime) {
        lastClickTime = System.currentTimeMillis();
        // A caller that asked for vanilla suppression keeps it open for the whole pair: the press
        // this is about to inject is processed a frame or two later, and a window that lapsed in
        // between would let the game run the vanilla attack the caller suppressed on purpose.
        if (shouldSuppressVanillaAttack()) {
            suppressNextVanillaAttack(Math.max(MIN_HOLD_MILLIS, holdTime) + PAIR_TAIL_MILLIS);
        }
        boolean held = physicallyHeld(keyCode);
        if (!requestPulse(keyCode)) {
            // The backlog is full, so no queued pair is coming for this request - and unlike the
            // emitter that owns an in-game fallback, this one has nothing else to fall back to.
            // Emitting it straight away is the only way it stays a click instead of a promise.
            submitPulseNow(() -> emitPair(keyCode, holdTime, held));
            return;
        }
        submitPulse(keyCode, () -> emitPair(keyCode, holdTime, held));
    }

    /** One press/release pair, on the most visible route this machine has. */
    private static void emitPair(int keyCode, int holdTime, boolean held) {
        int hold = (int) Math.max(holdTime, MIN_HOLD_MILLIS);
        int mask = buttonMask(keyCode);
        boolean windows = InputApi.isAvailable() && InputApi.supportsButton(keyCode);
        boolean robot = !windows && getInputDevice() != null && mask != 0;
        try {
            InputState.setPressed(keyCode, true);
            if (held) {
                releaseEdge(keyCode, mask, windows, robot);
                sleepQuietly(EDGE_GAP_MILLIS);
            }
            pressEdge(keyCode, mask, windows, robot);
            sleepQuietly(hold);
            if (!shouldLeavePressed(held, physicallyHeld(keyCode))) {
                releaseEdge(keyCode, mask, windows, robot);
            }
        } catch (Throwable ignored) {
        } finally {
            // A failed SendInput call can leave the OS state down even though the in-game
            // synthetic claim was already cleared. Retry the close for client-owned clicks;
            // this is deliberately skipped when the player's finger owned the button.
            if (!held && isMouseButton(keyCode)) {
                releaseEdge(keyCode, mask, windows, robot);
            }
            InputState.setPressed(keyCode, false);
        }
    }

    /**
     * Whether a finished pair may leave the button down.
     *
     * <p>True only for a button the player was already holding when the pulse started and is
     * <b>still</b> holding when it ends: the pair then added its press to a finger that is still on
     * the button, and releasing it would hand the OS a state that belongs to nobody. A button the
     * player let go of while the pair was in flight is always released, so a synthetic press can
     * never leave a button stuck down.
     *
     * <p>Pure, so the rule is pinned by {@code SimulatedClickClaimTest} without a mouse.
     */
    static boolean shouldLeavePressed(boolean heldAtRequest, boolean stillHeld) {
        return heldAtRequest && stillHeld;
    }

    private static void pressEdge(int keyCode, int mask, boolean windows, boolean robot) {
        try {
            if (windows) {
                // Announced before the edge leaves, through the OS-aware overload: a SendInput
                // press GLFW already reports fires no callback, and the ghost expectation that
                // would leave behind eats the player's next real press of this button.
                SyntheticInput.expectOsEdge(keyCode, GLFW.GLFW_PRESS);
                InputApi.mouseDown(keyCode);
            } else if (robot) {
                SyntheticInput.expectOsEdge(keyCode, GLFW.GLFW_PRESS);
                getInputDevice().mousePress(mask);
            } else {
                pressButton(keyCode); // announces its own edge
            }
        } catch (Throwable ignored) {
        }
    }

    private static void releaseEdge(int keyCode, int mask, boolean windows, boolean robot) {
        try {
            if (windows) {
                SyntheticInput.expectOsEdge(keyCode, GLFW.GLFW_RELEASE);
                if (InputApi.mouseUp(keyCode)) return;
                // JNA can be present while SendInput rejects a particular call. Fall through to
                // Robot instead of treating the failed call as a successful release.
                robot = false;
            }
            Robot fallback = getInputDevice();
            if (fallback != null && mask != 0) {
                SyntheticInput.expectOsEdge(keyCode, GLFW.GLFW_RELEASE);
                fallback.mouseRelease(mask);
            } else {
                releaseButton(keyCode); // announces its own edge
            }
        } catch (Throwable ignored) {
        }
    }

    private static void sleepQuietly(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
    }

	public static void keyClick(int keyCode, int millis) {
		lastKeyTime = System.currentTimeMillis();
		int mask = keyMask(keyCode);
		if (InputApi.isAvailable()) {
			clickExecutor.execute(() -> {
				if (physicallyHeld(keyCode)) return;
				try {
					// Only keys SendInput can actually send: an expectation with no edge behind
					// it would linger and eat the player's next real press of this key.
					boolean sendable = keyCode >= 32 && keyCode <= 126;
					if (sendable) SyntheticInput.expectOsEdge(keyCode, GLFW.GLFW_PRESS);
					InputApi.keyDown(keyCode);
					Thread.sleep(Math.max(millis, 35));
					if (sendable) SyntheticInput.expectOsEdge(keyCode, GLFW.GLFW_RELEASE);
					InputApi.keyUp(keyCode);
				} catch (InterruptedException ignored) {
				}
			});
			return;
		}
		if (getInputDevice() != null && mask != 0) {
			clickExecutor.execute(() -> {
				if (physicallyHeld(keyCode)) return;
				try {
					SyntheticInput.expectOsEdge(keyCode, GLFW.GLFW_PRESS);
					inputDevice.keyPress(mask);
					Thread.sleep(Math.max(millis, 35));
					SyntheticInput.expectOsEdge(keyCode, GLFW.GLFW_RELEASE);
					inputDevice.keyRelease(mask);
				} catch (Throwable ignored) {
				}
			});
			return;
		}
		InputUtil.Key key = InputUtil.Type.KEYSYM.createFromCode(keyCode);
		MinecraftClient mc = MinecraftClient.getInstance();
		KeyBinding.setKeyPressed(key, true);
		KeyBinding.onKeyPressed(key);
		mc.execute(() -> KeyBinding.setKeyPressed(key, false));
	}

	public static long getLastKeyTime() {
		return lastKeyTime;
	}

	public static void mouseMove(double deltaX, double deltaY) {
		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc == null || mc.getWindow() == null) return;
		double clampedX = clamp(deltaX, -40.0D, 40.0D);
		double clampedY = clamp(deltaY, -40.0D, 40.0D);
		if (Math.abs(clampedX) < 0.25D && Math.abs(clampedY) < 0.25D) return;

		if (InputApi.isAvailable()) {
			int[] pos = InputApi.queryPointer();
			if (pos != null) {
				InputApi.mouseMove(
						(int) Math.round(pos[0] + clampedX),
						(int) Math.round(pos[1] + clampedY)
				);
			}
		} else if (getInputDevice() != null) {
			try {
				Point location = MouseInfo.getPointerInfo().getLocation();
				inputDevice.mouseMove(
						(int) Math.round(location.x + clampedX),
						(int) Math.round(location.y + clampedY)
				);
			} catch (RuntimeException ignored) {
			}
		}
		EventDispatcher.fire(new MouseMoveListener.MouseMoveEvent(mc.getWindow().getHandle(), clampedX, clampedY));
	}

	private static boolean isMouseButton(int keyCode) {
		return keyCode >= GLFW.GLFW_MOUSE_BUTTON_1 && keyCode <= GLFW.GLFW_MOUSE_BUTTON_LAST;
	}

	/**
	 * The player's own finger, never the client's own injection.
	 *
	 * <p>This used to read GLFW directly - and GLFW cannot tell {@code SendInput}/{@code Robot}
	 * edges from a finger, so the press this very pair injected came back as "the player holds it",
	 * which made {@link #shouldLeavePressed(boolean, boolean)} conclude the button should stay down
	 * after the player had already let go.
	 */
	private static boolean physicallyHeld(int keyCode) {
		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc == null || mc.getWindow() == null) return false;
		// The attribution table is deliberately conservative, but it can outlive a GLFW
		// release when the window loses focus or a launcher batches callbacks. Never let that
		// stale table keep a synthetic left-click alive: the current physical GLFW state is the
		// final authority for whether the user's finger is actually down.
		if (isMouseButton(keyCode)) {
			long handle = mc.getWindow().getHandle();
			if (GLFW.glfwGetWindowAttrib(handle, GLFW.GLFW_FOCUSED) != GLFW.GLFW_TRUE) return false;
			if (GLFW.glfwGetMouseButton(handle, keyCode) != GLFW.GLFW_PRESS) return false;
		}
		return SyntheticInput.isPlayerDown(keyCode);
	}

    /**
     * The AWT mask for a button, or 0 when AWT has none.
     *
     * <p>AWT knows only the three main buttons, so a side button gets 0 here - and 0 is exactly why
     * the emitter has to fall through to the OS path ({@code InputApi}) instead of quietly doing
     * nothing with a mask it cannot press.
     */
    private static int buttonMask(int keyCode) {
		return switch (keyCode) {
			case GLFW.GLFW_MOUSE_BUTTON_LEFT -> InputEvent.BUTTON1_DOWN_MASK;
			case GLFW.GLFW_MOUSE_BUTTON_RIGHT -> InputEvent.BUTTON3_DOWN_MASK;
			case GLFW.GLFW_MOUSE_BUTTON_MIDDLE -> InputEvent.BUTTON2_DOWN_MASK;
			default -> 0;
		};
	}

	private static int keyMask(int keyCode) {
		return switch (keyCode) {
			case GLFW.GLFW_KEY_LEFT_SHIFT, GLFW.GLFW_KEY_RIGHT_SHIFT -> KeyEvent.VK_SHIFT;
			case GLFW.GLFW_KEY_LEFT_CONTROL, GLFW.GLFW_KEY_RIGHT_CONTROL -> KeyEvent.VK_CONTROL;
			case GLFW.GLFW_KEY_LEFT_ALT, GLFW.GLFW_KEY_RIGHT_ALT -> KeyEvent.VK_ALT;
			default -> keyCode >= 32 && keyCode <= 126 ? keyCode : 0;
		};
	}

	private static double clamp(double value, double min, double max) {
		return Math.max(min, Math.min(max, value));
	}
}
