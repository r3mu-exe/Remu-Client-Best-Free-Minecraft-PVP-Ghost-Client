package dev.renderbridge.feature.visual;

import dev.renderbridge.config.NumberSettingEntry;
import dev.renderbridge.engine.DynamicLightingEngine;
import dev.renderbridge.feature.Feature;
import dev.renderbridge.feature.FeatureCategory;
import dev.renderbridge.util.ProtectedText;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.CrossbowItem;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Hand;

public final class FirstPersonRenderFeature extends Feature {
    private final NumberSettingEntry mainX = value(ProtectedText.fromInts(new int[]{0x53,0x76,0x65,0x6b,0x22,0x73,0x51,0x47,0x42,0x7f,0xc}), -1.0, 1.0, 0.0);
    private final NumberSettingEntry mainY = value(ProtectedText.fromInts(new int[]{0x53,0x76,0x65,0x6b,0x22,0x73,0x51,0x47,0x42,0x7f,0xd}), -1.0, 1.0, 0.0);
    private final NumberSettingEntry mainZ = value(ProtectedText.fromInts(new int[]{0x53,0x76,0x65,0x6b,0x22,0x73,0x51,0x47,0x42,0x7f,0xe}), -2.5, 2.5, 0.0);
    private final NumberSettingEntry offX = value(ProtectedText.fromInts(new int[]{0x51,0x71,0x6a,0x25,0x4a,0x5a,0x5e,0x4d,0x6,0x7}), -1.0, 1.0, 0.0);
    private final NumberSettingEntry offY = value(ProtectedText.fromInts(new int[]{0x51,0x71,0x6a,0x25,0x4a,0x5a,0x5e,0x4d,0x6,0x6}), -1.0, 1.0, 0.0);
    private final NumberSettingEntry offZ = value(ProtectedText.fromInts(new int[]{0x51,0x71,0x6a,0x25,0x4a,0x5a,0x5e,0x4d,0x6,0x5}), -2.5, 2.5, 0.0);

    public FirstPersonRenderFeature() {
        super(ProtectedText.fromInts(new int[]{0x48,0x7e,0x69,0x72,0x22,0x76,0x5f,0x4d,0x43,0x33}), ProtectedText.fromInts(new int[]{0x5f,0x73,0x66,0x70,0x71,0x4f,0x10,0x4f,0x4f,0x2d,0x27,0x39,0x67,0x33,0x1d,0x3,0x1d,0x8,0xf2,0xb5,0xfa,0xea,0xee,0xdd,0x96,0xdf,0xcb,0xae,0xb3,0xa7,0xa1,0xae,0x90,0x84}), -1, FeatureCategory.VISUAL);
        mainX.setDescription("Move the main-hand item left or right on screen.");
        mainY.setDescription("Move the main-hand item up or down on screen.");
        mainZ.setDescription("Move the main-hand item closer to or farther from the camera.");
        offX.setDescription("Move the offhand item left or right on screen.");
        offY.setDescription("Move the offhand item up or down on screen.");
        offZ.setDescription("Move the offhand item closer to or farther from the camera.");
        addSettings(mainX, mainY, mainZ, offX, offY, offZ);
    }

    public static void apply(MatrixStack matrices, ItemStack stack, Hand hand) {
        FirstPersonRenderFeature feature = DynamicLightingEngine.INSTANCE.getFeatureRegistry().getModule(FirstPersonRenderFeature.class);
        if (feature == null || !feature.isEnabled()) return;
        if (hand == Hand.MAIN_HAND && stack.getItem() instanceof CrossbowItem) return;
        if (hand == Hand.MAIN_HAND) {
            matrices.translate(feature.mainX.getValue(), feature.mainY.getValue(), feature.mainZ.getValue());
        } else {
            matrices.translate(feature.offX.getValue(), feature.offY.getValue(), feature.offZ.getValue());
        }
    }

    private static NumberSettingEntry value(ProtectedText name, double min, double max, double value) {
        return new NumberSettingEntry(name, min, max, value, 0.01);
    }
}
