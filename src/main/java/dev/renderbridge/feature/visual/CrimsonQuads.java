package dev.renderbridge.feature.visual;

import dev.renderbridge.feature.visual.particles.AuroraParticlePipelines;
import dev.renderbridge.util.RenderUtils;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;

final class CrimsonQuads {
    static Identifier texture(String name) {
        return Identifier.of("renderbridge", "zxzx/images/" + name + ".png");
    }

    static MatrixStack facing(Vec3d position) {
        MatrixStack matrices = RenderUtils.matrixFrom(position.x, position.y, position.z);
        matrices.multiply(MinecraftClient.getInstance().gameRenderer.getCamera().getRotation());
        return matrices;
    }

    static void draw(MatrixStack matrices, Identifier texture, float halfSize, int tl, int tr, int br, int bl) {
        if (halfSize <= 0.001f) return;
        RenderUtils.drawLayer(AuroraParticlePipelines.WORLD_PARTICLES_GLOW.apply(texture),
            vertices -> emit(vertices, matrices, halfSize, tl, tr, br, bl));
    }

    static void emit(VertexConsumer vertices, MatrixStack matrices, float halfSize, int tl, int tr, int br, int bl) {
        var matrix = matrices.peek().getPositionMatrix();
        vertices.vertex(matrix, -halfSize, halfSize, 0).texture(0, 1).color(tl);
        vertices.vertex(matrix, halfSize, halfSize, 0).texture(1, 1).color(tr);
        vertices.vertex(matrix, halfSize, -halfSize, 0).texture(1, 0).color(br);
        vertices.vertex(matrix, -halfSize, -halfSize, 0).texture(0, 0).color(bl);
    }

    private CrimsonQuads() {}
}
