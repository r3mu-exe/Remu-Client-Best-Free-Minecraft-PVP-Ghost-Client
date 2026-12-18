package dev.renderbridge.util;

/**
 * Serialises the OS-visible click pulses a module asks for, without ever losing a request.
 *
 * <p>Every simulated click has to become a <b>pair</b> of mouse edges - a press and a release (or a
 * release and a press when the player already holds the button) - and a pair takes time to emit, so
 * the emitter needs somewhere to put a request that arrives while another pair is going out.
 *
 * <p><b>The queue never decides by itself that two clicks are "close enough" to merge.</b> That was
 * the previous policy, and it is what broke click simulation outright: a request that arrived while
 * another was already waiting was folded into it, the pair that came out then covered both, and
 * {@link #take()} answered "nothing for you" to the worker task that had been spun up for the
 * second request. Callers were told the click had been handled (the emitter had already returned
 * success), so they skipped their own in-game fallback too - and the logical attack produced no
 * click at all, neither on the OS nor in the game. That is the "OS Click Sim does not work at all"
 * report.
 *
 * <p>Instead, {@link #request()} <b>answers synchronously</b>: it owns the request when there is room
 * behind the pair in flight, and refuses it (returning {@code false}) when the backlog is full.
 * A caller that is refused keeps its own fallback path, so a click is <b>never</b> silently gone.
 * The only reason to refuse is a flood far faster than a mouse can physically click, and even then
 * the request is counted ({@link #refused()}) rather than forgotten.
 *
 * <p>It is deliberately a plain, synchronised state machine with no threads, timers and no mouse
 * state of its own, so its policy is testable on its own ({@code ClickPulseQueueTest}).
 */
public final class ClickPulseQueue {
    /**
     * How many pulses may wait behind the one being emitted before requests are refused.
     *
     * <p>Small on purpose: the backlog exists to bridge the gap between two clicks that a human
     * really made, not to replay a queue of clicks seconds later. A request beyond this is better
     * served by the caller's own in-game click than by an OS edge arriving long after the fact.
     */
    public static final int CAPACITY = 4;

    private boolean inFlight;
    private int backlog;
    private long requested;
    private long emitted;
    private long refused;

    /**
     * Offers one pulse to the queue.
     *
     * @return {@code true} when this request has its own slot and will be emitted as its own pair;
     *     {@code false} when the backlog is full, and the caller must run its own fallback because
     *     no OS edge is coming for this request
     */
    public synchronized boolean request() {
        requested++;
        if (backlog >= CAPACITY) {
            refused++;
            return false;
        }
        backlog++;
        return true;
    }

    /**
     * Claims the next waiting request for the caller.
     *
     * @return {@code true} when this caller owns a pair to emit; {@code false} when a pair is
     *     already in flight or nothing is waiting
     */
    public synchronized boolean take() {
        if (inFlight || backlog == 0) return false;
        backlog--;
        inFlight = true;
        emitted++;
        return true;
    }

    /**
     * The claimed pair is finished, with its release guaranteed by the caller.
     *
     * <p>Must be reached from a {@code finally} on every path after a successful {@link #take()}: a
     * pair left "in flight" would refuse every later click for the rest of the session.
     */
    public synchronized void finish() {
        inFlight = false;
    }

    /** How many pulses were asked for since the last {@link #reset()}. */
    public synchronized long requested() {
        return requested;
    }

    /** How many press/release pairs were emitted since the last {@link #reset()}. */
    public synchronized long emitted() {
        return emitted;
    }

    /** Requests the queue could not take, because its backlog was already full. */
    public synchronized long refused() {
        return refused;
    }

    /** Requests that are accepted but have not been emitted yet. */
    public synchronized int backlog() {
        return backlog;
    }

    /** True when no pair is in flight and nothing is waiting. */
    public synchronized boolean isIdle() {
        return !inFlight && backlog == 0;
    }

    /**
     * Forgets everything.
     *
     * <p>Called when the owner is torn down or reset. A caller that resets with a pair in flight is
     * responsible for the release itself (the emitters' watchdogs do exactly that), because this
     * class never touches the mouse.
     */
    public synchronized void reset() {
        inFlight = false;
        backlog = 0;
        requested = 0L;
        emitted = 0L;
        refused = 0L;
    }
}
