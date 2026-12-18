package dev.renderbridge.gui.zxzx.api.system.files;

import com.google.gson.Gson;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.Identifier;

import java.io.IOException;

public final class FileUtil {
    private static final Gson GSON = new Gson();

    public static Identifier getImage(String path) {
        return Identifier.of("renderbridge", "zxzx/images/" + path + ".png");
    }

    public static <T> T fromJsonToInstance(Identifier identifier, Class<T> type) {
        try (var reader = MinecraftClient.getInstance().getResourceManager().openAsReader(identifier)) {
            return GSON.fromJson(reader, type);
        } catch (IOException e) {
            throw new IllegalStateException("Cannot read UI resource " + identifier, e);
        }
    }

    private FileUtil() {}
}
