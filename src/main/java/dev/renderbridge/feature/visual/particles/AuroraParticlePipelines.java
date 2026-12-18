package dev.renderbridge.feature.visual.particles;

import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderSetup;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.util.Identifier;
import net.minecraft.util.Util;

import java.util.function.Function;

/**
 * The world-space particle layers the client's visual modules draw billboards with.
 *
 * <p>Public entry point for the trail renderers outside this package ({@code VolleyPlumeFeature}
 * draws its own sprites through {@link #WORLD_PARTICLES_GLOW}): the layer is the same
 * texture-plus-glow pipeline Releon's particle modules use, so a ported trail cannot end up with a
 * blend or a depth rule of its own.
 */
public final class AuroraParticlePipelines {
    private static final RenderPipeline COLOR_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.POSITION_COLOR_SNIPPET)
                    .withLocation(Identifier.of("rich", "world_particles_color"))
                    .withVertexFormat(VertexFormats.POSITION_COLOR, VertexFormat.DrawMode.QUADS)
                    .withCull(false).withDepthTestFunction(DepthTestFunction.LEQUAL_DEPTH_TEST)
                    .withDepthWrite(false).withBlend(BlendFunction.LIGHTNING).build());
    static final RenderLayer QUADS = RenderLayer.of("world_particles_cube",
            RenderSetup.builder(COLOR_PIPELINE).translucent().expectedBufferSize(2048).build());

    private static final RenderPipeline LINES_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.POSITION_COLOR_SNIPPET)
                    .withLocation(Identifier.of("rich", "world_particles_lines"))
                    .withVertexFormat(VertexFormats.POSITION_COLOR, VertexFormat.DrawMode.DEBUG_LINES)
                    .withCull(false).withDepthTestFunction(DepthTestFunction.LEQUAL_DEPTH_TEST)
                    .withDepthWrite(false).withBlend(BlendFunction.LIGHTNING).build());
    static final RenderLayer LINES = RenderLayer.of("world_particles_lines",
            RenderSetup.builder(LINES_PIPELINE).translucent().expectedBufferSize(2048).build());

    private static final RenderPipeline GLOW_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.POSITION_TEX_COLOR_SNIPPET)
                    .withLocation(Identifier.of("rich", "world_particles_glow"))
                    .withVertexFormat(VertexFormats.POSITION_TEXTURE_COLOR, VertexFormat.DrawMode.QUADS)
                    .withCull(false).withDepthTestFunction(DepthTestFunction.LEQUAL_DEPTH_TEST)
                    .withDepthWrite(false).withBlend(BlendFunction.LIGHTNING)
                    .withSampler("Sampler0").build());
    public static final Function<Identifier, RenderLayer> GLOW = Util.memoize(texture -> RenderLayer.of(
            "world_particles_glow", RenderSetup.builder(GLOW_PIPELINE).texture("Sampler0", texture)
                    .translucent().expectedBufferSize(2048).build()));
    public static final Function<Identifier, RenderLayer> WORLD_PARTICLES_GLOW = GLOW;

    /**
     * The same textured layer with a depth test that refuses rather than admits: {@code LEQUAL} lets a
     * sprite at exactly the depth it is standing on through, which is what a particle wants, while a
     * trail's pieces are drawn <i>against</i> the world - a dash piece behind a block is hidden by it,
     * exactly as the source's own {@code GHOSTS_ESP} pipeline draws it.
     *
     * <p>It is a second pipeline for that one word, and it must stay one: an entity glow drawn through
     * this layer would sink into the surface it is standing on, and a trail piece drawn through
     * {@link #GLOW} would show through the terrain it is passing behind.
     */
    private static final RenderPipeline GHOST_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.POSITION_TEX_COLOR_SNIPPET)
                    .withLocation(Identifier.of("rich", "world_particles_ghost"))
                    .withVertexFormat(VertexFormats.POSITION_TEXTURE_COLOR, VertexFormat.DrawMode.QUADS)
                    .withCull(false).withDepthTestFunction(DepthTestFunction.LESS_DEPTH_TEST)
                    .withDepthWrite(false).withBlend(BlendFunction.LIGHTNING)
                    .withSampler("Sampler0").build());
    public static final Function<Identifier, RenderLayer> GHOST = Util.memoize(texture -> RenderLayer.of(
            "world_particles_ghost", RenderSetup.builder(GHOST_PIPELINE).texture("Sampler0", texture)
                    .translucent().expectedBufferSize(1536).build()));

    private AuroraParticlePipelines() {}
}
