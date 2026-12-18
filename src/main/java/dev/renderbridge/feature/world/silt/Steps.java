package dev.renderbridge.feature.world.silt;

import java.util.ArrayList;
import java.util.List;

/**
 * A list of steps run one after another, spread over a fixed time budget.
 *
 * <p>Steps that finish immediately are chained inside the same tick, so a run of instant work (a
 * hotbar select, a block the client predicts) costs no ticks at all. Only steps that really have to
 * wait for the server hold the queue up.
 *
 * <p>The budget is how long the <em>whole</em> run should last, not a pause between steps: step
 * {@code k} of {@code n} may not start before its slice, {@code (budget - finalStepTicks) * k /
 * (n - 1)}, so the waits are shared out evenly and the last step — the one that needs ticks of its
 * own, like a shot — starts early enough to finish inside the budget. When the slices of two steps
 * fall on the same tick they chain immediately, which is why the shortest delays still run instantly.
 */
public final class Steps {
    /** How many instantly finished steps may be chained in one tick. */
    private static final int MAX_STEPS_PER_TICK = 12;

    public enum Status {
        RUNNING,
        DONE,
        FAILED
    }

    public interface Action {
        Status tick();
    }

    private final List<Action> actions = new ArrayList<>();
    private final int budgetTicks;
    private final int finalStepTicks;
    private final int minStepTicks;
    private int index;
    private int ticks;
    private boolean running;
    private Runnable onComplete;

    public Steps() {
        this(0, 0, 0);
    }

    /**
     * @param budgetTicks    how long the whole run should take, in client ticks (0 = as fast as the
     *                       steps allow)
     * @param finalStepTicks how much of that budget the last step needs for itself
     */
    public Steps(int budgetTicks, int finalStepTicks) {
        this(budgetTicks, finalStepTicks, 0);
    }

    /**
     * @param minStepTicks ticks each step holds the queue for before the next one may start. One
     *                     tick per step is what makes a run of instant work (a hotbar select, a block
     *                     placement) visibly happen one after another instead of all inside a tick.
     */
    public Steps(int budgetTicks, int finalStepTicks, int minStepTicks) {
        this.budgetTicks = Math.max(0, budgetTicks);
        this.finalStepTicks = Math.max(0, finalStepTicks);
        this.minStepTicks = Math.max(0, minStepTicks);
    }

    public Steps add(Action action) {
        actions.add(action);
        return this;
    }

    public Steps onComplete(Runnable callback) {
        this.onComplete = callback;
        return this;
    }

    public void start() {
        index = 0;
        ticks = 0;
        running = !actions.isEmpty();
    }

    public boolean isRunning() {
        return running;
    }

    public void cancel() {
        running = false;
    }

    public void tick() {
        if (!running) {
            return;
        }
        ticks++;
        for (int step = 0; step < MAX_STEPS_PER_TICK && running; step++) {
            if (index >= actions.size()) {
                finish();
                return;
            }
            // Slots are counted from zero, so a step may start on the tick after its slot; without
            // that the first two slots would both land on tick 1 and their steps would run together.
            if (ticks - 1 < slotFor(index)) {
                return;
            }

            Status status = actions.get(index).tick();
            if (status == Status.RUNNING) {
                return;
            }
            if (status == Status.FAILED) {
                running = false;
                return;
            }

            index++;
            if (index >= actions.size()) {
                finish();
                return;
            }
        }
    }

    /** The tick step {@code step} is allowed to start on. */
    private int slotFor(int step) {
        if (step <= 0) {
            return 0;
        }
        int floor = step * minStepTicks;
        int steps = actions.size();
        if (budgetTicks <= 0 || steps <= 1) {
            return floor;
        }
        int room = budgetTicks - finalStepTicks;
        if (room <= 0) {
            // The budget cannot even hold the last step, so there is nothing to share out.
            return floor;
        }
        // Share the room the budget leaves evenly, rounding so the last step starts exactly at the
        // end of it. Every step is at least one tick apart, which is what makes the pacing readable
        // and every slot change visible, and a longer budget is always a longer run.
        int usable = Math.max(steps - 1, room);
        int spread = (int) Math.round((double) usable * step / (steps - 1));
        return Math.max(floor, spread);
    }

    private void finish() {
        running = false;
        if (onComplete != null) {
            onComplete.run();
        }
    }
}
