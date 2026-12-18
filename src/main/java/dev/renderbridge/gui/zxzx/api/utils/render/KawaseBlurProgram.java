package dev.renderbridge.gui.zxzx.api.utils.render;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.gl.SimpleFramebuffer;
import net.minecraft.client.util.math.MatrixStack;
import dev.renderbridge.event.events.HudListener.HudEvent;
import lombok.experimental.UtilityClass;


import dev.renderbridge.gui.zxzx.api.system.interfaces.QuickImports;
import dev.renderbridge.gui.zxzx.api.utils.framelimiter.FrameLimiter;
import dev.renderbridge.gui.zxzx.api.utils.render.pipeline.ZxcvPipelines;
import dev.renderbridge.gui.zxzx.api.utils.render.pipeline.ZxcvRenderer;
import dev.renderbridge.gui.zxzx.api.utils.render.pipeline.ZxcvTextures;
import dev.renderbridge.gui.zxzx.api.utils.render.pipeline.ZxcvUniform;
import dev.renderbridge.gui.zxzx.client.features.modules.render.InterfaceModule;

import java.util.ArrayList;
import java.util.List;

@UtilityClass
public class KawaseBlurProgram implements QuickImports {
    public final List<SimpleFramebuffer> fbos = new ArrayList<>();

    private boolean needsRefresh = true;
    private final FrameLimiter f = new FrameLimiter(false);
    private SimpleFramebuffer hudScratch;
    private SimpleFramebuffer hudBlur;
    private HudEvent capturedHudEvent;

    public void load() {
        var framebuffer = mc.getFramebuffer();
        if (framebuffer.textureWidth <= 0 || framebuffer.textureHeight <= 0) return;
        if (fbos.size() != InterfaceModule.getPasses() + 1 || fbos.getFirst().textureWidth != framebuffer.textureWidth
                || fbos.getFirst().textureHeight != framebuffer.textureHeight) {
            recreate();
        }
    }

    public void recreate() {
        if (mc.getWindow() == null) return;

        fbos.forEach(Framebuffer::delete);
        fbos.clear();
        needsRefresh = true;

        for (int i = 0; i <= InterfaceModule.getPasses(); i++) {
            fbos.add(createFbo());
        }
    }

    public void render(MatrixStack matrixStack) {
        if (InterfaceModule.getGlassy() == 1f || fbos.isEmpty()) return;

        if (needsRefresh) {
            needsRefresh = false;
            blur();
        } else {
            f.execute(40, KawaseBlurProgram::blur);
        }
    }

    private void blur() {
            int actualPasses = Math.max(fbos.size() - 1, 1);

            applyBlurPass(ZxcvPipelines.BLUR_DOWNSCALE, mc.getFramebuffer(), fbos.getFirst(), 0, actualPasses);

            for (int i = 0; i < actualPasses; i++) {
                applyBlurPass(ZxcvPipelines.BLUR_DOWNSCALE, fbos.get(i), fbos.get(i + 1), i + 1, actualPasses);
            }

            for (int i = actualPasses; i > 0; i--) {
                applyBlurPass(ZxcvPipelines.BLUR_UPSCALE, fbos.get(i), fbos.get(i - 1), i, actualPasses);
            }
    }

    private void applyBlurPass(RenderPipeline pipeline, Framebuffer source, Framebuffer destination, int pass, int actualPasses) {
        applyBlurPass(pipeline, source, destination, InterfaceModule.getOffset() * (pass / (float) actualPasses));
    }

    private void applyBlurPass(RenderPipeline pipeline, Framebuffer source, Framebuffer destination, float offset) {
        ZxcvRenderer.getInstance().fullscreen(pipeline, destination, source.getColorAttachmentView(), ZxcvTextures.sampler(), ZxcvUniform.of(
                0f, 0f, 0f, 0f,
                0.5f / source.textureWidth, 0.5f / source.textureHeight, offset, 0f
        ));
    }

    public Framebuffer captureHud(HudEvent event) {
        if (capturedHudEvent == event) return hudBlur;
        Framebuffer source = mc.getFramebuffer();
        if (source.textureWidth <= 0 || source.textureHeight <= 0) return null;
        int width = Math.max(1, source.textureWidth / 4);
        int height = Math.max(1, source.textureHeight / 4);
        if (hudBlur == null || hudBlur.textureWidth != width || hudBlur.textureHeight != height) {
            if (hudScratch != null) hudScratch.delete();
            if (hudBlur != null) hudBlur.delete();
            hudScratch = new SimpleFramebuffer("HUD blur scratch", width, height, false);
            hudBlur = new SimpleFramebuffer("HUD blur", width, height, false);
        }
        // Filter the entire 4×4 source footprint before dropping to quarter resolution.
        // A sparse sample shimmers on block edges as the camera moves behind the translucent HUD.
        applyBlurPass(ZxcvPipelines.HUD_BLUR_SAMPLE, source, hudScratch, 0f);
        applyBlurPass(ZxcvPipelines.BLUR_UPSCALE, hudScratch, hudBlur, 2f);
        capturedHudEvent = event;
        return hudBlur;
    }

    private SimpleFramebuffer createFbo() {
        var framebuffer = mc.getFramebuffer();
        return new SimpleFramebuffer("zxcv Blur", framebuffer.textureWidth, framebuffer.textureHeight, false);
    }
}
