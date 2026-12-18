package dev.renderbridge.bootstrap;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.entrypoint.PreLaunchEntrypoint;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Hides the payload from Mod Menu before Mod Menu reads its configuration.
 *
 * <p>Mod Menu keeps its hidden ids in the per-profile {@code config/modmenu.json}; a freshly
 * created profile starts with an empty list, so a manual entry does not survive a new instance.
 * This pre-launch hook runs in every profile before Mod Menu's client entrypoint and adds the
 * id to that profile's file. It is deliberately silent: a log line naming the mod would defeat
 * the hide, and a cosmetic failure must never stop the game.
 */
public final class ModMenuHider implements PreLaunchEntrypoint {
    private static final String MOD_ID = "renderbridge";
    private static final String CONFIG_FILE = "modmenu.json";
    private static final String HIDDEN_MODS = "hidden_mods";
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    @Override
    public void onPreLaunch() {
        try {
            if (!FabricLoader.getInstance().isModLoaded("modmenu")) {
                return;
            }
            ensureHidden(FabricLoader.getInstance().getConfigDir().resolve(CONFIG_FILE));
        } catch (Exception | LinkageError ignored) {
            // Cosmetic only: a broken config or a missing optional library must never turn
            // into a failed launch.
        }
    }

    /**
     * Adds {@link #MOD_ID} to {@code hidden_mods}, preserving every other key and id.
     *
     * @return true when the file was rewritten, false when it was already hidden or unreadable
     */
    static boolean ensureHidden(Path file) throws IOException {
        JsonObject root;
        if (Files.exists(file)) {
            try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                JsonElement parsed = JsonParser.parseReader(reader);
                if (!parsed.isJsonObject()) {
                    return false;
                }
                root = parsed.getAsJsonObject();
            } catch (JsonParseException malformed) {
                // Leave a broken file exactly as the user wrote it; Mod Menu will report it.
                return false;
            }
        } else {
            root = new JsonObject();
        }

        JsonElement current = root.get(HIDDEN_MODS);
        JsonArray hidden;
        if (current == null || current.isJsonNull()) {
            hidden = new JsonArray();
            root.add(HIDDEN_MODS, hidden);
        } else if (current.isJsonArray()) {
            hidden = current.getAsJsonArray();
        } else {
            return false;
        }

        for (JsonElement element : hidden) {
            if (element.isJsonPrimitive() && element.getAsJsonPrimitive().isString()
                    && MOD_ID.equals(element.getAsString())) {
                return false;
            }
        }

        hidden.add(MOD_ID);
        Path parent = file.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        try (Writer writer = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
            GSON.toJson(root, writer);
            writer.write(System.lineSeparator());
        }
        return true;
    }
}
