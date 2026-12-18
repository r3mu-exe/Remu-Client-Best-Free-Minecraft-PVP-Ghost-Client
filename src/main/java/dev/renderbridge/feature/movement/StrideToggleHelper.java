package dev.renderbridge.feature.movement;

import dev.renderbridge.engine.DynamicLightingEngine;
import dev.renderbridge.event.events.TickListener;
import dev.renderbridge.feature.Feature;
import dev.renderbridge.feature.FeatureCategory;
import dev.renderbridge.feature.attack.quell.handlers.SprintOverrideHandler;
import dev.renderbridge.util.ProtectedText;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.util.math.Vec2f;

/**
 * Sprint — forces sprint when moving forward.
 */
public final class StrideToggleHelper extends Feature implements TickListener {

    public StrideToggleHelper() {
        super(
            ProtectedText.fromInts(new int[]{0x4D,0x67,0x7E,0x6C,0x6C,0x4F}),
            ProtectedText.fromInts(new int[]{0x55,0x72,0x69,0x75,0x22,0x48,0x40,0x5B,0x4F,0x31,0x20,0x24,0x24,0x24,0x58,0x10,0x1B,0x13,0xF3,0xF8,0xF3,0xFF,0xE9,0xDA,0xD7,0xC3,0xC8,0xA4}),
            -1,
            FeatureCategory.CONTROL
        );
    }

    @Override
    public void onEnable() {
        eventBus.add(TickListener.class, this);
        super.onEnable();
    }

    @Override
    public void onDisable() {
        eventBus.remove(TickListener.class, this);
        MinecraftClient client = DynamicLightingEngine.mc;
        if (client != null && client.player != null) {
            client.player.setSprinting(false);
            setSprintKeyState(false);
        }
        super.onDisable();
    }

    @Override
    public void onTick() {
        MinecraftClient client = DynamicLightingEngine.mc;
        if (client == null || client.player == null || client.world == null) return;

        ClientPlayerEntity player = client.player;

        Vec2f moveInput = player.input.getMovementInput();
        if (moveInput.y > 0 && !SprintOverrideHandler.isSuppressSprint()) {
            player.setSprinting(true);
            setSprintKeyState(true);
        }
    }

    private void setSprintKeyState(boolean desired) {
        MinecraftClient client = DynamicLightingEngine.mc;
        if (client == null || client.options == null) return;
        client.options.sprintKey.setPressed(desired);
    }
}
