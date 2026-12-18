package dev.renderbridge.feature.visual;

import dev.renderbridge.util.RenderUtils;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.shape.VoxelShape;
import org.joml.Matrix4f;

import java.awt.Color;

final class AuroraRenderUtil {
    private AuroraRenderUtil() {}

    static int rgba(int r, int g, int b, int a) {
        return ((a & 255) << 24) | ((r & 255) << 16) | ((g & 255) << 8) | (b & 255);
    }

    static int alpha(int color, float alpha) {
        int a = Math.max(0, Math.min(255, Math.round(((color >>> 24) & 255) * alpha)));
        return (a << 24) | (color & 0x00FFFFFF);
    }

    static int lerp(int first, int second, float value) {
        float t = Math.max(0.0f, Math.min(1.0f, value));
        int a = Math.round(((first >>> 24) & 255) + (((second >>> 24) & 255) - ((first >>> 24) & 255)) * t);
        int r = Math.round(((first >>> 16) & 255) + (((second >>> 16) & 255) - ((first >>> 16) & 255)) * t);
        int g = Math.round(((first >>> 8) & 255) + (((second >>> 8) & 255) - ((first >>> 8) & 255)) * t);
        int b = Math.round((first & 255) + ((second & 255) - (first & 255)) * t);
        return rgba(r, g, b, a);
    }

    static void billboard(Vec3d position, float width, float height, int color) {
        if (((color >>> 24) & 255) == 0) return;
        float r = ((color >>> 16) & 255) / 255.0f;
        float g = ((color >>> 8) & 255) / 255.0f;
        float b = (color & 255) / 255.0f;
        float a = ((color >>> 24) & 255) / 255.0f;
        float hw = width * 0.5f;
        float hh = height * 0.5f;
        MatrixStack matrices = RenderUtils.matrixFrom(position.x, position.y, position.z);
        Matrix4f matrix = matrices.peek().getPositionMatrix();
        RenderUtils.drawLayer(RenderLayers.debugQuads(), consumer -> {
            consumer.vertex(matrix, -hw, -hh, 0).color(r, g, b, a);
            consumer.vertex(matrix, hw, -hh, 0).color(r, g, b, a);
            consumer.vertex(matrix, hw, hh, 0).color(r, g, b, a);
            consumer.vertex(matrix, -hw, hh, 0).color(r, g, b, a);
        });
    }

    static void cube(Vec3d position, float size, int color) {
        MatrixStack matrices = RenderUtils.matrixFrom(position.x, position.y, position.z);
        float half = size * 0.5f;
        RenderUtils.renderFilledBox(matrices, -half, -half, -half, half, half, half, new Color(color, true));
    }

    static void ring(Vec3d center, double radius, int segments, int color, float width) {
        MatrixStack matrices = RenderUtils.matrixFrom(center.x, center.y, center.z);
        Color lineColor = new Color(color, true);
        for (int i = 0; i < segments; i++) {
            double a = Math.PI * 2.0 * i / segments;
            double b = Math.PI * 2.0 * (i + 1) / segments;
            RenderUtils.renderLine(matrices, lineColor,
                    new Vec3d(Math.cos(a) * radius, 0, Math.sin(a) * radius),
                    new Vec3d(Math.cos(b) * radius, 0, Math.sin(b) * radius));
        }
    }

    static int rainbow(long offset) {
        float hue = Math.floorMod(System.currentTimeMillis() + offset, 2400L) / 2400.0f;
        return 0xFF000000 | (Color.HSBtoRGB(hue, 0.82f, 1.0f) & 0x00FFFFFF);
    }

    static void shape(BlockPos pos, VoxelShape shape, int color) {
        if (((color >>> 24) & 255) == 0 || shape.isEmpty()) return;
        MatrixStack matrices = RenderUtils.matrixFrom(pos.getX(), pos.getY(), pos.getZ());
        Color tint = new Color(color, true);
        shape.forEachBox((minX, minY, minZ, maxX, maxY, maxZ) -> {
            RenderUtils.renderFilledBox(matrices, (float) minX, (float) minY, (float) minZ,
                    (float) maxX, (float) maxY, (float) maxZ, tint);
            RenderUtils.renderBoxOutline(matrices, new Box(minX, minY, minZ, maxX, maxY, maxZ), tint, 1.0f);
        });
    }
}
