package dev.renderbridge.feature.misc;

final class HoverShiftPolicy {
    static final int OFFHAND_SWAP_BUTTON = 40;

    private HoverShiftPolicy() {
    }

    static int chooseSwapButton(boolean offhandEmpty, boolean[] hotbarEmpty) {
        if (offhandEmpty) return OFFHAND_SWAP_BUTTON;
        for (int slot = 0; slot < hotbarEmpty.length; slot++) {
            if (hotbarEmpty[slot]) return slot;
        }
        return -1;
    }
}
