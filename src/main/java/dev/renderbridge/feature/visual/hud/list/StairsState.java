package dev.renderbridge.feature.visual.hud.list;

import dev.renderbridge.gui.zxzx.api.utils.render.pipeline.ZxcvPipelines;
import dev.renderbridge.gui.zxzx.api.utils.render.pipeline.ZxcvRenderer;
import dev.renderbridge.gui.zxzx.api.utils.render.pipeline.ZxcvUniform;

/** Adin's StairsState geometry with a 1.21.11 uniform buffer for the row attributes. */
public final class StairsState {
    public static final int FLUSH_INNER = 1;
    public static final int FLUSH_TOP = 2;
    public static final int NONE = -1;
    private static final int ANTIALIAS_PADDING = 1;

    public record Row(int innerX, int y, int width, int height, int above, int below, int radius, int edges,
                      boolean mirrored, boolean first, boolean last) {}

    private StairsState() {}

    public static void draw(ZxcvRenderer renderer, Row row, int color) {
        float left = (row.edges() & FLUSH_INNER) != 0 ? 0 : -ANTIALIAS_PADDING;
        float right = Math.max(row.width(), Math.max(row.above(), row.below())) + row.radius() + ANTIALIAS_PADDING;
        float top = row.first() ? -ANTIALIAS_PADDING : 0;
        float bottom = row.last() ? row.height() + ANTIALIAS_PADDING : row.height();
        float screenLeft = row.mirrored() ? row.innerX() - left : row.innerX() + left;
        float screenRight = row.mirrored() ? row.innerX() - right : row.innerX() + right;
        float screenTop = row.y() + top;
        float screenBottom = row.y() + bottom;

        var pipeline = ZxcvPipelines.LIST_STAIRS;
        var vertices = renderer.begin(pipeline);
        vertices.vertex(screenLeft, screenTop, 0).color(color);
        vertices.vertex(screenLeft, screenBottom, 0).color(color);
        vertices.vertex(screenRight, screenBottom, 0).color(color);
        vertices.vertex(screenRight, screenTop, 0).color(color);
        renderer.submit(vertices, pipeline, ZxcvUniform.of(left, top, right, bottom,
            row.width(), row.height(), row.radius(), row.edges(), row.above(), row.below()));
    }
}
