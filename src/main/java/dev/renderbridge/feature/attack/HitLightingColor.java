package dev.renderbridge.feature.attack;

import dev.renderbridge.compat.Access;
import dev.renderbridge.engine.DynamicLightingEngine;
import dev.renderbridge.event.events.InputCallbackHolder;
import dev.renderbridge.event.events.SprintListener;
import dev.renderbridge.event.events.TickListener;
import dev.renderbridge.feature.FeatureCategory;
import dev.renderbridge.feature.Feature;
import dev.renderbridge.util.ProtectedText;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.effect.StatusEffects;

/**
 * CritAssist — Echo-style legit criticals.
 *
 * When falling (not on ground, y velocity <= 0):
 *   - Sets suppressSprintOnAttack flag
 *   - JadeMixin intercepts keySprint.isPressed() → returns false
 *   - Vanilla's tickMovement() naturally stops sprint
 *   - AlderMixin sends STOP_SPRINTING as backup
 *
 * No entity-level interception, no key state override.
 * Server sees natural sprint stop → allows crit.
 *
 * Airborne-forward hand-off (automatic mode switch): the Triggerbot's "no air W hit"
 * guard refuses any swing that starts while airborne with the forward key held — the
 * exact window a crit lives in. When that guard is armed, CritAssist switches to
 * releasing the forward key for the swings that would otherwise be dropped: the key
 * is really released (so the movement packet agrees), the guard sees no held key and
 * the hit goes through as a crit, then the key is synced back to the physical state.
 * With the guard off, CritAssist behaves exactly as before.
 */
public final class HitLightingColor extends Feature implements TickListener, SprintListener {

    private boolean stoppedSprint = false;
    private boolean releasedForward = false;

    public HitLightingColor() {
        super(
                ProtectedText.fromInts(new int[]{0x5D,0x65,0x65,0x71,0x43,0x48,0x43,0x40,0x55,0x2B}),
                ProtectedText.fromInts(new int[]{0x56,0x72,0x60,0x75,0x71,0x1B,0x53,0x5B,0x4F,0x2B,0x3D,0x2E,0x2B,0x2F,0x58,0x19,0x07,0x13,0xEF,0xB5,0xF0,0xF2,0xA0,0xCA,0xC2,0xC0,0xD4,0xAD,0xB3,0xBD,0xAF,0xE1,0x8D,0x87,0x9E,0x8C,0x8C,0x6F,0x30,0x7E,0x6E,0x56,0x58,0x48,0x0A,0x45,0x39,0x3D,0x22,0x2E,0x12,0x12,0x5C}),
                -1,
                FeatureCategory.ATTACK
        );
    }

    @Override
    public void onEnable() {
        eventBus.add(TickListener.class, this);
        eventBus.add(SprintListener.class, this);
        super.onEnable();
    }

    @Override
    public void onDisable() {
        eventBus.remove(TickListener.class, this);
        eventBus.remove(SprintListener.class, this);
        stoppedSprint = false;
        endForwardRelease();
        InputCallbackHolder.suppressSprintOnAttack = false;
        // Undo any setPressed(false) from the last suppression: sync back to the
        // physical key state so sprint isn't dead after disabling mid-fall.
        syncSprintKeyBack();
        super.onDisable();
    }

    @Override
    public void onTick() {
        if (mc == null || mc.player == null || mc.world == null) {
            standDown();
            return;
        }

        // A screen owns the keys while it is open, so nothing below may run under one - see
        // AirWCritGate.mayWriteKeyState. Both restores below write a real binding, and a binding
        // written with the inventory open is read by every tick's input pass (ClientPlayerEntity
        // .tickMovement -> input.tick) while its release is eaten by the screen: the player walked
        // forward with the inventory up and could not stop it. The state is dropped instead, and
        // closing the screen re-syncs every key to the physical one (LarchMixin).
        if (!AirWCritGate.mayWriteKeyState(mc.currentScreen != null)) {
            standDown();
            return;
        }

        // Echo's exact condition: falling (not on ground + y velocity <= 0)
        boolean shouldStop = !mc.player.isOnGround()
                && mc.player.getVelocity().y <= 0.0;

        if (shouldStop) {
            if (!stoppedSprint && mc.player.isSprinting()) {
                // Echo's SprintController.setForceStopSprint(true) — ONCE
                mc.player.setSprinting(false);
                mc.options.sprintKey.setPressed(false);
            }
            InputCallbackHolder.suppressSprintOnAttack = true;
            stoppedSprint = true;
            // Airborne-forward hand-off: only for a swing the guard is the sole blocker for.
            updateForwardRelease();
        } else if (stoppedSprint || releasedForward) {
            InputCallbackHolder.suppressSprintOnAttack = false;
            stoppedSprint = false;
            endForwardRelease();
            // Landing: for hold-to-sprint the apex setPressed(false) wiped the key state,
            // and key states are event-driven (no per-tick re-poll on Windows), so sprint
            // stays dead even while Ctrl is held. Re-sync to the physical state so a
            // still-held key resumes immediately (released key stays off — no phantom
            // sprint). A screen owns the keys, and this branch cannot be reached under one.
            syncSprintKeyBack();
        }
    }

    /**
     * Drops the suppression without writing a single key binding. This is what the module does
     * while a screen owns the keys, and when the game is gone: the keys the game holds are its own,
     * and closing the screen hands every held key back to the player anyway.
     */
    private void standDown() {
        stoppedSprint = false;
        releasedForward = false;
        InputCallbackHolder.suppressSprintOnAttack = false;
        InputCallbackHolder.releasedForwardForCrit = false;
    }

    /**
     * Hands the sprint key back to the physical state, for hold-to-sprint only: toggle sprint
     * (StickyKeyBinding) manages itself — {@code setPressed(false)} is a no-op there while
     * {@code setPressed(true)} would FLIP the toggle. Never written while a screen owns the keys.
     */
    private void syncSprintKeyBack() {
        if (mc == null || mc.options == null || isToggleSprint()) return;
        if (!AirWCritGate.mayWriteKeyState(mc.currentScreen != null)) return;
        Access.resetPressed(mc.options.sprintKey);
    }

    /**
     * Releases the forward key while the Triggerbot's airborne-forward guard is the
     * only thing refusing a swing, so that swing (and its crit) can land. The request
     * is re-evaluated every tick: once the hit is out (or the crit window closes) the
     * key is handed straight back to the physical state.
     */
    private void updateForwardRelease() {
        if (!isReleaseWanted()) {
            if (releasedForward) {
                endForwardRelease();
            }
            return;
        }
        if (releasedForward) {
            return;
        }
        releasedForward = true;
        InputCallbackHolder.releasedForwardForCrit = true;
        mc.options.forwardKey.setPressed(false);
    }

    private boolean isReleaseWanted() {
        SparkColorMapper spark = DynamicLightingEngine.INSTANCE.getFeatureRegistry()
                .getModule(SparkColorMapper.class);
        return spark != null && spark.airWReleaseWanted();
    }

    private void endForwardRelease() {
        releasedForward = false;
        InputCallbackHolder.releasedForwardForCrit = false;
        if (mc == null || mc.options == null) return;
        // A screen owns the keys: handing W back now would press a key whose release the screen
        // eats, which is the "walks forward with the inventory open" report. Vanilla wiped the
        // bindings on the way in and the screen's close re-syncs them.
        if (!AirWCritGate.mayWriteKeyState(mc.currentScreen != null)) return;
        // Sync back to the real key state: still-held → moves again immediately,
        // released → stays off (no phantom forward).
        Access.resetPressed(mc.options.forwardKey);
    }

    private boolean isToggleSprint() {
        return mc.options != null
                && mc.options.getSprintToggled() != null
                && mc.options.getSprintToggled().getValue();
    }

    /**
     * Echo-style sprint interception.
     * When flag is set, return false for sprint key check.
     * Vanilla naturally stops sprinting.
     */
    @Override
    public void onSprintCheck(SprintListener.SprintEvent event) {
        if (InputCallbackHolder.suppressSprintOnAttack) {
            event.setShouldSprint(false);
        }
    }

    /**
     * Checks if the player can naturally crit.
     */
    public static boolean canCrit() {
        var mc = MinecraftClient.getInstance();
        if (mc == null || mc.player == null) return false;
        return !mc.player.isOnGround()
                && !mc.player.hasVehicle()
                && !mc.player.isClimbing()
                && !mc.player.isTouchingWater()
                && !mc.player.hasStatusEffect(StatusEffects.BLINDNESS)
                && mc.player.fallDistance > 0.0F;
    }
}
