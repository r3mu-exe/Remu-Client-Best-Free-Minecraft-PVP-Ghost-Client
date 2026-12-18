package dev.renderbridge.gui.zxzx.api.system.configs;

import dev.renderbridge.compat.ModLogger;
import dev.renderbridge.gui.zxzx.api.system.backend.ClientInfo;
import dev.renderbridge.gui.zxzx.client.ui.theme.Theme;
import dev.renderbridge.gui.zxzx.client.ui.theme.basic.CrimsonTheme;

import java.awt.Color;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Properties;

public final class ThemeManager {
    private static final ThemeManager INSTANCE = new ThemeManager();

    public static ThemeManager getInstance() { return INSTANCE; }

    private ThemeManager() {}

    public Theme load() {
        Theme theme = new CrimsonTheme().update();
        Path file = file();
        if (!Files.isRegularFile(file)) return theme;
        var colors = new Properties();
        try {
            for (String line : Files.readAllLines(file)) {
                int split = line.indexOf('=');
                if (split > 0) colors.setProperty(line.substring(0, split).trim(), line.substring(split + 1).trim());
            }
            for (Theme.ElementColor element : theme.getElementColors()) {
                String color = colors.getProperty(element.getName());
                if (color != null) {
                    try {
                        element.setColor(new Color(Integer.parseInt(color), true));
                    } catch (NumberFormatException ignored) {
                        // Keep Crimson's default for this color.
                    }
                }
            }
        } catch (IOException exception) {
            ModLogger.err("Could not load palette", exception);
        }
        return theme;
    }

    public void save(Theme theme) {
        Path file = file();
        var colors = new ArrayList<String>();
        colors.add("name=Crimson");
        for (Theme.ElementColor element : theme.getElementColors()) {
            colors.add(element.getName() + "=" + element.getColor().getRGB());
        }
        try {
            Files.createDirectories(file.getParent());
            Files.write(file, colors);
        } catch (IOException exception) {
            ModLogger.err("Could not save palette", exception);
        }
    }

    private static Path file() {
        return Path.of(ClientInfo.CONFIG_PATH_THEMES).resolve("Crimson.theme");
    }
}
