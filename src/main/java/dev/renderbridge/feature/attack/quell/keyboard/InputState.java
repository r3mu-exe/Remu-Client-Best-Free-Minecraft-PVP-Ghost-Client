package dev.renderbridge.feature.attack.quell.keyboard;

import dev.renderbridge.feature.attack.quell.event.input.AttackKeyEvent;
import dev.renderbridge.feature.attack.quell.event.input.KeybindingEvent;
import dev.renderbridge.feature.attack.quell.event.input.UseKeyEvent;


import net.minecraft.client.MinecraftClient;
import net.minecraft.client.input.MouseInput;
import net.minecraft.client.option.KeyBinding;
import dev.renderbridge.compat.Access;
import net.minecraft.client.util.InputUtil;
import org.lwjgl.glfw.GLFW;

public final class InputState {
    private InputState() {
    }

    
    public static void applyExtraClicks(KeybindingEvent event) {
        if (event.cancelled || event.getClickCountDelta() <= 0
                || MinecraftClient.getInstance().currentScreen != null) {
            return;
        }
        MinecraftClient client = MinecraftClient.getInstance();
        if (event instanceof AttackKeyEvent) {
            replayMouseClicks(client, client.options.attackKey, event.getClickCountDelta());
        } else if (event instanceof UseKeyEvent) {
            replayMouseClicks(client, client.options.useKey, event.getClickCountDelta());
        }
    }

    private static void replayMouseClicks(MinecraftClient client, KeyBinding binding, int count) {
        if (KeybindingCache.isPressed(binding)) {
            return;
        }
        KeyStateOverrides.setPressed(binding, true);
        InputUtil.Key key = Access.boundKey(binding);
        if (key.getCategory() != InputUtil.Type.MOUSE) {
            return;
        }
        boolean wasPressed = binding.isPressed();
        long handle = client.getWindow().getHandle();
        MouseInput input = new MouseInput(key.getCode(), 0);
        for (int i = 0; i < count; i++) {
            dev.renderbridge.util.SyntheticInput.expect(key.getCode(), GLFW.GLFW_PRESS);
            Access.pressMouse(client.mouse, handle, input, GLFW.GLFW_PRESS);
            dev.renderbridge.util.SyntheticInput.expect(key.getCode(), GLFW.GLFW_RELEASE);
            Access.pressMouse(client.mouse, handle, input, GLFW.GLFW_RELEASE);
        }
        binding.setPressed(wasPressed);
    }
}
