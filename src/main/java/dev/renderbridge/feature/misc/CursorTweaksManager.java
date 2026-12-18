package dev.renderbridge.feature.misc;

import dev.renderbridge.engine.DynamicLightingEngine;
import dev.renderbridge.event.CursorDragState;
import dev.renderbridge.event.events.HandledScreenMouseListener;
import dev.renderbridge.compat.Access;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.slot.Slot;
import net.minecraft.screen.slot.SlotActionType;

/**
 * Ported cursor-drag logic for Remu Client.
 * Handles LMB drag (shift-click + merge) and RMB drag (distribute).
 * Registers as HandledScreenMouseListener — events fired by the mixin (loader jar).
 */
public final class CursorTweaksManager implements HandledScreenMouseListener {

    private static final MinecraftClient mc = MinecraftClient.getInstance();
    private static final CursorTweaksManager INSTANCE = new CursorTweaksManager();

    public static boolean enabled = false;

    // State
    private Slot lastPointedSlot;
    private boolean lmbDragging;
    private boolean rmbDragging;
    private boolean rmbDragStarted;

    public static void setEnabled(boolean on) {
        enabled = on;
        if (on) {
            DynamicLightingEngine.INSTANCE.getEventDispatcher().add(HandledScreenMouseListener.class, INSTANCE);
        } else {
            DynamicLightingEngine.INSTANCE.getEventDispatcher().remove(HandledScreenMouseListener.class, INSTANCE);
            INSTANCE.resetState();
        }
    }

    // --- EventListener methods ---

    @Override
    public void onMouseClicked(HandledScreenClickEvent event) {
        if (!(mc.currentScreen instanceof HandledScreen<?>)) return;

        HandledScreen<?> screen = event.screen;
        lastPointedSlot = Access.pointedSlot(screen, event.click.x(), event.click.y());
        ItemStack cursorStack = mc.player.currentScreenHandler.getCursorStack();
        int button = event.click.button();

        if (button == 0) {
            if (cursorStack.isEmpty()) {
                lmbDragging = true;
            }
        } else if (button == 1) {
            rmbDragging = true;
            rmbDragStarted = false;
            CursorDragState.setRmbDragActive(false);
        }
    }

    @Override
    public void onMouseDragged(HandledScreenDragEvent event) {
        if (!(mc.currentScreen instanceof HandledScreen<?>)) return;

        HandledScreen<?> screen = event.screen;
        Slot pointedSlot = Access.pointedSlot(screen, event.click.x(), event.click.y());

        if (pointedSlot == lastPointedSlot) return;

        ItemStack cursorStack = mc.player.currentScreenHandler.getCursorStack();
        int button = event.click.button();

        if (rmbDragging && button == 1 && !rmbDragStarted) {
            rmbDragStarted = true;
            CursorDragState.setRmbDragActive(true);
        }

        lastPointedSlot = pointedSlot;

        if (pointedSlot == null) return;

        if (button == 0 && lmbDragging) {
            ItemStack slotStack = pointedSlot.getStack();
            if (slotStack.isEmpty()) return;

            boolean shiftDown = isShiftDown();

            if (cursorStack.isEmpty()) {
                if (!shiftDown) return;
                clickSlot(screen, pointedSlot, 0, SlotActionType.QUICK_MOVE);
            } else {
                if (!areStacksCompatible(slotStack, cursorStack)) return;
                if (shiftDown) {
                    clickSlot(screen, pointedSlot, 0, SlotActionType.QUICK_MOVE);
                } else {
                    if (cursorStack.getCount() + slotStack.getCount() > cursorStack.getMaxCount()) return;
                    clickSlot(screen, pointedSlot, 0, SlotActionType.PICKUP);
                    if (!isCraftingOutput(pointedSlot)) {
                        clickSlot(screen, pointedSlot, 0, SlotActionType.PICKUP);
                    }
                }
            }
        } else if (button == 1 && rmbDragStarted) {
            rmbTweakMaybeClickSlot(screen, pointedSlot, cursorStack);
        }
    }

    @Override
    public void onMouseReleased(HandledScreenReleaseEvent event) {
        int button = event.click.button();
        if (button == 0) {
            lmbDragging = false;
        } else if (button == 1) {
            rmbDragging = false;
            rmbDragStarted = false;
            CursorDragState.setRmbDragActive(false);
        }
        lastPointedSlot = null;
    }

    // --- Helpers ---

    private void rmbTweakMaybeClickSlot(HandledScreen<?> screen, Slot slot, ItemStack cursorStack) {
        if (slot == null) return;
        if (!cursorStack.isEmpty()) return;
        if (isCraftingOutput(slot)) return;

        ItemStack slotStack = slot.getStack();
        if (!slotStack.isEmpty()) {
            if (!areStacksCompatible(slotStack, cursorStack)) return;
            if (slotStack.getCount() >= slot.getMaxItemCount()) return;
        }
        clickSlot(screen, slot, 1, SlotActionType.PICKUP);
    }

    private static void clickSlot(HandledScreen<?> screen, Slot slot, int button, SlotActionType actionType) {
        Access.clickSlot(screen, slot, button, 0, actionType);
    }

    private static boolean areStacksCompatible(ItemStack a, ItemStack b) {
        if (a.isEmpty() || b.isEmpty()) return true;
        return ItemStack.areItemsAndComponentsEqual(a, b);
    }

    private static boolean isCraftingOutput(Slot slot) {
        return slot.getClass().getName().contains("CraftingResult") ||
               slot.getClass().getName().contains("Result");
    }

    private static boolean isShiftDown() {
        long window = mc.getWindow().getHandle();
        return org.lwjgl.glfw.GLFW.glfwGetKey(window, org.lwjgl.glfw.GLFW.GLFW_KEY_LEFT_SHIFT) == org.lwjgl.glfw.GLFW.GLFW_PRESS
                || org.lwjgl.glfw.GLFW.glfwGetKey(window, org.lwjgl.glfw.GLFW.GLFW_KEY_RIGHT_SHIFT) == org.lwjgl.glfw.GLFW.GLFW_PRESS;
    }

    public void resetState() {
        lastPointedSlot = null;
        lmbDragging = false;
        rmbDragging = false;
        rmbDragStarted = false;
        CursorDragState.setRmbDragActive(false);
    }
}
