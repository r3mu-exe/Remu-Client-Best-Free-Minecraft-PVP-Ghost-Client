package dev.renderbridge.feature.attack.quell.modules.internals;

import dev.renderbridge.feature.attack.quell.QuellRuntime;
import dev.renderbridge.feature.attack.quell.event.EventBus;
import dev.renderbridge.feature.attack.quell.event.EventPriority;
import dev.renderbridge.feature.attack.quell.event.Subscribe;
import dev.renderbridge.feature.attack.quell.event.input.PlayerInputEvent;
import dev.renderbridge.feature.attack.quell.event.movement.RotationContext;
import dev.renderbridge.feature.attack.quell.event.movement.RotationEvent;
import dev.renderbridge.feature.attack.quell.handlers.rotation.AimState;
import dev.renderbridge.feature.movement.StrideMirrorFeature;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.math.MathHelper;

/** Echo's internal silent-aim service, registered once for the shared rotation pipeline. */
public final class QuietTrack {
    /** Echo's persisted Silent Aim choices, retained in source order. */
    public enum Mode { NONE, SILENT, STRICT }
    private static final int[][] DIRECTIONS = {
            {1, 0}, {1, 1}, {0, 1}, {-1, 1}, {-1, 0}, {-1, -1}, {0, -1}, {1, -1}
    };
    private static final QuietTrack INSTANCE = new QuietTrack();

    private boolean installed;

    private QuietTrack() { }

    public static void install() {
        if (INSTANCE.installed) return;
        INSTANCE.installed = true;
        EventBus.subscribe(INSTANCE);
    }

    public static boolean renderRotations() { return StrideMirrorFeature.renderRotations(); }

    private boolean isCorrectionEnabled() { return StrideMirrorFeature.correctionMode() != Mode.NONE; }

    private boolean shouldCorrectMovement() {
        Mode mode = StrideMirrorFeature.correctionMode();
        if (mode == Mode.SILENT) return true;
        if (mode != Mode.STRICT) return false;
        var owner = QuellRuntime.rotations.snapshot().owner();
        return owner != null && owner.requiresMovementCorrection();
    }

    @Subscribe
    private void onRotationQuery(RotationEvent event) {
        if (event.getContext() != RotationContext.MOVEMENT || !isCorrectionEnabled()
                || !QuellRuntime.rotations.isSilentRotationActive()) return;
        event.setYaw(QuellRuntime.rotations.effectiveRotation().yaw());
        event.setPitch(QuellRuntime.rotations.effectiveRotation().pitch());
    }

    @Subscribe(priority = EventPriority.LOWEST)
    private void onPlayerInput(PlayerInputEvent event) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || !shouldCorrectMovement() || !QuellRuntime.rotations.isSilentRotationActive()) return;
        if (QuellRuntime.rotations.snapshot().state() == AimState.OVERRIDE) return;

        int forward = multiplier(event.forward, event.backward);
        int strafe = multiplier(event.left, event.right);
        if (forward == 0 && strafe == 0) return;
        int steps = Math.round(MathHelper.wrapDegrees(
                QuellRuntime.rotations.effectiveRotation().yaw() - client.player.getYaw()) / 45.0F);
        for (int index = 0; index < DIRECTIONS.length; index++) {
            if (DIRECTIONS[index][0] != forward || DIRECTIONS[index][1] != strafe) continue;
            int[] corrected = DIRECTIONS[Math.floorMod(index + steps, DIRECTIONS.length)];
            event.forward = corrected[0] > 0;
            event.backward = corrected[0] < 0;
            event.left = corrected[1] > 0;
            event.right = corrected[1] < 0;
            return;
        }
    }

    private static int multiplier(boolean positive, boolean negative) {
        return positive == negative ? 0 : positive ? 1 : -1;
    }
}
