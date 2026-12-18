package dev.renderbridge.feature.attack.quell.handlers;

import dev.renderbridge.event.events.SprintListener;
import dev.renderbridge.feature.attack.quell.MinecraftAccess;
import net.minecraft.client.option.GameOptions;
import net.minecraft.client.option.StickyKeyBinding;

/** The suppression path from Echo's SprintOverrideHandler. */
public final class SprintOverrideHandler implements MinecraftAccess, SprintListener {
    private static boolean suppressSprint;

    public static void setSuppressSprint(boolean suppress) {
        suppressSprint = suppress;
        if (!suppress || CLIENT.player == null || !CLIENT.player.isSprinting()) {
            return;
        }
        CLIENT.player.setSprinting(false);
        setSprintKeyPressed(false);
    }

    private static void setSprintKeyPressed(boolean pressed) {
        GameOptions options = CLIENT.options;
        if (options == null) {
            return;
        }
        if (options.sprintKey instanceof StickyKeyBinding && options.getSprintToggled().getValue()) {
            if (options.sprintKey.isPressed() != pressed) {
                options.sprintKey.setPressed(true);
            }
            return;
        }
        options.sprintKey.setPressed(pressed);
    }

    @Override
    public void onSprintCheck(SprintEvent event) {
        if (suppressSprint) {
            event.setShouldSprint(false);
        }
    }

    public static boolean isSuppressSprint() {
        return suppressSprint;
    }
}
