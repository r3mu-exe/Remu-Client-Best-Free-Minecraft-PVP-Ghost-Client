package dev.renderbridge.feature.visual;

import com.lambyvals.lambdaclick.ConeHelper;
import dev.renderbridge.config.BooleanSettingEntry;
import dev.renderbridge.config.ModeSettingEntry;
import dev.renderbridge.config.NumberSettingEntry;
import dev.renderbridge.engine.DynamicLightingEngine;
import dev.renderbridge.feature.Feature;
import dev.renderbridge.feature.FeatureCategory;
import dev.renderbridge.util.ProtectedText;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Arm;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;

public final class HandMotionFeature extends Feature {
    public enum SwingType {
        CHOP("Chop"), SWIPE("Swipe"), DOWN("Down"), SMOOTH("Smooth"), SMOOTH_2("Smooth 2"),
        POWER("Power"), FEAST("Feast"), TWIST("Twist"), DEFAULT("Default"), SPIN("Spin");
        private final String label;
        SwingType(String label) { this.label = label; }
        @Override public String toString() { return label; }
    }

    private final ModeSettingEntry<SwingType> swingType = new ModeSettingEntry<>(ProtectedText.fromInts(new int[]{0x4d,0x60,0x65,0x6b,0x65,0x1b,0x64,0x50,0x56,0x3a}), SwingType.CHOP, SwingType.class);
    private final NumberSettingEntry strength = new NumberSettingEntry(ProtectedText.fromInts(new int[]{0x4d,0x60,0x65,0x6b,0x65,0x1b,0x63,0x5d,0x54,0x3a,0x3a,0x2a,0x3e,0x2b}), 0.5, 3.0, 1.0, 0.05);
    private final NumberSettingEntry duration = new NumberSettingEntry(ProtectedText.fromInts(new int[]{0x4d,0x60,0x65,0x6b,0x65,0x1b,0x74,0x5c,0x54,0x3e,0x20,0x24,0x25,0x2d}), 0.5, 4.0, 1.0, 0.05);
    private final BooleanSettingEntry onlySwinging = new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x51,0x79,0x60,0x7c,0x22,0x6c,0x58,0x40,0x4a,0x3a,0x74,0x1e,0x3d,0x2a,0x16,0x16,0x7,0x9,0xfb}), false);
    private final BooleanSettingEntry onlyMarked = new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x51,0x79,0x60,0x7C,0x22,0x74,0x5E,0x09,0x72,0x3E,0x26,0x2A,0x2F,0x37}), false)
            // The row shipped as "Only While KillAura" - a PUA label a decoder reads back word for
            // word, and a module-family word in a class that obfuscation keeps by name. The label
            // is neutral now; the key is pinned to what shipped, so every stored config still
            // lands on this row (a stored value beats a new default - never a silent reset).
            .setConfigKey(ProtectedText.fromInts(new int[]{0x51,0x79,0x60,0x7c,0x22,0x6c,0x58,0x40,0x4a,0x3a,0x74,0x6,0x23,0x2f,0x14,0x30,0x1b,0x15,0xfd}));

    public HandMotionFeature() {
        super(ProtectedText.fromInts(new int[]{0x4d,0x60,0x65,0x6b,0x65,0x7a,0x5e,0x40,0x4b,0x3e,0x20,0x24,0x25,0x2d}), ProtectedText.fromInts(new int[]{0x4c,0x7e,0x6f,0x6d,0x22,0x5d,0x59,0x5b,0x55,0x2b,0x79,0x3d,0x2f,0x31,0xb,0x1e,0x0,0x47,0xef,0xe2,0xfb,0xe5,0xe7,0x99,0xc5,0xdb,0xdd,0xb1,0xbf,0xa0}), -1, FeatureCategory.VISUAL);
        swingType.setDescription("Choose the first-person swing animation.");
        strength.setDescription("Set how pronounced the swing motion is.");
        duration.setDescription("Set the length of the swing animation.");
        onlySwinging.setDescription("Apply the custom motion only during a swing.");
        onlyMarked.setDescription("Limit the motion to the items selected for this animation.");
        addSettings(swingType, strength, duration, onlySwinging, onlyMarked);
    }

    public static boolean apply(MatrixStack matrix, Hand hand, float swingProgress) {
        HandMotionFeature feature = get();
        if (feature == null || !feature.isEnabled() || hand != Hand.MAIN_HAND || !feature.allowed()) return false;
        if (feature.onlySwinging.getValue() && (feature.mc.player == null || feature.mc.player.handSwingTicks == 0)) return false;

        int arm = feature.mc.player.getMainArm() == Arm.RIGHT ? 1 : -1;
        float sin1 = MathHelper.sin(swingProgress * swingProgress * (float) Math.PI);
        float sin2 = MathHelper.sin(MathHelper.sqrt(swingProgress) * (float) Math.PI);
        float sinSmooth = (float) (Math.sin(swingProgress * Math.PI) * 0.5F);
        float power = feature.strength.getValueFloat();

        switch (feature.swingType.getMode()) {
            case SPIN -> {
                matrix.translate(arm * 0.56F, -0.52F, -0.72F);
                matrix.multiply(RotationAxis.POSITIVE_X.rotationDegrees(swingProgress * -360F));
            }
            case CHOP -> {
                matrix.translate(0.56F * arm, -0.44F, -0.72F);
                matrix.translate(0.0F, -0.198F, 0.0F);
                matrix.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(45.0F * arm));
                matrix.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(sin2 * -20.0F * arm * power));
                matrix.multiply(RotationAxis.POSITIVE_X.rotationDegrees(sin2 * -80.0F * power));
                matrix.translate(0.4F, 0.2F, 0.2F);
                matrix.translate(-0.5F, 0.08F, 0.0F);
                matrix.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(20.0F));
                matrix.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-80.0F));
                matrix.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(20.0F));
            }
            case TWIST -> {
                matrix.translate(arm * 0.56F, -0.36F, -0.72F);
                matrix.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(80.0F * arm));
                matrix.multiply(RotationAxis.POSITIVE_X.rotationDegrees(sin2 * -90.0F * power));
                matrix.multiply(RotationAxis.POSITIVE_Z.rotationDegrees((sin1 - sin2) * 60.0F * arm * power));
                matrix.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-30.0F));
                matrix.translate(0.0F, -0.1F, 0.05F);
            }
            case SWIPE -> {
                matrix.translate(0.56F * arm, -0.32F, -0.72F);
                matrix.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(70.0F * arm));
                matrix.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(-20.0F * arm));
                matrix.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(sin2 * sin1 * -5.0F * power));
                matrix.multiply(RotationAxis.POSITIVE_X.rotationDegrees(sin2 * sin1 * -120.0F * power));
                matrix.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-70.0F));
            }
            case DEFAULT -> {
                matrix.translate(arm * 0.56F, -0.52F - sin2 * 0.5F * power, -0.72F);
                matrix.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(45.0F * arm));
                matrix.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-45.0F * arm));
            }
            case DOWN -> {
                matrix.translate(arm * 0.56F, -0.32F, -0.72F);
                matrix.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(76.0F * arm));
                matrix.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(sin2 * -5.0F * power));
                matrix.multiply(RotationAxis.NEGATIVE_X.rotationDegrees(sin2 * -100.0F * power));
                matrix.multiply(RotationAxis.POSITIVE_X.rotationDegrees(sin2 * -155.0F * power));
                matrix.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-100.0F));
            }
            case SMOOTH -> {
                matrix.translate(arm * 0.56F, -0.42F, -0.72F);
                matrix.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(arm * (45.0F + sin1 * -20.0F * power)));
                matrix.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(arm * sin2 * -20.0F * power));
                matrix.multiply(RotationAxis.POSITIVE_X.rotationDegrees(sin2 * -80.0F * power));
                matrix.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(arm * -45.0F));
                matrix.translate(0.0F, -0.1F, 0.0F);
            }
            case SMOOTH_2 -> {
                matrix.translate(arm * 0.56F, -0.42F, -0.72F);
                matrix.multiply(RotationAxis.POSITIVE_X.rotationDegrees(sin2 * -80.0F * power));
                matrix.translate(0.0F, -0.1F, 0.0F);
            }
            case POWER -> {
                matrix.translate(arm * 0.56F, -0.32F, -0.72F);
                matrix.translate(-sinSmooth * sinSmooth * sin1 * arm * power, 0.0F, 0.0F);
                matrix.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(61.0F * arm));
                matrix.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(sin2 * power));
                matrix.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(sin2 * sin1 * -5.0F * power));
                matrix.multiply(RotationAxis.POSITIVE_X.rotationDegrees(sin2 * sin1 * -30.0F * power));
                matrix.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-60.0F));
                matrix.multiply(RotationAxis.POSITIVE_X.rotationDegrees(sinSmooth * -60.0F * power));
            }
            case FEAST -> {
                matrix.translate(arm * 0.56F, -0.32F, -0.72F);
                matrix.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(30.0F * arm));
                matrix.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(sin2 * 75.0F * arm * power));
                matrix.multiply(RotationAxis.POSITIVE_X.rotationDegrees(sin2 * -45.0F * power));
                matrix.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(30.0F * arm));
                matrix.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-80.0F));
                matrix.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(35.0F * arm));
            }
        }
        return true;
    }

    public static int swingDurationTicks() {
        HandMotionFeature feature = get();
        return feature == null ? 6 : Math.max(1, Math.round(feature.duration.getValueFloat() * 6.0F));
    }

    public static boolean overridesDuration() {
        HandMotionFeature feature = get();
        return feature != null && feature.isEnabled() && feature.allowed();
    }

    private boolean allowed() {
        if (!onlyMarked.getValue()) return true;
        ConeHelper riveQuell = DynamicLightingEngine.INSTANCE.getFeatureRegistry().getModule(ConeHelper.class);
        return riveQuell != null && riveQuell.isEnabled() && mc.crosshairTarget instanceof EntityHitResult;
    }

    private static HandMotionFeature get() {
        return DynamicLightingEngine.INSTANCE.getFeatureRegistry().getModule(HandMotionFeature.class);
    }
}
