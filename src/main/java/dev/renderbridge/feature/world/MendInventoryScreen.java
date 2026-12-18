package dev.renderbridge.feature.world;

import dev.renderbridge.compat.PointerCapture;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import net.minecraft.client.input.KeyInput;
import net.minecraft.client.util.Window;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.screen.slot.Slot;
import net.minecraft.screen.slot.SlotActionType;
import org.lwjgl.glfw.GLFW;

/** Inventory input is owned by the transfer until it releases this screen. */
final class MendInventoryScreen extends InventoryScreen {
    private boolean ownsInput;
    private double pointerX;
    private double pointerY;

    MendInventoryScreen(PlayerEntity player) {
        super(player);
    }

    void takeInput(double mouseX, double mouseY) {
        movePointer(mouseX, mouseY);
        ownsInput = true;
        PointerCapture.take(this);
    }

    void hideNativePointer(Window window) {
        GLFW.glfwSetInputMode(window.getHandle(), GLFW.GLFW_CURSOR, GLFW.GLFW_CURSOR_HIDDEN);
    }

    void releaseInput(Window window) {
        if (!ownsInput) return;
        ownsInput = false;
        PointerCapture.release(this);
        if (GLFW.glfwGetInputMode(window.getHandle(), GLFW.GLFW_CURSOR) == GLFW.GLFW_CURSOR_HIDDEN) {
            GLFW.glfwSetInputMode(window.getHandle(), GLFW.GLFW_CURSOR, GLFW.GLFW_CURSOR_NORMAL);
        }
    }

    void movePointer(double x, double y) {
        pointerX = x;
        pointerY = y;
    }

    void movePointerOffSlots(Window window) {
        movePointer(window.getWidth() * 0.05, window.getHeight() * 0.1);
    }

    double pointerX() { return pointerX; }
    double pointerY() { return pointerY; }
    int left() { return x; }
    int top() { return y; }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        if (!ownsInput || client == null) {
            super.render(context, mouseX, mouseY, delta);
            return;
        }
        Window window = client.getWindow();
        int x = (int) (pointerX * window.getScaledWidth() / window.getWidth());
        int y = (int) (pointerY * window.getScaledHeight() / window.getHeight());
        super.render(context, x, y, delta);
        context.fill(x - 1, y - 1, x + 6, y + 2, 0xff181818);
        context.fill(x - 1, y + 2, x + 2, y + 7, 0xff181818);
        context.fill(x, y, x + 5, y + 1, 0xfff0f0f0);
        context.fill(x, y + 1, x + 1, y + 6, 0xfff0f0f0);
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        return ownsInput || super.mouseClicked(click, doubled);
    }

    @Override
    protected void onMouseClick(Slot slot, int slotId, int button, SlotActionType actionType) {
        if (!ownsInput) super.onMouseClick(slot, slotId, button, actionType);
    }

    @Override
    public boolean mouseReleased(Click click) {
        return ownsInput || super.mouseReleased(click);
    }

    @Override
    public boolean mouseDragged(Click click, double dx, double dy) {
        return ownsInput || super.mouseDragged(click, dx, dy);
    }

    @Override
    public void mouseMoved(double x, double y) {
        if (!ownsInput) super.mouseMoved(x, y);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        return ownsInput || super.mouseScrolled(x, y, horizontal, vertical);
    }

    @Override
    public boolean keyPressed(KeyInput input) {
        return ownsInput || super.keyPressed(input);
    }

    @Override
    public void removed() {
        try {
            super.removed();
        } finally {
            if (client != null) releaseInput(client.getWindow());
        }
    }
}
