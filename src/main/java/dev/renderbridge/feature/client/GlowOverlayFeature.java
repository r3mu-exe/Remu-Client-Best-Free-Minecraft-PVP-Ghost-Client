package dev.renderbridge.feature.client;

import dev.renderbridge.compat.CompatFacade;
import dev.renderbridge.engine.DynamicLightingEngine;
import dev.renderbridge.event.events.PacketReceiveListener;
import dev.renderbridge.gui.ClientGuiScreen;
import dev.renderbridge.gui.GuiScreenFactory;
import dev.renderbridge.gui.GuiSounds;
import dev.renderbridge.feature.FeatureCategory;
import dev.renderbridge.feature.Feature;
import dev.renderbridge.config.BooleanSettingEntry;
import dev.renderbridge.config.ModeSettingEntry;
import dev.renderbridge.config.NumberSettingEntry;
import dev.renderbridge.config.StringSettingEntry;
import dev.renderbridge.util.ProtectedText;
import dev.renderbridge.util.VeilHush;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import net.minecraft.network.packet.s2c.play.OpenScreenS2CPacket;
import org.lwjgl.glfw.GLFW;

public final class GlowOverlayFeature extends Feature implements PacketReceiveListener {

	public enum ThemePreset {
		// Remu now holds the website palette exactly (its tailwind config): orange accent on
		// the near-black #111113 / #222226 surfaces. Both screens read their colours from
		// here through GuiTheme, so a preset changes the panel GUI and the sidebar GUI.
		Ember(249, 115, 22, 17, 17, 19, 34, 34, 38),
		Ocean(50, 170, 255, 12, 18, 38, 0, 100, 200),
		Cyber(0, 240, 220, 12, 24, 32, 0, 180, 200),
		Neon(220, 50, 255, 20, 10, 32, 180, 0, 255),
		Fire(255, 110, 20, 32, 14, 10, 255, 50, 0),
		Forest(40, 220, 100, 12, 24, 16, 0, 180, 80),
		Midnight(130, 100, 240, 14, 12, 30, 80, 40, 200),
		Gold(255, 215, 30, 28, 22, 10, 255, 180, 0),
		Glassy(180, 210, 255, 12, 16, 28, 80, 120, 180),
		Black(200, 200, 200, 8, 8, 8, 30, 30, 30),
		// The website's other accent colours, one click each.
		Rose(225, 29, 72, 17, 17, 19, 34, 34, 38),
		Violet(168, 85, 247, 17, 17, 19, 34, 34, 38),
		Indigo(79, 70, 229, 17, 17, 19, 34, 34, 38);

		public final int accentR, accentG, accentB;
		public final int panelR, panelG, panelB;
		public final int outlineR, outlineG, outlineB;

		ThemePreset(int aR, int aG, int aB, int pR, int pG, int pB, int oR, int oG, int oB) {
			this.accentR = aR; this.accentG = aG; this.accentB = aB;
			this.panelR = pR; this.panelG = pG; this.panelB = pB;
			this.outlineR = oR; this.outlineG = oG; this.outlineB = oB;
		}
	}

	public static final ModeSettingEntry<ThemePreset> themePreset = new ModeSettingEntry<>(
			ProtectedText.fromInts(new int[]{0x4A,0x7F,0x69,0x68,0x67}),
			ThemePreset.Ember, ThemePreset.class);

	/**
	 * Which settings screen the client opens. Part of the normal settings, so it is saved
	 * with the config, kept per profile, and shown - and switchable - in both screens.
	 *
	 * <p>The default is the <b>sidebar</b> layout: a new install opens the interface the product
	 * leads with ("new gui ko by default kardena hai matlab koi naya banda use kare toh by default
	 * new wale gui dikhe"). A config that already stored a choice keeps it, so an existing user is
	 * never moved off the layout they picked.
	 */
	public static final ModeSettingEntry<dev.renderbridge.gui.GuiVariant> guiVariant =
			new ModeSettingEntry<>(dev.renderbridge.gui.GuiText.GUI_STYLE,
				dev.renderbridge.gui.GuiVariant.CASCADE,
				dev.renderbridge.gui.GuiVariant.class);

	public static final NumberSettingEntry modernScale = new NumberSettingEntry(ProtectedText.fromInts(new int[]{0x4d,0x74,0x6d,0x69,0x67}), 0.45, 1.5, 0.9, 0.05)
			.setDescription(ProtectedText.fromInts(new int[]{0x5D,0x7F,0x6D,0x6B,0x65,0x5E,0x10,0x5D,0x4E,0x3A,0x74,0x3E,0x23,0x39,0x1D,0x51,0x01,0x01,0xBC,0xD6,0xFE,0xE2,0xE3,0xD2,0xF1,0xFA,0xED,0xFD,0xAA,0xB2,0xA6,0xA4,0x92,0x84,0xCC,0x84,0x8C,0x7F,0x30,0x6A,0x69,0x51,0x40,0x5F,0x45,0x4F,0x2B,0x7F}));
	public static final NumberSettingEntry modernGlass = new NumberSettingEntry(ProtectedText.fromInts(new int[]{0x59,0x7b,0x6d,0x76,0x71,0x42}), 0, 1, 0.1, 0.1)
			.setDescription("Blend more of the blurred game scene into the panels.");
	public static final BooleanSettingEntry hoverDescriptions = new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x56,0x78,0x7a,0x60,0x70,0x1b,0x54,0x4c,0x55,0x3c,0x26,0x24,0x3a,0x37,0x11,0x1e,0x0,0x14}), true)
			.setDescription("Show a short tooltip when you hover over a module or setting.");
	public static final NumberSettingEntry hoverDescriptionSize = new NumberSettingEntry(ProtectedText.fromInts(new int[]{0x56,0x78,0x7a,0x60,0x70,0x1b,0x54,0x4c,0x55,0x3c,0x26,0x24,0x3a,0x37,0x11,0x1e,0x0,0x47,0xef,0xfc,0xe8,0xee}), 75, 175, 100, 5)
			.setDescription("Scale the text in hover descriptions. 100% uses the original size.");
	public static final NumberSettingEntry modernPasses = new NumberSettingEntry(ProtectedText.fromInts(new int[]{0x5c,0x7b,0x79,0x77,0x22,0x6b,0x51,0x5a,0x55,0x3a,0x27}), 1, 5, 3, 1)
			.setDescription(ProtectedText.fromInts(new int[]{0x5D,0x7F,0x6D,0x6B,0x65,0x5E,0x10,0x41,0x49,0x28,0x74,0x20,0x2B,0x2D,0x01,0x51,0x1E,0x06,0xEF,0xE6,0xF7,0xF8,0xA0,0xCA,0xD9,0xC9,0xD0,0xB8,0xB4,0xF3,0xBC,0xA9,0x9B,0xD7,0xAF,0x89,0x8B,0x78,0x7B,0x4E,0x53,0x76,0x14,0x4F,0x4B,0x40,0x33,0x36,0x3C,0x28,0x09,0x1B,0x16,0x45}));
	public static final NumberSettingEntry modernOffset = new NumberSettingEntry(ProtectedText.fromInts(new int[]{0x5c,0x7b,0x79,0x77,0x22,0x74,0x56,0x4f,0x55,0x3a,0x20}), 5, 25, 12, 1)
			.setDescription(ProtectedText.fromInts(new int[]{0x5D,0x7F,0x6D,0x6B,0x65,0x5E,0x10,0x41,0x49,0x28,0x74,0x2B,0x2B,0x31,0x58,0x05,0x06,0x02,0xBC,0xD6,0xFE,0xE2,0xE3,0xD2,0xF1,0xFA,0xED,0xFD,0xB8,0xBF,0xBD,0xB3,0xDE,0x84,0x9C,0x97,0x87,0x7A,0x74,0x7A,0x28}));
	public static final ModeSettingEntry<dev.renderbridge.gui.zxzx.client.services.ClickSounds.Pack> modernSound =
			new ModeSettingEntry<>(ProtectedText.fromInts(new int[]{0x5d,0x7b,0x65,0x66,0x69,0x1b,0x63,0x46,0x53,0x31,0x30,0x3e}), dev.renderbridge.gui.zxzx.client.services.ClickSounds.Pack.BLOP,
					dev.renderbridge.gui.zxzx.client.services.ClickSounds.Pack.class);
	public static final NumberSettingEntry modernSoundVolume = new NumberSettingEntry(ProtectedText.fromInts(new int[]{0x5d,0x7b,0x65,0x66,0x69,0x1b,0x66,0x46,0x4a,0x2a,0x39,0x28}), 0, 1, 0.6, 0.05);

	/**
	 * Dark (default) or light surfaces for both interfaces. A normal setting, so it saves with
	 * the config and appears as the ClickGUI module's "Theme" row.
	 */
	public static final ModeSettingEntry<dev.renderbridge.gui.ClickGuiTheme> clickGuiTheme =
			new ModeSettingEntry<>(dev.renderbridge.gui.GuiText.THEME,
				dev.renderbridge.gui.ClickGuiTheme.DARK,
				dev.renderbridge.gui.ClickGuiTheme.class);

	/**
	 * The accent every control is drawn in: rose, always.
	 *
	 * <p>It is <b>not</b> a row any more - neither screen offers it, so nothing but this default
	 * can reach it ("accent ko by default rose pe rakho and clickgui module se hatado"). The field
	 * stays because it is what {@link #clickGuiAccentRgb()} and the palette read; deleting it would
	 * mean a second place where the accent is spelled out.
	 */
	public static final ModeSettingEntry<dev.renderbridge.gui.AccentChoice> clickGuiAccent =
			new ModeSettingEntry<>(dev.renderbridge.gui.GuiText.ACCENT,
				dev.renderbridge.gui.AccentChoice.ROSE,
				dev.renderbridge.gui.AccentChoice.class);

    // Custom gradient color sliders
    public static final NumberSettingEntry gradStartRed = new NumberSettingEntry(ProtectedText.fromInts(new int[]{0x59,0x65,0x6D,0x61,0x22,0x68,0x44,0x48,0x54,0x2B,0x74,0x1F}), 0, 255, 249, 1);
    public static final NumberSettingEntry gradStartGreen = new NumberSettingEntry(ProtectedText.fromInts(new int[]{0x59,0x65,0x6D,0x61,0x22,0x68,0x44,0x48,0x54,0x2B,0x74,0x0A}), 0, 255, 115, 1);
    public static final NumberSettingEntry gradStartBlue = new NumberSettingEntry(ProtectedText.fromInts(new int[]{0x59,0x65,0x6D,0x61,0x22,0x68,0x44,0x48,0x54,0x2B,0x74,0x0F}), 0, 255, 22, 1);
    public static final NumberSettingEntry gradEndRed = new NumberSettingEntry(ProtectedText.fromInts(new int[]{0x59,0x65,0x6D,0x61,0x22,0x7E,0x5E,0x4D,0x06,0x0D}), 0, 255, 34, 1);
    public static final NumberSettingEntry gradEndGreen = new NumberSettingEntry(ProtectedText.fromInts(new int[]{0x59,0x65,0x6D,0x61,0x22,0x7E,0x5E,0x4D,0x06,0x18}), 0, 255, 34, 1);
    public static final NumberSettingEntry gradEndBlue = new NumberSettingEntry(ProtectedText.fromInts(new int[]{0x59,0x65,0x6D,0x61,0x22,0x7E,0x5E,0x4D,0x06,0x1D}), 0, 255, 38, 1);

	public static void applyPreset(ThemePreset preset) {
		red.setValue(preset.accentR); green.setValue(preset.accentG); blue.setValue(preset.accentB);
		panelRed.setValue(preset.panelR); panelGreen.setValue(preset.panelG); panelBlue.setValue(preset.panelB);
		outlineRed.setValue(preset.outlineR); outlineGreen.setValue(preset.outlineG); outlineBlue.setValue(preset.outlineB);
		// Set gradient start/end from accent + outline
		gradStartRed.setValue(preset.accentR); gradStartGreen.setValue(preset.accentG); gradStartBlue.setValue(preset.accentB);
		// The end stop darkens the accent instead of falling to the near-black outline, so
		// headers, sliders and pills keep the site's orange wash instead of fading to grey.
		gradEndRed.setValue(Math.round(preset.accentR * GRADIENT_END_SHADE));
		gradEndGreen.setValue(Math.round(preset.accentG * GRADIENT_END_SHADE));
		gradEndBlue.setValue(Math.round(preset.accentB * GRADIENT_END_SHADE));
		rainbow.setValue(false);
	}

	/** How far the gradient's end stop is darkened from the accent (see {@link #applyPreset}). */
	private static final float GRADIENT_END_SHADE = 0.55F;

	/**
	 * Bumped whenever the shipped default palette changes.
	 *
	 * <p>Colours are ordinary persisted settings, so a config written by an older build keeps
	 * re-applying its own palette and the new look never reaches it. The revision is stored
	 * with the config: a config below the current revision is migrated once, and any palette
	 * the user picks afterwards sticks for good.
	 *
	 * <p>Revision 3 is the fixed role table in {@code gui/kit/Theme} (the light secondary greys
	 * are deeper, and every role carries its own alpha). Both screens draw from those roles now,
	 * so the migration only cleans up the legacy colour settings; it never touches a module,
	 * keybind or layout choice.
	 */
	private static final int THEME_REVISION = 3;

	/**
	 * Migrates the colour settings to the current shipped palette (the website's).
	 *
	 * <p>Only the colours are touched - never a module, keybind or layout choice - and it
	 * runs at most once per config, so hand-picked colours are preserved from then on.
	 *
	 * @return {@code true} when something changed and the config should be saved
	 */
	public static boolean ensureSitePalette() {
		if (themeRevision.getValueInt() >= THEME_REVISION) return false;
		applyPreset(ThemePreset.Ember);
		// The sidebar's size used to be able to hold the removed FIT value (8.0). Snap it onto
		// a real preset, otherwise a config that was saved with it would keep asking for a
		// window larger than the design allows.
		sidebarScale.setValue(dev.renderbridge.gui.kit.UiScale.sanitise(sidebarScale()));
		// Text, muted labels and control tracks are part of the site palette too.
		textRed.setValue(250); textGreen.setValue(250); textBlue.setValue(250);
		mutedRed.setValue(82); mutedGreen.setValue(82); mutedBlue.setValue(91);
		trackRed.setValue(26); trackGreen.setValue(26); trackBlue.setValue(29);
		themeRevision.setValue(THEME_REVISION);
		return true;
	}

	public static final NumberSettingEntry red = new NumberSettingEntry(ProtectedText.fromInts(new int[]{0x4C,0x72,0x68}), 0, 255, 249, 1);
	public static final NumberSettingEntry green = new NumberSettingEntry(ProtectedText.fromInts(new int[]{0x59,0x65,0x69,0x60,0x6C}), 0, 255, 115, 1);
	public static final NumberSettingEntry blue = new NumberSettingEntry(ProtectedText.fromInts(new int[]{0x5C,0x7B,0x79,0x60}), 0, 255, 22, 1);

	public static final NumberSettingEntry panelRed = new NumberSettingEntry(ProtectedText.fromInts(new int[]{0x4E,0x76,0x62,0x60,0x6E,0x1B,0x62,0x4C,0x42}), 0, 255, 17, 1);
	public static final NumberSettingEntry panelGreen = new NumberSettingEntry(ProtectedText.fromInts(new int[]{0x4E,0x76,0x62,0x60,0x6E,0x1B,0x77,0x5B,0x43,0x3A,0x3A}), 0, 255, 17, 1);
	public static final NumberSettingEntry panelBlue = new NumberSettingEntry(ProtectedText.fromInts(new int[]{0x4E,0x76,0x62,0x60,0x6E,0x1B,0x72,0x45,0x53,0x3A}), 0, 255, 19, 1);
	public static final NumberSettingEntry outlineRed = new NumberSettingEntry(ProtectedText.fromInts(new int[]{0x51,0x62,0x78,0x69,0x6B,0x55,0x55,0x09,0x74,0x3A,0x30}), 0, 255, 34, 1);
	public static final NumberSettingEntry outlineGreen = new NumberSettingEntry(ProtectedText.fromInts(new int[]{0x51,0x62,0x78,0x69,0x6B,0x55,0x55,0x09,0x61,0x2D,0x31,0x28,0x24}), 0, 255, 34, 1);
	public static final NumberSettingEntry outlineBlue = new NumberSettingEntry(ProtectedText.fromInts(new int[]{0x51,0x62,0x78,0x69,0x6B,0x55,0x55,0x09,0x64,0x33,0x21,0x28}), 0, 255, 38, 1);
	public static final NumberSettingEntry textRed = new NumberSettingEntry(ProtectedText.fromInts(new int[]{0x4A,0x72,0x74,0x71,0x22,0x69,0x55,0x4D}), 0, 255, 250, 1);
	public static final NumberSettingEntry textGreen = new NumberSettingEntry(ProtectedText.fromInts(new int[]{0x4A,0x72,0x74,0x71,0x22,0x7C,0x42,0x4C,0x43,0x31}), 0, 255, 250, 1);
	public static final NumberSettingEntry textBlue = new NumberSettingEntry(ProtectedText.fromInts(new int[]{0x4A,0x72,0x74,0x71,0x22,0x79,0x5C,0x5C,0x43}), 0, 255, 250, 1);
	public static final NumberSettingEntry mutedRed = new NumberSettingEntry(ProtectedText.fromInts(new int[]{0x53,0x62,0x78,0x60,0x66,0x1B,0x62,0x4C,0x42}), 0, 255, 82, 1);
	public static final NumberSettingEntry mutedGreen = new NumberSettingEntry(ProtectedText.fromInts(new int[]{0x53,0x62,0x78,0x60,0x66,0x1B,0x77,0x5B,0x43,0x3A,0x3A}), 0, 255, 82, 1);
	public static final NumberSettingEntry mutedBlue = new NumberSettingEntry(ProtectedText.fromInts(new int[]{0x53,0x62,0x78,0x60,0x66,0x1B,0x72,0x45,0x53,0x3A}), 0, 255, 91, 1);
	public static final NumberSettingEntry trackRed = new NumberSettingEntry(ProtectedText.fromInts(new int[]{0x4A,0x65,0x6D,0x66,0x69,0x1B,0x62,0x4C,0x42}), 0, 255, 26, 1);
	public static final NumberSettingEntry trackGreen = new NumberSettingEntry(ProtectedText.fromInts(new int[]{0x4A,0x65,0x6D,0x66,0x69,0x1B,0x77,0x5B,0x43,0x3A,0x3A}), 0, 255, 26, 1);
	public static final NumberSettingEntry trackBlue = new NumberSettingEntry(ProtectedText.fromInts(new int[]{0x4A,0x65,0x6D,0x66,0x69,0x1B,0x72,0x45,0x53,0x3A}), 0, 255, 29, 1);
	public static final NumberSettingEntry alphaWindow = new NumberSettingEntry(ProtectedText.fromInts(new int[]{0x49,0x7E,0x62,0x61,0x6D,0x4C,0x10,0x68,0x4A,0x2F,0x3C,0x2C}), 0, 255, 255, 1);
	public static final NumberSettingEntry settingsAlpha = new NumberSettingEntry(ProtectedText.fromInts(new int[]{0x4D,0x72,0x78,0x71,0x6B,0x55,0x57,0x5A,0x06,0x1E,0x38,0x3D,0x22,0x22}), 0, 255, 255, 1);
	public static final NumberSettingEntry hoverAlpha = new NumberSettingEntry(ProtectedText.fromInts(new int[]{0x56,0x78,0x7A,0x60,0x70,0x1B,0x71,0x45,0x56,0x37,0x35}), 0, 255, 13, 1);
	public static final NumberSettingEntry glowAlpha = new NumberSettingEntry(ProtectedText.fromInts(new int[]{0x59,0x7B,0x63,0x72,0x22,0x7A,0x5C,0x59,0x4E,0x3E}), 0, 255, 46, 1);
	// Hidden from the settings list; Ctrl + wheel adjusts and persists this value.
	public static final NumberSettingEntry guiScale = new NumberSettingEntry(ProtectedText.fromInts(new int[]{0x59,0x42,0x45,0x25,0x51,0x58,0x51,0x45,0x43}), 0.50, 1.60, 0.70, 0.05);

	/**
	 * The sidebar interface's own size: one of {@code UiScale}'s four presets (100 %, 125 %,
	 * 150 %, 200 %), defaulting to 100 % like the interface it was ported from. The panel
	 * screen keeps its own {@link #guiScale}, which is why this is a separate entry.
	 *
	 * <p>{@link #sidebarScale()} sanitises the stored value, so a config written by a build
	 * whose default was {@code FIT} (8.0) opens at 100 % instead of a window the size of the
	 * screen.
	 */
	public static final NumberSettingEntry sidebarScale = new NumberSettingEntry(ProtectedText.fromInts(new int[]{0x4B,0x5E,0x2C,0x56,0x61,0x5A,0x5C,0x4C}), 1.00, 2.00, 1.00, 0.25);
	/** Palette revision marker; hidden, see {@link #ensureSitePalette()}. */
	public static final NumberSettingEntry themeRevision = new NumberSettingEntry(ProtectedText.fromInts(new int[]{0x4A,0x7F,0x69,0x68,0x67,0x1B,0x4C,0x78,0x6B,0x67,0x6D,0x4D,0x67,0x78,0x63}), 0, 8, 0, 1);
	public static final NumberSettingEntry panelWidth = new NumberSettingEntry(ProtectedText.fromInts(new int[]{0x4E,0x76,0x62,0x60,0x6E,0x1B,0x67,0x40,0x42,0x2B,0x3C}), 100, 260, 136, 1);
	public static final NumberSettingEntry panelGap = new NumberSettingEntry(ProtectedText.fromInts(new int[]{0x4E,0x76,0x62,0x60,0x6E,0x1B,0x77,0x48,0x56}), 0, 24, 5, 1);
	public static final NumberSettingEntry headerHeight = new NumberSettingEntry(ProtectedText.fromInts(new int[]{0x56,0x72,0x6D,0x61,0x67,0x49,0x10,0x61,0x43,0x36,0x33,0x25,0x3E}), 14, 32, 19, 1);
	public static final NumberSettingEntry moduleHeight = new NumberSettingEntry(ProtectedText.fromInts(new int[]{0x58,0x72,0x6D,0x71,0x77,0x49,0x55,0x09,0x6E,0x3A,0x3D,0x2A,0x22,0x37}), 12, 26, 15, 1);
	public static final NumberSettingEntry settingHeight = new NumberSettingEntry(ProtectedText.fromInts(new int[]{0x4D,0x72,0x78,0x71,0x6B,0x55,0x57,0x6C,0x48,0x2B,0x26,0x34,0x6A,0x0B,0x1D,0x18,0x09,0x0F,0xE8}), 14, 26, 17, 1);
	// Post processing was removed on 2026-09-29 (the user asked for it back on the previous day and
	// then for it to go: "remove post processing"). Nothing draws the backdrop blur any more, so
	// the ClickGUI module no longer owns a switch for it and no screen runs a pass. Do not bring
	// the switch back without one: a setting that toggles nothing is the exact state the old
	// `Shader Background` row was in after the modern GUI was deleted.
	public static final NumberSettingEntry animationSpeed = new NumberSettingEntry(ProtectedText.fromInts(new int[]{0x5F,0x79,0x65,0x68,0x63,0x4F,0x59,0x46,0x48,0x7F,0x07,0x3D,0x2F,0x26,0x1C}), 0.5, 2.0, 1.5, 0.1);
	public static final NumberSettingEntry settingSlide = new NumberSettingEntry(ProtectedText.fromInts(new int[]{0x4D,0x72,0x78,0x71,0x6B,0x55,0x57,0x6C,0x48,0x2B,0x26,0x34,0x6A,0x10,0x14,0x18,0x0A,0x02}), 0, 10, 0, 1);
	public static final NumberSettingEntry scrollSpeed = new NumberSettingEntry(ProtectedText.fromInts(new int[]{0x4D,0x74,0x7E,0x6A,0x6E,0x57,0x10,0x7A,0x56,0x3A,0x31,0x29}), 6, 36, 17, 1);

	public static final BooleanSettingEntry breathing = new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x5C,0x65,0x69,0x64,0x76,0x53,0x59,0x47,0x41}), false)
			.setDescription(ProtectedText.fromInts(new int[]{0x5D,0x78,0x60,0x6A,0x70,0x1B,0x52,0x5B,0x43,0x3E,0x20,0x25,0x23,0x2D,0x1F,0x51,0x0B,0x01,0xFA,0xF0,0xF1,0xFF,0xA0,0x91,0xD9,0xC1,0xC8,0xA4,0xFA,0xA4,0xA1,0xB5,0x96,0xD7,0x9E,0x84,0x8B,0x75,0x72,0x66,0x71,0x1F,0x5B,0x4B,0x4C,0x0A}));
	public static final BooleanSettingEntry rainbow = new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x4C,0x76,0x65,0x6B,0x60,0x54,0x47}), false)
			.setDescription(ProtectedText.fromInts(new int[]{0x5B,0x79,0x6D,0x67,0x6E,0x5E,0x43,0x09,0x6A,0x18,0x16,0x19,0x1B,0x63,0x15,0x1E,0x0A,0x02}));

	public static final BooleanSettingEntry background = new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x5C,0x76,0x6F,0x6E,0x65,0x49,0x5F,0x5C,0x48,0x3B}), true).setDescription(ProtectedText.fromInts(new int[]{0x4C,0x72,0x62,0x61,0x67,0x49,0x43,0x09,0x52,0x37,0x31,0x6D,0x28,0x22,0x1B,0x1A,0x09,0x15,0xF3,0xE0,0xFC,0xEF,0xA0,0xD6,0xD0,0x8F,0xD0,0xB5,0xBF,0xF3,0x8B,0xAD,0x97,0x94,0x87,0xC5,0xA5,0x6E,0x79}));
	public static final NumberSettingEntry backgroundCapacity = new NumberSettingEntry(ProtectedText.fromInts(new int[]{0x5C,0x76,0x6F,0x6E,0x65,0x49,0x5F,0x5C,0x48,0x3B,0x74,0x0E,0x2B,0x33,0x19,0x12,0x07,0x13,0xE5}), 0, 255, 140, 1)
			.setVisible(() -> background.getValue());
	public static final BooleanSettingEntry customFont = new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x5D,0x62,0x7F,0x71,0x6D,0x56,0x10,0x6F,0x49,0x31,0x20}), true);

	private static final BooleanSettingEntry preventClose = new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x4E,0x65,0x69,0x73,0x67,0x55,0x44,0x09,0x65,0x33,0x3B,0x3E,0x2F}), true)
			.setDescription(ProtectedText.fromInts(new int[]{0x58,0x78,0x7E,0x25,0x71,0x5E,0x42,0x5F,0x43,0x2D,0x27,0x6D,0x3D,0x2A,0x0C,0x19,0x4E,0x01,0xEE,0xF0,0xF7,0xF1,0xE5,0x99,0xC6,0xC3,0xD1,0xBA,0xB3,0xBD,0xBB,0xE1,0x8A,0x9F,0x8D,0x91,0xC2,0x7F,0x7F,0x67,0x21,0x4B,0x14,0x41,0x4F,0x57,0x78,0x28,0x21,0x32,0x5C,0x1A,0x02,0x0E,0x0E,0xB9,0xE2,0xE7,0xE1,0x9D,0xFD,0xE6,0xE1}));

	public static final BooleanSettingEntry roundedCorners = new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x4C,0x78,0x79,0x6B,0x66,0x5E,0x54,0x09,0x65,0x30,0x26,0x23,0x2F,0x31,0x0B}), true)
			.setDescription(ProtectedText.fromInts(new int[]{0x4C,0x78,0x79,0x6B,0x66,0x1B,0x40,0x48,0x48,0x3A,0x38,0x6D,0x29,0x2C,0x0A,0x1F,0x0B,0x15,0xEF,0xBB,0xB2,0xCF,0xE9,0xCA,0xD7,0xCD,0xC8,0xB8,0xFA,0xB5,0xA7,0xB3,0xDE,0x92,0x94,0x84,0x81,0x6F,0x30,0x7A,0x77,0x4A,0x55,0x5F,0x4F,0x03,0x28,0x30,0x20,0x22,0x10,0x06}));
	public static final NumberSettingEntry roundQuads = new NumberSettingEntry(ProtectedText.fromInts(new int[]{0x4C,0x78,0x79,0x6B,0x66,0x55,0x55,0x5A,0x55}), 1, 10, 2, 1)
			.setVisible(() -> roundedCorners.getValue());
	public static final ModeSettingEntry<AnimationMode> animationMode = new ModeSettingEntry<>(ProtectedText.fromInts(new int[]{0x5F,0x79,0x65,0x68,0x63,0x4F,0x59,0x46,0x48,0x2C}), AnimationMode.Positive, AnimationMode.class);
	public static final BooleanSettingEntry antiAliasing = new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x53,0x44,0x4D,0x44}), true)
			.setDescription(ProtectedText.fromInts(new int[]{0x5F,0x79,0x78,0x6C,0x22,0x7A,0x5C,0x40,0x47,0x2C,0x3D,0x23,0x2D,0x63,0x04,0x51,0x3A,0x0F,0xF5,0xE6,0xB2,0xE8,0xE1,0xD7,0x96,0xC6,0xC9,0xAD,0xBB,0xB0,0xBC,0xE1,0x8E,0x92,0x9E,0x83,0x8D,0x69,0x7D,0x68,0x68,0x5C,0x51,0x0D,0x43,0x45,0x78,0x28,0x21,0x32,0x5B,0x07,0x17,0x4B,0x15,0xEA,0xFF,0xE1,0xE3,0x9D,0xCE,0xC1,0xC9,0xC2,0xBB,0xA5,0xBF,0xE5,0xA0,0x8E,0x84,0xC9,0x81,0x76,0x62,0x68,0x79,0x23,0x4C,0x59,0x4B,0x4A,0x7C,0x34,0x72,0x38,0x2D,0x16,0x19,0x1B,0x0C,0xF8,0xE8,0xB3,0xE4,0xEE,0xD1,0xDC,0x8C,0xD9}));

	/**
	 * Whether the vanilla HUD is dropped while one of the client's screens is open.
	 *
	 * <p>On is the shipped look: the panels are complete, so the hotbar, hearts and XP bar
	 * underneath them would only show through. Off puts the whole vanilla HUD back behind the
	 * panels - the hotbar included - for the player who wants to see it while the menu is open.
	 * The loader's {@code HazeMixin} reads the published flag, never this class directly.
	 */
	public static final BooleanSettingEntry hideVanillaHud = new BooleanSettingEntry(
			ProtectedText.fromInts(new int[]{0x56,0x7E,0x68,0x60,0x22,0x6D,0x51,0x47,0x4F,0x33,0x38,0x2C,0x6A,0x0B,0x2D,0x35}), true)
			.setDescription(ProtectedText.fromInts(new int[]{0x4D,0x7F,0x63,0x72,0x71,0x1B,0x44,0x41,0x43,0x7F,0x22,0x2C,0x24,0x2A,0x14,0x1D,0x0F,0x47,0xF4,0xFA,0xE6,0xE9,0xE1,0xCB,0x96,0xCE,0xCA,0xB9,0xFA,0x9B,0x9D,0x85,0xDE,0x95,0x89,0x8D,0x8B,0x75,0x74,0x29,0x72,0x57,0x51,0x0D,0x49,0x4F,0x31,0x34,0x20,0x33,0x5C,0x06,0x11,0x19,0x05,0xFC,0xF8,0xFC,0xA4,0xD4,0xD4,0xC0,0xDC,0xC4,0xBF,0xB3,0xEC,0xAA,0xA4,0xDB,0x98,0x80,0x82,0x76,0x7A,0x6A,0x2A,0x77,0x50,0x54,0x43,0x09}));

	public static final StringSettingEntry hiddenCategories = new StringSettingEntry(ProtectedText.fromInts(new int[]{0x56,0x7E,0x68,0x61,0x67,0x55,0x10,0x6A,0x47,0x2B,0x31,0x2A,0x25,0x31,0x11,0x14,0x1D}), "")
			.setDescription(ProtectedText.fromInts(new int[]{0x5D,0x78,0x61,0x68,0x63,0x16,0x43,0x4C,0x56,0x3E,0x26,0x2C,0x3E,0x26,0x1C,0x51,0x0D,0x06,0xE8,0xF0,0xF5,0xE4,0xF2,0xC0,0x96,0xC1,0xC5,0xB0,0xBF,0xA0,0xE8,0xB5,0x91,0xD7,0x84,0x8C,0x86,0x7E,0x30,0x21,0x55,0x48,0x5B,0x5F,0x4E,0x0F,0x78,0x12,0x3C,0x3E,0x0F,0x01,0x13,0x07,0x4C,0xB9,0xDB,0xE6,0xF7,0xDE,0x96,0x93,0xFA,0xC4,0xB0,0xB3,0xA9,0xB7,0xEE,0xDB,0xB3,0x85,0x8F,0x7A,0x7A,0x79,0x23}));
	public static final StringSettingEntry hiddenModules = new StringSettingEntry(ProtectedText.fromInts(new int[]{0x56,0x7E,0x68,0x61,0x67,0x55,0x10,0x64,0x49,0x3B,0x21,0x21,0x2F,0x30}), "")
			.setDescription(ProtectedText.fromInts(new int[]{0x5D,0x78,0x61,0x68,0x63,0x16,0x43,0x4C,0x56,0x3E,0x26,0x2C,0x3E,0x26,0x1C,0x51,0x03,0x08,0xF8,0xE0,0xFE,0xEE,0xA0,0xD7,0xD7,0xC2,0xC1,0xAE,0xFA,0xA7,0xA7,0xE1,0x96,0x9E,0x88,0x80}));
	public static final BooleanSettingEntry showOldModules = new BooleanSettingEntry(
			ProtectedText.fromInts(new int[]{77,127,99,114,34,116,92,77,6,18,59,41,63,47,29,2}), false)
			.setDescription(ProtectedText.fromInts(new int[]{90,126,127,117,110,90,73,9,84,58,32,36,56,38,28,81,3,8,248,224,254,238,243,153,223,193,132,158,182,186,171,170,185,162,165}));

	public enum AnimationMode {
		Normal, Positive, Off;
	}

	public GlowOverlayFeature() {
		super(ProtectedText.fromInts(new int[]{0x5D,0x7B,0x65,0x66,0x69,0x7C,0x65,0x60}),
				ProtectedText.fromInts(new int[]{0x4D,0x72,0x78,0x71,0x6B,0x55,0x57,0x5A,0x06,0x39,0x3B,0x3F,0x6A,0x37,0x10,0x14,0x4E,0x04,0xF0,0xFC,0xF7,0xE5,0xF4}),
				GLFW.GLFW_KEY_RIGHT_SHIFT,
				FeatureCategory.INTERFACE);

		// No accent row: the interface's accent is rose, and a setting that only ever moves one
		// glyph's tint is a row the user asked to be rid of ("accent ko by default rose pe rakho
		// and clickgui module se hatado"). The field stays - it is what draws the accent - it is
		// simply not a row any more, so nothing but the default can reach it.
		modernSound.setDescription("Choose the sound played when a module is toggled.");
		modernSoundVolume.setDescription("Set how loud the module toggle sound plays.");
		clickGuiTheme.setVisible(false);
		roundQuads.setDescription("Round the corners of GUI controls.");
		addSettings(roundedCorners, roundQuads, alphaWindow, guiVariant, clickGuiTheme,
				guiScale.setVisible(() -> false),
				// Persisted so it survives a restart, but the size control lives in the sidebar's
				// own settings menu rather than as a module row.
				sidebarScale.setVisible(() -> false),
				// Persisted so the palette migration runs once per config, but never a row.
				themeRevision.setVisible(() -> false),
				// Appended last, so every row above keeps its index in the legacy config order.
				showOldModules,
				hideVanillaHud, modernScale, modernGlass, modernPasses, modernOffset, modernSound,
				modernSoundVolume.andVisible(() -> !modernSound.isMode(
						dev.renderbridge.gui.zxzx.client.services.ClickSounds.Pack.OFF)),
				hoverDescriptions, hoverDescriptionSize);
		guiVariant.setVisible(false);
	}

	@Override
	public java.util.List<dev.renderbridge.config.SettingEntry<?>> legacySettingOrder() {
		var rows = new java.util.ArrayList<>(getSettings());
		rows.remove(hoverDescriptions);
		rows.remove(hoverDescriptionSize);
		rows.add(hoverDescriptions);
		rows.add(hoverDescriptionSize);
		return rows;
	}

	public static float hoverDescriptionScale() {
		return hoverDescriptionSize.getValueFloat() / 100f;
	}

	/** True when the user picked the light palette. */
	public static boolean lightTheme() {
		return false;
	}

	/**
	 * Publishes {@link #hideVanillaHud} to the loader-side HUD mixin. Called when the interface
	 * opens and on every frame it draws, so a stored config is applied on the first open and a
	 * click on the row takes effect immediately.
	 *
	 * <p>Stream Proof overrides the row: while that module is on, the vanilla HUD (hotbar, hearts,
	 * XP, crosshair) stays on the player's screen, because the capture-excluded surface carries
	 * this client's 2D drawing and never the game's own HUD - hiding it would take it from the
	 * player without taking it from the recording.
	 */
	public static void publishHudVisibility() {
		CompatFacade.hideVanillaHud = hideVanillaHud.getValue() && !VeilHush.streamProofOn();
	}

	/** The accent the interface is drawn in, as a bare RGB. */
	public static int clickGuiAccentRgb() {
		return clickGuiAccent.getMode().rgb();
	}

	/**
	 * The sidebar interface's size request (see {@link #sidebarScale}), as one of the four legal
	 * presets. Never returns an out-of-range value, so the layout can trust it.
	 */
	public static float sidebarScale() {
		return dev.renderbridge.gui.kit.UiScale.sanitise((float) sidebarScale.getValue());
	}

	public static void setSidebarScale(float value) {
		sidebarScale.setValue(dev.renderbridge.gui.kit.UiScale.sanitise(value));
	}

	/** The size preset index (see {@code gui.kit.UiScale}) the stored value belongs to. */
	public static int sidebarScaleIndex() {
		return dev.renderbridge.gui.kit.UiScale.nearest(sidebarScale()).ordinal();
	}

	public static void setSidebarScaleIndex(int index) {
		var all = dev.renderbridge.gui.kit.UiScale.ALL;
		setSidebarScale(all[Math.max(0, Math.min(index, all.length - 1))].factor);
	}

	@Override
	public void onEnable() {
		publishHudVisibility();
		eventBus.add(PacketReceiveListener.class, this);
		if (mc.getWindow() == null) {
			super.onEnable();
			return;
		}
		DynamicLightingEngine.INSTANCE.previousScreen = mc.currentScreen;

		if (mc.currentScreen instanceof InventoryScreen) {
			DynamicLightingEngine.INSTANCE.guiInitialized = true;
		}

		DynamicLightingEngine.INSTANCE.settingsScreen = GuiScreenFactory.createSelected();
		mc.setScreenAndRender(DynamicLightingEngine.INSTANCE.settingsScreen);
		// The opening cue goes through the same table the screen plays its own sounds from, so it
		// is the voice the user picked instead of a second, older one that never changed with it.

		super.onEnable();
	}

	@Override
	public void onDisable() {
		eventBus.remove(PacketReceiveListener.class, this);

		if (mc.currentScreen instanceof ClientGuiScreen guiScreen) {
			// The screen owns its exit. A screen with a closing animation starts it here and tears
			// itself down when the animation is over; tearing it down from this side instead is
			// what made RShift close the interface in a single frame while Escape - which goes
			// through the screen's own close() - animated.
			guiScreen.requestClose();
		} else if (mc.currentScreen instanceof InventoryScreen) {
			DynamicLightingEngine.INSTANCE.guiInitialized = false;
		}

		super.onDisable();
	}

	@Override
	public void onPacketReceive(PacketReceiveEvent event) {
		if (DynamicLightingEngine.INSTANCE.guiInitialized) {
			if (event.packet instanceof OpenScreenS2CPacket) {
				if (preventClose.getValue())
					event.cancel();
			}
		}
	}
}
