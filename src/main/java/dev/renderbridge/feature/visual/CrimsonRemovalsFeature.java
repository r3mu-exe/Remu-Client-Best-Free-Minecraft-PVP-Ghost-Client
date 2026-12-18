package dev.renderbridge.feature.visual;

import dev.renderbridge.compat.CompatFacade;
import dev.renderbridge.config.SelectionSettingEntry;
import dev.renderbridge.event.events.TickListener;
import dev.renderbridge.feature.Feature;
import dev.renderbridge.feature.FeatureCategory;
import dev.renderbridge.util.ProtectedText;

import java.util.List;

public final class CrimsonRemovalsFeature extends Feature implements TickListener {
    private final SelectionSettingEntry elements = new SelectionSettingEntry("Remove",
        List.of("fire", "hurt", "wall", "water", "scoreboard", "glow", "effects", "boss"),
        List.of("Fire overlay", "Hurt camera", "Inwall overlay", "Water overlay",
            "Scoreboard", "Glow effect", "Bad effects", "Boss bar"));

    public CrimsonRemovalsFeature() {
        super(
            ProtectedText.fromInts(new int[]{0x4c, 0x72, 0x61, 0x6a, 0x74, 0x5a, 0x5c, 0x5a}),
            ProtectedText.fromInts(new int[]{0x5d, 0x7f, 0x63, 0x6a, 0x71, 0x5e, 0x10, 0x5e, 0x4e, 0x36, 0x37, 0x25, 0x6a, 0x26, 0x1e, 0x17, 0x0b, 0x04, 0xe8, 0xe6, 0xb2, 0xff, 0xef, 0x99, 0xde, 0xc6, 0xc0, 0xb8, 0xfa, 0xbc, 0xa6, 0xe1, 0x87, 0x98, 0x99, 0x97, 0xc2, 0x68, 0x73, 0x7b, 0x63, 0x5a, 0x5a, 0x03}),
            -1,
            FeatureCategory.VISUAL);
        elements.setDescription("Choose which vanilla screen effects to hide.");
        addSettings(elements);
    }

    @Override public void onEnable() {
        eventBus.add(TickListener.class, this);
        onTick();
        super.onEnable();
    }

    @Override public void onDisable() {
        eventBus.remove(TickListener.class, this);
        CompatFacade.visualRemovals = 0;
        super.onDisable();
    }

    @Override public void onTick() {
        int mask = 0;
        var selected = elements.selectedKeys();
        for (int index = 0; index < elements.keys().size(); index++) {
            if (selected.contains(elements.keys().get(index))) mask |= 1 << index;
        }
        CompatFacade.visualRemovals = mask;
    }
}
