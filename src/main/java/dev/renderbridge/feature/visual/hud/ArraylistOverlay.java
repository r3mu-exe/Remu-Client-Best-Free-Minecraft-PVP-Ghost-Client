package dev.renderbridge.feature.visual.hud;

import dev.renderbridge.compat.ModLogger;
import dev.renderbridge.compat.PanelCompat;
import dev.renderbridge.config.BooleanSettingEntry;
import dev.renderbridge.config.KeybindSettingEntry;
import dev.renderbridge.config.ModeSettingEntry;
import dev.renderbridge.config.NumberSettingEntry;
import dev.renderbridge.config.SettingEntry;
import dev.renderbridge.engine.DynamicLightingEngine;
import dev.renderbridge.event.events.PostHudListener;
import dev.renderbridge.feature.ActivationOnlyFeature;
import dev.renderbridge.feature.Feature;
import dev.renderbridge.feature.FeatureCategory;
import dev.renderbridge.feature.client.GlowOverlayFeature;
import dev.renderbridge.feature.visual.hud.list.StairsState;
import dev.renderbridge.feature.visual.hud.list.Text;
import dev.renderbridge.feature.visual.hud.list.TextColorSettings;
import dev.renderbridge.gui.kit.Colors;
import dev.renderbridge.gui.kit.Theme;
import dev.renderbridge.gui.kit.Transition;
import dev.renderbridge.gui.zxzx.api.utils.render.pipeline.ZxcvRenderer;
import dev.renderbridge.util.ProtectedText;
import dev.renderbridge.util.VeilHush;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Adin's ModuleList, with Remu's settings and Minecraft 1.21.11 render submission. */
public final class ArraylistOverlay extends Feature implements PostHudListener {
    private static final float MARGIN = 4f;
    private static final float HEIGHT = 12f;
    private static final float PADDING = 5f;
    private static final float EDGE_PADDING = 2f;
    private static final float GAP = 3f;
    private static final float RADIUS = 4f;
    private static final float TEXT_SIZE = 8f;
    private static final int BACKGROUND = 0xFF0F0F0F;
    private static final int DETAIL_TEXT = 0xFFE4E4E7;
    private static final int REVEAL_MILLIS = 200;
    private static final int LEGACY_BIND_INDEX = 15;
    private static final int LEGACY_PREFIX_INDEX = 22;
    private static final int LEGACY_OPACITY_INDEX = 24;
    private static final int LEGACY_ROW_COUNT = 27;

    enum Anchor { START, CENTER, END }

    private record Row(CharSequence name, CharSequence info, float width, float shown) {}

    private final BooleanSettingEntry prefix = new BooleanSettingEntry("Prefix", true)
        .setConfigKey("Details").setDescription("Show module details beside their names.");
    private final NumberSettingEntry size = new NumberSettingEntry("Scale", 50, 200, 100, 1)
        .setDescription("Set the size of the list as a percentage.");
    private final NumberSettingEntry backgroundOpacity = new NumberSettingEntry("Background opacity", 0, 100, 90, 1)
        .setDescription("Control how much of the game shows through the list. Set to 0 for text only.");
    private final ModeSettingEntry<Anchor> horizontal = new ModeSettingEntry<>("Horizontal anchor", Anchor.END, Anchor.class)
        .setDescription("Attach the list to the left, center, or right of the screen.");
    private final ModeSettingEntry<Anchor> vertical = new ModeSettingEntry<>("Vertical anchor", Anchor.START, Anchor.class)
        .setDescription("Attach the list to the top, center, or bottom of the screen.");
    private final NumberSettingEntry offsetX = new NumberSettingEntry("Horizontal offset", -1024, 1024, MARGIN, 1)
        .setDescription("Move the list horizontally from its anchor.");
    private final NumberSettingEntry offsetY = new NumberSettingEntry("Vertical offset", -1024, 1024, MARGIN, 1)
        .setDescription("Move the list vertically from its anchor.");
    private final TextColorSettings colors = new TextColorSettings();
    private final Map<Feature, Transition> reveals = new HashMap<>();

    public ArraylistOverlay() {
        super(
                ProtectedText.fromInts(new int[]{0x5F,0x65,0x7E,0x64,0x7B,0x77,0x59,0x5A,0x52}),
                ProtectedText.fromInts(new int[]{0x4D,0x7F,0x63,0x72,0x71,0x1B,0x55,0x5F,0x43,0x2D,0x2D,0x6D,0x2F,0x2D,0x19,0x13,0x02,0x02,0xF8,0xB5,0xFF,0xE4,0xE4,0xCC,0xDA,0xCA,0x84,0xB4,0xB4,0xF3,0xA9,0xE1,0x9D,0x9B,0x89,0x84,0x8C,0x37,0x30,0x6A,0x73,0x4C,0x40,0x42,0x47,0x4A,0x22,0x30,0x2C,0x2B,0x19,0x55,0x1E,0x02,0x13,0xED,0xB8}),
                -1,
                FeatureCategory.INTERFACE);
        addSettings(prefix, size, backgroundOpacity, horizontal, vertical, offsetX, offsetY);
        colors.settings().forEach(this::addSetting);
    }

    @Override
    public boolean isEnabledByDefault() { return true; }

    @Override
    public List<SettingEntry<?>> legacySettingOrder() {
        var entries = new ArrayList<SettingEntry<?>>(Collections.nCopies(LEGACY_ROW_COUNT, null));
        for (SettingEntry<?> setting : getSettings()) {
            if (setting instanceof KeybindSettingEntry key && key.isModuleKey()) {
                entries.set(LEGACY_BIND_INDEX, key);
            } else if (setting != prefix && setting != backgroundOpacity) {
                entries.add(setting);
            }
        }
        entries.set(LEGACY_PREFIX_INDEX, prefix);
        entries.set(LEGACY_OPACITY_INDEX, backgroundOpacity);
        return entries;
    }

    @Override
    public void onEnable() {
        eventBus.add(PostHudListener.class, this);
        super.onEnable();
    }

    @Override
    public void onDisable() {
        eventBus.remove(PostHudListener.class, this);
        super.onDisable();
    }

    @Override
    public void onPostHud(PostHudEvent event) {
        if (mc.player == null || mc.world == null || mc.options.hudHidden || VeilHush.mutesNativeHud()) return;
        if (mc.currentScreen != null && PanelCompat.isSettingsScreen(mc.currentScreen)) return;
        var renderer = ZxcvRenderer.getInstance();
        try {
            drawList(renderer);
            renderer.flush();
        } catch (RuntimeException failure) {
            renderer.finishFrame();
            ModLogger.err("HUD render error: " + failure.getMessage(), failure);
        }
    }

    private void drawList(ZxcvRenderer renderer) {
        Theme.update();
        float scale = GlowOverlayFeature.sidebarScale() * size.getValueFloat() / 100f;
        float textSize = TEXT_SIZE * scale;
        float padding = PADDING * scale;
        float edgePadding = EDGE_PADDING * scale;
        float gap = GAP * scale;
        List<Row> rows = new ArrayList<>();
        for (Feature module : DynamicLightingEngine.INSTANCE.getFeatureRegistry().getModules()) {
            if (module.isHidden() || module instanceof ActivationOnlyFeature) continue;
            Transition reveal = reveals.computeIfAbsent(module, key -> new Transition(key.isEnabled() ? 1f : 0f, REVEAL_MILLIS, Transition.Easing.EASE_OUT_EXPO));
            reveal.set(module.isEnabled() ? 1f : 0f);
            float shown = reveal.value();
            if (shown <= 0f) continue;
            CharSequence name = module.getName();
            CharSequence info = prefix.getValue() ? module.getHudInfo() : "";
            if (info == null) info = "";
            float width = Text.width(name, textSize) + (info.length() == 0 ? 0f : gap + Text.width(info, textSize));
            rows.add(new Row(name, info, width + padding + edgePadding, shown));
        }
        if (rows.isEmpty()) return;
        rows.sort(Comparator.comparingDouble(Row::width).reversed()
            .thenComparing((a, b) -> ProtectedText.compareIgnoreCase(a.name(), b.name())));
        var window = mc.getWindow();
        int screenWidth = window.getScaledWidth();
        int height = Math.max(1, Math.round(HEIGHT * scale));
        int radius = Math.round(RADIUS * scale);
        int[] widths = new int[rows.size()];
        int[] heights = new int[rows.size()];
        int[] tops = new int[rows.size()];
        int listHeight = 0;
        for (int i = 0; i < widths.length; i++) {
            widths[i] = Math.round(rows.get(i).width());
            heights[i] = Math.round(height * rows.get(i).shown());
            tops[i] = listHeight;
            listHeight += heights[i];
        }
        int listWidth = widths[0];
        int x = Math.round(position(horizontal.getMode(), offsetX.getValueFloat(), listWidth, screenWidth));
        int y = Math.round(position(vertical.getMode(), offsetY.getValueFloat(), Math.max(1, listHeight), window.getScaledHeight()));
        boolean rightAligned = horizontal.getMode() != Anchor.START;
        int edge = rightAligned ? x + listWidth : x;
        boolean flushSide = rightAligned ? edge >= screenWidth : edge <= 0;
        boolean flushTop = y <= 0;
        int background = Colors.withAlpha(BACKGROUND, backgroundOpacity.getValueFloat() / 100f);
        Text.ColorAt color = colors.colorAt(scale);
        int[] slides = new int[widths.length];
        for (int i = 0; i < widths.length; i++) slides[i] = Math.round((1f - rows.get(i).shown()) * widths[i]);
        int edges = (flushSide ? StairsState.FLUSH_INNER : 0) | (flushTop ? StairsState.FLUSH_TOP : 0);
        for (int i = 0; i < widths.length; i++) {
            if (heights[i] <= 0) continue;
            int above = neighbour(widths, heights, slides, i, -1);
            int below = neighbour(widths, heights, slides, i, 1);
            int innerX = rightAligned ? edge + slides[i] : edge - slides[i];
            StairsState.Row shape = new StairsState.Row(innerX, y + tops[i], widths[i], heights[i], above, below, radius,
                    edges, rightAligned, above == StairsState.NONE, below == StairsState.NONE);
            Row row = rows.get(i);
            int rowX = rightAligned ? innerX - widths[i] : innerX;
            if (!Colors.transparent(background)) {
                StairsState.draw(renderer, shape, Colors.withAlpha(background, row.shown()));
            }
            float textX = rowX + (rightAligned ? padding : edgePadding);
            float centerY = shape.y() + shape.height() * 0.5f;
            Text.drawCentered(renderer, row.name(), textX, centerY, textSize, color, row.shown());
            if (row.info().length() > 0) {
                Text.drawCentered(renderer, row.info(), textX + Text.width(row.name(), textSize) + gap,
                    centerY, textSize, DETAIL_TEXT, row.shown());
            }
        }
    }

    static float position(Anchor anchor, float offset, float size, float screen) {
        return switch (anchor) {
            case START -> offset;
            case CENTER -> (screen - size) * 0.5f + offset;
            case END -> screen - size - offset;
        };
    }

    static int neighbour(int[] widths, int[] heights, int[] slides, int index, int direction) {
        for (int j = index + direction; j >= 0 && j < widths.length; j += direction) {
            if (heights[j] <= 0) continue;
            int extent = widths[j] + slides[index] - slides[j];
            return extent > 0 ? extent : StairsState.NONE;
        }
        return StairsState.NONE;
    }
}
