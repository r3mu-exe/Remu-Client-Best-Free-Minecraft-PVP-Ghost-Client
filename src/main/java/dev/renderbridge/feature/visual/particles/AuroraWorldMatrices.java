package dev.renderbridge.feature.visual.particles;

import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.RotationAxis;

public final class AuroraWorldMatrices {
    private AuroraWorldMatrices() {
    }

    public static MatrixStack cameraView(float cameraYaw, float cameraPitch) {
        MatrixStack matrices = new MatrixStack();
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(cameraPitch));
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(cameraYaw + 180.0f));
        return matrices;
    }
}
