package com.lambyvals.lumenflare;

import dev.renderbridge.compat.Access;
import dev.renderbridge.util.DelayLane;
import dev.renderbridge.util.InputApi;
import dev.renderbridge.util.InputState;
import dev.renderbridge.util.NativeMouse;
import dev.renderbridge.util.SyntheticInput;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.Mouse;
import net.minecraft.client.input.MouseInput;
import org.lwjgl.glfw.GLFW;

import java.awt.Robot;
import java.awt.event.InputEvent;

/**
 * Emits one RMB click pulse while keeping control of the vanilla item use it triggers.
 *
 * <p>{@link #pulse(MinecraftClient)} emits a real OS click and claims the action;
 * {@link #pulseForVanillaUse(MinecraftClient)} emits the same click inside the game
 * and leaves the action to vanilla. See both methods for when to use which.
 *
 * <p><b>Every OS edge walks the client's shared click lane</b> ({@link NativeMouse}). Each module
 * owns its own bridge instance and its own {@code pulseActive} latch, so two right-click macros
 * (a crystal place and a firework, say) used to emit their pairs on two private workers at once:
 * {@code DOWN, DOWN, up, up} on the right button, which Windows collapses into a single click -
 * one of the two pulses silently never happened. The shared worker serializes them instead, and
 * the stuck-verify release rides the same lane so it can never cut another pulse's pair in half.
 */
public final class ItemUseBridge {
    private static final long EDGE_GAP_MILLIS = 35L;
    /**
     * How long after a held pulse that ended pressed we re-check that the finger is actually on
     * the button. The player can release inside the gap and their release event can still be in
     * flight when the second edge is decided; this catches that last race and hands the OS button
     * back up instead of leaving the game reading a right button nobody is holding.
     */
    private static final long STUCK_VERIFY_MILLIS = 50L;
    private final DelayLane lane;
    private volatile boolean pulseActive;
    private Robot robot;
    private boolean robotAttempted;

    public ItemUseBridge(String threadName) {
        lane = new DelayLane(threadName);
    }

    public void pulse(MinecraftClient client) {
        pulse(client, true, false);
    }

    /**
     * Emits one click for an action the GAME keeps ownership of, injected straight
     * into Minecraft's own mouse handler.
     *
     * <p>Two properties matter here, and both are deliberate:
     *
     * <ul>
     *   <li><b>The button is not claimed.</b> {@link #pulse(MinecraftClient)} flags the
     *       button as consumed, which makes the game read it as held while cancelling the
     *       vanilla action for it — right for a module that attacks/places through its own
     *       path, fatal for one whose action <em>is</em> the vanilla item use (Fast XP, Fast
     *       Pot): claiming it cancels the throw, so nothing is thrown at all.</li>
     *   <li><b>The click never becomes an OS mouse edge.</b> An OS-level release on a button
     *       the player is holding desyncs the button state Windows and GLFW report: the
     *       trailing re-press then keeps reading "held" after the player let go, so a module
     *       that keys off "is the button still down" can never see the release and would keep
     *       firing forever. Calling Minecraft's mouse handler produces the same click
     *       (keybinding state, queued press, click counters) while leaving Windows/GLFW —
     *       hence the module's own held check — truthful.</li>
     * </ul>
     */
    public void pulseForVanillaUse(MinecraftClient client) {
        pulse(client, false, true);
    }

    private void pulse(MinecraftClient client, boolean claimVanillaAction, boolean gameLevelOnly) {
        if (client == null || client.getWindow() == null || pulseActive) {
            return;
        }

        long window = client.getWindow().getHandle();
        // The attributed finger, never raw GLFW: this pulse's own injected press flips GLFW just
        // like a finger would, so asking GLFW here is asking the client whether the client is
        // holding the button.
        boolean physicallyHeld = SyntheticInput.isPlayerDown(GLFW.GLFW_MOUSE_BUTTON_RIGHT);
        int firstEdge = physicallyHeld ? GLFW.GLFW_RELEASE : GLFW.GLFW_PRESS;
        int secondEdge = physicallyHeld ? GLFW.GLFW_PRESS : GLFW.GLFW_RELEASE;
        pulseActive = true;
        if (claimVanillaAction) {
            InputState.suppress(GLFW.GLFW_MOUSE_BUTTON_RIGHT, 500L);
        }

        if (!gameLevelOnly && hasOsInput()) {
            // On the shared lane: serialized with every other OS emitter, never interleaved.
            NativeMouse.submitPulseNow(() -> emitOsPulse(firstEdge, secondEdge));
            return;
        }

        Mouse mouse = mouse(client);
        SyntheticInput.expect(GLFW.GLFW_MOUSE_BUTTON_RIGHT, firstEdge);
        Access.pressMouse(mouse, window, rightMouseInput(), firstEdge);
        lane.after(
            EDGE_GAP_MILLIS,
            () -> {
                try {
                    client.execute(() -> finishInternalPulse(client, secondEdge, claimVanillaAction));
                } catch (Throwable ignored) {
                    // Client shutting down / task queue gone: never leave the pulse
                    // latched, or the caller would stop clicking for good.
                    pulseActive = false;
                }
            }
        );
    }

    public boolean isPulseActive() {
        return pulseActive;
    }

    private void emitOsPulse(int firstEdge, int secondEdge) {
        try {
            emitOsEdge(firstEdge);
            try {
                Thread.sleep(EDGE_GAP_MILLIS);
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
            } finally {
                emitOsEdge(secondEdge);
            }
        } finally {
            pulseActive = false;
            if (secondEdge == GLFW.GLFW_PRESS) {
                // The pulse ended with the OS button down. If the player let go inside the gap,
                // that press belongs to nobody and the OS would keep reporting "held" - hand the
                // button back up once the events have had time to land.
                scheduleStuckVerify();
            }
        }
    }

    /** Releases the right button after a held pulse if no finger is actually on it. */
    private void scheduleStuckVerify() {
        try {
            lane.after(STUCK_VERIFY_MILLIS, () -> {
                if (pulseActive) return; // another pulse owns the button now
                // On the shared lane, so this single release can never land inside another
                // pulse's pair and cut it in half (that half-pair is a ghost expectation that
                // later eats the player's real release).
                NativeMouse.submitPulseNow(() -> {
                    if (pulseActive) return;
                    if (SyntheticInput.isPlayerDown(GLFW.GLFW_MOUSE_BUTTON_RIGHT)) return;
                    emitOsEdge(GLFW.GLFW_RELEASE);
                });
            });
        } catch (Throwable ignored) {
            // The lane refused the task: the attribution already keeps the gate honest,
            // this is only the OS-side cleanup.
        }
    }

    private void finishInternalPulse(MinecraftClient client, int secondEdge, boolean claimVanillaAction) {
        try {
            if (client.getWindow() == null) {
                return;
            }
            if (claimVanillaAction) {
                InputState.suppress(GLFW.GLFW_MOUSE_BUTTON_RIGHT, 500L);
            }
            SyntheticInput.expect(GLFW.GLFW_MOUSE_BUTTON_RIGHT, secondEdge);
            Access.pressMouse(mouse(client),
                client.getWindow().getHandle(),
                rightMouseInput(),
                secondEdge
            );
        } finally {
            pulseActive = false;
        }
    }

    private boolean hasOsInput() {
        return InputApi.isAvailable() || robot() != null;
    }

    private void emitOsEdge(int action) {
        if (InputApi.isAvailable()) {
            // Announced before the edge goes out — through the OS-aware overload, so an edge
            // GLFW already reports (a no-op that fires no callback) does not leave a ghost
            // expectation behind to eat the player's next real edge.
            SyntheticInput.expectOsEdge(GLFW.GLFW_MOUSE_BUTTON_RIGHT, action);
            if (action == GLFW.GLFW_PRESS) {
                InputApi.mouseDown(GLFW.GLFW_MOUSE_BUTTON_RIGHT);
            } else {
                InputApi.mouseUp(GLFW.GLFW_MOUSE_BUTTON_RIGHT);
            }
            return;
        }

        Robot fallback = robot();
        if (fallback == null) {
            return;
        }
        SyntheticInput.expectOsEdge(GLFW.GLFW_MOUSE_BUTTON_RIGHT, action);
        if (action == GLFW.GLFW_PRESS) {
            fallback.mousePress(InputEvent.BUTTON3_DOWN_MASK);
        } else {
            fallback.mouseRelease(InputEvent.BUTTON3_DOWN_MASK);
        }
    }

    private synchronized Robot robot() {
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

    private Mouse mouse(MinecraftClient client) {
        return Access.mouse(client);
    }

    private MouseInput rightMouseInput() {
        return new MouseInput(GLFW.GLFW_MOUSE_BUTTON_RIGHT, 0);
    }
}
