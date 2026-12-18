package dev.renderbridge.feature.misc;

import dev.renderbridge.compat.CompatFacade;
import dev.renderbridge.config.BooleanSettingEntry;
import dev.renderbridge.config.FriendStore;
import dev.renderbridge.config.StringSettingEntry;
import dev.renderbridge.engine.DynamicLightingEngine;
import dev.renderbridge.event.events.TickListener;
import dev.renderbridge.feature.Feature;
import dev.renderbridge.feature.FeatureCategory;
import dev.renderbridge.util.ProtectedText;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;

/**
 * Name Protect — every rendered string that contains the player's own nickname (and, when
 * {@code Friends} is on, a friend's) is shown with the {@code Name} setting in its place.
 *
 * <p>A 1:1 port of Releon's own module. The port's shape is a consequence of this client's split:
 * the text factory the game renders through is loader-resident, while this module lives in
 * {@code core.bin} and the loader cannot see it. So the module <b>publishes</b> what to mask and what
 * with ({@link CompatFacade#publishNameMask}) and the loader's own hook
 * ({@code PearlMixin}) reads that on every run of characters the game renders. One place
 * decides, one place replaces.
 *
 * <p>The mask is republished once a tick while the module is on, which is what makes the settings
 * live: the {@code Name} row is typed in a menu, and a friend added or removed with the friend key
 * changes the target list — neither of those goes through a code path that could tell the module, so
 * the tick is where both are noticed. Disabling clears the mask, and a cleared mask is one boolean
 * read: the strings are then the game's own, byte for byte.
 */
public final class PaleInkFeature extends Feature implements TickListener {

    private final StringSettingEntry name = new StringSettingEntry(
            // "Name"
            ProtectedText.fromInts(new int[]{0x50, 0x76, 0x61, 0x60}), "");
    private final BooleanSettingEntry friends = new BooleanSettingEntry(
            // "Friends"
            ProtectedText.fromInts(new int[]{0x58, 0x65, 0x65, 0x60, 0x6C, 0x5F, 0x43}), true);

    public PaleInkFeature() {
        super(
                // "Name Protect"
                ProtectedText.fromInts(new int[]{0x50, 0x76, 0x61, 0x60, 0x22, 0x6B, 0x42, 0x46, 0x52, 0x3A, 0x37, 0x39}),
                // "Hides your nickname in rendered text."
                ProtectedText.fromInts(new int[]{0x56, 0x7E, 0x68, 0x60, 0x71, 0x1B, 0x49, 0x46, 0x53, 0x2D, 0x74, 0x23,
                        0x23, 0x20, 0x13, 0x1F, 0x0F, 0x0A, 0xF9, 0xB5, 0xFB, 0xE5, 0xA0, 0xCB, 0xD3, 0xC1, 0xC0, 0xB8, 0xA8,
                        0xB6, 0xAC, 0xE1, 0x8A, 0x92, 0x94, 0x91, 0xCC}),
                -1,
                FeatureCategory.WORLD
        );
        friends.setDescription("Apply name masking to friends as well.");
        addSettings(name, friends);
    }

    @Override
    public void onEnable() {
        eventBus.add(TickListener.class, this);
        publishMask();
        super.onEnable();
    }

    @Override
    public void onDisable() {
        eventBus.remove(TickListener.class, this);
        CompatFacade.clearNameMask();
        super.onDisable();
    }

    @Override
    public void onTick() {
        publishMask();
    }

    /** Publishes the current settings, which is what the loader's text hook reads. */
    private void publishMask() {
        String own = mc.getSession() == null ? null : mc.getSession().getUsername();
        String[] targets = friends.getValue() ? namesOf(friendNames()) : null;
        CompatFacade.publishNameMask(own, targets, name.getValue());
    }

    private Collection<String> friendNames() {
        FriendStore store = DynamicLightingEngine.INSTANCE == null
                ? null
                : DynamicLightingEngine.INSTANCE.getFriendManager();
        return store == null ? Collections.emptySet() : store.getFriendNames();
    }

    /**
     * The friend names as the mask wants them.
     *
     * <p>Sorted, because the friend list is a hash set: a stable order makes the mask deterministic
     * (and what is drawn from it the same from one tick to the next), and the caller only ever
     * iterates it. Blanks are dropped here as well as in {@link CompatFacade} — an empty search
     * string would match every string the game renders.
     */
    static String[] namesOf(Collection<String> names) {
        if (names == null || names.isEmpty()) {
            return new String[0];
        }
        List<String> kept = new ArrayList<>(names.size());
        for (String name : names) {
            if (name != null && !name.isEmpty() && !kept.contains(name)) {
                kept.add(name);
            }
        }
        Collections.sort(kept);
        return kept.toArray(new String[0]);
    }
}
