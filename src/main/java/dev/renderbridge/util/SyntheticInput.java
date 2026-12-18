package dev.renderbridge.util;

import net.minecraft.client.MinecraftClient;
import org.lwjgl.glfw.GLFW;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedDeque;
import java.util.function.IntPredicate;
import java.util.function.LongSupplier;

/**
 * Answers "is the player's own finger on this button?" while the client itself emits real OS input.
 *
 * <p>{@code SendInput} clicks and {@code Robot} presses are, at the window level, indistinguishable
 * from the player's: they arrive as ordinary GLFW callbacks and flip {@code glfwGetMouseButton}.
 * So a hold-gate that reads GLFW directly (or the raw device state) cannot tell its own synthetic
 * click from the finger — and a pulse that releases-then-re-presses while the player lets go ends
 * with the OS button stuck <b>down</b>, which reads as a held button forever ("right click nahi
 * bhi dabare tab bhi anchor macro work karra hai").
 *
 * <p>The way out is attribution by <b>expectation</b>: every injection site calls
 * {@link #expect(int, int)} <em>before</em> sending its edge, and the event is then matched against
 * the pending queue when it comes back through {@link #onButtonEvent(int, int)}. A matched event is
 * ours and changes nothing; an unmatched event is the player's and updates the tracked state.
 * Ordering is preserved by the OS input stream (our edge is queued before the player's later
 * release), and matching is per-action, so a batch of events in any interleaving lands on the right
 * answer: two RELEASEs where one was expected consume the expectation and attribute the second to
 * the player.
 *
 * <p>Expectations expire ({@link #EXPECT_WINDOW_MILLIS}) so a callback that never arrives — the
 * window lost focus and {@code LarkMixin} skipped the fire — cannot swallow a later real press.
 */
public final class SyntheticInput {
	/** An injected edge we are still waiting to see come back through the event stream. */
	private record Expectation(int action, long atMillis) {
	}

	/** How long an unmatched injected edge stays eligible for its callback. */
	static final long EXPECT_WINDOW_MILLIS = 250L;

	/** Injected edges not yet observed as events, per button/key code. */
	private static final Map<Integer, ConcurrentLinkedDeque<Expectation>> pending = new ConcurrentHashMap<>();
	/** The player's own state, per code: set only by events no expectation claimed. */
	private static final Map<Integer, Boolean> playerDown = new ConcurrentHashMap<>();

	/** Swappable so tests can age expectations out without sleeping. */
	static LongSupplier clock = System::currentTimeMillis;
	/** GLFW's own answer, swappable so a test can hold a button down without a window. */
	static IntPredicate glfwDown = SyntheticInput::readGlfw;

	private SyntheticInput() {
	}

	/**
	 * Announces an edge the client is about to inject for {@code keyCode}.
	 *
	 * <p>For edges delivered <b>directly</b> to the game's own handler (a call into
	 * {@code Mouse.onMouseButton}, a directly fired {@code ButtonEvent}): the callback is the
	 * injection itself and always arrives, so the expectation is unconditional. The first call
	 * for a button also snapshots GLFW as the baseline: at that moment no synthetic edge exists
	 * yet, so it is the player's state.
	 */
	public static void expect(int keyCode, int action) {
		playerDown.computeIfAbsent(keyCode, code -> glfwDown.test(code));
		queueFor(keyCode).addLast(new Expectation(action, clock.getAsLong()));
	}

	/**
	 * Announces an edge headed for the <b>OS</b> ({@code SendInput}, {@code Robot}).
	 *
	 * <p>GLFW only fires a callback when the state actually <i>changes</i>, so an edge the window
	 * already reports is a no-op: nothing will ever come back to claim the expectation. That ghost
	 * then sits in the queue for {@link #EXPECT_WINDOW_MILLIS} and eats the player's next real edge
	 * of the same action — a swallowed press keeps the hold-gate closed for the whole hold, which
	 * is the "anchor macro kabhi kabhi nahi hora" race. So the expectation is only queued when the
	 * edge is about to flip GLFW.
	 *
	 * <p>Never use this for a direct-callback edge: those fire regardless of GLFW's state, and
	 * skipping the queue there would attribute the injection to the player instead.
	 */
	public static void expectOsEdge(int keyCode, int action) {
		playerDown.computeIfAbsent(keyCode, code -> glfwDown.test(code));
		if (glfwDown.test(keyCode) == (action == GLFW.GLFW_PRESS)) return;
		queueFor(keyCode).addLast(new Expectation(action, clock.getAsLong()));
	}

	/**
	 * Feeds one input event (GLFW callback or a directly fired {@code ButtonEvent}) through the
	 * attribution: claimed when a fresh expectation matches this button and action, otherwise it is
	 * the player's and becomes the tracked state.
	 *
	 * <p>{@link GLFW#GLFW_REPEAT} changes nothing — it only says a key that is already down was
	 * held long enough to auto-repeat.
	 */
	public static void onButtonEvent(int keyCode, int action) {
		if (action == GLFW.GLFW_REPEAT) return;

		ConcurrentLinkedDeque<Expectation> queue = pending.get(keyCode);
		if (queue != null) {
			// Scan for a fresh expectation with this action: the window may batch several
			// callbacks into one poll, and the player's edge can sit between ours in that
			// batch, so head-only matching would mis-attribute one of them.
			for (Expectation expectation : queue) {
				if (expectation.action() == action
						&& clock.getAsLong() - expectation.atMillis() <= EXPECT_WINDOW_MILLIS) {
					queue.remove(expectation);
					return; // our own edge: the player's state does not move
				}
			}
		}
		playerDown.put(keyCode, action == GLFW.GLFW_PRESS);
	}

	/**
	 * The player's own finger on {@code keyCode}, never a synthetic press.
	 *
	 * <p>Before any event or expectation has been seen for this code there is nothing tracked yet,
	 * and GLFW is still honest — no injection has happened — so it is the right fallback.
	 */
	public static boolean isPlayerDown(int keyCode) {
		Boolean tracked = playerDown.get(keyCode);
		if (tracked != null) return tracked;
		return glfwDown.test(keyCode);
	}

	/** Test seam: clears every tracked button and pending expectation. */
	static void reset() {
		pending.clear();
		playerDown.clear();
		clock = System::currentTimeMillis;
		glfwDown = SyntheticInput::readGlfw;
	}

	/** GLFW's own cached state, or false where there is no window to ask. */
	private static boolean readGlfw(int keyCode) {
		// The vanilla singleton only, never a core class: this class ships in the LOADER jar
		// (LarkMixin feeds it before core is even loaded), and a reference to the engine's own
		// field would be a loader -> core dependency, which does not resolve at runtime.
		MinecraftClient client = MinecraftClient.getInstance();
		if (client == null || client.getWindow() == null) return false;
		long handle = client.getWindow().getHandle();
		if (keyCode >= GLFW.GLFW_MOUSE_BUTTON_1 && keyCode <= GLFW.GLFW_MOUSE_BUTTON_LAST)
			return GLFW.glfwGetMouseButton(handle, keyCode) == GLFW.GLFW_PRESS;
		if (keyCode == GLFW.GLFW_KEY_UNKNOWN) return false;
		return GLFW.glfwGetKey(handle, keyCode) == GLFW.GLFW_PRESS;
	}

	private static ConcurrentLinkedDeque<Expectation> queueFor(int keyCode) {
		return pending.computeIfAbsent(keyCode, code -> new ConcurrentLinkedDeque<>());
	}
}
