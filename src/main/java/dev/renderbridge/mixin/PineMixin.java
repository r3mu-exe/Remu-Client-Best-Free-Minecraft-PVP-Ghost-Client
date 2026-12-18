package dev.renderbridge.mixin;

import com.mojang.blaze3d.buffers.GpuBufferSlice;
import dev.renderbridge.compat.RivePulse;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.client.render.SectionRenderState;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.render.state.WorldRenderState;
import net.minecraft.client.util.Handle;
import net.minecraft.client.util.ObjectAllocator;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.profiler.Profiler;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The world's own two ends of the Kill Effect's scan: the frame it is measured in, and the moment it
 * is drawn.
 *
 * <p><b>The capture.</b> At the head of the world's render the projection and position matrices the
 * frame is built with, and the camera the frame is drawn from, are remembered for this frame. The
 * source keeps exactly these in its own render helper ({@code Render3D.lastProjMat},
 * {@code lastModMat}, {@code lastCameraPos}) for the same reason: the wave has to rebuild a world
 * position out of the <i>depth</i> of a pixel, which it can only do with the inverse of the matrices
 * that produced that pixel, and the two matrices it needs are not passed to the method it draws in.
 *
 * <p><b>The draw.</b> It runs at the point the source picked: immediately after the translucent
 * chunk layer has been submitted ({@code SectionRenderState.renderSection}, the group at
 * {@code ordinal = 1}, which is the frame graph's own translucent pass), and into the frame's main
 * target. Drawing it any earlier puts the shell behind the water it belongs on; any later, past the
 * hand and the HUD, which are not what a world-space shockwave is measured against.
 *
 * <p>{@code require = 0} on the draw, and it is deliberate: the injection point names a private,
 * unmapped method of the world renderer, and a client whose game does not have it must launch with
 * an effect that simply stays away rather than a mixin that fails to apply.
 */
@Mixin(WorldRenderer.class)
public abstract class PineMixin {

    /** This frame's projection, position and camera, kept for the scan {@link RivePulse} draws. */
    private static Matrix4f renderbridge$projection;
    private static Matrix4f renderbridge$position;
    private static Vec3d renderbridge$cameraPos;

    @Inject(
        method = "render(Lnet/minecraft/client/util/ObjectAllocator;Lnet/minecraft/client/render/RenderTickCounter;ZLnet/minecraft/client/render/Camera;Lorg/joml/Matrix4f;Lorg/joml/Matrix4f;Lorg/joml/Matrix4f;Lcom/mojang/blaze3d/buffers/GpuBufferSlice;Lorg/joml/Vector4f;Z)V",
        at = @At("HEAD"), require = 0)
    private void renderbridge$captureFrame(ObjectAllocator allocator, RenderTickCounter tickCounter,
                                   boolean renderBlockOutline, Camera camera, Matrix4f positionMatrix,
                                   Matrix4f projectionMatrix, Matrix4f frustumMatrix, GpuBufferSlice fog,
                                   Vector4f fogColor, boolean renderSky, CallbackInfo ci) {
        if (projectionMatrix == null || positionMatrix == null || camera == null) {
            return;
        }
        renderbridge$projection = new Matrix4f(projectionMatrix);
        renderbridge$position = new Matrix4f(positionMatrix);
        renderbridge$cameraPos = camera.getCameraPos();
    }

    /**
     * The frame graph's own terrain method, at its translucent group.
     *
     * <p>Its name is the intermediary one - it has no yarn name - which is why the injection spells
     * {@code method_62214}: the same string is the method's name in the mapped runtime and in the
     * shipped one, so the hook lands in both.
     */
    @Inject(
        method = "method_62214(Lcom/mojang/blaze3d/buffers/GpuBufferSlice;Lnet/minecraft/client/render/state/WorldRenderState;Lnet/minecraft/util/profiler/Profiler;Lorg/joml/Matrix4f;Lnet/minecraft/client/util/Handle;Lnet/minecraft/client/util/Handle;ZLnet/minecraft/client/util/Handle;Lnet/minecraft/client/util/Handle;)V",
        at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/render/SectionRenderState;renderSection(Lnet/minecraft/client/render/BlockRenderLayerGroup;Lnet/minecraft/client/gl/GpuSampler;)V",
            ordinal = 1, shift = At.Shift.AFTER),
        require = 0)
    private void renderbridge$riveScanAfterTranslucent(GpuBufferSlice fog, WorldRenderState levelRenderState,
                                               Profiler profiler, Matrix4f positionMatrix,
                                               Handle mainTarget, Handle translucentTarget,
                                               boolean renderBlockOutline, Handle itemEntityTarget,
                                               Handle entityOutlineTarget, CallbackInfo ci) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null || client.player == null || client.world == null) {
            return;
        }
        if (RivePulse.isDisabledAfterError()) {
            return;
        }

        Framebuffer target = mainTarget != null ? (Framebuffer) mainTarget.get() : client.getFramebuffer();
        if (target == null || renderbridge$projection == null || renderbridge$position == null || renderbridge$cameraPos == null) {
            return;
        }

        RivePulse.renderAfterTranslucent(target, renderbridge$projection, renderbridge$position, renderbridge$cameraPos);
    }
}
