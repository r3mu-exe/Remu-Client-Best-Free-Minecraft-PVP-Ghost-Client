package dev.renderbridge.feature.world;

import dev.renderbridge.compat.CompatFacade;
import dev.renderbridge.config.BooleanSettingEntry;
import dev.renderbridge.config.ColorSettingEntry;
import dev.renderbridge.config.ModeSettingEntry;
import dev.renderbridge.config.NumberSettingEntry;
import dev.renderbridge.event.events.TickListener;
import dev.renderbridge.feature.Feature;
import dev.renderbridge.feature.FeatureCategory;
import dev.renderbridge.util.ProtectedText;
import dev.renderbridge.gui.zxzx.client.ui.theme.basic.CrimsonTheme;

public final class CrimsonAmbienceFeature extends Feature implements TickListener {
    private enum Time {
        NoChange("No change", -1), Dawn("Dawn", 23041), Day("Day", 1000), Noon("Noon", 6000),
        Dusk("Dusk", 12610), Night("Night", 13000), Midnight("Mid Night", 18000);
        private final String label;
        private final long tick;
        Time(String label, long tick) { this.label = label; this.tick = tick; }
        @Override public String toString() { return label; }
    }

    private enum Weather {
        NoChange, Sunny, Rainy, Snowy, Thunder;
        @Override public String toString() { return this == NoChange ? "No change" : name(); }
    }

    private final ModeSettingEntry<Time> time = new ModeSettingEntry<>("Time", Time.Day, Time.class)
        .setConfigKey("Sky time preset");
    private final ModeSettingEntry<Weather> weather = new ModeSettingEntry<>("Weather", Weather.Sunny, Weather.class)
        .setConfigKey("Sky weather preset");
    private final BooleanSettingEntry customFog = new BooleanSettingEntry("Custom fog", false);
    private final NumberSettingEntry red = channel("Fog red", CrimsonTheme.PRIMARY.getRed());
    private final NumberSettingEntry green = channel("Fog green", CrimsonTheme.PRIMARY.getGreen());
    private final NumberSettingEntry blue = channel("Fog blue", CrimsonTheme.PRIMARY.getBlue());
    private final ColorSettingEntry fogColor = new ColorSettingEntry("Fog color", red, green, blue)
        .visibleWhen(customFog::getValue);
    private final NumberSettingEntry fogDistance = new NumberSettingEntry("Fog distance", -8, 25, -8, 1)
        .setVisible(customFog::getValue);
    private final NumberSettingEntry fogDensity = new NumberSettingEntry("Fog density", 0, 100, 100, 1)
        .setVisible(customFog::getValue);

    public CrimsonAmbienceFeature() {
        super(
                // "Ambience"
                ProtectedText.fromInts(new int[]{0x5F, 0x7A, 0x6E, 0x6C, 0x67, 0x55, 0x53, 0x4C}),
                "Customize the client-side sky, weather, and fog.", -1, FeatureCategory.VISUAL);
        time.setDescription("Choose the time of day shown on your screen.");
        weather.setDescription("Choose the weather displayed on your screen.");
        customFog.setDescription("Use your own fog color and distance.");
        fogColor.setDescription("Choose the color of the custom fog.");
        fogDistance.setDescription("Move the point where fog starts closer or farther away.");
        fogDensity.setDescription("Set how quickly the fog thickens after it starts.");
        addSettings(time, weather, customFog, red, green, blue, fogColor, fogDistance, fogDensity);
    }

    private NumberSettingEntry channel(String name, int value) {
        return new NumberSettingEntry(name, 0, 255, value, 1).setVisible(ColorSettingEntry.channelsVisible(customFog::getValue));
    }

    @Override public void onEnable() {
        eventBus.add(TickListener.class, this);
        onTick();
        super.onEnable();
    }

    @Override public void onDisable() {
        eventBus.remove(TickListener.class, this);
        CompatFacade.visualTime = -1;
        CompatFacade.ambiencePrecipitation = CompatFacade.SKY_NOT_FORCED;
        CompatFacade.visualThunder = false;
        CompatFacade.ambienceFog = false;
        CompatFacade.visualFogDistances = false;
        super.onDisable();
    }

    @Override public void onTick() {
        CompatFacade.visualTime = time.getMode().tick;
        CompatFacade.ambiencePrecipitation = switch (weather.getMode()) {
            case NoChange -> CompatFacade.SKY_NOT_FORCED;
            case Sunny -> CompatFacade.SKY_NONE;
            case Snowy -> CompatFacade.SKY_SNOW;
            case Rainy, Thunder -> CompatFacade.SKY_RAIN;
        };
        CompatFacade.visualThunder = weather.isMode(Weather.Thunder);
        CompatFacade.ambienceFogColor = fogColor.getColor();
        CompatFacade.visualFogStart = fogDistance.getValueFloat();
        CompatFacade.visualFogLength = fogDensity.getValueFloat();
        CompatFacade.ambienceFog = customFog.getValue();
        CompatFacade.visualFogDistances = customFog.getValue();
    }
}
