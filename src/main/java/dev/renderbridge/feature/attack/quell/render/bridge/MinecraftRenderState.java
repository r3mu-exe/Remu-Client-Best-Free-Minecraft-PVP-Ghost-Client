package dev.renderbridge.feature.attack.quell.render.bridge;
public final class MinecraftRenderState {
    public static boolean isConnectedToLocalServer(net.minecraft.client.MinecraftClient client) {
        return client != null && client.getServer() != null;
    }
    public static net.minecraft.client.gui.screen.Screen getScreen() {
        return net.minecraft.client.MinecraftClient.getInstance().currentScreen;
    }
    public static void setScreen(net.minecraft.client.gui.screen.Screen screen) {
        net.minecraft.client.MinecraftClient.getInstance().setScreen(screen);
    }
}
