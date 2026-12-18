package com.lambyvals.lumenpulse.emit;

import dev.renderbridge.util.DelayLane;
import dev.renderbridge.util.NativeMouse;
import dev.renderbridge.util.SyntheticInput;
import org.lwjgl.glfw.GLFW;

import java.awt.Robot;
import java.awt.event.InputEvent;

/**
 * Emits OS-visible mouse edges on the client's shared click lane so rendering never stalls.
 *
 * <p>A pulse is a <b>pair</b> of edges, and the worker that emits one used to answer "I am busy"
 * to the next request - that answer was a dropped click, and it is the "OS Click Sim not working
 * every time" report: the client clicked, the OS never saw it. Requests now go through the lane
 * {@link NativeMouse} owns, which gives each accepted request its own pair from a small backlog.
 *
 * <p><b>That lane is shared with every other OS emitter on purpose</b> (Triggerbot's
 * {@code NativeMouse.emitClick}, the right-click bridges). This class used to run its pairs on a
 * private worker beside them, so two emitters firing inside the same ~35 ms window - AutoCrystal
 * hitting while Triggerbot hits, in every real crystal fight - put two pairs on the wire as
 * {@code DOWN, DOWN, up, up}: Windows delivers no second DOWN while the button is already down, so
 * the pairs collapsed into a single click. Both modules landed their in-game hits and one of the
 * two OS clicks never happened ("os level click sim kabhi kabhi nahi karti"). One lane per button
 * makes the second pair wait its turn instead of interleaving.
 *
 * <p><b>The lane's answer is what the caller acts on.</b> {@code emit} returns {@code true} only
 * when this request really does own a pair, and {@code false} when the backlog is full - and a
 * {@code false} makes {@code PulseEmitter} emit the click in-game instead, so the logical attack
 * always produces a click somewhere. Returning success for a request that was quietly merged into
 * another pair is exactly how both halves died at once: the OS never saw an edge and the in-game
 * fallback was skipped because the emitter had been told the click was handled.
 */
final class NativePulseBridge {
    private static final long UNHELD_RELEASE_WATCHDOG_MS = 80L;
    private final DelayLane watchdog = new DelayLane("input-pulse-watchdog");
    private final UnheldGuard unheldPulses = new UnheldGuard();

    private Robot robot;
    private boolean robotAttempted;
    private volatile boolean heldPulseInProgress;
    /**
     * Set the first time SendInput refuses an edge, which means the OS route is unusable on this
     * machine. It is sticky on purpose: an emitter that kept choosing a route it cannot use would
     * keep promising clicks it never delivers.
     */
    private volatile boolean windowsEmitFailed;
    private volatile boolean windowsFailureReported;

    boolean emit(boolean physicallyHeld) {
        PulseEmitPlan plan = PulseEmitPlan.forPhysicalState(physicallyHeld);
        Robot fallback = device();
        EmitRoute.Route route = EmitRoute.choose(
            physicallyHeld,
            !windowsEmitFailed && NativeInputApi.isAvailable(),
            fallback != null
        );
        if (route == EmitRoute.Route.INTERNAL) {
            return false;
        }

        // Asked before anything is queued, so the answer is true only when a pair really is coming
        // for this request. A "no" is the caller's cue to click in-game instead of losing the click.
        if (!NativeMouse.requestPulse(GLFW.GLFW_MOUSE_BUTTON_LEFT)) {
            return false;
        }
        UnheldGuard.Ticket unheldTicket = physicallyHeld ? null : unheldPulses.queue();
        NativeMouse.submitPulse(GLFW.GLFW_MOUSE_BUTTON_LEFT, () -> {
            try {
                // A generation mismatch means a reset cancelled us while we waited, which is the one
                // case a request is meant to disappear.
                if (!physicallyHeld && !unheldPulses.begin(unheldTicket)) {
                    return;
                }
                if (physicallyHeld) {
                    heldPulseInProgress = true;
                } else {
                    watchdog.after(
                        UNHELD_RELEASE_WATCHDOG_MS,
                        () -> watchdogRelease(unheldTicket)
                    );
                }
                if (route == EmitRoute.Route.WINDOWS) {
                    emitWindows(plan);
                } else {
                    emitRobot(fallback, plan);
                }
            } finally {
                // The pair owns the button for its own duration, and this is where that ends.
                if (physicallyHeld) {
                    heldPulseInProgress = false;
                } else if (releaseLeftButton()) {
                    unheldPulses.finish(unheldTicket);
                }
                // The lane slot itself is finished by the shared worker in a finally of its own,
                // so no throw here can latch it - every later click keeps flowing.
            }
        });
        return true;
    }

    boolean isHeldPulseInProgress() {
        return heldPulseInProgress;
    }

    void resetUnheldPulse() {
        if (unheldPulses.reset()) {
            releaseLeftButton();
        }
    }

    void forceReleaseUnheldPulse() {
        releaseLeftButton();
        unheldPulses.reset();
    }

    private void watchdogRelease(UnheldGuard.Ticket ticket) {
        // On the shared lane: this single release must never land inside another pulse's pair
        // and cut it in half (a half pair is a ghost expectation that later eats a real edge).
        NativeMouse.submitPulseNow(() -> {
            if (unheldPulses.requiresRelease(ticket)) {
                if (releaseLeftButton()) {
                    unheldPulses.finish(ticket);
                }
            }
        });
    }

    private boolean releaseLeftButton() {
        boolean released = false;
        if (!windowsEmitFailed && NativeInputApi.isAvailable()) {
            released = NativeInputApi.emit(PulseEmitPlan.Edge.RELEASE);
        }
        // Only when the Windows release did not happen: emitting the same edge twice leaves the
        // second one with no GLFW state change behind it, and an expectation that never sees its
        // callback sits in the queue and can eat the player's next real release for up to 250 ms.
        if (!released) {
            Robot fallback = device();
            if (fallback != null) {
                try {
                    SyntheticInput.expectOsEdge(GLFW.GLFW_MOUSE_BUTTON_LEFT, GLFW.GLFW_RELEASE);
                    fallback.mouseRelease(InputEvent.BUTTON1_DOWN_MASK);
                    released = true;
                } catch (RuntimeException ignored) {
                    // The Windows release above remains the primary recovery path.
                }
            }
        }
        return released;
    }

    private synchronized Robot device() {
        if (!robotAttempted) {
            robotAttempted = true;
            try {
                robot = new Robot();
                robot.setAutoDelay(0);
            } catch (Throwable ignored) {
                robot = null;
            }
        }
        return robot;
    }

    private void emitWindows(PulseEmitPlan plan) {
        try {
            for (int index = 0; index < plan.edges().size(); index++) {
                if (!NativeInputApi.emit(plan.edges().get(index))) {
                    // The Windows route is dead on this machine - SendInput refused the event. It
                    // used to fail here in complete silence, which looks exactly like "OS Click Sim
                    // does nothing at all": no exception, no log, and the caller had already been
                    // told the click was handled. Say it once, and stop choosing this route so the
                    // next click goes to the in-game path instead of vanishing.
                    reportWindowsFailure();
                    Robot fallback = device();
                    if (fallback != null) {
                        // Finish from the edge that failed, never from the start: replaying the
                        // whole plan would repeat edge 0, and for a held pulse (release-then-press)
                        // that leaves the button in the opposite state to the player's finger.
                        emitRobotFrom(fallback, plan, index);
                    }
                    return;
                }
                waitBetweenEdges(plan, index);
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
        }
    }

    /**
     * Reports the dead OS route once, on stdout next to the loader's own probes.
     *
     * <p>Deliberately a one-shot: this runs on the pulse worker, and a message per click would
     * drown the log it exists to make readable.
     */
    private void reportWindowsFailure() {
        windowsEmitFailed = true;
        if (windowsFailureReported) {
            return;
        }
        windowsFailureReported = true;
        System.out.println("OS click emit failed (SendInput refused); "
            + "clicks fall back to the in-game path");
    }

    private void emitRobot(Robot device, PulseEmitPlan plan) {
        emitRobotFrom(device, plan, 0);
    }

    private void emitRobotFrom(Robot device, PulseEmitPlan plan, int fromIndex) {
        try {
            for (int index = fromIndex; index < plan.edges().size(); index++) {
                if (plan.edges().get(index) == PulseEmitPlan.Edge.PRESS) {
                    SyntheticInput.expectOsEdge(GLFW.GLFW_MOUSE_BUTTON_LEFT, GLFW.GLFW_PRESS);
                    device.mousePress(InputEvent.BUTTON1_DOWN_MASK);
                } else {
                    SyntheticInput.expectOsEdge(GLFW.GLFW_MOUSE_BUTTON_LEFT, GLFW.GLFW_RELEASE);
                    device.mouseRelease(InputEvent.BUTTON1_DOWN_MASK);
                }
                waitBetweenEdges(plan, index);
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
        } catch (RuntimeException ignored) {
            // The internal callback fallback remains available on the next pulse.
        }
    }

    private void waitBetweenEdges(PulseEmitPlan plan, int index) throws InterruptedException {
        if (index + 1 < plan.edges().size()) {
            Thread.sleep(plan.edgeGapMillis());
        }
    }
}

