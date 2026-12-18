package dev.renderbridge.gui;

import dev.renderbridge.engine.DynamicLightingEngine;
import dev.renderbridge.compat.CompatFacade;
import dev.renderbridge.compat.ModLogger;
import dev.renderbridge.feature.client.AudioCueFeature;
import dev.renderbridge.compat.GleamCompat;
import dev.renderbridge.config.ConfigStore;
import dev.renderbridge.feature.FeatureCategory;
import dev.renderbridge.feature.Feature;
import dev.renderbridge.feature.client.GlowOverlayFeature;
import dev.renderbridge.gui.kit.NumberEditor;
import dev.renderbridge.config.BooleanSettingEntry;
import dev.renderbridge.config.ChoiceSettingEntry;
import dev.renderbridge.config.KeybindSettingEntry;
import dev.renderbridge.config.RangeSettingEntry;
import dev.renderbridge.config.ModeSettingEntry;
import dev.renderbridge.config.NumberSettingEntry;
import dev.renderbridge.config.SettingEntry;
import dev.renderbridge.config.StringSettingEntry;
import dev.renderbridge.render.nanovg.FontManager;
import dev.renderbridge.render.nanovg.Renderer;
import dev.renderbridge.render.nanovg.FrameManager;
import dev.renderbridge.util.ConfigCloud;
import dev.renderbridge.util.KeyUtils;
import dev.renderbridge.util.CharSequences;
import dev.renderbridge.util.ProtectedText;
import dev.renderbridge.util.VeilHush;
import dev.renderbridge.gui.search.SearchBarLayout;
import dev.renderbridge.gui.search.SearchQueryModel;
import dev.renderbridge.gui.kit.Icons;
import dev.renderbridge.gui.kit.RegistryPicker;
import dev.renderbridge.feature.attack.quell.settings.RegistryPickerSettingEntry;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.CharInput;
import net.minecraft.client.input.KeyInput;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.sound.SoundEvent;
import net.minecraft.text.Text;
import net.minecraft.util.math.MathHelper;
import org.lwjgl.glfw.GLFW;

import java.awt.Color;
import java.awt.Toolkit;
import java.awt.datatransfer.StringSelection;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

public final class SettingsScreen extends Screen implements ClientGuiScreen {
    private static final int COL_TEXT_OFF = 0xFF71717A;
    private static final float TEXT_SIZE = 9.0f;
    private static final float HEADER_TEXT_SIZE = 12.0f;
    private static List<Panel> panels;
    private static float alpha = 1.0f;
    private static float itemAlpha = 1.0f;
    private static int guiLeftLimit;
    private static int guiTopLimit;
    private static int guiWidthLimit = 800;
    private static int guiHeightLimit = 600;
    private static final Map<Object, double[]> animatedValues = new HashMap<>();
    private static final Map<RegistryPickerSettingEntry<?>, RegistryPicker> registryPickers = new IdentityHashMap<>();

    private static RegistryPicker registryPicker(RegistryPickerSettingEntry<?> setting) {
        return registryPickers.computeIfAbsent(setting,
            value -> new RegistryPicker(0, 0, 0, 0, 1.0F, value));
    }

    private static RegistryPicker openRegistryPicker() {
        for (RegistryPicker picker : registryPickers.values()) if (picker.capturesInput()) return picker;
        return null;
    }

    // Animation-state keys must NEVER be built from decoded module/setting names:
    // those Strings used to be retained here permanently and showed up in memory
    // string scans (System Informer/Process Hacker) even with the GUI closed.
    // Keys are now object identity + an int purpose, which contain no plaintext.
    private record AnimKey(Object ref, int kind) {
    }
    private static final int ANIM_EXPAND = 0;
    private static final int ANIM_HEADER = 1;
    private static final int ANIM_MODULE_HOVER = 2;
    private static final int ANIM_TOGGLE = 4;
    private static CharSequence tooltipDesc;
    /**
     * One tooltip bar per frame, at most. The hover description used to be able to reach
     * the NanoVG frame twice (a re-render of the same screen re-ran the draw while the
     * hover info was still set), which painted a second copy of the text — unbacked and
     * clipped — over the corner of the screen. The bar is now drawn once and the flag is
     * cleared at the start of every frame.
     */
    private static boolean tooltipDrawn;
    // Right-click targets for the config / search toggle. ProtectedText constants keep the
    // labels out of the constant pool and never materialise a PUA String in the heap.

    private static ConfigPanel configPanel;
    private static final String SEARCH_POSITION_KEY = "search_bar";
    private static final int SEARCH_BAR_WIDTH = 260;
    private static final int SEARCH_BAR_HEIGHT = 24;
    private static final int SEARCH_GRIP_WIDTH = 20;
    private static final int SEARCH_RESULTS_GAP = 4;
    private static final int SEARCH_RESULT_ROW_HEIGHT = 20;
    private static final int SEARCH_RESULTS_MAX_HEIGHT = 250;
    private static final SearchQueryModel searchModel = new SearchQueryModel();
    private static SearchBarLayout.Position searchPosition = new SearchBarLayout.Position(0, 0);
    private static int searchScroll;
    private static final Set<Object> hoverNow = new HashSet<>();
    private static final Set<Object> hoverPrev = new HashSet<>();

    // The panels screen has always had its own voice: higher pitched than the sidebar's hover (1.6
    // against 1.0), so the two layouts stay distinguishable. The <b>gains</b> are lifted with the
    // sidebar's, because the backup's numbers turned out to be a third of the loudness this
    // interface needs: at Volume 100 % these constants are exactly what is heard, and the old hover
    // at 0.15 was inaudible under the game ("sounds and volume bohot kaam hai 100 pe rakhne ke baad
    // bhi"). The clamp is 1.5 so the Volume row can push past the defaults.
    private static long lastSliderTick;
    private static long lastScrollSound;

    private static void playSound(SoundEvent sound, float volume, float pitch) {
        try {
            if (DynamicLightingEngine.mc == null || DynamicLightingEngine.mc.getSoundManager() == null) return;
            if (!AudioCueFeature.isActive()) return;
            float adjustedVolume = MathHelper.clamp(volume * AudioCueFeature.volumeScale(), 0.0F, GuiSoundOptions.MAX_VOLUME_SCALE);
            if (adjustedVolume <= 0.0F) return;
            DynamicLightingEngine.mc.getSoundManager().play(PositionedSoundInstance.ui(sound, pitch, adjustedVolume));
        } catch (Throwable t) {
            ModLogger.err("playSound error", t);
        }
    }

    private static void playHover() {
        playSound(ModSounds.resolve(AudioCueFeature.selectedHoverSound()), 0.65f, 1.6f);
    }

    private static void playSliderTick() {
        long now = System.currentTimeMillis();
        if (now - lastSliderTick > 90) {
            lastSliderTick = now;
            playSound(ModSounds.resolve(AudioCueFeature.selectedClickSound()), 0.50f, 1.3f);
        }
    }

    private static void playClick() {
        playSound(ModSounds.resolve(AudioCueFeature.selectedClickSound()), 0.9f, 1.0f);
    }

    private static void playKeypress() {
        playSound(ModSounds.resolve(GuiSoundOptions.defaultSoundId(GuiSoundOptions.SoundRole.KEYPRESS)), 0.70f, 1.0f);
    }

    private static void playScroll() {
        long now = System.currentTimeMillis();
        if (now - lastScrollSound < 45L) return;
        lastScrollSound = now;
        playSound(ModSounds.resolve(GuiSoundOptions.defaultSoundId(GuiSoundOptions.SoundRole.SCROLL)), 0.60f, 1.0f);
    }

    private static void playToggle(boolean on) {
        playSound(ModSounds.resolve(AudioCueFeature.selectedToggleSound(on)), on ? 0.95f : 0.85f, 1.0f);
    }

    // ---- Layout switcher -----------------------------------------------------------------
    /**
     * One-click exchange with the sidebar layout, drawn in the top-right corner. The choice
     * is the {@code GUI style} setting, so it survives a restart and can be flipped back
     * from the sidebar screen's swap button.
     */
    private static final String GUI_SWAP_ICON = "assets/renderbridge/gui/swap.png";
    private static final float SWAP_BUTTON_SIZE = 20.0F;
    private static final float SWAP_BUTTON_MARGIN = 10.0F;
    private static float swapButtonX = -1.0F;
    private static float swapButtonY = SWAP_BUTTON_MARGIN;

    private static void layoutSwapButton(float screenW) {
        swapButtonX = screenW - SWAP_BUTTON_SIZE - SWAP_BUTTON_MARGIN;
    }

    private static boolean inSwapButton(float mouseX, float mouseY) {
        if (swapButtonX < 0.0F) layoutSwapButton(canvasWidth());
        return mouseX >= swapButtonX && mouseX <= swapButtonX + SWAP_BUTTON_SIZE
            && mouseY >= swapButtonY && mouseY <= swapButtonY + SWAP_BUTTON_SIZE;
    }

    private void renderSwapButton(float screenW, int mouseX, int mouseY) {
        layoutSwapButton(screenW);
        boolean hovered = inSwapButton(mouseX, mouseY);
        if (hovered) {
            tooltipDesc = GuiText.SWAP_GUI;
            if (!hoverPrev.contains(GuiText.SWAP_GUI)) playHover();
            hoverNow.add(GuiText.SWAP_GUI);
        }
        int radius = Math.min(8, corner());
        if (hovered) {
            drawSmoothRoundedRect((int) swapButtonX, (int) swapButtonY,
                (int) SWAP_BUTTON_SIZE, (int) SWAP_BUTTON_SIZE, radius, alphaColor(accentColor(), 0.30f));
        } else {
            drawSmoothRoundedRect((int) swapButtonX, (int) swapButtonY,
                (int) SWAP_BUTTON_SIZE, (int) SWAP_BUTTON_SIZE, radius, alphaColor(GuiTheme.wash(0x1A)));
        }
        drawOutline((int) swapButtonX, (int) swapButtonY,
            (int) SWAP_BUTTON_SIZE, (int) SWAP_BUTTON_SIZE,
            hovered ? alphaColor(accentColor(), 0.90F) : alphaColor(GuiTheme.wash(0x24)));
        int icon = Renderer.loadImage(GUI_SWAP_ICON);
        if (icon <= 0) return;
        float inset = 4.0F;
        Renderer.drawImageTinted(icon, swapButtonX + inset, swapButtonY + inset,
            SWAP_BUTTON_SIZE - inset * 2.0F, SWAP_BUTTON_SIZE - inset * 2.0F,
            toColor(hovered ? accentColor() : textColor()));
    }

    private Panel draggingPanel;
    private boolean draggingConfigPanel;
    private boolean draggingSearchBar;
    private int dragOffsetX;
    private int dragOffsetY;	private SettingEntry<?> listeningKeybind;
	private Feature listeningModule;
	private StringSettingEntry editingString;
	private String editingContent = "";
	private final NumberEditor numberEditor = new NumberEditor();
	private record NumberTarget(SettingEntry<?> entry, String value, java.util.function.DoubleConsumer write) {}
	// Toggle-on-release press candidate: a row press becomes a click (toggle)
	// when the mouse is released on the same row. Modules are always kept in
	// alphabetical order — no drag-to-reorder.
	private GuiModule pressCandidate;
	private Panel pressCandidatePanel;
	/**
	 * Guards the module toggle performed on mouse release. Disabling a combat
	 * module makes it flush its own input pulses, which emits a synthetic mouse
	 * release straight back into this screen. Without this flag that nested
	 * release toggled the same module a second time (so Auto Mace looked likes it
	 * refused to turn off) and cleared the pending press candidate mid-flight,
	 * leaving the outer frame dereferencing null and crashing the game.
	 */
	private boolean resolvingModuleRelease;
	private final long openedAt = System.currentTimeMillis();

    public SettingsScreen() {
        super(Text.literal("Render Bridge"));
        panels = new ArrayList<>();
        initPanels();
        configPanel = new ConfigPanel(0, 0);
        configPanel.visible = false;
        searchModel.clear();
        searchModel.blur();
        searchScroll = 0;
        GleamCompat.register(screen -> {
            if (screen == this) {
                this.renderNanoVG();
            }
        });
    }

    private static Set<String> hiddenCategorySet() {
        String raw = GlowOverlayFeature.hiddenCategories.getValue().strip();
        if (raw.isEmpty()) return Set.of();
        return Arrays.stream(raw.split(","))
                .map(String::strip)
                .collect(Collectors.toSet());
    }

    private static String hiddenModulesRaw = "";
    private static Set<String> hiddenModulesParsed = Set.of();

    /**
     * The hidden-module names, parsed once per setting value.
     *
     * <p>This ran once per panel per frame - a split, a stream and a fresh {@code HashSet} for a
     * list that only changes when the user edits it in the settings menu.
     */
    private static Set<String> hiddenModuleSet() {
        String raw = GlowOverlayFeature.hiddenModules.getValue().strip();
        if (raw.equals(hiddenModulesRaw)) return hiddenModulesParsed;
        hiddenModulesRaw = raw;
        hiddenModulesParsed = raw.isEmpty()
            ? Set.of()
            : Arrays.stream(raw.split(",")).map(String::strip).collect(Collectors.toSet());
        return hiddenModulesParsed;
    }

    /**
     * Case-insensitive membership test for a decoded module/category name against the
     * hidden-name sets. Never encodes either side, so no deterministic ciphertext or
     * PUA String of a module name enters the heap.
     */
    private static boolean isHidden(Set<String> hidden, CharSequence name) {
        if (hidden.isEmpty()) return false;
        for (String entry : hidden) {
            if (ProtectedText.equalsIgnoreCase(name, entry)) return true;
        }
        return false;
    }

	private static void initPanels() {
		Set<String> hiddenCats = hiddenCategorySet();
		int x = 5;
		for (FeatureCategory category : FeatureCategory.values()) {
			if (isHidden(hiddenCats, category.name)) continue;
			// getModulesInCategory returns modules sorted A→B→C; panels keep that
			// order always (no persisted drag-reorder can override it).
			List<Feature> modules = DynamicLightingEngine.INSTANCE.getFeatureRegistry().getModulesInCategory(category);
			if (modules.isEmpty()) continue;
			Panel panel = new Panel(category.name, "p" + panels.size(), Icons.category(category).path(), x, 5);
			for (Feature module : modules) panel.addModule(new GuiModule(module));
			panels.add(panel);
			x += panelWidth() + panelGap();
		}
	}

    @Override
    protected void init() {
        if (client != null) {
            centerPanels();
            super.init();
        }
    }

    private void centerPanels() {
        if (panels.isEmpty()) return;
        int logicalW = Math.round(canvasWidth());
        int logicalH = Math.round(canvasHeight());
        Map<String, double[]> saved = null;
        if (DynamicLightingEngine.INSTANCE != null && DynamicLightingEngine.INSTANCE.getConfigManager() != null) {
            saved = DynamicLightingEngine.INSTANCE.getConfigManager().loadGuiPositions();
        }
        boolean anySaved = saved != null && !saved.isEmpty();
        int restoredPanelCount = 0;
        int[] defaultXs = PanelRowLayout.centeredXs(
            logicalW, panels.size(), panelWidth(), panelGap());
        int y = 4;
        for (int index = 0; index < panels.size(); index++) {
            Panel panel = panels.get(index);
            double[] pos = saved != null ? saved.get(panel.key) : null;
            if (pos != null) {
                // Values > 1.0 are legacy absolute canvas pixels; values <= 1.0 are
                // normalized fractions that scale with the current resolution.
                panel.x = (int) Math.round(pos[0] > 1.0 ? pos[0] : pos[0] * logicalW);
                panel.y = (int) Math.round(pos[1] > 1.0 ? pos[1] : pos[1] * logicalH);
                restoredPanelCount++;
            } else {
                panel.x = defaultXs[index];
                panel.y = y;
            }
        }
        if (!anySaved) {
            for (Panel panel : panels) panel.y = y;
        }
        if (restoredPanelCount == panels.size() && panelsShareOneRow()) {
            int[] restoredXs = new int[panels.size()];
            for (int index = 0; index < panels.size(); index++) restoredXs[index] = panels.get(index).x;
            int[] correctedXs = PanelRowLayout.ensureMinimumGaps(
                logicalW, restoredXs, panelWidth(), panelGap());
            for (int index = 0; index < panels.size(); index++) panels.get(index).x = correctedXs[index];
        }
        double[] cfgPos = saved != null ? saved.get(ConfigPanel.POS_KEY) : null;
        if (cfgPos != null) {
            configPanel.x = (int) Math.round(cfgPos[0] > 1.0 ? cfgPos[0] : cfgPos[0] * logicalW);
            configPanel.y = (int) Math.round(cfgPos[1] > 1.0 ? cfgPos[1] : cfgPos[1] * logicalH);
        } else {
            configPanel.x = Math.max(8, logicalW - configPanel.width() - 8);
            configPanel.y = 4;
        }
        SearchBarLayout.Position fallback = SearchBarLayout.defaultPosition(
            logicalW, logicalH, SEARCH_BAR_WIDTH, SEARCH_BAR_HEIGHT, 10);
        searchPosition = SearchBarLayout.clamp(
            SearchBarLayout.restore(saved != null ? saved.get(SEARCH_POSITION_KEY) : null,
                logicalW, logicalH, fallback),
            logicalW, logicalH, SEARCH_BAR_WIDTH, SEARCH_BAR_HEIGHT);
    }

    private void layoutPanelsTopCenter() {
        int[] xPositions = PanelRowLayout.centeredXs(
            Math.round(canvasWidth()), panels.size(), panelWidth(), panelGap());
        for (int index = 0; index < panels.size(); index++) {
            Panel panel = panels.get(index);
            panel.x = xPositions[index];
            panel.y = 4;
        }
    }

    private static boolean panelsShareOneRow() {
        if (panels == null || panels.size() < 2) return true;
        int rowY = panels.getFirst().y;
        for (Panel panel : panels) {
            if (Math.abs(panel.y - rowY) > 1) return false;
        }
        return true;
    }

    private static void saveGuiPositions() {
        if (DynamicLightingEngine.INSTANCE == null
                || DynamicLightingEngine.INSTANCE.getConfigManager() == null) return;
        Map<String, double[]> loaded = DynamicLightingEngine.INSTANCE.getConfigManager().loadGuiPositions();
        Map<String, double[]> positions = loaded == null ? new HashMap<>() : new HashMap<>(loaded);
        for (Panel panel : panels) {
            positions.put(panel.key, new double[]{panel.x / canvasWidth(), panel.y / canvasHeight()});
        }
        if (configPanel != null) {
            positions.put(ConfigPanel.POS_KEY,
                new double[]{configPanel.x / canvasWidth(), configPanel.y / canvasHeight()});
        }
        positions.put(SEARCH_POSITION_KEY, SearchBarLayout.normalize(searchPosition,
            Math.round(canvasWidth()), Math.round(canvasHeight())));
        DynamicLightingEngine.INSTANCE.getConfigManager().saveGuiPositions(positions);
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        // ClickGUI's Hide Vanilla HUD row is read by the loader's HUD mixin; publish it on the
        // frame so a click on the row takes effect without reopening the screen.
        GlowOverlayFeature.publishHudVisibility();
        super.render(context, mouseX, mouseY, delta);
    }

    /** Stream Proof's Click GUI family covers the vanilla dim as well as the panel itself. */
    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
        // The dim is vanilla drawing and can never move to the capture surface, so it only goes
        // away while the surface is actually carrying the panel - with no surface up the player
        // gets the ordinary screen, dim included.
        if (VeilHush.overlaysPanels()) return;
        super.renderBackground(context, mouseX, mouseY, delta);
    }

    public void renderNanoVG() {
        if (DynamicLightingEngine.mc.currentScreen != this) return;
        MinecraftClient mc = DynamicLightingEngine.mc;
        if (mc == null || mc.getWindow() == null) return;
        long handle = mc.getWindow().getHandle();
        int fbW = mc.getWindow().getFramebufferWidth();
        int fbH = mc.getWindow().getFramebufferHeight();
        if (handle == 0L || fbW <= 0 || fbH <= 0) return;
        try {
            FrameManager.beginFrame();
            if (!FrameManager.isInFrame()) return;
            // Both screens read the same palette, so they can never disagree about the theme.
            GuiTheme.syncFromSettings();
            alpha = fade();

            float screenW = canvasWidth();
            float screenH = canvasHeight();
            // MUST match currentMouseCanvasX() exactly (input side) — cursor pos is
            // window (logical) px but the NanoVG canvas is framebuffer px / canvasUnit,
            // so multiply by framebuffer/window ratio. A mismatch here makes hover and
            // clicks disagree on scaled displays (module toggle / right-click menu dead).
            int guiMouseX = currentMouseX();
            int guiMouseY = currentMouseY();

            if (GlowOverlayFeature.background.getValue()) {
                int capacity = MathHelper.clamp(GlowOverlayFeature.backgroundCapacity.getValueInt(), 0, 255);
                int topAlpha = Math.max(0, Math.min(255, capacity + 30));
                int botAlpha = Math.max(0, Math.min(255, capacity - 10));
                Renderer.drawRoundedRectGradient(0.0F, 0.0F, screenW, screenH, 0.0F,
                        alphaColor(rgba(12, 6, 22, topAlpha)),
                        alphaColor(rgba(5, 3, 12, botAlpha)));
            }

            float paneOpacity = windowOpacity();
            if (paneOpacity < 1.0F) {
                // A translucent window needs the game behind it to recede, otherwise the panels
                // are read as faint outlines floating over the world - the "washed out, not
                // glassy" report. The dim deepens exactly as far as the window's own alpha
                // drops, so a fully opaque window adds nothing.
                int backdrop = (int) ((1.0F - paneOpacity) * 160.0F);
                if (backdrop > 0) {
                    Renderer.drawRect(0.0F, 0.0F, screenW, screenH,
                        toColor(alphaColor(GuiTheme.withAlpha(0x000000, backdrop))));
                }
            }

            guiLeftLimit = 0;
            guiTopLimit = 0;
            guiWidthLimit = Math.round(screenW);
            guiHeightLimit = Math.round(screenH);

            keepPanelsInBounds();
            tooltipDrawn = false;
            hoverPrev.clear();
            hoverPrev.addAll(hoverNow);
            hoverNow.clear();
            if (configPanel != null && configPanel.visible) {
                Renderer.drawRect(0.0F, 0.0F, screenW, screenH, toColor(alphaColor(0xA0000000)));
                configPanel.consumePendingApply();
                configPanel.render(guiMouseX, guiMouseY);
            } else {
                if (configPanel != null) configPanel.consumePendingApply();
                for (Panel panel : panels) {
                    panel.render(guiMouseX, guiMouseY, listeningKeybind);
                }
                renderSearchResults(guiMouseX, guiMouseY);
                renderSearchBar(guiMouseX, guiMouseY);
            }
            for (RegistryPicker picker : registryPickers.values()) picker.drawLayer(guiMouseX, guiMouseY);
            renderSwapButton(screenW, guiMouseX, guiMouseY);
            for (Object key : hoverNow) {
            }
            if (tooltipDesc != null && !tooltipDrawn) {
                drawBottomTooltip(screenW, screenH, tooltipDesc);
                tooltipDrawn = true;
            }
            tooltipDesc = null;
            if (listeningKeybind != null) {
                Renderer.drawRect(0.0F, 0.0F, screenW, screenH, toColor(alphaColor(0xA0000000)));
                drawCenteredText("Press any key...", (int) (screenW / 2.0F), (int) (screenH / 2.0F), -1);
            }			if (editingString != null) {
				Renderer.drawRect(0.0F, 0.0F, screenW, screenH, toColor(alphaColor(0xA0000000)));
				drawCenteredText(editingContent + "_", (int) (screenW / 2.0F), (int) (screenH / 2.0F), -1);
			}
			if (numberEditor.active()) {
				Renderer.drawRect(0.0F, 0.0F, screenW, screenH, toColor(alphaColor(0xA0000000)));
				String value = numberEditor.text();
				int centerX = (int) (screenW / 2);
				int centerY = (int) (screenH / 2);
				int width = textWidth(value);
				int left = centerX - width / 2;
				if (numberEditor.selected() || numberEditor.invalid()) {
					int fill = numberEditor.invalid() ? 0xFF9A2738 : accentColor();
					Renderer.drawRoundedRect(left - 3, centerY - 3, Math.max(6, width + 6), 16, 3, toColor(fill));
				}
				drawCenteredText(value, centerX, centerY, -1);
				if (numberEditor.showCaret()) {
					int caret = left + textWidth(numberEditor.beforeCursor());
					Renderer.drawRect(caret, centerY, 1, 10, Color.WHITE);
				}
				drawCenteredText(numberEditor.invalid() ? "Enter a valid number" : "Enter to apply / Esc to cancel",
					centerX, centerY + 19, textColor());
			}
            FrameManager.endFrame();
        } catch (Throwable t) {
            // A throw mid-frame must not leave the canvas open (and, with Stream Proof's capture
            // surface, must not leave its target bound): the rest of the game would draw into it.
            FrameManager.endFrame();
            ModLogger.err("Settings render error: " + t.getMessage(), t);
        }
    }

    private static SearchBarLayout.Bounds searchBarBounds() {
        SearchBarLayout.Position rendered = renderedSearchPosition();
        return new SearchBarLayout.Bounds(rendered.x(), rendered.y(),
            SEARCH_BAR_WIDTH, SEARCH_BAR_HEIGHT);
    }

    private static boolean searchActive() {
        return !searchModel.query().isBlank();
    }

    private static List<GuiModule> searchResults() {
        if (!searchActive()) return List.of();
        Set<String> hiddenMods = hiddenModuleSet();
        List<GuiModule> results = new ArrayList<>();
        for (Panel panel : panels) {
            for (GuiModule module : panel.modules) {
                if (!isHidden(hiddenMods, module.module.getName())
                    && searchModel.matches(module.module.getName())) {
                    results.add(module);
                }
            }
        }
        return results;
    }

    private static int searchContentHeight(List<GuiModule> results) {
        if (results.isEmpty()) return SEARCH_RESULT_ROW_HEIGHT;
        int height = 0;
        for (GuiModule module : results) {
            height += SEARCH_RESULT_ROW_HEIGHT;
            if (searchModel.isExpanded(module)) height += module.contentHeight();
        }
        return height;
    }

    private static int searchResultsHeight() {
        if (!searchActive()) return 0;
        int availableBelow = Math.max(0,
            Math.round(canvasHeight()) - SEARCH_BAR_HEIGHT - SEARCH_RESULTS_GAP - 4);
        return Math.min(availableBelow,
            Math.min(SEARCH_RESULTS_MAX_HEIGHT, searchContentHeight(searchResults())));
    }

    private static SearchBarLayout.Position renderedSearchPosition() {
        int canvasW = Math.round(canvasWidth());
        int canvasH = Math.round(canvasHeight());
        if (!searchActive()) {
            return SearchBarLayout.clamp(searchPosition, canvasW, canvasH,
                SEARCH_BAR_WIDTH, SEARCH_BAR_HEIGHT);
        }
        return SearchBarLayout.clampWithDropdownBelow(searchPosition,
            canvasW, canvasH, SEARCH_BAR_WIDTH, SEARCH_BAR_HEIGHT,
            searchResultsHeight(), SEARCH_RESULTS_GAP);
    }

    private static SearchBarLayout.Bounds searchResultsBounds() {
        return SearchBarLayout.resultsBelow(renderedSearchPosition(), SEARCH_BAR_WIDTH,
            SEARCH_BAR_HEIGHT, searchResultsHeight(), SEARCH_RESULTS_GAP);
    }

    private void renderSearchResults(int mouseX, int mouseY) {
        if (!searchActive()) return;
        List<GuiModule> results = searchResults();
        SearchBarLayout.Bounds bounds = searchResultsBounds();
        int contentHeight = searchContentHeight(results);
        int maxScroll = Math.max(0, contentHeight - bounds.height());
        searchScroll = MathHelper.clamp(searchScroll, 0, maxScroll);

        drawGlow(bounds.x(), bounds.y(), bounds.width(), bounds.height());
        drawSmoothRoundedRect(bounds.x(), bounds.y(), bounds.width(), bounds.height(), 4, panelColor());
        drawGlassyOverlay(bounds.x(), bounds.y(), bounds.width(), bounds.height());
        drawOutline(bounds.x(), bounds.y(), bounds.width(), bounds.height(), outlineColor());

        if (results.isEmpty()) {
            drawCenteredText("No matching modules", bounds.x() + bounds.width() / 2,
                bounds.y() + 6, mutedColor());
            return;
        }

        int currentY = bounds.y() - searchScroll;
        for (GuiModule module : results) {
            int rowY = currentY;
            boolean rowVisible = rowY >= bounds.y() && rowY + SEARCH_RESULT_ROW_HEIGHT <= bounds.y() + bounds.height();
            boolean hovered = rowVisible && mouseX >= bounds.x() && mouseX <= bounds.x() + bounds.width()
                && mouseY >= rowY && mouseY < rowY + SEARCH_RESULT_ROW_HEIGHT;
            if (rowVisible) {
                if (hovered) {
                    drawSmoothRoundedRect(bounds.x() + 3, rowY + 2, bounds.width() - 6,
                        SEARCH_RESULT_ROW_HEIGHT - 4, 3, alphaColor(GuiTheme.wash(0x18)));
                    if (!hoverPrev.contains(module)) playHover();
                    hoverNow.add(module);
                }
                drawText(fit(module.module.getName(), bounds.width() - 58),
                    bounds.x() + 11, rowY + 6,
                    module.module.isEnabled() ? textColor() : offTextColor());
                String state = module.module.isEnabled() ? "ON" : "OFF";
                drawText(state, bounds.x() + bounds.width() - textWidth(state) - 9,
                    rowY + 6, module.module.isEnabled() ? accentColor() : mutedColor());
            }
            currentY += SEARCH_RESULT_ROW_HEIGHT;

            if (searchModel.isExpanded(module)) {
                int settingsTop = currentY;
                int settingsBottom = currentY + module.contentHeight();
                if (settingsBottom > bounds.y() && settingsTop < bounds.y() + bounds.height()) {
                    int visibleTop = Math.max(settingsTop, bounds.y());
                    int visibleBottom = Math.min(settingsBottom, bounds.y() + bounds.height());
                    drawSmoothRoundedRect(bounds.x() + 5, visibleTop, bounds.width() - 10,
                        visibleBottom - visibleTop, 3, alphaColor(settingsColor(), 0.82f));
                }
                int settingY = settingsTop + 4;
                for (SettingEntry<?> setting : module.module.getSettings()) {
                    if (!setting.isVisible()) continue;
                    if (settingY >= bounds.y() && settingY + settingHeight() <= bounds.y() + bounds.height()) {
                        renderSetting(module, setting, bounds.x() + 12, settingY,
                            bounds.width() - 24, mouseX, mouseY, setting == listeningKeybind);
                    }
                    settingY += settingHeight();
                }
                currentY = settingsBottom;
            }
        }

        if (maxScroll > 0) {
            int trackHeight = Math.max(1, bounds.height() - 8);
            int thumbHeight = Math.max(16, (int) (trackHeight * (bounds.height() / (double) contentHeight)));
            int travel = Math.max(1, trackHeight - thumbHeight);
            int thumbY = bounds.y() + 4 + (int) (travel * (searchScroll / (double) maxScroll));
            drawSmoothRoundedRect(bounds.x() + bounds.width() - 4, thumbY, 2, thumbHeight,
                1, alphaColor(accentColor(), 0.72f));
        }
    }

    private void renderSearchBar(int mouseX, int mouseY) {
        searchPosition = SearchBarLayout.clamp(searchPosition, Math.round(canvasWidth()),
            Math.round(canvasHeight()), SEARCH_BAR_WIDTH, SEARCH_BAR_HEIGHT);
        SearchBarLayout.Position rendered = renderedSearchPosition();
        int bx = rendered.x();
        int by = rendered.y();

        drawGlow(bx, by, SEARCH_BAR_WIDTH, SEARCH_BAR_HEIGHT);
        drawSmoothRoundedRect(bx, by, SEARCH_BAR_WIDTH, SEARCH_BAR_HEIGHT, panelColor());
        drawOutline(bx, by, SEARCH_BAR_WIDTH, SEARCH_BAR_HEIGHT,
            searchActive() ? alphaColor(accentColor(), 0.92f) : outlineColor());
        if (searchActive()) {
            // A flat accent underline; the gradient underline was one more place the hero
            // gradient showed up where it was not wanted.
            drawSmoothRoundedRect(bx + 7, by + SEARCH_BAR_HEIGHT - 3,
                SEARCH_BAR_WIDTH - SEARCH_GRIP_WIDTH - 14, 1, 1, alphaColor(accentColor(), 0.82f));
        }
        CharSequence label = searchModel.query().isEmpty()
            ? (searchModel.isFocused() ? "_" : GuiText.SEARCH_MODULES)
            : searchModel.query() + (searchModel.isFocused() ? "_" : "");
        drawText(fit(label, SEARCH_BAR_WIDTH - SEARCH_GRIP_WIDTH - 16), bx + 9, by + 8,
            searchModel.isFocused() ? textColor() : offTextColor());
        Renderer.drawRect(bx + SEARCH_BAR_WIDTH - SEARCH_GRIP_WIDTH, by + 4, 1,
            SEARCH_BAR_HEIGHT - 8, toColor(alphaColor(GuiTheme.wash(0x30))));
        drawCenteredText("::", bx + SEARCH_BAR_WIDTH - SEARCH_GRIP_WIDTH / 2, by + 8, textColor());
    }

    private boolean handleSearchResultsClick(int mouseX, int mouseY, int button, boolean doubled) {
        if (!searchActive()) return false;
        SearchBarLayout.Bounds bounds = searchResultsBounds();
        if (!bounds.contains(mouseX, mouseY)) return false;

        List<GuiModule> results = searchResults();
        int currentY = bounds.y() - searchScroll;
        for (GuiModule module : results) {
            boolean rowVisible = currentY >= bounds.y()
                && currentY + SEARCH_RESULT_ROW_HEIGHT <= bounds.y() + bounds.height();
            if (rowVisible && mouseY >= currentY && mouseY < currentY + SEARCH_RESULT_ROW_HEIGHT) {
                if (button == 0) {
                    module.module.toggle();
                    playToggle(module.module.isEnabled());
                } else if (button == 1) {
                    searchModel.toggleExpanded(module);
                    if (searchModel.isExpanded(module)) {
                        int overflow = currentY + SEARCH_RESULT_ROW_HEIGHT + module.contentHeight()
                            - (bounds.y() + bounds.height());
                        if (overflow > 0) searchScroll += overflow;
                    }
                    
                }
                return true;
            }
            currentY += SEARCH_RESULT_ROW_HEIGHT;

            if (searchModel.isExpanded(module)) {
                int settingsTop = currentY;
                int settingsBottom = currentY + module.contentHeight();
                int settingY = settingsTop + 4;
                for (SettingEntry<?> setting : module.module.getSettings()) {
                    if (!setting.isVisible()) continue;
                    boolean settingVisible = settingY >= bounds.y()
                        && settingY + settingHeight() <= bounds.y() + bounds.height();
                    if (settingVisible && mouseY >= settingY && mouseY < settingY + settingHeight()
                        && mouseX >= bounds.x() + 12 && mouseX <= bounds.x() + bounds.width() - 12
                        && clickSetting(module, setting, button, doubled, mouseX, mouseY, settingY,
                            bounds.x() + 12, bounds.width() - 24,
                            this::beginListening, this::beginStringEdit, this::beginNumberEdit)) {
                        return true;
                    }
                    settingY += settingHeight();
                }
                currentY = settingsBottom;
            }
        }
        return true;
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        if (numberEditor.active()) {
            numberEditor.blur();
            return true;
        }
        // Ignore clicks produced by our own input pulses (Auto Mace and friends):
        // a synthetic pulse must never toggle a module row, otherwise a module
        // that keeps pulsing makes its own off-switch unreachable.
        if (CompatFacade.shouldSuppressVanillaAction()) return false;
        if (CompatFacade.isSyntheticMouseEvent()) return false;
        int mouseX = currentMouseX();
        int mouseY = currentMouseY();
        int button = click.button();
        RegistryPicker openPicker = openRegistryPicker();
        if (openPicker != null && openPicker.click(mouseX, mouseY, button)) return true;
        if (captureMouseKeybind(button)) {
            return true;
        }
        // The side buttons have a purpose instead of none - they used to do nothing at all here.
        // Mouse 5 is the right mouse button's alias (the gesture that opens a module's settings and
        // a config panel's actions), mouse 4 is Back, which closes the config panel when it is up.
        if (button == KeyUtils.SIDE_FORWARD) {
            button = GLFW.GLFW_MOUSE_BUTTON_RIGHT;
        } else if (button == KeyUtils.SIDE_BACK) {
            if (configPanel != null && configPanel.visible) {
                configPanel.saveOnClose();
                configPanel.visible = false;
                
            }
            return true;
        }
        if (button == 0 && inSwapButton(mouseX, mouseY)) {
            
            GuiScreenFactory.swap(true);
            return true;
        }
        // ConfigPanel is centered overlay — no drag
        if (configPanel != null && configPanel.visible && configPanel.mouseClicked(mouseX, mouseY, button)) return true;
        if (handleSearchResultsClick(mouseX, mouseY, button, doubled)) return true;
        SearchBarLayout.Bounds searchBar = searchBarBounds();
		if (searchBar.contains(mouseX, mouseY) && button == 0) {
			if (mouseX >= searchBar.x() + searchBar.width() - SEARCH_GRIP_WIDTH) {
				searchPosition = renderedSearchPosition();
				draggingSearchBar = true;
				dragOffsetX = mouseX - searchPosition.x();
				dragOffsetY = mouseY - searchPosition.y();
			} else {
				searchModel.focus();
			}
			return true;
		}
		searchModel.blur();
		pressCandidate = null;
		pressCandidatePanel = null;
		for (Panel panel : panels) {
			if (panel.isHeaderHovered(mouseX, mouseY) && button == 0) {
				draggingPanel = panel;
				dragOffsetX = mouseX - panel.x;
				dragOffsetY = mouseY - panel.y;
				return true;
			}
			boolean handled = panel.mouseClicked(mouseX, mouseY, button, doubled, this::beginListening, this::beginStringEdit, this::beginNumberEdit);
			if (panel.pressCandidate != null) {
				pressCandidate = panel.pressCandidate;
				pressCandidatePanel = panel;
			}
			if (handled) return true;
		}
		return super.mouseClicked(click, doubled);
    }    @Override
	public boolean mouseReleased(Click click) {
		// Nested release produced by the toggle below (see resolvingModuleRelease).
		if (resolvingModuleRelease) return false;
		if (CompatFacade.shouldSuppressVanillaAction()) return false;
		if (CompatFacade.isSyntheticMouseEvent()) return false;
		// Take the candidate first and clear the fields before toggling: whatever
		// the toggle emits must not be able to re-enter this branch.
		GuiModule candidate = pressCandidate;
		pressCandidate = null;
		pressCandidatePanel = null;
		if (candidate != null && candidate.module != null) {
			resolvingModuleRelease = true;
			try {
				candidate.module.toggle();
				playToggle(candidate.module.isEnabled());
			} finally {
				resolvingModuleRelease = false;
			}
		}
		draggingPanel = null;
		draggingConfigPanel = false;
		draggingSearchBar = false;
		for (Panel panel : panels) panel.releaseSliders();
		if (DynamicLightingEngine.INSTANCE != null && DynamicLightingEngine.INSTANCE.getConfigManager() != null) {
			saveGuiPositions();
		}
		return super.mouseReleased(click);
	}    @Override
	public boolean mouseDragged(Click click, double deltaX, double deltaY) {
        if (CompatFacade.isSyntheticMouseEvent()) return false;
        int mouseX = currentMouseX();
        int mouseY = currentMouseY();
		if (draggingSearchBar) {
			searchPosition = SearchBarLayout.clamp(
				new SearchBarLayout.Position(mouseX - dragOffsetX, mouseY - dragOffsetY),
				Math.round(canvasWidth()), Math.round(canvasHeight()), SEARCH_BAR_WIDTH, SEARCH_BAR_HEIGHT);
			return true;
		}
		// ConfigPanel is centered overlay — no drag
		if (draggingPanel != null) {
			draggingPanel.x = mouseX - dragOffsetX;
			draggingPanel.y = mouseY - dragOffsetY;
			return true;
		}
		for (Panel panel : panels) {
			if (panel.drag(mouseX)) return true;
		}
		return super.mouseDragged(click, deltaX, deltaY);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        int guiMouseX = currentMouseX();
        int guiMouseY = currentMouseY();
        RegistryPicker openPicker = openRegistryPicker();
        if (openPicker != null && openPicker.mouseScrolled(guiMouseX, guiMouseY, verticalAmount)) return true;
        if (controlDown()) {
            adjustGuiScale(verticalAmount);
            return true;
        }
        if (searchActive()) {
            SearchBarLayout.Bounds results = searchResultsBounds();
            if (results.contains(guiMouseX, guiMouseY)) {
                int maxScroll = Math.max(0, searchContentHeight(searchResults()) - results.height());
                int previousScroll = searchScroll;
                searchScroll = MathHelper.clamp(
                    searchScroll - (int) Math.round(verticalAmount * GlowOverlayFeature.scrollSpeed.getValue()),
                    0, maxScroll);
                playScroll();
                return true;
            }
        }
        if (configPanel != null && configPanel.visible && configPanel.scroll(guiMouseX, guiMouseY, verticalAmount)) {
            playScroll();
            
            return true;
        }
        for (Panel panel : panels) {
            if (panel.scroll(guiMouseX, guiMouseY, verticalAmount)) {
                playScroll();
                
                return true;
            }
        }
        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    @Override
    public boolean keyPressed(KeyInput keyInput) {
        int keyCode = keyInput.key();
        if (numberEditor.key(keyCode, keyInput.modifiers())) return true;
        RegistryPicker openPicker = openRegistryPicker();
        if (openPicker != null && openPicker.key(keyCode, keyInput.modifiers())) return true;
        if (listeningKeybind instanceof KeybindSettingEntry keybindSetting) {
            setKeybind(keybindSetting, keyCode == GLFW.GLFW_KEY_ESCAPE ? -1 : keyCode);
            listeningKeybind = null;
            listeningModule = null;
            
            return true;
        }
        if (searchModel.isFocused()) {
            if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
                searchModel.escape();
                searchScroll = 0;
                return true;
            }
            if (keyCode == GLFW.GLFW_KEY_BACKSPACE) {
                searchModel.backspace();
                searchScroll = 0;
                
                return true;
            }
            if (keyCode == GLFW.GLFW_KEY_V && (keyInput.modifiers() & GLFW.GLFW_MOD_CONTROL) != 0) {
                searchModel.paste(DynamicLightingEngine.mc.keyboard.getClipboard());
                searchScroll = 0;
                
                return true;
            }
            if (keyCode == GLFW.GLFW_KEY_ENTER) {
                searchModel.blur();
                return true;
            }
            return true;
        }
        if (configPanel != null && configPanel.editingConfigName) {
            if (keyCode == GLFW.GLFW_KEY_ESCAPE || keyCode == GLFW.GLFW_KEY_ENTER) {
                configPanel.editingConfigName = false;
                return true;
            }
            if (keyCode == GLFW.GLFW_KEY_BACKSPACE && !configPanel.configName.isEmpty()) {
                configPanel.configName = configPanel.configName.substring(0, configPanel.configName.length() - 1);
                
                return true;
            }
            if (keyCode == GLFW.GLFW_KEY_V && (keyInput.modifiers() & GLFW.GLFW_MOD_CONTROL) != 0) {
                configPanel.configName += DynamicLightingEngine.mc.keyboard.getClipboard();
                
                return true;
            }
            return true;
        }
        if (configPanel != null && configPanel.editingShareCode) {
            if (keyCode == GLFW.GLFW_KEY_ESCAPE || keyCode == GLFW.GLFW_KEY_ENTER) {
                configPanel.editingShareCode = false;
                return true;
            }
            if (keyCode == GLFW.GLFW_KEY_BACKSPACE && !configPanel.shareCode.isEmpty()) {
                configPanel.shareCode = configPanel.shareCode.substring(0, configPanel.shareCode.length() - 1);
                
                return true;
            }
            if (keyCode == GLFW.GLFW_KEY_V && (keyInput.modifiers() & GLFW.GLFW_MOD_CONTROL) != 0) {
                configPanel.shareCode += DynamicLightingEngine.mc.keyboard.getClipboard().toUpperCase();
                
                return true;
            }
            return true;
        }
		if (editingString != null) {
			if (keyCode == GLFW.GLFW_KEY_ESCAPE || keyCode == GLFW.GLFW_KEY_ENTER) {
				editingString.setValue(editingContent.strip());
				editingString = null;
				editingContent = "";
				return true;
			}
			if (keyCode == GLFW.GLFW_KEY_BACKSPACE && !editingContent.isEmpty()) {
				editingContent = editingContent.substring(0, editingContent.length() - 1);
				
				return true;
			}
			if (keyCode == GLFW.GLFW_KEY_V && (keyInput.modifiers() & GLFW.GLFW_MOD_CONTROL) != 0) {
				editingContent += DynamicLightingEngine.mc.keyboard.getClipboard();
				
				return true;
			}
		}
        if (configPanel != null && configPanel.visible) {
            configPanel.saveOnClose();
            configPanel.visible = false;
            
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            close();
            return true;
        }
        return super.keyPressed(keyInput);
    }

    @Override
    public boolean charTyped(CharInput charInput) {
        if (numberEditor.active()) {
            if (charInput.isValidChar()) numberEditor.type(charInput.asString());
            return true;
        }
        RegistryPicker openPicker = openRegistryPicker();
        if (openPicker != null && charInput.isValidChar()) {
            String typed = charInput.asString();
            for (int i = 0; i < typed.length(); i++) openPicker.typed(typed.charAt(i));
            return true;
        }
        if (searchModel.isFocused() && charInput.isValidChar()) {
            searchModel.paste(charInput.asString());
            searchScroll = 0;
            playKeypress();
            
            return true;
        }
        if (configPanel != null && configPanel.editingConfigName && charInput.isValidChar()) {
            configPanel.configName += charInput.asString();
            playKeypress();
            
            return true;
        }
        if (configPanel != null && configPanel.editingShareCode && charInput.isValidChar()) {
            configPanel.shareCode += charInput.asString().toUpperCase();
            playKeypress();
            
            return true;
        }
		if (editingString != null && charInput.isValidChar()) {				editingContent += charInput.asString();
				playKeypress();
			
			return true;
		}
		return super.charTyped(charInput);
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    @Override
    public void close() {
        DynamicLightingEngine.INSTANCE.getFeatureRegistry().getModule(GlowOverlayFeature.class).setEnabledStatus(false);
        onGuiClose();
    }

    @Override
    public void requestClose() {
        // This layout has no exit animation, so its own close() is the whole teardown. The hook
        // exists so the module's off-switch asks the screen to close instead of tearing it down
        // from the outside - on the sidebar that is the difference between an animated exit and
        // the interface vanishing in one frame.
        close();
    }

    @Override
	public void onGuiClose() {
		if (listeningKeybind instanceof KeybindSettingEntry keybindSetting) keybindSetting.setListening(false);
		listeningKeybind = null;
		listeningModule = null;
		editingString = null;
		editingContent = "";
		numberEditor.cancel();
		pressCandidate = null;
		pressCandidatePanel = null;
		searchModel.blur();
		draggingSearchBar = false;
		DynamicLightingEngine.INSTANCE.getProfileManager().saveProfile();
		DynamicLightingEngine.INSTANCE.getConfigManager().saveMainConfig();
		saveGuiPositions();
		
		DynamicLightingEngine.mc.setScreenAndRender(DynamicLightingEngine.INSTANCE.previousScreen);
		GleamCompat.unregister();
	}

    private void beginListening(GuiModule module, SettingEntry<?> setting) {
        if (setting instanceof KeybindSettingEntry keybindSetting) {
            if (listeningKeybind instanceof KeybindSettingEntry oldKeybind) oldKeybind.setListening(false);
            listeningModule = module.module;
            listeningKeybind = keybindSetting;
            keybindSetting.setListening(true);
        }
    }	private void beginStringEdit(StringSettingEntry setting) {
		editingString = setting;
		editingContent = setting.getValue();
	}

    private void beginNumberEdit(NumberTarget target) {
        numberEditor.start(target.entry(), target.value(), target.write());
    }

    private void setKeybind(KeybindSettingEntry keybindSetting, int key) {
        keybindSetting.setKey(key);
        keybindSetting.setListening(false);
        if (keybindSetting.isModuleKey() && listeningModule != null) listeningModule.setKey(key);
    }

    /** Captures every GLFW mouse button, including middle and side buttons. */
    @Override
    public boolean captureMouseKeybind(int button) {
        if (!(listeningKeybind instanceof KeybindSettingEntry keybindSetting)) {
            return false;
        }
        if (button < GLFW.GLFW_MOUSE_BUTTON_1 || button > GLFW.GLFW_MOUSE_BUTTON_LAST) {
            return false;
        }
        setKeybind(keybindSetting, mouseButtonKey(button));
        listeningKeybind = null;
        listeningModule = null;
        return true;
    }

    private static int mouseButtonKey(int button) {
        return switch (button) {
            case 0 -> 0;
            case 1 -> 1;
            case 2 -> 2;
            default -> button;
        };
    }

    private float fade() {
        float progress = Math.min(1.0f, (System.currentTimeMillis() - openedAt) / 150.0f);
        return smooth(progress);
    }

    private int currentMouseX() {
        return currentMouseCanvasX(true);
    }

    private int currentMouseY() {
        return currentMouseCanvasX(false);
    }

    /**
     * Converts the OS cursor position to NanoVG canvas coordinates.
     * The canvas is drawn in framebuffer pixels scaled by (guiScale * REF_SCALE), while
     * GLFW cursor positions are in window (logical) pixels. On scaled displays these
     * differ, which made clicks/drags land at the wrong place. We multiply by the
     * framebuffer/window ratio first so input matches the render transform exactly.
     */
    private static int currentMouseCanvasX(boolean xAxis) {
        if (DynamicLightingEngine.mc == null || DynamicLightingEngine.mc.getWindow() == null) return 0;
        long handle = DynamicLightingEngine.mc.getWindow().getHandle();
        double[] cursorX = new double[1];
        double[] cursorY = new double[1];
        GLFW.glfwGetCursorPos(handle, cursorX, cursorY);
        // BUG FIX: Use separate arrays for width/height — passing the same array
        // to both params causes the C function to overwrite width with height,
        // giving wrong scale on non-uniform DPI displays.
        int[] fbW = new int[1];
        int[] fbH = new int[1];
        GLFW.glfwGetFramebufferSize(handle, fbW, fbH);
        int[] wW = new int[1];
        int[] wH = new int[1];
        GLFW.glfwGetWindowSize(handle, wW, wH);
        double scaleX = (double) fbW[0] / Math.max(1, wW[0]);
        double scaleY = (double) fbH[0] / Math.max(1, wH[0]);
        double value = xAxis ? cursorX[0] * scaleX : cursorY[0] * scaleY;
        return (int) Math.round(value / canvasUnit());
    }

    private static float canvasUnit() {
        return renderScale() * FrameManager.REF_SCALE;
    }

    private static float renderScale() {
        return GlowOverlayFeature.guiScale.getValueFloat();
    }

    private static boolean controlDown() {
        if (DynamicLightingEngine.mc == null || DynamicLightingEngine.mc.getWindow() == null) return false;
        long window = DynamicLightingEngine.mc.getWindow().getHandle();
        return GLFW.glfwGetKey(window, GLFW.GLFW_KEY_LEFT_CONTROL) == GLFW.GLFW_PRESS
            || GLFW.glfwGetKey(window, GLFW.GLFW_KEY_RIGHT_CONTROL) == GLFW.GLFW_PRESS;
    }

    private void adjustGuiScale(double wheelAmount) {
        double previousScale = GlowOverlayFeature.guiScale.getValue();
        double nextScale = GuiScaleController.adjust(previousScale, wheelAmount);
        if (Math.abs(nextScale - previousScale) < 0.0001) return;

        double oldWidth = canvasWidth();
        double oldHeight = canvasHeight();
        double[] configRatio = configPanel == null ? null
            : new double[]{configPanel.x / oldWidth, configPanel.y / oldHeight};
        double[] searchRatio = new double[]{searchPosition.x() / oldWidth, searchPosition.y() / oldHeight};

        GlowOverlayFeature.guiScale.setValue(nextScale);
        int newWidth = Math.round(canvasWidth());
        int newHeight = Math.round(canvasHeight());
        guiWidthLimit = newWidth;
        guiHeightLimit = newHeight;
        if (configPanel != null && configRatio != null) {
            configPanel.x = (int) Math.round(configRatio[0] * newWidth);
            configPanel.y = (int) Math.round(configRatio[1] * newHeight);
        }
        searchPosition = SearchBarLayout.clamp(
            new SearchBarLayout.Position(
                (int) Math.round(searchRatio[0] * newWidth),
                (int) Math.round(searchRatio[1] * newHeight)),
            newWidth, newHeight, SEARCH_BAR_WIDTH, SEARCH_BAR_HEIGHT);
        keepPanelsInBounds();
        layoutPanelsTopCenter();
        
    }

    private static float canvasWidth() {
        return Math.max(1.0f, (float) DynamicLightingEngine.mc.getWindow().getFramebufferWidth() / (renderScale() * FrameManager.REF_SCALE));
    }

    private static float canvasHeight() {
        return Math.max(1.0f, (float) DynamicLightingEngine.mc.getWindow().getFramebufferHeight() / (renderScale() * FrameManager.REF_SCALE));
    }

    private static int panelWidth() {
        return MathHelper.clamp(GlowOverlayFeature.panelWidth.getValueInt(), 100, 260);
    }

    private static int panelGap() {
        return MathHelper.clamp(GlowOverlayFeature.panelGap.getValueInt(), 0, 24);
    }

    private static int headerHeight() {
        return MathHelper.clamp(GlowOverlayFeature.headerHeight.getValueInt(), 14, 32);
    }

    private static int moduleHeight() {
        return MathHelper.clamp(GlowOverlayFeature.moduleHeight.getValueInt(), 12, 26);
    }

    private static int settingHeight() {
        return MathHelper.clamp(GlowOverlayFeature.settingHeight.getValueInt(), 14, 26);
    }

    private static int corner() {
        if (!GlowOverlayFeature.roundedCorners.getValue()) return 0;
        return MathHelper.clamp(GlowOverlayFeature.roundQuads.getValueInt(), 1, 10);
    }

    private void keepPanelsInBounds() {
        for (Panel panel : panels) {
            int minX = guiLeftLimit + 8;
            int maxX = Math.max(minX, guiWidthLimit - panel.width() - 4);
            int minY = guiTopLimit + 4;
            int maxY = Math.max(minY, guiHeightLimit - panel.getHeight() - 4);
            panel.x = MathHelper.clamp(panel.x, minX, maxX);
            panel.y = MathHelper.clamp(panel.y, minY, maxY);
        }
        if (configPanel != null) {
            int minX = guiLeftLimit + 8;
            int maxX = Math.max(minX, guiWidthLimit - configPanel.width() - 4);
            int minY = guiTopLimit + 4;
            int maxY = Math.max(minY, guiHeightLimit - configPanel.getHeight() - 4);
            configPanel.x = MathHelper.clamp(configPanel.x, minX, maxX);
            configPanel.y = MathHelper.clamp(configPanel.y, minY, maxY);
        }
    }

    private static float smooth(float value) {
        return value * value * (3.0f - 2.0f * value);
    }

    private static int alphaColor(int color) {
        return alphaColor(color, itemAlpha);
    }

    private static int alphaColor(int color, float factor) {
        int colorAlpha = color >>> 24;
        int outAlpha = MathHelper.clamp((int) ((float) colorAlpha * alpha * factor), 0, 255);
        return outAlpha << 24 | color & 0xFFFFFF;
    }

    // -------------------------------------------------------------------------------
    // Palette: the website's, fixed. Every colour comes from GuiTheme so this screen and
    // the sidebar can never drift apart, and a stored palette cannot repaint either one.
    // Opacity is the only value that still comes from a setting.
    // -------------------------------------------------------------------------------

    private static int accentColor() {
        return GuiTheme.accent();
    }

    /** Panel body: the theme's background, which is near-black in the dark palette. */
    private static int panelColor() {
        return GuiTheme.withAlpha(GuiTheme.SITE_BG, MathHelper.clamp(GlowOverlayFeature.alphaWindow.getValueInt(), 60, 255));
    }

    private static int settingsColor() {
        return GuiTheme.withAlpha(GuiTheme.SITE_BG, MathHelper.clamp(GlowOverlayFeature.settingsAlpha.getValueInt(), 60, 255));
    }

    /** The category bar, one step above the body so it reads as a title. */
    private static int headerColor() {
        return GuiTheme.withAlpha(GuiTheme.SITE_SURFACE, MathHelper.clamp(GlowOverlayFeature.alphaWindow.getValueInt(), 60, 255));
    }

    /**
     * How opaque the window itself is, 0-1, from the Window Alpha setting.
     *
     * <p>The panels screen's own furniture - the drop shadow, the hover lift, the backdrop - is
     * scaled by this. Drawn at full strength around a nearly clear panel, the shadow was the
     * only thing left of the window: a black halo with nothing inside it.
     */
    private static float windowOpacity() {
        return MathHelper.clamp(GlowOverlayFeature.alphaWindow.getValueInt(), 60, 255) / 255.0F;
    }

    private static int outlineColor() {
        return GuiTheme.border(GuiTheme.BORDER_ALPHA);
    }

    private static int textColor() {
        return GuiTheme.text();
    }

    private static int mutedColor() {
        return GuiTheme.body();
    }

    private static int trackColor() {
        // Same value as the sidebar's control/field fill, so inputs and slider tracks match.
        return GuiTheme.border(255);
    }

    private static int hoverColor() {
        return GuiTheme.hover();
    }

    private static int hoverColor(float progress) {
        return GuiTheme.hover(progress);
    }

    /**
     * The halo behind a primary button.
     *
     * <p>It used to be a white wash, which turned into a pale smear around every button once
     * the window was translucent - the "weird white glow" look. It carries the accent now, so
     * it reads as the button lifting rather than as light leaking out of it.
     */
    private static int glowColor() {
        // Scaled by the window's own opacity: a glow behind a nearly clear control tints it,
        // which is what made the search bar go pink at a low Window Alpha.
        return GuiTheme.accent(GuiTheme.GLOW_ALPHA / 255.0f * windowOpacity());
    }

    /**
     * The label of a disabled control.
     *
     * <p>A fixed mid grey is legible on the dark palette and washes out on the light one, where
     * it reads as an empty row rather than as a disabled one.
     */
    private static int offTextColor() {
        return GuiTheme.LIGHT ? 0xFF1A1A1A : COL_TEXT_OFF;
    }

    /**
     * The corner radius of a module row - one value for the wash, its outline and its hover.
     *
     * <p>These used to disagree (`accentFill` capped at 6, `drawOutline` used
     * {@code min(corner(), height / 2)} = 9 at roundness 10), so the wash's rounded corners poked
     * out past the outline and every enabled row showed four little coloured squares.
     */
    private static int moduleRowRadius(int rectHeight) {
        return dev.renderbridge.gui.kit.RowMetrics.rowRadius(corner(), rectHeight);
    }

    /** The website's hero gradient, spread across the category panels (left → right). */
    private static int categoryGradient(float t) {
        return GuiTheme.gradientAt(t);
    }

    private static float panelGradientT(int panelIndex) {
        if (panels == null || panels.isEmpty()) return 0.0f;
        return (float) panelIndex / Math.max(1, panels.size() - 1);
    }

    private static void drawGlassyOverlay(int x, int y, int w, int h) {
        // White-on-white is invisible in the light palette, so the wash comes from the theme.
        Renderer.drawRoundedRectGradient(x, y, w, h, corner(),
                alphaColor(GuiTheme.GLASS_HOVER), alphaColor(GuiTheme.GLASS));
    }

    /**
     * The category bar.
     *
     * <p>It used to be filled with a slice of the hero gradient, which painted a purple bar on
     * top of every column and read as the theme being "overdone". It is a plain surface now -
     * the gradient is reserved for the enabled module rows, where it earns its keep.
     */
    private static void drawGradientHeader(int x, int y, int w, int h, int panelIndex) {
        Renderer.drawRoundedRectVarying(x, y, w, h, corner(), corner(), 0, 0,
                toColor(alphaColor(headerColor())));
    }

    /**
     * The depth under a category panel: a dark, offset silhouette, never a light halo.
     *
     * <p>A white glow here is what made a translucent window look hazy - light does not leak
     * out from behind a floating panel, it falls away from it.
     */
    private static void drawPanelGlow(int x, int y, int w, int h, int panelIndex) {
        // The alpha byte carries the fade and the window opacity; OR-ing 0xFF000000 on top of
        // it (which is what this did) forces every glow to fully opaque black, whatever the two
        // settings say.
        int glowAlpha = Math.max(0, Math.min(255, (int) (70 * alpha * windowOpacity())));
        if (glowAlpha <= 1) return;
        Renderer.drawGlowShadow(x, y, w, h, corner(), glowAlpha << 24, 12.0f);
    }

    /** Slider fill in the floating panels' accent ramp. */
    private static void drawSliderFill(int x, int y, int w, int h) {
        if (w <= 0 || h <= 0) return;
        int a = MathHelper.clamp((int) (255.0f * GuiTheme.CONTROL_WASH * alpha), 0, 255);
        if (a <= 1) return;
        drawPanelAccent(x, y, w, h, Math.min(h / 2, corner()), a);
    }

    private static void accentFill(int x, int y, int w, int h, float strength) {
        if (w <= 0 || h <= 0 || strength <= 0.0f) return;
        // The wash is a single pass now, so its coverage is recomposited to whatever the old
        // two-pass stack left behind. Without this conversion an enabled row comes out at
        // roughly half the heft it had before the halves rewrite, and an orange stop that used
        // to read as part of one saturated wash reads as muddy brown over the row's surface -
        // which is what "the gradient's colours went completely wrong" was.
        float coverage = GuiTheme.recompose(strength * alpha, GuiTheme.WASH_PASSES);
        int a = MathHelper.clamp((int) (255.0f * coverage), 0, 255);
        if (a <= 0) return;
        drawPanelAccent(x, y, w, h, moduleRowRadius(h), a);
    }

    private static void drawPanelAccent(int x, int y, int w, int h, int radius, int opacity) {
        Renderer.drawRoundedRectGradient3H(x, y, w, h, radius,
                dev.renderbridge.gui.kit.Draw.saturatedAccent(GuiTheme.washStart(opacity)),
                dev.renderbridge.gui.kit.Draw.saturatedAccent(GuiTheme.washMid(opacity)),
                dev.renderbridge.gui.kit.Draw.saturatedAccent(GuiTheme.washEnd(opacity)));
    }

    private static int rgba(int red, int green, int blue, int alpha) {
        return MathHelper.clamp(alpha, 0, 255) << 24
                | MathHelper.clamp(red, 0, 255) << 16
                | MathHelper.clamp(green, 0, 255) << 8
                | MathHelper.clamp(blue, 0, 255);
    }

    private static int blendColor(int from, int to, float progress) {
        progress = MathHelper.clamp(progress, 0.0f, 1.0f);
        int a = (int) ((from >>> 24 & 0xFF) + ((to >>> 24 & 0xFF) - (from >>> 24 & 0xFF)) * progress);
        int r = (int) ((from >>> 16 & 0xFF) + ((to >>> 16 & 0xFF) - (from >>> 16 & 0xFF)) * progress);
        int g = (int) ((from >>> 8 & 0xFF) + ((to >>> 8 & 0xFF) - (from >>> 8 & 0xFF)) * progress);
        int b = (int) ((from & 0xFF) + ((to & 0xFF) - (from & 0xFF)) * progress);
        return rgba(r, g, b, a);
    }

    private static float animated(Object key, float target) {
        long now = System.currentTimeMillis();
        double[] state = animatedValues.get(key);
        if (state == null) {
            state = new double[]{target, now};
            animatedValues.put(key, state);
            return target;
        }
        if (GlowOverlayFeature.animationMode.isMode(GlowOverlayFeature.AnimationMode.Off)) {
            state[0] = target;
            state[1] = now;
            return target;
        }
        double current = state[0];
        double dt = MathHelper.clamp((now - state[1]) / 1000.0, 0.0, 0.05);
        state[1] = now;
        double base = GlowOverlayFeature.animationMode.isMode(GlowOverlayFeature.AnimationMode.Positive) ? 1.5 : 1.0;
        double speed = base * MathHelper.clamp(GlowOverlayFeature.animationSpeed.getValueFloat(), 0.5f, 2.0f);
        double rate = 5.0 * speed;
        current = target + (current - target) * Math.exp(-rate * dt);
        if (Math.abs(target - current) < 0.002) current = target;
        state[0] = current;
        return (float) current;
    }

    private static int fontId() {
        if (GlowOverlayFeature.customFont.getValue() && FontManager.getCustomFont() > 0) {
            return FontManager.getCustomFont();
        }
        int regular = Renderer.getRegularFontId();
        return regular > 0 ? regular : 1;
    }

    private static Color toColor(int argb) {
        return new Color(argb >>> 16 & 0xFF, argb >>> 8 & 0xFF, argb & 0xFF, argb >>> 24 & 0xFF);
    }

    private static void drawText(CharSequence text, int x, int y, int color) {
        Renderer.drawTextWithFont(text, x, y, TEXT_SIZE, toColor(alphaColor(color)), fontId());
    }

    private static void drawCenteredText(CharSequence text, int x, int y, int color) {
        float tw = Renderer.getTextWidthWithFont(text, TEXT_SIZE, fontId());
        Renderer.drawTextWithFont(text, x - tw / 2.0F, y, TEXT_SIZE, toColor(alphaColor(color)), fontId());
    }

    private static int textWidth(CharSequence text) {
        return (int) Renderer.getTextWidthWithFont(text, TEXT_SIZE, fontId());
    }

    private static void drawHeaderText(CharSequence text, int x, int y, int color) {
        Renderer.drawTextWithFont(text, x, y, HEADER_TEXT_SIZE, toColor(alphaColor(color)), fontId());
    }

    private static void drawModuleExpandIcon(String icon, int rightX, int y, ModuleRowVisualState state) {
        float size = 11.5F;
        float iconWidth = Renderer.getTextWidthWithFont(icon, size, fontId());
        float iconX = rightX - iconWidth;
        // White (the theme's text colour) on an enabled row, dimmed otherwise - the accent is
        // reserved for the row wash so a toggled module does not read as a different colour.
        int color = state.hasPersistentAccent()
            ? textColor()
            : state == ModuleRowVisualState.DISABLED_HOVERED ? mutedColor() : offTextColor();
        Renderer.drawTextWithFont(icon, iconX, y, size, toColor(alphaColor(color)), fontId());
    }

    private static float headerTextWidth(CharSequence text) {
        return Renderer.getTextWidthWithFont(text, HEADER_TEXT_SIZE, fontId());
    }

    private static CharSequence fitHeader(CharSequence text, int maxWidth) {
        if (headerTextWidth(text) <= maxWidth) return text;
        int limit = text.length() - 1;
        while (limit > 0 && headerTextWidth(CharSequences.ellipsized(text, limit)) > maxWidth) limit--;
        return CharSequences.ellipsized(text, limit);
    }

    private static void drawSmoothRoundedRect(int x, int y, int rectWidth, int rectHeight, int color) {
        if (rectWidth <= 0 || rectHeight <= 0) return;
        int radius = Math.min(corner(), Math.min(rectWidth, rectHeight) / 2);
        Renderer.drawRoundedRect(x, y, rectWidth, rectHeight, radius, alphaColor(color));
    }

    private static void drawSmoothRoundedRect(int x, int y, int rectWidth, int rectHeight, int radius, int color) {
        if (rectWidth <= 0 || rectHeight <= 0) return;
        radius = Math.min(radius, Math.min(rectWidth, rectHeight) / 2);
        Renderer.drawRoundedRect(x, y, rectWidth, rectHeight, radius, alphaColor(color));
    }

    private static void drawHoverRect(int x, int y, int rectWidth, int rectHeight, int color) {
        // Same radius as the row's own wash and outline, so a hovered row and an enabled row
        // have identical corners.
        drawSmoothRoundedRect(x, y, rectWidth, rectHeight, moduleRowRadius(rectHeight), color);
    }

    /** An outline with an explicit radius, for shapes that share a radius with a fill. */
    private static void drawOutline(int x, int y, int rectWidth, int rectHeight, int radius, int color) {
        if (rectWidth <= 0 || rectHeight <= 0) return;
        radius = Math.max(0, Math.min(radius, Math.min(rectWidth, rectHeight) / 2));
        Renderer.drawRoundedRectOutline(x, y, rectWidth, rectHeight, radius, 1.0F, toColor(alphaColor(color)));
    }

    private static void drawGlow(int x, int y, int rectWidth, int rectHeight) {
        drawSmoothRoundedRect(x - 1, y - 1, rectWidth + 2, rectHeight + 2, glowColor());
    }

    private static void drawOutline(int x, int y, int rectWidth, int rectHeight, int color) {
        if (rectWidth <= 0 || rectHeight <= 0) return;
        int radius = Math.min(corner(), Math.min(rectWidth, rectHeight) / 2);
        Renderer.drawRoundedRectOutline(x, y, rectWidth, rectHeight, radius, 1.0F, toColor(alphaColor(color)));
    }

    /**
     * A module row's wash and outline, at one radius.
     *
     * <p>Both shapes come from here so the outline can never be rounder than the fill it sits
     * on - the mismatch is what showed four coloured corner squares on every enabled row.
     */
    private static void drawRowWash(int x, int y, int w, int h, float strength, int outlineColor) {
        accentFill(x, y, w, h, strength);
        if (outlineColor != 0) {
            drawOutline(x, y, w, h, moduleRowRadius(h), outlineColor);
        }
    }

    /**
     * Simple bottom tooltip: a box styled exactly like the module panels
     * (same panel background + outline, rounded corners) with the description
     * text centered in it, sitting along the bottom of the screen.
     */
    private static void drawBottomTooltip(float screenW, float screenH, CharSequence desc) {
        float tooltipScale = GlowOverlayFeature.hoverDescriptionScale();
        float fontSize = TEXT_SIZE * tooltipScale;
        int barH = Math.round(18 * tooltipScale);
        int screenWidth = Math.round(screenW);
        int barY = Math.round(screenH) - barH - 6;
        if (barY < 0 || screenWidth <= 0) return;
        // Never inherit a panel's scissor: a clipped bar lost its background and showed the
        // description as a stray fragment in the corner of the screen.
        Renderer.resetScissor();
        int font = fontId();
        CharSequence fitted = fit(desc, Math.max(20, screenWidth - 60), fontSize, font);
        float textWidth = Renderer.getTextWidthWithFont(fitted, fontSize, font);
        // Clamped so the box and the text can never be centered off-screen.
        int boxW = Math.min(screenWidth - 8, (int) textWidth + 16);
        int boxX = Math.round((screenW - boxW) / 2.0F);
        // The bar takes the theme's surface, so it is a black strip with light text in the
        // dark palette and a light strip with dark text in the light one.
        int barFill = alphaColor(settingsColor());
        Renderer.drawRoundedRectGradientH(boxX, barY, boxW, barH, corner(), barFill, barFill);
        drawOutline(boxX, barY, boxW, barH, outlineColor());
        Renderer.drawTextWithFont(fitted, Math.round(screenW / 2.0F) - textWidth / 2.0F,
                barY + 5 * tooltipScale, fontSize, toColor(alphaColor(textColor())), font);
    }

    private static CharSequence fit(CharSequence text, int maxWidth) {
        return fit(text, maxWidth, TEXT_SIZE, fontId());
    }

    private static CharSequence fit(CharSequence text, int maxWidth, float fontSize, int font) {
        if ((int) Renderer.getTextWidthWithFont(text, fontSize, font) <= maxWidth) return text;
        int limit = text.length() - 1;
        while (limit > 0 && (int) Renderer.getTextWidthWithFont(
                CharSequences.ellipsized(text, limit), fontSize, font) > maxWidth) limit--;
        return CharSequences.ellipsized(text, limit);
    }

    private static String format(double value) {
        return String.format(java.util.Locale.ROOT, "%.2f", value);
    }

    private static void renderSetting(GuiModule module, SettingEntry<?> setting, int x, int y, int settingWidth, int mouseX, int mouseY, boolean listening) {
        if (setting instanceof BooleanSettingEntry booleanSetting) {
            boolean on = booleanSetting.getValue();
            drawText(setting.getName(), x, y + 3, on ? textColor() : offTextColor());
            // Pill toggle: 24x12 with a radius of half its height and a 8px knob inset by 2,
            // which is the shape the sidebar's Toggle draws. The fill is the wash band, the
            // flat accent is what the outlines and tracks keep.
            int pillW = 24;
            int pillH = 12;
            int pillX = x + settingWidth - pillW - 2;
            int pillY = y + 2;
            int pillR = pillH / 2;
            float animTarget = on ? 1.0f : 0.0f;
            float animProgress = animated(new AnimKey(setting, ANIM_TOGGLE), animTarget);
            // Both the track and the knob come from the theme: a literal near-white knob sat on
            // a near-white track in the light palette, which is a toggle nobody can see.
            // Exactly the sidebar's pill: the outline is what gives an off toggle its shape on
            // a dark surface, where the track alone is the same value as the row behind it.
            Renderer.drawRoundedRect(pillX, pillY, pillW, pillH, pillR,
                    toColor(GuiTheme.mix(GuiTheme.TOGGLE_OFF_BORDER, GuiTheme.accent(), animProgress)));
            Renderer.drawRoundedRect(pillX + 1, pillY + 1, pillW - 2, pillH - 2, Math.max(0, pillR - 1),
                    toColor(GuiTheme.mix(GuiTheme.TOGGLE_OFF_TRACK, GuiTheme.accent(), animProgress)));
            if (animProgress > 0.01f) {
                int onAlpha = Math.round(255.0f * GuiTheme.CONTROL_WASH * animProgress * alpha);
                drawPanelAccent(pillX + 1, pillY + 1, pillW - 2, pillH - 2, Math.max(0, pillR - 1), onAlpha);
            }
            int knobSize = pillH - 4;
            float knobX = pillX + 2 + animProgress * (pillW - knobSize - 4);
            Renderer.drawRoundedRect((int) knobX, pillY + 2, knobSize, knobSize, knobSize / 2,
                    toColor(GuiTheme.knob(animProgress)));
        } else if (setting instanceof NumberSettingEntry numberSetting) {
            String value = dev.renderbridge.gui.kit.Slider.format(numberSetting.getValue(), numberSetting.getIncrement());
            drawSliderCaption(setting, value, x, y, settingWidth);
            drawSmoothRoundedRect(x, y + 12, settingWidth, 4, trackColor());
            double percent = MathHelper.clamp((numberSetting.getValue() - numberSetting.getMin()) / (numberSetting.getMax() - numberSetting.getMin()), 0.0, 1.0);
            int fillWidth = Math.max(1, (int) (settingWidth * (float) percent));
            drawSliderFill(x, y + 12, fillWidth, 4);
            // Knob dot at end of slider: accent ring with the on-accent face, like the
            // sidebar's Slider.
            int knobX = x + fillWidth - 3;
            int knobY = y + 11;
            Renderer.drawRoundedRect(knobX, knobY, 6, 6, 3, toColor(accentColor()));
            Renderer.drawRoundedRect(knobX + 1, knobY + 1, 4, 4, 2, toColor(GuiTheme.KNOB_ON));
        } else if (setting instanceof RangeSettingEntry minMaxSetting) {
            String value = rangeValue(minMaxSetting, false) + " – " + rangeValue(minMaxSetting, true);
            drawSliderCaption(setting, value, x, y, settingWidth);
            drawSmoothRoundedRect(x, y + 12, settingWidth, 4, trackColor());
            double minPercent = MathHelper.clamp((minMaxSetting.getMinValue() - minMaxSetting.getMin()) / (minMaxSetting.getMax() - minMaxSetting.getMin()), 0.0, 1.0);
            double maxPercent = MathHelper.clamp((minMaxSetting.getMaxValue() - minMaxSetting.getMin()) / (minMaxSetting.getMax() - minMaxSetting.getMin()), 0.0, 1.0);
            int minX = x + (int) (settingWidth * (float) minPercent);
            int maxX = x + (int) (settingWidth * (float) maxPercent);
            drawSliderFill(minX, y + 12, Math.max(1, maxX - minX), 4);
            // Single knob at midpoint of range
            int midKnobX = (minX + maxX) / 2 - 3;
            Renderer.drawRoundedRect(midKnobX, y + 11, 6, 6, 3, toColor(accentColor()));
            Renderer.drawRoundedRect(midKnobX + 1, y + 12, 4, 4, 2, toColor(GuiTheme.KNOB_ON));
        } else if (setting instanceof ModeSettingEntry<?> modeSetting) {
            drawText(setting.getName(), x, y + 3, mutedColor());
            String mode = modeSetting.getMode().name().replace('_', ' ');
            drawText(mode, x + settingWidth - textWidth(mode), y + 3, textColor());
        } else if (setting instanceof KeybindSettingEntry keybindSetting) {
            // Null-tolerant on purpose: an unnameable key used to NPE right here, which took
            // the rest of the panel's settings down with it.
            CharSequence keyLabel = keybindSetting.getKey() == -1 ? null : KeyUtils.getKey(keybindSetting.getKey());
            String keyName = listening ? "..."
                : (keyLabel == null ? "NONE" : keyLabel.toString().toUpperCase());
            drawText(setting.getName(), x, y + 3, mutedColor());
            String label = "[" + keyName + "]";
            drawText(label, x + settingWidth - textWidth(label), y + 3, textColor());
        } else if (setting instanceof ChoiceSettingEntry choiceSetting) {
            // A choice row shows its selected answer on the right, like a mode row: the panels
            // layout cycles it on click, so the name itself is the control's label.
            drawText(setting.getName(), x, y + 3, mutedColor());
            CharSequence choice = choiceSetting.selected();
            drawText(choice, x + settingWidth - textWidth(choice), y + 3, textColor());
        } else if (setting instanceof StringSettingEntry stringSetting) {
            String value = stringSetting.getValue();
            drawText(setting.getName(), x, y + 3, mutedColor());
            CharSequence fitted = fit(value, settingWidth / 2);
            drawText(fitted, x + settingWidth - textWidth(fitted), y + 3, textColor());
        } else if (setting instanceof RegistryPickerSettingEntry<?> pickerSetting) {
            drawText(setting.getName(), x, y + 3, mutedColor());
            RegistryPicker picker = registryPicker(pickerSetting);
            // The selector opens a full searchable popup, so the collapsed form is only a
            // compact icon button. This avoids fighting the setting label on narrow panels.
            int controlWidth = Math.max(20, settingHeight() - 2);
            picker.setX(x + settingWidth - controlWidth);
            picker.setY(y);
            picker.setWidth(controlWidth);
            picker.setHeight(Math.max(16, settingHeight() - 2));
            picker.setBottomLimit(canvasHeight() - 4);
            picker.active = true;
            picker.visible = true;
            picker.draw(mouseX, mouseY);
        }
    }

    private static void drawSliderCaption(SettingEntry<?> setting, String value, int x, int y, int width) {
        int valueWidth = textWidth(value);
        drawText(fit(setting.getName(), Math.max(0, width - valueWidth - 6)), x, y + 1, mutedColor());
        drawText(value, x + width - valueWidth, y + 1, textColor());
    }

    private static String rangeValue(RangeSettingEntry range, boolean upper) {
        return dev.renderbridge.gui.kit.Slider.format(
            upper ? range.getMaxValue() : range.getMinValue(), range.getIncrement());
    }

    private static boolean clickSetting(GuiModule module, SettingEntry<?> setting, int button, boolean doubled, int mouseX, int mouseY, int settingY, int sliderX, int sliderWidth, Consumer<SettingClick> onListen, Consumer<StringSettingEntry> onString, Consumer<NumberTarget> onNumber) {
		if (setting instanceof BooleanSettingEntry booleanSetting) {
			if (button == 0) {
				booleanSetting.toggle();
				playToggle(booleanSetting.getValue());
				return true;
			}
		} else if (setting instanceof NumberSettingEntry numberSetting) {
			if (button == 0) {
				if (mouseY - settingY < 11) {
                    String value = dev.renderbridge.gui.kit.Slider.format(numberSetting.getValue(), numberSetting.getIncrement());
                    if (doubled && mouseX >= sliderX + sliderWidth - textWidth(value) - 3) {
                        module.draggingNumber = null;
                        onNumber.accept(new NumberTarget(numberSetting, value, numberSetting::setValue));
                    }
                    return true;
                }
                playClick();
				module.draggingNumber = numberSetting;
				module.draggingSliderX = sliderX;
				module.draggingSliderWidth = sliderWidth;
				updateNumber(numberSetting, mouseX, sliderX, sliderWidth);
				return true;
			}
		} else if (setting instanceof RangeSettingEntry minMaxSetting) {
            if (button == 0) {
                if (mouseY - settingY < 11) {
                    String low = rangeValue(minMaxSetting, false);
                    String high = rangeValue(minMaxSetting, true);
                    if (doubled && mouseX >= sliderX + sliderWidth - textWidth(low + " – " + high) - 3) {
                        boolean upper = mouseX >= sliderX + sliderWidth - textWidth(high) - 2;
                        module.draggingRange = null;
                        onNumber.accept(new NumberTarget(minMaxSetting, upper ? high : low,
                            upper ? minMaxSetting::setMaxValue : minMaxSetting::setMinValue));
                    }
                    return true;
                }
                double minX = sliderX + sliderWidth * ((minMaxSetting.getMinValue() - minMaxSetting.getMin()) / (minMaxSetting.getMax() - minMaxSetting.getMin()));
                double maxX = sliderX + sliderWidth * ((minMaxSetting.getMaxValue() - minMaxSetting.getMin()) / (minMaxSetting.getMax() - minMaxSetting.getMin()));
                module.draggingRange = minMaxSetting;
                module.draggingRangeMax = Math.abs(maxX - minX) < 0.5
                        ? (Math.abs(minMaxSetting.getMinValue() - minMaxSetting.getMin()) < 1.0E-4
                        ? true
                        : (Math.abs(minMaxSetting.getMaxValue() - minMaxSetting.getMax()) < 1.0E-4 ? false : mouseX >= maxX))
                        : Math.abs(mouseX - maxX) <= Math.abs(mouseX - minX);
                module.draggingSliderX = sliderX;
                module.draggingSliderWidth = sliderWidth;
                updateRange(minMaxSetting, mouseX, sliderX, sliderWidth, module.draggingRangeMax);
                return true;
            }
        } else if (setting instanceof ModeSettingEntry<?> modeSetting) {
            if (button == 0 || button == 1) {
                if (button == 0) modeSetting.cycle();
                else {
                    int size = modeSetting.getMode().getDeclaringClass().getEnumConstants().length;
                    modeSetting.setModeIndex((modeSetting.getModeIndex() - 1 + size) % size);
                }
                // No theme presets any more: the palette is fixed in GuiTheme, so a mode row
                // only cycles its own value.
                
                return true;
            }
        } else if (setting instanceof ChoiceSettingEntry choiceSetting) {
            // Same contract a mode row has always had here: left click steps forward, right click
            // steps back, so the panels layout needs no popup of its own.
            if (button == 0 || button == 1) {
                int size = choiceSetting.options().length;
                choiceSetting.select(choiceSetting.index() + (button == 0 ? 1 : size - 1));
                return true;
            }
        } else if (setting instanceof RegistryPickerSettingEntry<?> pickerSetting) {
            return registryPicker(pickerSetting).click(mouseX, mouseY, button);
        } else {
            if (setting instanceof KeybindSettingEntry) {
                onListen.accept(new SettingClick(module, setting));
                return true;
            }
            if (setting instanceof StringSettingEntry stringSetting && button == 0) {
                onString.accept(stringSetting);
                return true;
            }
        }
        return false;
    }

    private void beginListening(SettingClick click) {
        beginListening(click.module(), click.setting());
    }

    private static void updateNumber(NumberSettingEntry setting, int mouseX, int sliderX, int sliderWidth) {
        double percent = MathHelper.clamp((double) (mouseX - sliderX) / Math.max(1, sliderWidth), 0.0, 1.0);
        setting.setValue(setting.getMin() + percent * (setting.getMax() - setting.getMin()));
        
    }

    private static void updateRange(RangeSettingEntry setting, int mouseX, int sliderX, int sliderWidth, boolean max) {
        double percent = MathHelper.clamp((double) (mouseX - sliderX) / Math.max(1, sliderWidth), 0.0, 1.0);
        double value = setting.getMin() + percent * (setting.getMax() - setting.getMin());
        if (max) setting.setMaxValue(Math.max(value, setting.getMinValue()));
        else setting.setMinValue(Math.min(value, setting.getMaxValue()));
        
    }

    private static final class Panel {
        private final CharSequence title;
        private final String key;
        private final String icon;
        private int iconId;
        /** Stable animation keys: this runs every frame, and {@code AnimKey} is a record. */
        private final AnimKey headerKey;
        private final List<GuiModule> modules = new ArrayList<>();
		private int x;
		private int y;
		private GuiModule pressCandidate;
		private int pressCandidateY;

        private Panel(CharSequence title, String key, String icon, int x, int y) {
            this.title = title;
            this.key = key;
            this.icon = icon;
            this.iconId = -1;
            this.headerKey = new AnimKey(this, ANIM_HEADER);
            this.x = x;
            this.y = y;
        }

        private int width() {
            return panelWidth();
        }

        private void addModule(GuiModule module) {
            modules.add(module);
        }

        private boolean isShown(GuiModule module, Set<String> hiddenMods) {
            return !isHidden(hiddenMods, module.module.getName());
        }

        private int visibleRowsBelow(int index, Set<String> hiddenMods) {
            int count = 0;
            for (int i = index + 1; i < modules.size(); i++) {
                if (isShown(modules.get(i), hiddenMods)) count++;
            }
            return count;
        }

        private boolean isHeaderHovered(int mouseX, int mouseY) {
            return mouseX >= x && mouseX <= x + width() && mouseY >= y && mouseY < y + headerHeight();
        }

        private int getHeight() {
            Set<String> hiddenMods = hiddenModuleSet();
            int panelHeight = headerHeight();
            for (int i = 0; i < modules.size(); ++i) {
                GuiModule module = modules.get(i);
                if (!isShown(module, hiddenMods)) continue;
                panelHeight += moduleHeight();
                panelHeight += (int) (module.viewportHeight(y + panelHeight,
                    visibleRowsBelow(i, hiddenMods)) * module.expandProgress);
            }
            return panelHeight + 5;
        }

        private int panelIndex() {
            return panels != null ? panels.indexOf(this) : 0;
        }

        private void render(int mouseX, int mouseY, SettingEntry<?> listening) {
            for (GuiModule module : modules) {
                module.expandProgress = animated(module.expandKey, module.expanded ? 1.0f : 0.0f);
            }
            int panelHeight = getHeight();
            int pi = panelIndex();
            boolean headerHovered = mouseX >= x && mouseX <= x + width() && mouseY >= y && mouseY < y + headerHeight();
            // Subtle glow on hover
            if (headerHovered) {
                // A dark lift, not a coloured glow: this used to take the hero gradient's
                // colour and tinted the whole panel purple whenever the pointer crossed it.
                int lift = (int) (50 * alpha * windowOpacity());
                if (lift > 1) {
                    Renderer.drawGlowShadow(x - 2, y - 2, width() + 4, panelHeight + 4, corner() + 2,
                            lift << 24, 10.0f);
                }
            }
            drawPanelGlow(x, y, width(), panelHeight, pi);
            drawSmoothRoundedRect(x, y, width(), panelHeight, panelColor());
            drawGlassyOverlay(x, y, width(), panelHeight);
            drawOutline(x, y, width(), panelHeight, outlineColor());
            float iconSize = Math.max(11.0f, Math.min(16.0f, headerHeight() * 0.62f));
            int centerX = x + width() / 2;
            CharSequence headerTitle = fitHeader(title, width() - 24 - Math.round(iconSize));
            float gap = 5.0f;
            float blockW = iconSize + gap + headerTextWidth(headerTitle);
            float startX = centerX - blockW / 2.0F;
            int iconX = Math.round(startX);
            int iconY = y + Math.round(headerHeight() / 2.0F - iconSize / 2.0F);
            int textX = Math.round(startX + iconSize + gap);
            if (iconId < 0) iconId = Renderer.loadImage(icon);
            // Black on the light palette and white on the dark one, never a literal white: a
            // white glyph on a white panel is the "light theme me icons nazar nahi aate" report,
            // and a dim grey one reads as a smudge on either.
            // drawImageTinted, not drawImage: the plain image pattern only carries the tint's
            // alpha, so this call used to ask for black on the light palette and get the glyph's
            // own white back - the "light theme me category icons nazar nahi aate" report.
            Renderer.drawImageTinted(iconId, iconX, iconY, iconSize, iconSize,
                    toColor(alphaColor(GuiTheme.iconOnSurface())));
            // Category titles are plain theme text (white in the dark palette) instead of a
            // gradient, which was the purple the user objected to.
            drawHeaderText(headerTitle, textX, y + headerHeight() / 2 - 4, textColor());
            // A hairline under the bar, in the theme's outline colour.
            drawSmoothRoundedRect(x + 6, y + headerHeight() - 2, width() - 12, 1,
                    alphaColor(outlineColor()));
            float headProg = animated(headerKey, headerHovered ? 1.0f : 0.0f);
            if (headProg > 0.02f) {
                drawHoverRect(x, y, width(), headerHeight(), hoverColor(headProg * 0.75f));
            }
            if (headerHovered) {
                if (!hoverPrev.contains(this)) playHover();
                hoverNow.add(this);
            }
            Set<String> hiddenMods = hiddenModuleSet();
            int currentY = y + headerHeight() + 2;
            for (int i = 0; i < modules.size(); ++i) {
                GuiModule module = modules.get(i);
                if (!isShown(module, hiddenMods)) continue;
                boolean hovered = mouseX >= x && mouseX <= x + width() && mouseY >= currentY && mouseY < currentY + moduleHeight() - 1;
                boolean enabled = module.module.isEnabled();
                ModuleRowVisualState visualState = ModuleRowVisualState.resolve(enabled, hovered);
                int moduleTextColor = enabled ? textColor() : offTextColor();
                float modProg = animated(module.hoverKey, hovered ? 1.0f : 0.0f);
                if (visualState.hasPersistentAccent()) {
                    float fillStrength = visualState == ModuleRowVisualState.ENABLED_HOVERED
                        ? 0.36F : 0.25F;
                    // One colour at one alpha - the outline used to ramp up with the hover
                    // animation and read as a white flash around a toggled module - and one
                    // radius for both shapes, so the corners line up.
                    boolean outlined = visualState == ModuleRowVisualState.ENABLED_HOVERED && modProg > 0.02F;
                    drawRowWash(x + 3, currentY, width() - 6, moduleHeight() - 1, fillStrength,
                        outlined ? alphaColor(accentColor(), 0.55F) : 0);
                } else if (visualState == ModuleRowVisualState.DISABLED_HOVERED && modProg > 0.02F) {
                    drawHoverRect(x + 3, currentY, width() - 6, moduleHeight() - 1,
                        hoverColor(modProg * 0.62F));
                }
                if (hovered) {
                    CharSequence description = module.module.getDescription();
                    // Blank check on the ENCODED form — never materialize the decoded text.
                    if (description != null && !ProtectedText.isBlankEncoded(description)) {
                        tooltipDesc = description;
                    }
                    if (!hoverPrev.contains(module)) playHover();
                    hoverNow.add(module);
                }
                if (!enabled) moduleTextColor = blendColor(moduleTextColor, textColor(), modProg);
                drawCenteredText(fit(module.module.getName(), width() - 22), x + width() / 2, currentY + 3, moduleTextColor);
                int visibleSettings = module.visibleSettings();
                if (visibleSettings > 0) {
                    drawModuleExpandIcon(module.expanded ? "-" : "+", x + width() - 8, currentY + 1, visualState);
                }
                currentY += moduleHeight();
                int fullHeight = module.viewportHeight(currentY, visibleRowsBelow(i, hiddenMods));
                int visibleHeight = (int) (fullHeight * module.expandProgress);
                module.clampScroll(fullHeight);
                int settingY = currentY + 4 - module.scrollOffset;
                int expandedBottom = currentY + visibleHeight;
                float fadeIn = MathHelper.clamp(module.expandProgress * 3.0f, 0.0f, 1.0f);
                for (SettingEntry<?> setting : module.module.getSettings()) {
                    if (!setting.isVisible()) continue;
                    if (settingY >= currentY + 3 && settingY + settingHeight() <= expandedBottom - 2) {
                        itemAlpha = module.settingAlpha(settingY, currentY, expandedBottom) * fadeIn;
                        renderSetting(module, setting, x + 10, settingY, width() - 20, mouseX, mouseY, setting == listening);
                        // Hovering a setting row shows its description in the bottom bar.
                        if (mouseX >= x + 10 && mouseX <= x + width() - 10 && mouseY >= settingY && mouseY < settingY + settingHeight()) {
                            CharSequence settingDesc = setting.getDescription();
                            if (settingDesc != null && !ProtectedText.isBlankEncoded(settingDesc)) {
                                tooltipDesc = settingDesc;
                            }
                        }
                    }
                    settingY += settingHeight();
                }
                boolean settingsHovered = mouseX >= x && mouseX <= x + width() && mouseY >= currentY && mouseY < expandedBottom;
                if (settingsHovered && module.maxScroll(fullHeight) > 0) {
                    int barHeight = Math.max(12, (int) ((visibleHeight - 8) * ((double) visibleHeight / Math.max(1, module.contentHeight()))));
                    int barTravel = Math.max(1, visibleHeight - 8 - barHeight);
                    int barY = currentY + 4 + (int) (barTravel * ((double) module.scrollOffset / module.maxScroll(fullHeight)));
                    drawSmoothRoundedRect(x + width() - 7, barY, 2, barHeight, 1,
                            alphaColor(accentColor(), 0.86f));
                }
                itemAlpha = 1.0f;
                currentY = expandedBottom;
            }            if (headerHovered) {
                // One accent colour at one alpha, like every other hover in the interface.
                Renderer.drawRoundedRectOutline(x - 1, y - 1, width() + 2, panelHeight + 2,
                        Math.min(corner() + 1, (panelHeight + 2) / 2), 1.5F,
                        toColor(alphaColor(accentColor(), 0.9f)));
            }
        }
		private boolean mouseClicked(double mouseX, double mouseY, int button, boolean doubled, Consumer<SettingClick> onListen, Consumer<StringSettingEntry> onString, Consumer<NumberTarget> onNumber) {
			pressCandidate = null;
			Set<String> hiddenMods = hiddenModuleSet();
			int currentY = y + headerHeight() + 2;
			for (int i = 0; i < modules.size(); ++i) {
				GuiModule module = modules.get(i);
				if (!isShown(module, hiddenMods)) continue;
				if (mouseX >= x && mouseX <= x + width() && mouseY >= currentY && mouseY < currentY + moduleHeight() - 1) {
					if (button == 0) {
						pressCandidate = module;
						pressCandidateY = (int) mouseY;
						return true;
					}
                    if (button == 1) {
                        // Compare on the ENCODED display name — no decoded String is created.
                        if (ProtectedText.puaEquals(module.module.getName(), GuiText.CONFIGS)) {
                            if (configPanel != null) {
                                configPanel.visible = !configPanel.visible;
                                if (configPanel.visible) {
                                    configPanel.centerOnScreen();
                                }
                                
                            }
                            return true;
                        }
                        if (ProtectedText.puaEquals(module.module.getName(), GuiText.SEARCH)) {
                            searchModel.focus();
                            searchModel.clear();
                            searchScroll = 0;
                            
                            return true;
                        }
                        module.toggleOpen();
                        
                        return true;
                    }
                    return true;
                }
                currentY += moduleHeight();
                int fullHeight = module.viewportHeight(currentY, visibleRowsBelow(i, hiddenMods));
                int visibleHeight = (int) (fullHeight * module.expandProgress);
                module.clampScroll(fullHeight);
                int settingY = currentY + 4 - module.scrollOffset;
                int expandedBottom = currentY + visibleHeight;
                for (SettingEntry<?> setting : module.module.getSettings()) {
                    if (!setting.isVisible()) continue;
                    if (mouseY >= currentY && mouseY < expandedBottom
                            && mouseX >= x + 10 && mouseX <= x + width() - 10
                            && mouseY >= settingY && mouseY < settingY + settingHeight()
                            && clickSetting(module, setting, button, doubled, (int) mouseX, (int) mouseY, settingY, x + 10, width() - 20, onListen, onString, onNumber)) {
						return true;
					}
                    settingY += settingHeight();
                }
                currentY = expandedBottom;
            }
            return mouseX >= x && mouseX <= x + width() && mouseY >= y && mouseY < y + getHeight();
        }

        private boolean scroll(int mouseX, int mouseY, double amount) {
            Set<String> hiddenMods = hiddenModuleSet();
            int currentY = y + headerHeight() + 2;
            for (int i = 0; i < modules.size(); ++i) {
                GuiModule module = modules.get(i);
                if (!isShown(module, hiddenMods)) continue;
                currentY += moduleHeight();
                int fullHeight = module.viewportHeight(currentY, visibleRowsBelow(i, hiddenMods));
                int visibleHeight = (int) (fullHeight * module.expandProgress);
                int expandedBottom = currentY + visibleHeight;
                if (mouseX >= x && mouseX <= x + width() && mouseY >= currentY && mouseY < expandedBottom && module.maxScroll(fullHeight) > 0) {
                    module.scrollOffset = MathHelper.clamp(module.scrollOffset - (int) Math.round(amount * GlowOverlayFeature.scrollSpeed.getValue()), 0, module.maxScroll(fullHeight));
                    return true;
                }
                currentY = expandedBottom;
            }
            return false;
        }

        private boolean drag(int mouseX) {
            Set<String> hiddenMods = hiddenModuleSet();
            for (GuiModule module : modules) {
                if (!isShown(module, hiddenMods)) continue;
                for (SettingEntry<?> setting : module.module.getSettings()) {
                    if (setting instanceof NumberSettingEntry numberSetting && module.draggingNumber == numberSetting) {
                        updateNumber(numberSetting, mouseX, module.draggingSliderX, module.draggingSliderWidth);
                        playSliderTick();
                        return true;
                    }
                    if (setting instanceof RangeSettingEntry minMaxSetting && module.draggingRange == minMaxSetting) {
                        updateRange(minMaxSetting, mouseX, module.draggingSliderX, module.draggingSliderWidth, module.draggingRangeMax);
                        playSliderTick();
                        return true;
                    }
                }
            }
            return false;
        }

        private void releaseSliders() {
            for (GuiModule module : modules) {
                module.draggingNumber = null;
                module.draggingRange = null;
                module.draggingSliderX = 0;
                module.draggingSliderWidth = 0;
            }
        }
    }

    private static final class ConfigPanel {
        private static final int WIDTH = 260;
        private static final int ROW_H = 14;
        private static final int VISIBLE_ROWS = 6;
        private static final String POS_KEY = "cfg";
        private final String title = "Config manager";
        private int x;
        private int y;
        private boolean visible;
        private List<String> configs = new ArrayList<>();
        private int selected = -1;
        private int listScroll;
        // Name input
        private String configName = "";
        private boolean editingConfigName;
        // Cloud share
        private String shareCode = "";
        private boolean editingShareCode;
        // Feedback
        private String feedback = "";
        private boolean feedbackOk = true;
        private long feedbackTime;
        // Auto-save
        private String activeConfigName = null;
        private volatile String pendingApplyJson;

        private ConfigPanel(int x, int y) {
            this.x = x;
            this.y = y;
        }

        private void refresh() {
            ConfigStore manager = DynamicLightingEngine.INSTANCE.getConfigManager();
            configs = manager == null ? new ArrayList<>() : manager.list();
            if (selected >= configs.size()) {
                selected = configs.size() - 1;
                activeConfigName = selected >= 0 ? configs.get(selected) : null;
            }
            listScroll = MathHelper.clamp(listScroll, 0, Math.max(0, configs.size() - VISIBLE_ROWS));
        }

        private int width() { return WIDTH; }

        private int getHeight() {
            // header + list + name input + Save/Load/Delete + code input + Share/Apply + feedback
            return headerHeight() + 2 + VISIBLE_ROWS * ROW_H + 4 + 16 + 4 + 18 + 4 + 16 + 4 + 18 + 6;
        }

        private boolean isHeaderHovered(int mouseX, int mouseY) {
            return mouseX >= x && mouseX <= x + width() && mouseY >= y && mouseY < y + headerHeight();
        }

        private int listTop() { return y + headerHeight() + 2; }

        private void centerOnScreen() {
            if (DynamicLightingEngine.mc == null || DynamicLightingEngine.mc.getWindow() == null) return;
            float sw = canvasWidth();
            float sh = canvasHeight();
            x = (int) Math.max(8, (sw - width()) / 2.0f);
            y = (int) Math.max(8, (sh - getHeight()) / 2.0f);
        }

        private void saveOnClose() {
            if (activeConfigName != null) {
                try { DynamicLightingEngine.INSTANCE.getConfigManager().save(activeConfigName); } catch (Exception ignored) {}
            }
        }

        // ---- Layout helpers ----
        private int inputTop() { return listTop() + VISIBLE_ROWS * ROW_H + 4; }
        private int buttonsTop() { return inputTop() + 16 + 4; }
        private int codeTop() { return buttonsTop() + 18; }
        private int shareTop() { return codeTop() + 16 + 4; }

        // ---- Render ----
        private void render(int mouseX, int mouseY) {
            refresh();
            int panelHeight = getHeight();
            boolean headerHovered = isHeaderHovered(mouseX, mouseY);
            int cfgPi = panels != null ? panels.size() : 0;
            drawPanelGlow(x, y, width(), panelHeight, cfgPi);
            drawSmoothRoundedRect(x, y, width(), panelHeight, panelColor());
            drawGlassyOverlay(x, y, width(), panelHeight);
            drawOutline(x, y, width(), panelHeight, outlineColor());
            drawCenteredText(title, x + width() / 2, y + headerHeight() / 2 - 4, textColor());
            if (headerHovered) drawSmoothRoundedRect(x, y, width(), headerHeight(), alphaColor(GuiTheme.wash(0x14)));

            // Config list
            int lt = listTop();
            drawSmoothRoundedRect(x + 2, lt, width() - 4, VISIBLE_ROWS * ROW_H, alphaColor(0x16000000));
            for (int i = listScroll; i < Math.min(configs.size(), listScroll + VISIBLE_ROWS); i++) {
                int ry = lt + (i - listScroll) * ROW_H;
                boolean hovered = mouseX >= x + 2 && mouseX <= x + width() - 2 && mouseY >= ry && mouseY < ry + ROW_H;
                boolean sel = i == selected;
                if (hovered || sel) drawSmoothRoundedRect(x + 2, ry + 1, width() - 4, ROW_H - 2, sel ? alphaColor(accentColor(), 0.30f) : alphaColor(GuiTheme.wash(0x14)));
                drawText(fit(configs.get(i), width() - 10), x + 5, ry + 3, sel ? textColor() : mutedColor());
            }

            // Name input
            int inputY = inputTop();
            drawSmoothRoundedRect(x + 2, inputY, width() - 4, 16, trackColor());
            if (editingConfigName) drawOutline(x + 2, inputY, width() - 4, 16, alphaColor(accentColor(), 0.9f));
            String cursor = editingConfigName && (System.currentTimeMillis() / 500L) % 2L == 0L ? "_" : "";
            String nameDisplay = configName.isEmpty() && !editingConfigName ? "type name..." : configName + cursor;
            drawText(fit(nameDisplay, width() - 12), x + 5, inputY + 4, configName.isEmpty() ? mutedColor() : textColor());

            // Save / Load / Delete
            int by = buttonsTop();
            int gap = 2;
            int innerW = width() - 4;
            int bw = (innerW - gap * 2) / 3;
            int bx = x + 2;
            // Button tints follow the website palette: orange accent for the primary
            // action, indigo/rose secondary+danger, purple for sharing.
            drawButton("Save", bx, by, bw, 16, mouseX, mouseY, accentColor(), !configName.isBlank() || selected >= 0);
            drawButton("Load", bx + bw + gap, by, bw, 16, mouseX, mouseY, 0xFF4F46E5, !configName.isBlank() || selected >= 0);
            drawButton("Delete", bx + 2 * (bw + gap), by, bw, 16, mouseX, mouseY, 0xFFE11D48, selected >= 0 || !configName.isBlank());

            // Code input
            int cTop = codeTop();
            drawSmoothRoundedRect(x + 2, cTop, width() - 4, 16, trackColor());
            if (editingShareCode) drawOutline(x + 2, cTop, width() - 4, 16, alphaColor(accentColor(), 0.9f));
            String cCursor = editingShareCode && (System.currentTimeMillis() / 500L) % 2L == 0L ? "_" : "";
            String cDisplay = shareCode.isEmpty() && !editingShareCode ? "code..." : shareCode + cCursor;
            drawText(fit(cDisplay, width() - 12), x + 5, cTop + 4, shareCode.isEmpty() ? mutedColor() : textColor());

            // Share / Apply
            int bw2 = (innerW - gap) / 2;
            int sTop = shareTop();
            drawButton("Share", bx, sTop, bw2, 16, mouseX, mouseY, 0xFFA855F7, true);
            drawButton("Apply", bx + bw2 + gap, sTop, bw2, 16, mouseX, mouseY, accentColor(), !shareCode.isBlank());

            // Feedback
            if (!feedback.isEmpty()) {
                float age = (System.currentTimeMillis() - feedbackTime) / 2200.0f;
                if (age < 1.0f) {
                    int color = feedbackOk ? 0xFF22C55E : 0xFFE11D48;
                    drawText(fit(feedback, width() - 10), x + 5, y + panelHeight - 11, alphaColor(color, 1.0f - age));
                } else feedback = "";
            }
            if (headerHovered) drawOutline(x - 1, y - 1, width() + 2, panelHeight + 2, alphaColor(accentColor(), 0.9f));
        }

        private boolean drawButton(String label, int bx, int by, int bw, int bh, int mouseX, int mouseY, int tint, boolean enabled) {
            boolean hovered = enabled && mouseX >= bx && mouseX <= bx + bw && mouseY >= by && mouseY < by + bh;
            boolean primary = (tint & 0xFFFFFF) == (GuiTheme.accent() & 0xFFFFFF);
            if (primary) {
                // A flat accent primary button with white text, matching the sidebar's FILLED
                // button now that the hero gradient is kept for module rows only.
                drawSmoothRoundedRect(bx, by, bw, bh, 6, alphaColor(trackColor()));
                drawSmoothRoundedRect(bx, by, bw, bh, 6,
                    alphaColor(accentColor(), enabled ? (hovered ? 1.0f : 0.85f) : 0.35f));
                drawText(label, bx + bw / 2 - textWidth(label) / 2, by + 4,
                    enabled ? GuiTheme.onAccent() : offTextColor());
                return hovered;
            }
            drawSmoothRoundedRect(bx, by, bw, bh, hovered ? alphaColor(tint, 0.55f) : alphaColor(tint, 0.26f));
            drawText(label, bx + bw / 2 - textWidth(label) / 2, by + 4, enabled ? textColor() : offTextColor());
            return hovered;
        }

        private boolean inBody(int mouseX, int mouseY) {
            return mouseX >= x && mouseX <= x + width() && mouseY >= y && mouseY < y + getHeight();
        }

        // ---- Click ----
        private boolean mouseClicked(int mouseX, int mouseY, int button) {
            if (button != 0) return true;

            int lt = listTop();
            int gap = 2;
            int innerW = width() - 4;
            int bw = (innerW - gap * 2) / 3;
            int bx = x + 2;
            int bw2 = (innerW - gap) / 2;

            // Config list click
            if (mouseX >= x + 2 && mouseX <= x + width() - 2 && mouseY >= lt && mouseY < lt + VISIBLE_ROWS * ROW_H) {
                int index = (mouseY - lt) / ROW_H + listScroll;
                if (index >= 0 && index < configs.size()) {
                    selected = index;
                    configName = configs.get(index);
                    editingConfigName = false;
                    activeConfigName = configs.get(index);
                    
                }
                return true;
            }
            // Name input
            int inputY = inputTop();
            if (mouseX >= x + 2 && mouseX <= x + width() - 2 && mouseY >= inputY && mouseY < inputY + 16) {
                editingConfigName = true;
                editingShareCode = false;
                return true;
            }
            // Code input
            int cTop = codeTop();
            if (mouseX >= x + 2 && mouseX <= x + width() - 2 && mouseY >= cTop && mouseY < cTop + 16) {
                editingShareCode = true;
                editingConfigName = false;
                return true;
            }
            // Save / Load / Delete
            int by = buttonsTop();
            if (inRect(mouseX, mouseY, bx, by, bw, 16)) {  saveConfig(); return true; }
            if (inRect(mouseX, mouseY, bx + bw + gap, by, bw, 16)) {  loadConfig(); return true; }
            if (inRect(mouseX, mouseY, bx + 2 * (bw + gap), by, bw, 16)) {  deleteConfig(); return true; }
            // Share / Apply
            int sTop = shareTop();
            if (inRect(mouseX, mouseY, bx, sTop, bw2, 16)) {  shareConfig(); return true; }
            if (inRect(mouseX, mouseY, bx + bw2 + gap, sTop, bw2, 16)) {  applyConfig(); return true; }

            return true;
        }

        private boolean scroll(int mouseX, int mouseY, double amount) {
            int lt = listTop();
            if (mouseX >= x && mouseX <= x + width() && mouseY >= lt && mouseY < lt + VISIBLE_ROWS * ROW_H) {
                listScroll = MathHelper.clamp(listScroll - (int) Math.round(amount), 0, Math.max(0, configs.size() - VISIBLE_ROWS));
                return true;
            }
            return false;
        }

        private boolean inRect(int mx, int my, int rx, int ry, int rw, int rh) {
            return mx >= rx && mx <= rx + rw && my >= ry && my < ry + rh;
        }

        // ---- Actions ----
        private void setFeedback(String msg, boolean ok) {
            feedback = msg;
            feedbackOk = ok;
            feedbackTime = System.currentTimeMillis();
        }

        private void saveConfig() {
            String name = configName.isBlank() ? (selected >= 0 && selected < configs.size() ? configs.get(selected) : "") : configName.strip();
            if (name.isEmpty()) { setFeedback("Enter a name!", false); return; }
            boolean ok = DynamicLightingEngine.INSTANCE.getConfigManager().save(name);
            activeConfigName = ok ? name : null;
            setFeedback(ok ? "Saved '" + name + "'" : "Save failed", ok);
            refresh();
        }

        private void loadConfig() {
            String name = configName.isBlank() ? (selected >= 0 && selected < configs.size() ? configs.get(selected) : "") : configName.strip();
            if (name.isEmpty()) { setFeedback("No config selected!", false); return; }
            boolean ok = DynamicLightingEngine.INSTANCE.getConfigManager().load(name);
            activeConfigName = ok ? name : null;
            setFeedback(ok ? "Loaded '" + name + "'" : "Load failed", ok);
            refresh();
        }

        private void deleteConfig() {
            String name = configName.isBlank() ? (selected >= 0 && selected < configs.size() ? configs.get(selected) : "") : configName.strip();
            if (name.isEmpty()) { setFeedback("No config selected!", false); return; }
            boolean ok = DynamicLightingEngine.INSTANCE.getConfigManager().delete(name);
            if (ok) { selected = -1; configName = ""; activeConfigName = null; }
            setFeedback(ok ? "Deleted '" + name + "'" : "Delete failed", ok);
            refresh();
        }

        private void shareConfig() {
            String exported = DynamicLightingEngine.INSTANCE.getConfigManager().export();
            if (exported == null) { setFeedback("Export failed", false); return; }
            setFeedback("Uploading...", true);
            new Thread(() -> {
                try {
                    String code = ConfigCloud.share(exported);
                    shareCode = code;
                    boolean copied = false;
                    try { DynamicLightingEngine.mc.keyboard.setClipboard(code); copied = true; } catch (Exception ignored) {
                        try { Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new StringSelection(code), null); copied = true; } catch (Exception ignored2) {}
                    }
                    setFeedback(copied ? "Code copied!" : "Code: " + code, true);
                } catch (Exception e) { setFeedback("Share failed", false); }
            }, "config-share").start();
        }

        private void applyConfig() {
            String code = shareCode.trim().toUpperCase();
            if (code.isEmpty()) { setFeedback("Enter a code first!", false); return; }
            setFeedback("Fetching...", true);
            new Thread(() -> {
                try {
                    String config = ConfigCloud.fetch(code);
                    pendingApplyJson = config;
                } catch (Exception e) { setFeedback("Failed: " + e.getMessage(), false); }
            }, "config-apply").start();
        }

        /** Called on the main render thread — applies pending cloud config safely. */
        private void consumePendingApply() {
            if (pendingApplyJson == null) return;
            String json = pendingApplyJson;
            pendingApplyJson = null;
            try {
                ConfigStore manager = DynamicLightingEngine.INSTANCE.getConfigManager();
                manager.save("Backup");
                boolean ok = manager.importFrom(json);
                if (ok) {
                    // Determine a name for the imported config and save it to disk
                    String name = configName.isBlank() ? (selected >= 0 && selected < configs.size() ? configs.get(selected) : null) : configName.strip();
                    if (name == null || name.isEmpty()) name = "Imported";
                    manager.save(name);
                    activeConfigName = name;
                    configName = name;
                }
                setFeedback(ok ? "Config applied!" : "Invalid config", ok);
                refresh();
            } catch (Exception e) {
                setFeedback("Import error", false);
            }
        }
    }
    private static final class GuiModule {
        private final Feature module;
        private boolean expanded;
        private NumberSettingEntry draggingNumber;
        private RangeSettingEntry draggingRange;
        private boolean draggingRangeMax;
        private int draggingSliderX;
        private int draggingSliderWidth;
        private int scrollOffset;
        private float expandProgress;
        private float enableProgress;
        /** Stable animation keys: allocating one per row per frame is pure garbage. */
        private final AnimKey expandKey;
        private final AnimKey hoverKey;

        private GuiModule(Feature module) {
            this.module = module;
            this.expandKey = new AnimKey(this, ANIM_EXPAND);
            this.hoverKey = new AnimKey(this, ANIM_MODULE_HOVER);
        }

        private int visibleSettings() {
            int visible = 0;
            for (SettingEntry<?> setting : module.getSettings()) {
                if (setting.isVisible()) ++visible;
            }
            return visible;
        }

        private void toggleOpen() {
            expanded = !expanded;
            scrollOffset = 0;
        }

        private int contentHeight() {
            return 8 + visibleSettings() * settingHeight();
        }

        private int viewportHeight(int startY, int rowsBelow) {
            int reservedRows = rowsBelow * moduleHeight();
            int max = Math.max(42, guiHeightLimit - startY - reservedRows - 12);
            return Math.max(0, Math.min(contentHeight(), max));
        }

        private int maxScroll(int viewportHeight) {
            return Math.max(0, contentHeight() - viewportHeight);
        }

        private void clampScroll(int viewportHeight) {
            scrollOffset = MathHelper.clamp(scrollOffset, 0, maxScroll(viewportHeight));
        }

        private float settingAlpha(int settingY, int viewTop, int viewBottom) {
            return MathHelper.clamp((viewBottom - settingY - 4) / (settingHeight() + 2.0f), 0.0f, 1.0f);
        }
    }

    private record SettingClick(GuiModule module, SettingEntry<?> setting) {
    }
}
