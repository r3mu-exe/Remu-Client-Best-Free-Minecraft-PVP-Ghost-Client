package dev.renderbridge.gui.zxzx.api.utils.render.pipeline;

import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gl.UniformType;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.util.Identifier;

public final class ZxcvPipelines {
    public static final String UBO = "ZxcvParams";
    public static final RenderPipeline RECT = rectangle("rect", false);
    public static final RenderPipeline GRADIENT_RECT = rectangle("gradient_rect", false);
    public static final RenderPipeline LIST_STAIRS = gui("list_stairs")
        .withVertexShader(id("core/list/stairs"))
        .withFragmentShader(id("core/list/stairs"))
        .withVertexFormat(VertexFormats.POSITION_COLOR, VertexFormat.DrawMode.QUADS).build();
    public static final RenderPipeline LIST_TEXT = gui("list_text")
        .withVertexShader(id("core/list/text"))
        .withFragmentShader(id("core/list/text"))
        .withShaderDefine("MSDF_RANGE", 4f)
        .withSampler("Sampler0")
        .withVertexFormat(VertexFormats.POSITION_TEXTURE_COLOR, VertexFormat.DrawMode.QUADS).build();
    public static final RenderPipeline TEXTURE_RECT = rectangle("texture_rect", true);
    public static final RenderPipeline BLURRED_RECT = rectangle("blurred_rect", true);
    public static final RenderPipeline TEXT_10 = text("text_10", 10f);
    public static final RenderPipeline TEXT_12 = text("text_12", 12f);
    public static final RenderPipeline TEXT_32 = text("text_32", 32f);
    public static final RenderPipeline TEXT = TEXT_32;
    public static final RenderPipeline BLUR_DOWNSCALE = fullscreen("downscale");
    public static final RenderPipeline BLUR_UPSCALE = fullscreen("upscale");
    public static final RenderPipeline HUD_BLUR_SAMPLE = fullscreen("hud_sample");

    public static RenderPipeline worldEdges(String name, DepthTestFunction depth) {
        var shader = id("core/zxzx/viewport/edge");
        return RenderPipeline.builder(RenderPipelines.TRANSFORMS_AND_PROJECTION_SNIPPET)
            .withLocation(id("pipeline/zxzx/" + name))
            .withVertexShader(shader).withFragmentShader(shader)
            .withVertexFormat(VertexFormats.POSITION_TEXTURE_COLOR, VertexFormat.DrawMode.QUADS)
            .withDepthTestFunction(depth).withDepthWrite(false)
            .withBlend(BlendFunction.TRANSLUCENT).withCull(false).build();
    }

    private static RenderPipeline rectangle(String name, boolean textured) {
        var builder = gui(name);
        if (textured) builder.withSampler("Sampler0");
        return builder.withVertexShader(id("core/zxzx/rect/" + name))
            .withFragmentShader(id("core/zxzx/rect/" + name))
            .withVertexFormat(textured ? VertexFormats.POSITION_TEXTURE_COLOR : VertexFormats.POSITION_COLOR,
                VertexFormat.DrawMode.QUADS).build();
    }

    private static RenderPipeline.Builder gui(String name) {
        return RenderPipeline.builder(RenderPipelines.TRANSFORMS_AND_PROJECTION_SNIPPET)
            .withLocation(id("pipeline/zxzx/" + name)).withUniform(UBO, UniformType.UNIFORM_BUFFER)
            .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST).withDepthWrite(false)
            .withBlend(BlendFunction.TRANSLUCENT).withCull(false);
    }

    private static RenderPipeline fullscreen(String name) {
        return RenderPipeline.builder().withLocation(id("pipeline/zxzx/" + name))
            .withVertexShader(Identifier.ofVanilla("core/screenquad"))
            .withFragmentShader(id("core/zxzx/post/blur/" + name))
            .withUniform(UBO, UniformType.UNIFORM_BUFFER).withSampler("InSampler")
            .withVertexFormat(VertexFormats.EMPTY, VertexFormat.DrawMode.TRIANGLES)
            .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST).withDepthWrite(false).withCull(false).build();
    }

    private static RenderPipeline text(String name, float range) {
        return gui(name).withVertexShader(Identifier.ofVanilla("core/position_tex_color"))
            .withFragmentShader(id("core/zxzx/msdf_text")).withShaderDefine("MSDF_RANGE", range)
            .withSampler("Sampler0")
            .withVertexFormat(VertexFormats.POSITION_TEXTURE_COLOR, VertexFormat.DrawMode.QUADS).build();
    }

    private static Identifier id(String path) {
        return Identifier.of("renderbridge", path);
    }

    private ZxcvPipelines() {}
}
