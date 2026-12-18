package dev.renderbridge.gui.zxzx.api.utils.render.pipeline;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import net.minecraft.client.gl.GpuSampler;
import com.mojang.blaze3d.textures.GpuTextureView;
import lombok.experimental.UtilityClass;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.Identifier;

@UtilityClass
public class ZxcvTextures {
    public GpuTextureView view(Identifier texture) {
        return MinecraftClient.getInstance().getTextureManager().getTexture(texture).getGlTextureView();
    }

    public GpuSampler sampler() {
        // zxcv's standalone atlases and render targets do not allocate mip
        // levels. Sampling them with mipmaps enabled reads undefined GPU memory
        // on 26.2 (garbled glyphs and tiled framebuffer fragments).
        return RenderSystem.getSamplerCache().get(FilterMode.LINEAR);
    }

    public GpuSampler nearest() {
        return RenderSystem.getSamplerCache().get(FilterMode.NEAREST);
    }
}
