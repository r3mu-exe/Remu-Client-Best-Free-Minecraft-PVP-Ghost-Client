package dev.renderbridge.feature.visual;

import net.minecraft.client.render.VertexConsumer;
import org.joml.Matrix4f;

final class PrismBounds {
    enum Form { Wire, Corners, Hull, Fill }

    private static final float NEAR = 0.08f;
    private static final float CORNER_LENGTH = 0.24f;
    private static final float BAR_CLEARANCE = 0.13f;
    // X/Y/Z are bit 0/1/2 in each vertex index. Adjacent faces choose the silhouette edges.
    private static final int[][] EDGES = {
        {0, 1, 2, 4}, {2, 3, 3, 4}, {4, 5, 2, 5}, {6, 7, 3, 5},
        {0, 2, 0, 4}, {1, 3, 1, 4}, {4, 6, 0, 5}, {5, 7, 1, 5},
        {0, 4, 0, 2}, {1, 5, 1, 2}, {2, 6, 0, 3}, {3, 7, 1, 3}
    };
    private static final int[][] FACES = {
        {0, 2, 6, 4}, {1, 5, 7, 3}, {0, 4, 5, 1},
        {2, 3, 7, 6}, {0, 1, 3, 2}, {4, 6, 7, 5}
    };

    private final float[] x = new float[8];
    private final float[] y = new float[8];
    private final float[] z = new float[8];
    private final boolean[] facing = new boolean[6];
    private final Matrix4f view = new Matrix4f();
    private float forwardX;
    private float forwardY;
    private float forwardZ;
    private float rightX;
    private float rightZ;
    private float viewWidthPerPixel;

    void view(float yaw, float pitch, int framebufferHeight, double verticalFov) {
        float yawRadians = (float) Math.toRadians(yaw);
        float pitchRadians = (float) Math.toRadians(pitch);
        float cos = (float) Math.cos(pitchRadians);
        rightX = -(float) Math.cos(yawRadians);
        rightZ = -(float) Math.sin(yawRadians);
        forwardX = -(float) Math.sin(yawRadians) * cos;
        forwardY = -(float) Math.sin(pitchRadians);
        forwardZ = (float) Math.cos(yawRadians) * cos;
        view.rotationX(pitchRadians).rotateY(yawRadians + (float) Math.PI);
        viewWidthPerPixel = (float) (2.0 * Math.tan(Math.toRadians(verticalFov * 0.5)) / Math.max(1, framebufferHeight));
    }

    void box(VertexConsumer buffer, Form form, float minX, float minY, float minZ,
             float maxX, float maxY, float maxZ, float width, int color) {
        for (int i = 0; i < 8; i++) {
            x[i] = (i & 1) == 0 ? minX : maxX;
            y[i] = (i & 2) == 0 ? minY : maxY;
            z[i] = (i & 4) == 0 ? minZ : maxZ;
        }
        facing[0] = minX > 0;
        facing[1] = maxX < 0;
        facing[2] = minY > 0;
        facing[3] = maxY < 0;
        facing[4] = minZ > 0;
        facing[5] = maxZ < 0;
        if (form == Form.Fill) {
            for (int i = 0; i < FACES.length; i++) {
                if (!facing[i]) continue;
                for (int point : FACES[i]) vertex(buffer, x[point], y[point], z[point], 0f, 0f, color);
            }
            return;
        }
        for (int[] edge : EDGES) {
            if (form == Form.Hull && facing[edge[2]] == facing[edge[3]]) continue;
            int start = edge[0];
            int end = edge[1];
            if (form == Form.Corners) {
                corner(buffer, start, end, width, color);
                corner(buffer, end, start, width, color);
            } else {
                line(buffer, x[start], y[start], z[start], x[end], y[end], z[end], width, color);
            }
        }
    }

    private void corner(VertexConsumer buffer, int start, int end, float width, int color) {
        float ax = x[start];
        float ay = y[start];
        float az = z[start];
        line(buffer, ax, ay, az, ax + (x[end] - ax) * CORNER_LENGTH,
                ay + (y[end] - ay) * CORNER_LENGTH, az + (z[end] - az) * CORNER_LENGTH, width, color);
    }

    void tracer(VertexConsumer buffer, float x, float y, float z, float width, int color) {
        // Start just ahead of the near plane, on the crosshair ray.
        float startDepth = NEAR * 2f;
        line(buffer, forwardX * startDepth, forwardY * startDepth, forwardZ * startDepth,
                x, y, z, width, color);
    }

    void healthBar(VertexConsumer buffer, float x, float bottom, float top, float z, float halfWidth,
                   float width, float ratio, int track, int fill) {
        float offset = halfWidth + BAR_CLEARANCE;
        x += rightX * offset;
        z += rightZ * offset;
        line(buffer, x, bottom, z, x, top, z, width + 2f, track);
        line(buffer, x, bottom, z, x, bottom + (top - bottom) * ratio, z, width, fill);
    }

    void line(VertexConsumer buffer, float ax, float ay, float az, float bx, float by, float bz,
              float width, int color) {
        float depthA = ax * forwardX + ay * forwardY + az * forwardZ;
        float depthB = bx * forwardX + by * forwardY + bz * forwardZ;
        if (depthA < NEAR && depthB < NEAR) return;
        if (depthA < NEAR) {
            float fraction = (NEAR - depthA) / (depthB - depthA);
            ax += (bx - ax) * fraction;
            ay += (by - ay) * fraction;
            az += (bz - az) * fraction;
            depthA = NEAR;
        } else if (depthB < NEAR) {
            float fraction = (NEAR - depthB) / (depthA - depthB);
            bx += (ax - bx) * fraction;
            by += (ay - by) * fraction;
            bz += (az - bz) * fraction;
            depthB = NEAR;
        }

        // A screen-facing ribbon keeps its pixel width under perspective and needs no GL line state.
        float dx = bx - ax;
        float dy = by - ay;
        float dz = bz - az;
        float sx = dy * az - dz * ay;
        float sy = dz * ax - dx * az;
        float sz = dx * ay - dy * ax;
        float sideLength = (float) Math.sqrt(sx * sx + sy * sy + sz * sz);
        if (sideLength < 0.00001f) return;
        float scale = (width * 0.5f + 0.5f) * viewWidthPerPixel / sideLength;
        sx *= scale;
        sy *= scale;
        sz *= scale;
        vertex(buffer, ax - sx * depthA, ay - sy * depthA, az - sz * depthA, -1f, 1f, color);
        vertex(buffer, bx - sx * depthB, by - sy * depthB, bz - sz * depthB, -1f, 1f, color);
        vertex(buffer, bx + sx * depthB, by + sy * depthB, bz + sz * depthB, 1f, 1f, color);
        vertex(buffer, ax + sx * depthA, ay + sy * depthA, az + sz * depthA, 1f, 1f, color);
    }

    private void vertex(VertexConsumer buffer, float x, float y, float z, float side, float stroke, int color) {
        buffer.vertex(view, x, y, z).texture(side, stroke).color(color);
    }
}
