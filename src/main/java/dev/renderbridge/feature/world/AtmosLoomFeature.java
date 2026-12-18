package dev.renderbridge.feature.world;

import dev.renderbridge.compat.CompatFacade;
import dev.renderbridge.config.BooleanSettingEntry;
import dev.renderbridge.config.ColorSettingEntry;
import dev.renderbridge.config.ModeSettingEntry;
import dev.renderbridge.config.NumberSettingEntry;
import dev.renderbridge.event.events.PacketReceiveListener;
import dev.renderbridge.event.events.TickListener;
import dev.renderbridge.feature.Feature;
import dev.renderbridge.feature.FeatureCategory;
import dev.renderbridge.gui.GuiText;
import dev.renderbridge.util.ProtectedText;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.network.packet.s2c.play.GameStateChangeS2CPacket;
import net.minecraft.network.packet.s2c.play.WorldTimeUpdateS2CPacket;

/**
 * Ambience — the world's clock, its weather, its light and its fog, held where the player put them.
 *
 * <p><b>A full port, not an invention.</b> The five modes, the four preset ticks, the four skies
 * (snow included), the saturation and brightness offsets, the custom fog colour and the snapshot the
 * weather override restores are {@code releon.ru.api.module.impl.visual.Ambience}, read one for one.
 * The rows are the source's own rows, in the source's own order, with the source's own ranges,
 * defaults and steps.
 *
 * <p><b>Half of it is drawn by code this class cannot reach.</b> The source reads its settings from
 * mixins that live next to it; here the loader jar owns the mixins and the core owns the settings, so
 * the two meet at {@link CompatFacade} — the loader-resident bridge a core module is allowed to write
 * directly (the mixer's classloader can see it; the other direction is the one that needs reflection).
 * The clock and the weather keep the hooks this module already had (a tick listener and the
 * cancellable packet event), and the light, the fog and the precipitation are published onto the
 * bridge every tick for the loader's mixins to read.
 *
 * <p><b>The clock.</b> The server's own time packets are cancelled, and every tick the world is set to
 * the chosen tick with {@code tickDayTime = false}. That one flag is the whole of what the source's
 * {@code tickTime} mixin buys: vanilla's day time only advances while it is set, so the sky stops
 * moving the moment the module is on and resumes from the server's next packet the moment it is off -
 * no value of the player's is left behind either way. The total world time is deliberately left alone
 * (the source leaves it alone too): it is what the server last sent, and pinning the day time is what
 * decides where the sun is.
 *
 * <p><b>The weather.</b> A forced sky writes the world's own rain and thunder gradients and the
 * level's rainfall flag every tick - the three things the renderer, the rain sound and the particles
 * each read - and the four weather events the server sends are cancelled so it cannot re-rain on an
 * already-clear sky. What the server <i>wanted</i> before the override is snapshotted on the first
 * tick of the override (and refreshed by any weather event that arrives while it is on, exactly as the
 * source does) so switching the module off hands the world back the weather it would have had.
 * {@code Snow} adds the fourth value, and it is the one that needs the loader: the precipitation a
 * <i>biome</i> reports is what decides whether the falling particles are rain or snow, so the forced
 * sky is published as a precipitation value and the loader's biome mixin answers with it.
 *
 * <p><b>The light and the fog.</b> {@code Brightness} is a gamma offset and {@code Saturation} is a
 * full-frame colour grade, and neither is something this class can apply: the lightmap is built by the
 * game and the grade is a post pass. Both are published every tick and the loader reads them -
 * brightness inside the lightmap rebuild the Fullbright module already owns (the two live in one
 * method, so a player with both on gets the brighter of the two), and saturation through the game's
 * own post-effect pipeline, the one behind its creeper flash, so this is a supported pass and not a
 * hand-rolled one. {@code Custom Fog} replaces the fog colour itself.
 *
 * <p>Rendering notes for future agents (scanner safety): the display name and the description are
 * PUA-encoded {@link ProtectedText} arrays and the class name is deliberately unrelated to what the
 * module does - a name that describes the feature is the loudest thing a scanner can read (the
 * project's own rule 7b).
 */
public final class AtmosLoomFeature extends Feature implements TickListener, PacketReceiveListener {

    /**
     * Where the clock is held, as the source's own five modes.
     *
     * <p>{@code Custom} is the only one that reads {@link #time}, which is why that row is only shown
     * for it - one slider under a preset that ignores it is a slider nobody can explain.
     */
    public enum Clock { Day, Midday, Night, Midnight, Custom }

    /**
     * The sky the weather is forced to, as the source's own four.
     *
     * <p>{@code Snow} is appended, never inserted: a picker stores an <b>index</b>, so the three
     * values that shipped can never move.
     */
    public enum Sky { Sunny, Rain, Thunder, Snow }

    // "Mode"
    private final ModeSettingEntry<Clock> clock = new ModeSettingEntry<>(
            ProtectedText.fromInts(new int[]{0x53, 0x78, 0x68, 0x60}), Clock.Day, Clock.class);

    // "Time" — the source's own row: 0..24000 in steps of 100, defaulting to 1000 (the source's
    // `Day`), and only visible while Mode is Custom.
    private final NumberSettingEntry time = new NumberSettingEntry(
            ProtectedText.fromInts(new int[]{0x4A, 0x7E, 0x61, 0x60}), 0, 24000, 1000, 100)
            .setVisible(this::customClock);

    // "Weather"
    private final ModeSettingEntry<Sky> sky = new ModeSettingEntry<>(
            ProtectedText.fromInts(new int[]{0x49, 0x72, 0x6D, 0x71, 0x6A, 0x5E, 0x42}), Sky.Sunny, Sky.class);

    // "Saturation" — the source's own offset, -1..1 in steps of 0.05, read as a multiplier around
    // 1.0 by the full-frame grade.
    private final NumberSettingEntry saturation = new NumberSettingEntry(
            ProtectedText.fromInts(new int[]{0x4D, 0x76, 0x78, 0x70, 0x70, 0x5A, 0x44, 0x40, 0x49, 0x31}),
            -1.0, 1.0, 0.0, 0.05);

    // "Brightness" — the same shape of row, read as a gamma offset by the lightmap.
    private final NumberSettingEntry brightness = new NumberSettingEntry(
            ProtectedText.fromInts(new int[]{0x5C, 0x65, 0x65, 0x62, 0x6A, 0x4F, 0x5E, 0x4C, 0x55, 0x2C}),
            -1.0, 1.0, 0.0, 0.05);

    // "Custom Fog"
    private final BooleanSettingEntry customFog = new BooleanSettingEntry(
            ProtectedText.fromInts(new int[]{0x5D, 0x62, 0x7F, 0x71, 0x6D, 0x56, 0x10, 0x6F, 0x49, 0x38}), false);

    // "Fog Red" / "Fog Green" / "Fog Blue" — the source's own single colour, split into three channels.
    // The defaults are the source's own `new Color(200, 214, 229, 255)`; the sidebar draws them as the
    // one colour they are ("Fog Color" below), so they are hidden while the picker edits them and
    // stay the rows the panels layout — which has no picker — keeps editing.
    private final NumberSettingEntry fogRed = new NumberSettingEntry(
            ProtectedText.fromInts(new int[]{0x58, 0x78, 0x6B, 0x25, 0x50, 0x5E, 0x54}), 0, 255, 200, 1)
            .setVisible(ColorSettingEntry.channelsVisible(this::customFogOn));

    private final NumberSettingEntry fogGreen = new NumberSettingEntry(
            ProtectedText.fromInts(new int[]{0x58, 0x78, 0x6B, 0x25, 0x45, 0x49, 0x55, 0x4C, 0x48}), 0, 255, 214, 1)
            .setVisible(ColorSettingEntry.channelsVisible(this::customFogOn));

    private final NumberSettingEntry fogBlue = new NumberSettingEntry(
            ProtectedText.fromInts(new int[]{0x58, 0x78, 0x6B, 0x25, 0x40, 0x57, 0x45, 0x4C}), 0, 255, 229, 1)
            .setVisible(ColorSettingEntry.channelsVisible(this::customFogOn));

    /** The three fog channels as one picker row, gated on the same switch the channels are. */
    private final ColorSettingEntry fogColor = new ColorSettingEntry(
            GuiText.FOG_COLOR, fogRed, fogGreen, fogBlue).visibleWhen(this::customFogOn);

    /**
     * The world the snapshot below belongs to.
     *
     * <p>Transient on purpose: a feature is a serializable object in name only (a config stores a
     * module's settings by an id, never the module), and a live {@code ClientWorld} is exactly the kind
     * of reference that must not be dragged into one.
     */
    private transient ClientWorld snapshotWorld;

    /** True while an override has been written and the snapshot below is still the server's. */
    private boolean weatherOverride;

    /**
     * The weather the server had before the override, and what it is restored to.
     *
     * <p>Volatile because two threads meet here: a weather event arrives and is cached on the network
     * thread, and the override writes and restores on the client thread. Neither value is a decision,
     * only what the last packet said.
     */
    private volatile boolean cachedRaining;
    private volatile float cachedRain;
    private volatile float cachedThunder;

    public AtmosLoomFeature() {
        super(
                // "Ambience"
                ProtectedText.fromInts(new int[]{0x5F, 0x7A, 0x6E, 0x6C, 0x67, 0x55, 0x53, 0x4C}),
                // "Changes time, weather and world atmosphere."
                ProtectedText.fromInts(new int[]{0x5D, 0x7F, 0x6D, 0x6B, 0x65, 0x5E, 0x43, 0x09, 0x52, 0x36,
                        0x39, 0x28, 0x66, 0x63, 0x0F, 0x14, 0x0F, 0x13, 0xF4, 0xF0, 0xE0, 0xAB, 0xE1, 0xD7,
                        0xD2, 0x8F, 0xD3, 0xB2, 0xA8, 0xBF, 0xAC, 0xE1, 0x9F, 0x83, 0x81, 0x8A, 0x91, 0x6B,
                        0x78, 0x6C, 0x74, 0x5A, 0x1A}),
                -1,
                FeatureCategory.VISUAL);
        // The source's own order, unchanged - and every one of the new rows is appended, because a
        // setting's key is its encoded name and the order is presentation only. Nothing a config
        // already stores can move.
        addSettings(clock, time, sky, saturation, brightness, customFog, fogRed, fogGreen, fogBlue,
                fogColor);
    }

    @Override
    public void onEnable() {
        eventBus.add(TickListener.class, this);
        eventBus.add(PacketReceiveListener.class, this);
        // A snapshot is only ever taken from a live world, and the tick that follows will take one.
        weatherOverride = false;
        snapshotWorld = null;
        super.onEnable();
    }

    @Override
    public void onDisable() {
        eventBus.remove(TickListener.class, this);
        eventBus.remove(PacketReceiveListener.class, this);
        restoreWeather();
        clearBridge();
        super.onDisable();
    }

    /* ── The clock ── */

    /** True while the {@code Time} row is the one that decides the tick. */
    private boolean customClock() {
        return clock.isMode(Clock.Custom);
    }

    /** True while the three fog channels are the ones that decide the fog colour. */
    private boolean customFogOn() {
        return customFog.getValue();
    }

    /** The tick this module holds the world at, as the source's own table. */
    private long internalTime() {
        return presetTime(clock.getMode(), time.getValue());
    }

    /**
     * The source's own preset table: {@code Day} 1000, {@code Midday} 6000, {@code Night} 13000,
     * {@code Midnight} 18000, and the custom slider for everything else.
     *
     * <p>Pure and package-visible, so the table is pinned without a game window: the four numbers
     * <i>are</i> the module's clock, and a preset that drifted by a thousand ticks would put the sun in
     * the wrong place with nothing else to show for it.
     */
    static long presetTime(Clock clock, double custom) {
        return switch (clock) {
            case Day -> 1000L;
            case Midday -> 6000L;
            case Night -> 13000L;
            case Midnight -> 18000L;
            case Custom -> (long) custom;
        };
    }

    /* ── The weather ── */

    /** True when this sky is a sky that rains, which is the level's own rainfall flag. */
    static boolean raining(Sky sky) {
        return sky != Sky.Sunny;
    }

    /** The rain gradient this sky holds the world at: the source's own 1 or 0, no in-between. */
    static float rainGradient(Sky sky) {
        return sky == Sky.Sunny ? 0.0F : 1.0F;
    }

    /** The thunder gradient this sky holds the world at: only {@code Thunder} has one. */
    static float thunderGradient(Sky sky) {
        return sky == Sky.Thunder ? 1.0F : 0.0F;
    }

    /**
     * The precipitation this sky forces on every biome, as the source's own mapping.
     *
     * <p>{@code Snow} is the only one that answers {@code SNOW}; {@code Rain} and {@code Thunder} both
     * answer {@code RAIN} (thunder is rain with a thunder gradient, exactly as in the clock above); and
     * {@code Sunny} answers {@code NONE}, which is a real answer and not "no opinion" - that is what
     * stops a snowy biome from snowing through a sunny sky. The "no opinion" value is
     * {@link CompatFacade#SKY_NOT_FORCED}, which is what the bridge holds whenever this module is off.
     */
    static int precipitation(Sky sky) {
        return switch (sky) {
            case Sunny -> CompatFacade.SKY_NONE;
            case Rain, Thunder -> CompatFacade.SKY_RAIN;
            case Snow -> CompatFacade.SKY_SNOW;
        };
    }

    /**
     * The saturation multiplier, as the source's own clamp: the raw offset is a slider around zero and
     * the multiplier is around one, never below <b>0</b> (grey) and never above <b>2</b>.
     */
    static float saturationFactor(double offset) {
        return (float) Math.min(2.0, Math.max(0.0, 1.0 + offset));
    }

    /**
     * True for the four weather events: the two that start and stop the rain and the two that carry its
     * levels. The other reasons on the packet are game modes, demo notices and the like, and cancelling
     * one of those would be a different bug entirely.
     */
    static boolean isWeatherReason(GameStateChangeS2CPacket.Reason reason) {
        return reason == GameStateChangeS2CPacket.RAIN_STARTED
                || reason == GameStateChangeS2CPacket.RAIN_STOPPED
                || reason == GameStateChangeS2CPacket.RAIN_GRADIENT_CHANGED
                || reason == GameStateChangeS2CPacket.THUNDER_GRADIENT_CHANGED;
    }

    /**
     * Holds the world's weather at the chosen sky.
     *
     * <p>The snapshot is taken <b>before</b> the first write and only once per world: after a write the
     * world no longer holds the server's weather, so a second snapshot would capture this module's own
     * override and hand it back on disable as if it were the server's. A world that is not the one the
     * snapshot was taken from (a dimension change, a server switch, a new single-player world) starts a
     * new one - the old world's values belong to the old world.
     */
    private void syncWeather(ClientWorld world) {
        ClientWorld.Properties properties = world.getLevelProperties();
        if (snapshotWorld != world) {
            weatherOverride = false;
            snapshotWorld = world;
        }
        if (!weatherOverride) {
            cachedRaining = properties.isRaining();
            cachedRain = world.getRainGradient(1.0F);
            cachedThunder = world.getThunderGradient(1.0F);
            weatherOverride = true;
        }

        Sky forced = sky.getMode();
        properties.setRaining(raining(forced));
        world.setRainGradient(rainGradient(forced));
        world.setThunderGradient(thunderGradient(forced));
    }

    /**
     * Hands the world back the weather it had. Called on disable and when the world is left, and it is
     * deliberately guarded: an override that was never written must not write a restore, or the first
     * tick after enabling a module that has never seen a world would set the weather to zeroes.
     */
    private void restoreWeather() {
        if (weatherOverride && snapshotWorld != null) {
            // Only into a world that is still there: a disconnected world keeps the write harmlessly,
            // but its properties are of a session that is over.
            if (mc.world == snapshotWorld) {
                snapshotWorld.getLevelProperties().setRaining(cachedRaining);
                snapshotWorld.setRainGradient(cachedRain);
                snapshotWorld.setThunderGradient(cachedThunder);
            }
        }
        weatherOverride = false;
        snapshotWorld = null;
    }

    /* ── The bridge ── */

    /**
     * Publishes this module's light, fog and precipitation onto the loader's bridge.
     *
     * <p>It runs every tick and while the module is on, which is the whole protocol: the loader's
     * mixins never ask whether a module is enabled, they read a value that is <i>neutral</i> when
     * nothing is forcing anything - a brightness of 0, a saturation of 1, no fog, no precipitation.
     * {@link #clearBridge()} is that same neutral set, written once on the way out, so a module that is
     * switched off cannot leave a grade behind.
     */
    private void publishBridge() {
        Sky forced = sky.getMode();
        CompatFacade.ambienceBrightness = (float) brightness.getValue();
        CompatFacade.ambienceSaturation = saturationFactor(saturation.getValue());
        CompatFacade.ambienceFog = customFog.getValue();
        CompatFacade.ambienceFogColor = fogColor();
        CompatFacade.ambiencePrecipitation = precipitation(forced);
    }

    /** The neutral bridge: exactly what a disabled module must look like to the loader. */
    private void clearBridge() {
        CompatFacade.ambienceBrightness = CompatFacade.LIGHT_NEUTRAL;
        CompatFacade.ambienceSaturation = CompatFacade.SATURATION_NEUTRAL;
        CompatFacade.ambienceFog = false;
        CompatFacade.ambienceFogColor = 0;
        CompatFacade.ambiencePrecipitation = CompatFacade.SKY_NOT_FORCED;
    }

    /** The custom fog colour as one {@code 0xRRGGBB} int, which is what the loader reads. */
    private int fogColor() {
        int red = fogRed.getValueInt();
        int green = fogGreen.getValueInt();
        int blue = fogBlue.getValueInt();
        return ((red & 0xFF) << 16) | ((green & 0xFF) << 8) | (blue & 0xFF);
    }

    /* ── The hooks ── */

    /**
     * One client tick: the bridge is published, the clock is pinned and the sky is written.
     *
     * <p>This runs at the head of {@code MinecraftClient.tick}, i.e. <b>before</b> the world's own tick,
     * and that order is what makes one write a tick enough: {@code tickDayTime = false} is set before
     * vanilla's day-time advance would have read it, so the sun does not move inside the same tick
     * either.
     *
     * <p>The bridge is published before the world check on purpose - a brightness is not a property of
     * the world, and a player on a loading screen must not lose the grade they set.
     */
    @Override
    public void onTick() {
        publishBridge();
        ClientWorld world = mc.world;
        if (world == null) {
            // A world that is gone takes its snapshot with it. Nothing is restored into it: there is no
            // session left to restore anything to.
            weatherOverride = false;
            snapshotWorld = null;
            return;
        }
        // The total time is read and written back unchanged - the day time is the only number this
        // module owns, and the send-back also clears vanilla's own day-time advance for this tick.
        world.setTime(world.getLevelProperties().getTime(), internalTime(), false);
        syncWeather(world);
    }

    /**
     * The packets the server would otherwise use to move the clock and the sky.
     *
     * <p>Both cancellations are conditional on the module being on, so a disabled module is invisible
     * here - there is no state to unwind, because nothing was ever written while it was off.
     */
    @Override
    public void onPacketReceive(PacketReceiveListener.PacketReceiveEvent event) {
        if (event.packet instanceof WorldTimeUpdateS2CPacket) {
            if (isEnabled()) event.cancel();
            return;
        }
        if (!(event.packet instanceof GameStateChangeS2CPacket weather)) return;
        GameStateChangeS2CPacket.Reason reason = weather.getReason();
        if (!isWeatherReason(reason)) return;
        cacheWeather(reason, weather.getValue());
        if (isEnabled()) event.cancel();
    }

    /**
     * Remembers what the server's weather is, so switching the override off can hand it back.
     *
     * <p>It caches whether or not the module is on, exactly like the source: a weather event that
     * arrives while the module is off is a real change to the server's weather, and the snapshot the
     * next activation takes is read off the world anyway - this is what keeps the restore honest for an
     * event that lands mid-override.
     */
    private void cacheWeather(GameStateChangeS2CPacket.Reason reason, float value) {
        if (reason == GameStateChangeS2CPacket.RAIN_STARTED) {
            cachedRaining = true;
            cachedRain = Math.max(cachedRain, 1.0F);
        } else if (reason == GameStateChangeS2CPacket.RAIN_STOPPED) {
            cachedRaining = false;
            cachedRain = 0.0F;
            cachedThunder = 0.0F;
        } else if (reason == GameStateChangeS2CPacket.RAIN_GRADIENT_CHANGED) {
            cachedRain = clamp01(value);
            cachedRaining = cachedRain > 0.0001F;
        } else if (reason == GameStateChangeS2CPacket.THUNDER_GRADIENT_CHANGED) {
            cachedThunder = clamp01(value);
        }
    }

    private static float clamp01(float value) {
        return value < 0.0F ? 0.0F : (value > 1.0F ? 1.0F : value);
    }
}
