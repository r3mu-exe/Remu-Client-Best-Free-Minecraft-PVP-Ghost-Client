package dev.renderbridge.feature.attack.quell.keyboard;

import dev.renderbridge.feature.attack.quell.EchoClient;
import dev.renderbridge.feature.attack.quell.MinecraftAccess;
import dev.renderbridge.feature.attack.quell.event.Event;
import dev.renderbridge.feature.attack.quell.event.EventPhase;
import dev.renderbridge.feature.attack.quell.event.input.AttackKeyEvent;
import dev.renderbridge.feature.attack.quell.event.input.DropKeyEvent;
import dev.renderbridge.feature.attack.quell.event.input.HotbarKeyEvent;
import dev.renderbridge.feature.attack.quell.event.input.KeybindingEvent;
import dev.renderbridge.feature.attack.quell.event.input.PickItemKeyEvent;
import dev.renderbridge.feature.attack.quell.event.input.SwapHandsKeyEvent;
import dev.renderbridge.feature.attack.quell.event.input.UseKeyEvent;

import java.util.function.IntFunction;
import net.minecraft.client.option.KeyBinding;
import dev.renderbridge.compat.Access;

public final class KeybindingEvents {
    private static boolean attackHandled;
    private static boolean useHandled;
    private static boolean pickBlockHandled;
    private static boolean swapHandsHandled;
    private static boolean dropHandled;
    private static int nextHotbarSlot;

    private KeybindingEvents() {
    }

    
    public static void beginInputCycle() {
        attackHandled = false;
        useHandled = false;
        boolean dispatchStateClear = EventPhase.isDispatchStateClear();
        pickBlockHandled = false;
        swapHandsHandled = false;
        dropHandled = false;
        nextHotbarSlot = 0;
        if (Event.getEventCounter() != 0) {
            EventPhase.setDispatchState(!dispatchStateClear);
        }
    }

    public static void onAttack() {
        boolean dispatchStateClear = EventPhase.isDispatchStateClear();
        boolean handled = attackHandled;
        if (!dispatchStateClear) {
            if (handled) return;
            handled = true;
        }
        attackHandled = handled;
        hasAction(MinecraftAccess.CLIENT.options.attackKey, AttackKeyEvent::new);
    }

    public static void onUse() {
        boolean dispatchState = EventPhase.getDispatchState();
        boolean handled = useHandled;
        if (dispatchState) {
            if (handled) return;
            handled = true;
        }
        useHandled = handled;
        hasAction(MinecraftAccess.CLIENT.options.useKey, UseKeyEvent::new);
    }

    public static void onPickBlock() {
        boolean dispatchStateClear = EventPhase.isDispatchStateClear();
        boolean handled = pickBlockHandled;
        if (!dispatchStateClear) {
            if (handled) return;
            handled = true;
        }
        pickBlockHandled = handled;
        hasAction(MinecraftAccess.CLIENT.options.pickItemKey, PickItemKeyEvent::new);
    }

    public static void onSwapHands() {
        boolean dispatchStateClear = EventPhase.isDispatchStateClear();
        boolean handled = swapHandsHandled;
        if (!dispatchStateClear) {
            if (handled) return;
            handled = true;
        }
        swapHandsHandled = handled;
        hasAction(MinecraftAccess.CLIENT.options.swapHandsKey, SwapHandsKeyEvent::new);
    }

    public static void onDrop() {
        boolean dispatchStateClear = EventPhase.isDispatchStateClear();
        boolean handled = dropHandled;
        if (!dispatchStateClear) {
            if (handled) return;
            handled = true;
        }
        dropHandled = handled;
        hasAction(MinecraftAccess.CLIENT.options.dropKey, DropKeyEvent::new);
    }

    
    public static void onHotbarSlot() {
        boolean dispatchStateClear = EventPhase.isDispatchStateClear();
        int slot = nextHotbarSlot++;
        if (!dispatchStateClear && slot < 0) return;
        if (slot >= MinecraftAccess.CLIENT.options.hotbarKeys.length) return;
        hasAction(MinecraftAccess.CLIENT.options.hotbarKeys[slot], clickCount -> new HotbarKeyEvent(slot, clickCount));
    }

    
    private static void hasAction(KeyBinding binding, IntFunction<KeybindingEvent> factory) {
        boolean dispatchState = EventPhase.getDispatchState();
        if (binding == null || MinecraftAccess.CLIENT.player == null) return;
        KeybindingEvent event = factory.apply(Access.getTimesPressed(binding));
        int clickCount;
        if (dispatchState) {
            event.post();
            InputState.applyExtraClicks(event);
            clickCount = event.cancelled ? 0 : event.getClickCount();
        } else {
            clickCount = event.getClickCount();
        }
        if (clickCount != Access.getTimesPressed(binding)) {
            Access.setTimesPressed(binding, clickCount);
        }
    }
}
