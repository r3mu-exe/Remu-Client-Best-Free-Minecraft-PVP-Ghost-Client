package dev.renderbridge.feature.attack.quell.event.input;
import dev.renderbridge.feature.attack.quell.event.Event;
import net.minecraft.util.PlayerInput;
public final class PlayerInputEvent extends Event {
    public boolean forward, backward, left, right, jump, sneak, sprint, allowMovementInFreecam;
    public final PlayerInput originalInput;
    public PlayerInputEvent(PlayerInput input) {
        originalInput = input;
        forward = input.forward(); backward = input.backward(); left = input.left(); right = input.right();
        jump = input.jump(); sneak = input.sneak(); sprint = input.sprint();
    }
    public PlayerInput toInput() { return new PlayerInput(forward, backward, left, right, jump, sneak, sprint); }

    public static float movementMultiplier(boolean positive, boolean negative) {
        if (positive == negative) return 0.0F;
        return positive ? 1.0F : -1.0F;
    }
}
