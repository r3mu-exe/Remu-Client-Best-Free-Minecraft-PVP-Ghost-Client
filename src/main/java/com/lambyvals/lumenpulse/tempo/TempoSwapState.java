package com.lambyvals.lumenpulse.tempo;

/** Remembers exactly one pre-swap hotbar slot until restoration consumes it. */
public final class TempoSwapState {
    private int originalSlot = -1;

    public void remember(int selectedSlot) {
        if (originalSlot == -1) {
            originalSlot = selectedSlot;
        }
    }

    public int takeRestoreSlot() {
        int slot = originalSlot;
        originalSlot = -1;
        return slot;
    }
}

