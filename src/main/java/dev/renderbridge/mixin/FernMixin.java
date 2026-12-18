package dev.renderbridge.mixin;

import dev.renderbridge.compat.CompatFacade;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.client.render.fog.FogRenderer;
import net.minecraft.client.world.ClientWorld;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Ambience's {@code Custom Fog}: the fog colour, replaced with the player's own.
 *
 * <p>1.21.11 builds the fog on the GPU: {@code FogRenderer.applyFog} works out the colour, writes the
 * whole fog uniform block into a mapped buffer, and hands the colour back to the caller - which is what
 * paints the sky. Both halves are replaced, exactly as the port's source does it, because replacing only
 * one leaves the horizon and the fog disagreeing:
 *
 * <ul>
 *   <li>the <b>buffer</b> - the colour that goes into the UBO, i.e. the fog the world is drawn
 *       through. This is the {@code @ModifyArg} below, at the argument the private
 *       {@code applyFog(ByteBuffer, int, Vector4f, float…)} is invoked with.</li>
 *   <li>the <b>returned</b> colour - what the caller keeps, i.e. the sky. That is the {@code @Inject}
 *       at the public method's RETURN.</li>
 * </ul>
 *
 * <p>The replacement colour keeps the original's alpha: the alpha is the fog's own blend amount, not
 * part of the colour the player picked, and overriding it would change how thick the fog is rather than
 * what colour it is. The switch is read off {@link CompatFacade} every call and is false whenever the
 * module is off, so this is a no-op for every player who has not asked for it.
 */
@Mixin(FogRenderer.class)
public abstract class FernMixin {
    @ModifyArgs(
        method = "applyFog(Lnet/minecraft/client/render/Camera;ILnet/minecraft/client/render/RenderTickCounter;FLnet/minecraft/client/world/ClientWorld;)Lorg/joml/Vector4f;",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/fog/FogRenderer;applyFog(Ljava/nio/ByteBuffer;ILorg/joml/Vector4f;FFFFFF)V")
    )
    private void setFogDistances(Args args) {
        if (!CompatFacade.visualFogDistances) return;
        float distance = Math.max(0f, args.<Float>get(6));
        float start = Math.clamp(CompatFacade.visualFogStart, -8f, distance);
        float end = Math.clamp(CompatFacade.visualFogStart + CompatFacade.visualFogLength, 0f, distance);
        args.set(3, start);
        args.set(4, end);
        args.set(5, start);
        args.set(6, end);
    }

    @ModifyArg(
        method = "applyFog(Lnet/minecraft/client/render/Camera;ILnet/minecraft/client/render/RenderTickCounter;FLnet/minecraft/client/world/ClientWorld;)Lorg/joml/Vector4f;",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/render/fog/FogRenderer;applyFog(Ljava/nio/ByteBuffer;ILorg/joml/Vector4f;FFFFFF)V"
        ),
        index = 2
    )
    private Vector4f renderbridge$fogBlockColor(Vector4f color) {
        return renderbridge$customFog(color);
    }

    @Inject(
        method = "applyFog(Lnet/minecraft/client/render/Camera;ILnet/minecraft/client/render/RenderTickCounter;FLnet/minecraft/client/world/ClientWorld;)Lorg/joml/Vector4f;",
        at = @At("RETURN"),
        cancellable = true
    )
    private void renderbridge$fogReturnedColor(Camera camera, int renderDistance, RenderTickCounter tickCounter,
                                       float tickProgress, ClientWorld world, CallbackInfoReturnable<Vector4f> cir) {
        cir.setReturnValue(renderbridge$customFog(cir.getReturnValue()));
    }

    /** The player's fog colour, or the one the game worked out when there is none to force. */
    private static Vector4f renderbridge$customFog(Vector4f color) {
        if (color == null || !CompatFacade.ambienceFog) return color;
        int custom = CompatFacade.ambienceFogColor;
        return new Vector4f(
                ((custom >> 16) & 0xFF) / 255.0F,
                ((custom >> 8) & 0xFF) / 255.0F,
                (custom & 0xFF) / 255.0F,
                color.w
        );
    }
}
