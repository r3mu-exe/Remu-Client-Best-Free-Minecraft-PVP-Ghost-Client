package com.lambyvals.lumenpulse.emit;

import dev.renderbridge.compat.Access;
import dev.renderbridge.util.DelayLane;
import dev.renderbridge.util.SyntheticInput;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.Mouse;
import net.minecraft.client.input.MouseInput;
import net.minecraft.entity.Entity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import org.lwjgl.glfw.GLFW;

import java.util.function.BooleanSupplier;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Owns one logical impact click at a time. Synthetic presses are always
 * paired with a release and cannot leave a queued vanilla attack behind.
 */
public final class PulseEmitter {
    private final NativePulseBridge nativeClicks = new NativePulseBridge();
    private final DelayLane internalClicks = new DelayLane("input-pulse-render");
    private final AtomicLong internalPulseGeneration = new AtomicLong();
    private boolean syntheticClickInProgress;
    private boolean syntheticPressActive;

    /**
     * Attacks the already selected entity. Smart mode and CPS Target Only must
     * call this only after confirming that the entity is under the crosshair.
     *
     * @return {@code true} only if this call performed one logical attack or
     *     swing; {@code false} when its guard or vanilla preconditions reject it
     */
    public boolean attack(MinecraftClient client, Entity target, boolean simulated) {
        if (!ready(client) || target == null || syntheticClickInProgress) {
            return false;
        }

        if (!simulated) {
            return attackSelectedDirectly(client, target);
        }

        if (!(client.crosshairTarget instanceof EntityHitResult hit) || hit.getEntity() != target) {
            return false;
        }

        if (!canPerformVanillaNonBlockAction(client)) {
            return false;
        }
        return performSynthetic(client, () -> performVanillaNonBlockAction(client));
    }

    /**
     * Sends one CPS pulse directly to the entity under the crosshair. Unlike
     * vanilla doAttack, this path is not rate-limited by Minecraft's local
     * attack cooldown; the CPS scheduler is the sole timing authority.
     */
    public boolean attackCps(MinecraftClient client, Entity target, boolean simulated) {
        return attackDirect(client, target, simulated);
    }

    /** Performs a direct, crosshair-validated entity hit with optional click simulation. */
    public boolean attackDirect(MinecraftClient client, Entity target, boolean simulated) {
        if (!ready(client) || target == null || syntheticClickInProgress) {
            return false;
        }
        if (!(client.crosshairTarget instanceof EntityHitResult hit) || hit.getEntity() != target) {
            return false;
        }
        return simulated
            ? performSynthetic(client, () -> attackSelectedDirectly(client, target))
            : attackSelectedDirectly(client, target);
    }

    /**
     * Performs the CPS Always action against vanilla's current crosshair
     * target. A block target is intentionally replaced with one hand swing so
     * generated CPS input can never start breaking a block.
     *
     * @return {@code true} only if this call performed one logical attack or
     *     swing; {@code false} when its guard or vanilla preconditions reject it
     */
    public boolean attackAlways(MinecraftClient client, boolean simulated) {
        if (!ready(client) || syntheticClickInProgress) {
            return false;
        }

        if (client.crosshairTarget instanceof BlockHitResult) {
            return simulated
                ? performSynthetic(client, () -> swingMainHand(client))
                : swingMainHand(client);
        }

        if (!canPerformVanillaNonBlockAction(client)) {
            return false;
        }
        return simulated
            ? performSynthetic(client, () -> performVanillaNonBlockAction(client))
            : performVanillaNonBlockAction(client);
    }

    /**
     * Releases any synthetic left-button state and removes an attack queued by
     * the synthetic press. This is safe to call for every lifecycle reset.
     */
    public void reset(MinecraftClient client) {
        internalPulseGeneration.incrementAndGet();
        nativeClicks.resetUnheldPulse();
        try {
            if (client != null) {
                pushMouseEdge(client, GLFW.GLFW_RELEASE);
            }
        } finally {
            try {
                clearQueuedAttack(client);
            } finally {
                syntheticPressActive = false;
                syntheticClickInProgress = false;
            }
        }
    }

    public boolean isSyntheticClickInProgress() {
        return syntheticClickInProgress;
    }

    /** Cancels queued Smart pulses and guarantees that synthetic LMB is released. */
    public void releaseUnheldPulse(MinecraftClient client) {
        nativeClicks.forceReleaseUnheldPulse();
        if (client == null) {
            return;
        }
        try {
            pushMouseEdge(client, GLFW.GLFW_RELEASE);
        } finally {
            clearQueuedAttack(client);
        }
    }

    /** Keeps CPS engaged during the brief OS-visible release/press pulse. */
    public boolean isPhysicalLeftHeld(MinecraftClient client) {
        return client != null
            && (nativeClicks.isHeldPulseInProgress()
                || SyntheticInput.isPlayerDown(GLFW.GLFW_MOUSE_BUTTON_LEFT));
    }

    private boolean ready(MinecraftClient client) {
        return client != null
            && client.player != null
            && client.world != null
            && client.interactionManager != null;
    }

    private boolean attackSelectedDirectly(MinecraftClient client, Entity target) {
        client.interactionManager.attackEntity(client.player, target);
        client.player.swingHand(Hand.MAIN_HAND);
        return true;
    }

    private boolean performVanillaNonBlockAction(MinecraftClient client) {
        if (!canPerformVanillaNonBlockAction(client)) {
            return false;
        }

        boolean vanillaResult = invokeVanillaAttack(client);
        // In 1.21.11 doAttack returns true for a completed block-break path,
        // while eligible entity and miss paths still perform their main-hand
        // swing before returning false. Block targets are handled separately.
        return vanillaResult
            || client.crosshairTarget.getType() == HitResult.Type.ENTITY
            || client.crosshairTarget.getType() == HitResult.Type.MISS;
    }

    private boolean canPerformVanillaNonBlockAction(MinecraftClient client) {
        if (client.crosshairTarget == null
            || client.crosshairTarget instanceof BlockHitResult
            || client.attackCooldown > 0
            || client.player.isRiding()
            || client.player.isSpectator()) {
            return false;
        }

        ItemStack stack = client.player.getStackInHand(Hand.MAIN_HAND);
        return stack.isItemEnabled(client.world.getEnabledFeatures())
            && !client.player.isBelowMinimumAttackCharge(stack, 0);
    }

    private boolean invokeVanillaAttack(MinecraftClient client) {
        return Access.attack(client);
    }

    private boolean swingMainHand(MinecraftClient client) {
        client.player.swingHand(Hand.MAIN_HAND);
        return true;
    }

    private boolean performSynthetic(MinecraftClient client, BooleanSupplier action) {
        syntheticClickInProgress = true;
        try {
            boolean executed = PulseGuard.runLogicalAction(action);
            if (!executed) {
                return false;
            }

            boolean physicallyHeld = SyntheticInput.isPlayerDown(GLFW.GLFW_MOUSE_BUTTON_LEFT);
            PulseGuard.arm();
            clearQueuedAttack(client);
            // Emit one real OS-visible pulse for keystroke/CPS overlays. Use
            // Minecraft's callback only when neither SendInput nor Robot is
            // available; running both paths would expose a duplicate click.
            if (!nativeClicks.emit(physicallyHeld)) {
                performInternalPulse(client, physicallyHeld);
            }
            return true;
        } finally {
            syntheticPressActive = false;
            syntheticClickInProgress = false;
        }
    }

    private void performInternalPulse(MinecraftClient client, boolean physicallyHeld) {
        if (physicallyHeld) {
            performHeldInternalPulse(client);
            return;
        }

        performUnheldInternalPulse(client);
    }

    private void performUnheldInternalPulse(MinecraftClient client) {
        long generation = internalPulseGeneration.incrementAndGet();
        syntheticPressActive = true;
        try {
            pushMouseEdge(client, GLFW.GLFW_PRESS);
            clearQueuedAttack(client);
        } finally {
            syntheticPressActive = false;
        }

        internalClicks.after(
            PulseEmitPlan.forPhysicalState(false).edgeGapMillis(),
            () -> client.execute(() -> finishUnheldInternalPulse(client, generation))
        );
    }

    private void finishUnheldInternalPulse(MinecraftClient client, long generation) {
        if (generation != internalPulseGeneration.get() || client.player == null) {
            return;
        }

        PulseGuard.arm();
        syntheticPressActive = true;
        try {
            pushMouseEdge(client, GLFW.GLFW_RELEASE);
        } finally {
            clearQueuedAttack(client);
            syntheticPressActive = false;
        }
    }

    private void performHeldInternalPulse(MinecraftClient client) {
        long generation = internalPulseGeneration.incrementAndGet();
        syntheticPressActive = true;
        try {
            pushMouseEdge(client, GLFW.GLFW_RELEASE);
            clearQueuedAttack(client);
        } finally {
            syntheticPressActive = false;
        }

        internalClicks.after(
            PulseEmitPlan.forPhysicalState(true).edgeGapMillis(),
            () -> client.execute(() -> finishHeldInternalPulse(client, generation))
        );
    }

    private void finishHeldInternalPulse(MinecraftClient client, long generation) {
        if (generation != internalPulseGeneration.get()
            || client.player == null
            || GLFW.glfwGetMouseButton(
                client.getWindow().getHandle(),
                GLFW.GLFW_MOUSE_BUTTON_LEFT
            ) != GLFW.GLFW_PRESS) {
            return;
        }

        PulseGuard.arm();
        syntheticPressActive = true;
        try {
            pushMouseEdge(client, GLFW.GLFW_PRESS);
            // Keep the queued press visible until Minecraft consumes it. The
            // suppression guard prevents it from causing a duplicate attack.
        } finally {
            syntheticPressActive = false;
        }
    }

    private Mouse mouse(MinecraftClient client) {
        return Access.mouse(client);
    }

    /**
     * Injects one mouse edge into Minecraft's own handler while flagging it as
     * synthetic, so no open screen treats our pulse as player input.
     */
    private void pushMouseEdge(MinecraftClient client, int action) {
        // Announced before the edge: LarkMixin fires the attribution for it on the way in, and
        // an unclaimed event would mark the player's own left-button state with our pulse.
        SyntheticInput.expect(GLFW.GLFW_MOUSE_BUTTON_LEFT, action);
        PulseGuard.beginInjection();
        try {
            Access.pressMouse(mouse(client),
                client.getWindow().getHandle(),
                leftMouseInput(),
                action
            );
        } finally {
            PulseGuard.endInjection();
        }
    }

    private void clearQueuedAttack(MinecraftClient client) {
        if (client != null) {
            Access.setTimesPressed(client.options.attackKey, 0);
        }
    }

    private MouseInput leftMouseInput() {
        return new MouseInput(GLFW.GLFW_MOUSE_BUTTON_LEFT, 0);
    }
}
