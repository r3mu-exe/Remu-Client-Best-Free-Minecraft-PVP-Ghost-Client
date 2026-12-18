package dev.renderbridge.feature.attack.quell.modules.impl.movement;

import dev.renderbridge.feature.attack.quell.event.EventPriority;
import dev.renderbridge.feature.attack.quell.event.Subscribe;
import dev.renderbridge.feature.attack.quell.event.input.PlayerInputEvent;
import dev.renderbridge.feature.attack.quell.event.interaction.EntityAttackEvent;
import dev.renderbridge.feature.attack.quell.event.lifecycle.WorldTickContextEvent;
import dev.renderbridge.feature.attack.quell.modules.ModuleCategory;
import dev.renderbridge.feature.attack.quell.modules.Module;
import dev.renderbridge.feature.attack.quell.modules.ModuleInfo;
import dev.renderbridge.feature.attack.quell.handlers.SprintOverrideHandler;
import dev.renderbridge.feature.attack.quell.keyboard.KeyStateOverrides;
import dev.renderbridge.feature.attack.quell.keyboard.KeybindingCache;
import dev.renderbridge.feature.attack.quell.render.bridge.MinecraftRenderState;
import dev.renderbridge.feature.attack.quell.settings.BooleanSetting;
import dev.renderbridge.feature.attack.quell.settings.ChoiceSetting;
import dev.renderbridge.feature.attack.quell.settings.IntSetting;
import dev.renderbridge.feature.attack.quell.utils.targeting.TargetSelection;
import dev.renderbridge.compat.Access;
import dev.renderbridge.compat.CompatFacade;
import dev.renderbridge.config.LegacySettingOrder;
import dev.renderbridge.config.SettingEntry;
import dev.renderbridge.event.events.SprintListener;
import dev.renderbridge.feature.FeatureCategory;
import dev.renderbridge.util.ProtectedText;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.PlayerInput;
import net.minecraft.util.math.Vec2f;

import java.util.Arrays;
import java.util.List;

/** Echo's Sprint Reset, wired to Remu's attack and keyboard events. */
public final class StrideResetModule extends Module {
    private final ChoiceSetting sprintResetMode = new ChoiceSetting(ProtectedText.fromInts(new int[]{0x53,0x78,0x68,0x60}), Mode.W_TAP.label,
        new CharSequence[]{Mode.W_TAP.label, Mode.S_TAP.label, Mode.NO_STOP.label, Mode.SNEAK.label});
    private final IntSetting reactionTime = new IntSetting(ProtectedText.fromInts(new int[]{0x4c,0x72,0x6d,0x66,0x76,0x52,0x5f,0x47,0x6,0xb,0x3d,0x20,0x2f}), 0, 0, 20);
    private final IntSetting duration = new IntSetting(ProtectedText.fromInts(new int[]{0x5a,0x62,0x7e,0x64,0x76,0x52,0x5f,0x47}), 3, 1, 20);
    private final IntSetting durationBetweenReset = new IntSetting(ProtectedText.fromInts(new int[]{0x5a,0x62,0x7e,0x64,0x76,0x52,0x5f,0x47,0x6,0x1d,0x31,0x39,0x3d,0x26,0x1d,0x1f,0x4e,0x35,0xf9,0xe6,0xf7,0xff}), 0, 0, 20);
    private final BooleanSetting groundOnly = new BooleanSetting(ProtectedText.fromInts(new int[]{0x59,0x65,0x63,0x70,0x6c,0x5f,0x10,0x66,0x48,0x33,0x2d}), false);
    private final BooleanSetting keySimulation = new BooleanSetting(ProtectedText.fromInts(new int[]{0x55,0x72,0x75,0x25,0x51,0x52,0x5d,0x5c,0x4a,0x3e,0x20,0x24,0x25,0x2d}), true);
    private final SprintOverrideHandler sprintOverrideHandler = new SprintOverrideHandler();
    private int lastResetTick;
    private boolean sprintSuppressionActive;
    private Mode simulatedMode;

    public StrideResetModule() {
        super(new ModuleInfo(ProtectedText.fromInts(new int[]{0x4d,0x67,0x7e,0x6c,0x6c,0x4f,0x10,0x7b,0x43,0x2c,0x31,0x39}), ProtectedText.fromInts(new int[]{0x5f,0x64,0x7f,0x6c,0x71,0x4f,0x43,0x9,0x51,0x36,0x20,0x25,0x6a,0x20,0x17,0x1c,0xc,0x8,0xbc,0xf4,0xe6,0xff,0xe1,0xda,0xdd,0xdc}), ModuleCategory.COMBAT));
        setCategory(FeatureCategory.CONTROL);
        settings.addAll(List.of(sprintResetMode, reactionTime, duration, durationBetweenReset, groundOnly, keySimulation));
        postInitialize();
        finishSettings();
    }

    @Override
    public void postInitialize() {
        lastResetTick = -1;
        reactionTime.row.setAllowOutOfRange(true);
        duration.row.setAllowOutOfRange(true);
        durationBetweenReset.row.setAllowOutOfRange(true);
        reactionTime.row.setDescription("Ticks after the hit before the reset starts. NoStop and Sneak wait at least 1 tick.");
        duration.row.setDescription("How many ticks to keep the reset active.");
        durationBetweenReset.row.setDescription("Minimum ticks between the starts of consecutive resets.");
        groundOnly.row.setVisible(() -> selectedMode().stopsMovement());
        groundOnly.row.setDescription("Do not interrupt forward movement while airborne.");
        keySimulation.row.setDescription("Simulate the movement keybinds during a reset.");
        sprintResetMode.row.setDescription("Choose how to reset sprint after a hit.");
        sprintResetMode.row.onChange(this::resetSprintResetState);
    }

    @Override
    public List<SettingEntry<?>> legacySettingOrder() {
        // Slot 1 was the old milliseconds slider. The old W-Tap and S-Tap ordinals are unchanged.
        return LegacySettingOrder.build(Arrays.asList(sprintResetMode.row, null), getSettings(),
            List.of(reactionTime.row, duration.row, durationBetweenReset.row, groundOnly.row, keySimulation.row));
    }

    private Mode selectedMode() {
        for (Mode mode : Mode.values()) {
            if (sprintResetMode.isSelected(mode.label)) {
                return mode;
            }
        }
        return Mode.W_TAP;
    }

    @Override
    public CharSequence getSuffix() {
        return selectedMode().label;
    }

    @Override
    public CharSequence getHudInfo() {
        return getSuffix();
    }

    @Override
    public void onEnable() {
        super.onEnable();
        eventBus.add(SprintListener.class, sprintOverrideHandler);
        resetSprintResetState();
        CompatFacade.movementKeyState = this::simulatedKeyState;
    }

    @Override
    public void onDisable() {
        CompatFacade.movementKeyState = null;
        super.onDisable();
        resetSprintResetState();
        eventBus.remove(SprintListener.class, sprintOverrideHandler);
    }

    @Subscribe
    public void onWorldTickContext(WorldTickContextEvent event) {
        resetSprintResetState();
    }

    private void resetSprintResetState() {
        lastResetTick = -1;
        simulatedMode = null;
        releaseSprintSuppression();
    }

    private void releaseSprintSuppression() {
        if (!sprintSuppressionActive) {
            return;
        }
        sprintSuppressionActive = false;
        SprintOverrideHandler.setSuppressSprint(false);
    }

    public boolean isValidTarget(LivingEntity entity) {
        return TargetSelection.isValidTarget(entity);
    }

    @Subscribe(priority = EventPriority.LOWEST)
    public void onEntityAttack(EntityAttackEvent.Pre event) {
        if (isOutsideWorld() || event.cancelled || event.getPlayer() != client.player) {
            return;
        }
        if (lastResetTick > client.player.age) {
            resetSprintResetState();
        }
        if (MinecraftRenderState.getScreen() != null) {
            return;
        }
        Mode mode = selectedMode();
        boolean moving = mode == Mode.NO_STOP ? client.player.isSprinting() : !(client.player.forwardSpeed <= 0.0);
        if (!moving) {
            return;
        }
        if (!(event.getTarget() instanceof LivingEntity target)) {
            return;
        }
        if (!isValidTarget(target)) {
            return;
        }
        if (lastResetTick != -1 && client.player.age - lastResetTick < durationBetweenReset.getValue()) {
            return;
        }
        lastResetTick = client.player.age;
        applyToCurrentInput(mode);
    }

    @Subscribe
    public void onPlayerInput(PlayerInputEvent event) {
        if (isOutsideWorld()) {
            resetSprintResetState();
            return;
        }
        if (lastResetTick > client.player.age) {
            resetSprintResetState();
        }
        if (lastResetTick == -1) {
            return;
        }
        if (MinecraftRenderState.getScreen() != null || client.player.isDead() || !client.isWindowFocused()) {
            resetSprintResetState();
            return;
        }
        applyReset(selectedMode(), event);
    }

    private void applyReset(Mode mode, PlayerInputEvent input) {
        int elapsed = client.player.age - lastResetTick;
        int delay = mode.requiresOneTickDelay() ? Math.max(1, reactionTime.getValue()) : reactionTime.getValue();
        int end = delay + duration.getValue();
        if (elapsed >= end) {
            lastResetTick = -1;
            releaseSprintSuppression();
            if (simulatedMode == null) restoreInput(mode, input);
            else clearKeySimulation(input);
            return;
        }
        if (elapsed < delay) {
            clearKeySimulation(input);
            return;
        }
        boolean skipAirborne = mode.stopsMovement() && groundOnly.getValue() && !client.player.isOnGround();
        if (skipAirborne) clearKeySimulation(input);
        switch (mode) {
            case W_TAP -> {
                input.forward = skipAirborne && isForwardPressed();
                if (!skipAirborne) {
                    KeyStateOverrides.setPressed(client.options.forwardKey, false);
                }
            }
            case S_TAP -> {
                if (skipAirborne) {
                    input.forward = isForwardPressed();
                } else {
                    input.forward = false;
                    input.backward = true;
                    KeyStateOverrides.setPressed(client.options.forwardKey, false);
                    KeyStateOverrides.setPressed(client.options.backKey, true);
                }
            }
            case NO_STOP -> {
                sprintSuppressionActive = true;
                SprintOverrideHandler.setSuppressSprint(true);
                input.sprint = false;
            }
            case SNEAK -> {
                input.sneak = true;
                KeyStateOverrides.setPressed(client.options.sneakKey, true);
            }
        }
        simulatedMode = keySimulation.getValue() && !skipAirborne ? mode : null;
    }

    private Boolean simulatedKeyState(KeyBinding key) {
        if (simulatedMode == null || !keySimulation.getValue() || isOutsideWorld()
                || client.currentScreen != null || !client.isWindowFocused() || client.player.isDead()) return null;
        var options = client.options;
        return switch (simulatedMode) {
            case W_TAP -> key == options.forwardKey ? Boolean.FALSE : null;
            case S_TAP -> key == options.forwardKey ? Boolean.FALSE : key == options.backKey ? Boolean.TRUE : null;
            case NO_STOP -> key == options.sprintKey ? Boolean.FALSE : null;
            case SNEAK -> key == options.sneakKey ? Boolean.TRUE : null;
        };
    }

    private void clearKeySimulation(PlayerInputEvent input) {
        Mode previous = simulatedMode;
        simulatedMode = null;
        if (previous == null) return;
        if (previous == Mode.NO_STOP) {
            input.sprint = client.options.sprintKey.isPressed();
        } else {
            restoreInput(previous, input);
        }
    }

    private void restoreInput(Mode mode, PlayerInputEvent input) {
        switch (mode) {
            case W_TAP -> input.forward = isForwardPressed();
            case S_TAP -> {
                input.forward = isForwardPressed();
                input.backward = isBackwardPressed();
            }
            case SNEAK -> input.sneak = isSneakPressed();
        }
    }

    private void applyToCurrentInput(Mode mode) {
        if (client.player.input == null) {
            return;
        }
        PlayerInput keys = client.player.input.playerInput;
        PlayerInputEvent input = new PlayerInputEvent(keys);
        applyReset(mode, input);
        client.player.input.playerInput = input.toInput();
        Access.inputVector(client.player.input, new Vec2f(
            PlayerInputEvent.movementMultiplier(input.left, input.right),
            PlayerInputEvent.movementMultiplier(input.forward, input.backward)));
    }

    private boolean isForwardPressed() {
        return KeybindingCache.isPressed(client.options.forwardKey);
    }

    private boolean isBackwardPressed() {
        return KeybindingCache.isPressed(client.options.backKey);
    }

    private boolean isSneakPressed() {
        return KeybindingCache.isPressed(client.options.sneakKey);
    }

    enum Mode {
        W_TAP("W-Tap"), S_TAP("S-Tap"), NO_STOP("NoStop"), SNEAK("Sneak");

        final CharSequence label;

        Mode(CharSequence label) {
            this.label = label;
        }

        boolean requiresOneTickDelay() {
            return this == NO_STOP || this == SNEAK;
        }

        boolean stopsMovement() {
            return this == W_TAP || this == S_TAP;
        }
    }
}
