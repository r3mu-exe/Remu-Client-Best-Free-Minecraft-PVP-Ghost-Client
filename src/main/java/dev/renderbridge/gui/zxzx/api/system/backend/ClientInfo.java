package dev.renderbridge.gui.zxzx.api.system.backend;

import net.minecraft.client.MinecraftClient;

public final class ClientInfo {
    public static final String MOD_ID = "renderbridge";
    public static final String CONFIG_PATH_THEMES = MinecraftClient.getInstance().runDirectory.toPath()
        .resolve("config").resolve("zxzx-themes").toString();
    private ClientInfo() {}
}
