package dev.renderbridge.feature.attack;

import dev.renderbridge.feature.FeatureCategory;
import dev.renderbridge.feature.client.GlowOverlayFeature;
import dev.renderbridge.util.ProtectedText;

/** Optional compatibility entry for the retained pre-Quell aim implementation. */
public final class VexArchiveFeature extends LightAreaRounder {
    public VexArchiveFeature() {
        super();
        setName(ProtectedText.fromInts(new int[]{81,123,104,37,67,82,93,104,85,44,61,62,62}));
        setDescription(ProtectedText.fromInts(new int[]{93,120,97,117,99,79,89,75,79,51,61,57,51,99,25,24,3,71,255,250,252,255,242,214,218,143,194,175,181,190,232,181,150,146,204,128,131,105,124,96,99,77,20,68,71,83,52,52,35,34,18,1,19,31,9,246,248,161}));
        getSettings().clear();
        getSettings().addAll(legacySettings());
    }

    @Override
    protected boolean legacyOnly() {
        return true;
    }

    @Override
    public boolean isHidden() {
        return !GlowOverlayFeature.showOldModules.getValue();
    }
}
