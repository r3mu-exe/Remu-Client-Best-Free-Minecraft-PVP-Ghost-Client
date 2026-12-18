package dev.renderbridge.compat;

import net.minecraft.entity.player.PlayerEntity;


public final class PaleCompat {
    private static boolean paleHold;

    private PaleCompat() {}

    public static boolean paleHeld() {
        return paleHold;
    }

    public static void setPaleHold(boolean val) {
        paleHold = val;
    }

    public static void paleLock(PlayerEntity target) {
        CompatFacade.lockTarget(target);
    }
}
