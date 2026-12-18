package dev.renderbridge.feature.attack.quell.keyboard;
public final class KeybindingCache {
    public static boolean isPressed(net.minecraft.client.option.KeyBinding key) { return key != null && dev.renderbridge.compat.Access.isActuallyPressed(key); }
}
