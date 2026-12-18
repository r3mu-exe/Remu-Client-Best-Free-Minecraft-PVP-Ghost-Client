package com.lambyvals.lumenpulse.arc;

/** Tracks the spear preparation phases and the slot that must be restored. */
public final class ArcSequence {
    private Phase phase = Phase.IDLE;
    private int originalSlot = -1;

    public boolean begin(int selectedSlot) {
        if (phase != Phase.IDLE) {
            return false;
        }
        originalSlot = selectedSlot;
        phase = Phase.PRIMARY_NEEDS_SYNC;
        return true;
    }

    public boolean primaryNeedsSync() {
        return phase == Phase.PRIMARY_NEEDS_SYNC;
    }

    public void markPrimarySynced() {
        if (phase == Phase.PRIMARY_NEEDS_SYNC) {
            phase = Phase.PRIMARY_READY;
        }
    }

    public boolean primaryReady() {
        return phase == Phase.PRIMARY_READY;
    }

    public void requireFollowup() {
        if (phase == Phase.PRIMARY_READY) {
            phase = Phase.FOLLOWUP_NEEDS_SPEAR;
        }
    }

    public boolean followupNeedsSpear() {
        return phase == Phase.FOLLOWUP_NEEDS_SPEAR;
    }

    public void markFollowupSpearStaged() {
        if (phase == Phase.FOLLOWUP_NEEDS_SPEAR) {
            phase = Phase.FOLLOWUP_NEEDS_SYNC;
        }
    }

    public boolean followupNeedsSync() {
        return phase == Phase.FOLLOWUP_NEEDS_SYNC;
    }

    public void markFollowupSynced() {
        if (phase == Phase.FOLLOWUP_NEEDS_SYNC) {
            phase = Phase.FOLLOWUP_READY;
        }
    }

    public boolean followupReady() {
        return phase == Phase.FOLLOWUP_READY;
    }

    public boolean active() {
        return phase != Phase.IDLE;
    }

    public int finish() {
        return clear();
    }

    public int cancel() {
        return clear();
    }

    private int clear() {
        int slot = originalSlot;
        originalSlot = -1;
        phase = Phase.IDLE;
        return slot;
    }

    private enum Phase {
        IDLE,
        PRIMARY_NEEDS_SYNC,
        PRIMARY_READY,
        FOLLOWUP_NEEDS_SPEAR,
        FOLLOWUP_NEEDS_SYNC,
        FOLLOWUP_READY
    }
}

