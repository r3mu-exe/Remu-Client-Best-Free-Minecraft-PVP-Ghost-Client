package dev.renderbridge.config;

import java.util.function.BooleanSupplier;

import dev.renderbridge.gui.GuiVariant;

/**
 * A colour row: three channel settings, presented as the one colour they are.
 *
 * <p>Every colour this client shipped before the picker was a group of bare 0-255 number
 * rows - the source of each port had one {@code new Color(r, g, b, a)} and this settings
 * framework had no colour a saved block could carry, so the colour was split into its bytes
 * and the user was left with three sliders that only mean something together. This entry is
 * that missing type: it holds the same three {@link NumberSettingEntry} rows and reads and
 * writes them as one packed colour.
 *
 * <p>It owns <b>no</b> value of its own, deliberately:
 *
 * <ul>
 *   <li>the three channels stay the persisted settings, so every value a user already saved
 *       is still theirs - a picker that moved the colour to a new key would reset it,</li>
 *   <li>the module keeps reading exactly the rows it always read (a row that is not read is a
 *       row that must not ship), and</li>
 *   <li>the window draws the picker in place of the three slider rows, with the channels
 *       {@code setVisible(() -> false)} - they persist, they are read, and they are no longer
 *       three numbers nobody can picture.</li>
 * </ul>
 *
 * <p>{@code ConfigStore} and {@code ProfileStore} write a setting by its type, so this entry
 * is skipped there on purpose: its channels are what is saved, and a second key for the same
 * colour could only disagree with them.
 *
 * <p><b>Both layouts stay usable.</b> Only the sidebar layout draws a picker; the panels layout
 * is the older screen and has no colour control of its own, so {@link #channelsVisible()} keeps the
 * three channel rows visible there and this row hides itself ({@link #visibleWhen}). Nothing is
 * lost either way: the sidebar edits the colour through the picker, panels keeps editing it
 * through the rows it always had, and a stored value is the channels' own in both.
 */
public final class ColorSettingEntry extends SettingEntry<ColorSettingEntry> {

	/**
	 * True while the picker is the editor a colour row draws through - the sidebar layout.
	 *
	 * <p>Read on every visibility check rather than cached, so flipping the GUI style in the
	 * settings menu moves the colour rows with it, without a restart.
	 */
	public static boolean pickerShown() {
		return GuiVariant.current() != GuiVariant.PANELS;
	}

	/**
	 * The gate of the three channel rows a colour row presents: hidden in the sidebar, where the
	 * picker edits them, and the module's own rows in the panels layout, which has no picker.
	 */
	public static BooleanSupplier channelsVisible() {
		return () -> !pickerShown();
	}

	/**
	 * The same gate for a colour the module itself gates ("only while Custom Fog is on"): the rows
	 * follow that switch again the moment the picker is not the editor.
	 */
	public static BooleanSupplier channelsVisible(BooleanSupplier moduleGate) {
		BooleanSupplier gate = moduleGate;
		return () -> !pickerShown() && (gate == null || gate.getAsBoolean());
	}

	/**
	 * Adds the module's own gate ("only while Custom Fog is on") to the picker's own: the row is
	 * drawn when the picker is up <b>and</b> the module says the colour applies.
	 */
	public ColorSettingEntry visibleWhen(BooleanSupplier moduleGate) {
		BooleanSupplier gate = moduleGate;
		setVisible(() -> pickerShown() && (gate == null || gate.getAsBoolean()));
		return this;
	}

	private final NumberSettingEntry red;
	private final NumberSettingEntry green;
	private final NumberSettingEntry blue;

	public ColorSettingEntry(CharSequence name, NumberSettingEntry red, NumberSettingEntry green,
	                         NumberSettingEntry blue) {
		super(name);
		this.red = red;
		this.green = green;
		this.blue = blue;
		// Hidden by default: a layout that cannot draw a picker must not draw an empty row where
		// the three channels used to be (see the class doc).
		setVisible(() -> pickerShown());
	}

	/** The row the red channel is stored in, so a test can read what the picker wrote. */
	public NumberSettingEntry red() {
		return red;
	}

	public NumberSettingEntry green() {
		return green;
	}

	public NumberSettingEntry blue() {
		return blue;
	}

	/** The colour the three channels hold right now, as 0xRRGGBB. */
	public int getColor() {
		return channel(red) << 16 | channel(green) << 8 | channel(blue);
	}

	/**
	 * Writes a colour through the three channels.
	 *
	 * <p>Each channel keeps its own clamp and step ({@code NumberSettingEntry.setValue} owns
	 * them), so a colour goes into the very settings the module reads - there is no second
	 * place the value could live.
	 */
	public void setColor(int rgb) {
		red.setValue(rgb >> 16 & 0xFF);
		green.setValue(rgb >> 8 & 0xFF);
		blue.setValue(rgb & 0xFF);
	}

	/** A channel as the 0-255 byte a colour carries, whatever the slider's own step quantised to. */
	private static int channel(NumberSettingEntry entry) {
		int value = entry.getValueInt();
		return value < 0 ? 0 : (value > 255 ? 255 : value);
	}
}
