package dev.renderbridge.feature.attack.quell.keyboard;
public record InputKey(int code, boolean mouse) implements dev.renderbridge.feature.attack.quell.MinecraftAccess {
    public static final InputKey NONE = new InputKey(-1, false);
    public static final InputKey MOUSE_RIGHT = new InputKey(1, true);
    public static InputKey fromMouseCode(int code) { return new InputKey(code,true); }
    public static InputKey fromCode(int code) { return new InputKey(code,false); }
    public boolean isPressed() {
        return code >= 0 && (mouse
                ? org.lwjgl.glfw.GLFW.glfwGetMouseButton(CLIENT.getWindow().getHandle(), code) == 1
                : net.minecraft.client.util.InputUtil.isKeyPressed(CLIENT.getWindow(), code));
    }
}
