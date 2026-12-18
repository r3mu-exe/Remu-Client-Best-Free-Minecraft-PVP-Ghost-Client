package dev.renderbridge.compat;

public final class GaitCompat {
    public static boolean gaitDrag;
    public static boolean gaitWeb;
    public static boolean gaitSand;
    public static boolean gaitBerry;
    /** No Jump Delay — LivingEntity.jump() tail inject clears the vanilla jump cooldown. */
    public static boolean gaitJump;

    private GaitCompat() {}
}
