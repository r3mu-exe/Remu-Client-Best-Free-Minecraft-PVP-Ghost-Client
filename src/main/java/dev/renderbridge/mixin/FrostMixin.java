package dev.renderbridge.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.renderbridge.compat.Access;
import dev.renderbridge.compat.CompatFacade;
import dev.renderbridge.compat.SaturatePass;
import net.minecraft.client.gl.PostEffectProcessor;
import net.minecraft.client.gl.ShaderLoader;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Set;

/**
 * Ambience's {@code Saturation}, asked for and supplied at the game's own post-effect slot.
 *
 * <p>Two halves, both on {@code GameRenderer.render}:
 *
 * <ul>
 *   <li><b>The ask.</b> At the head of the frame the module's saturation decides whether this client
 *       wants the effect. It is asked for through the game's own
 *       {@code setPostProcessor(Identifier)} - the same call the creeper flash uses - and given up with
 *       {@code clearPostProcessor()} the moment the value goes back to neutral, so a player who never
 *       touches the row never has a pass in their frame at all. An effect that is <b>already</b> up and
 *       is not ours (a creeper, a spider) is left alone: the game's own flash wins the frame, and the
 *       grade comes back the frame after it.</li>
 *   <li><b>The supply.</b> The game then loads the effect by id and renders it where it renders its own,
 *       with its own targets and framebuffers. {@link SaturatePass} answers that load with a pipeline
 *       carrying this frame's amount, and passes every other id straight through.</li>
 * </ul>
 *
 * <p>The frame the effect lands in is the game's, which is the whole point of doing it this way: the
 * grade is applied after the world and before the interface, exactly where the source applies its own,
 * with no raw-GL pass of ours to get the ordering wrong.
 */
@Mixin(GameRenderer.class)
public abstract class FrostMixin {

    @Inject(
        method = "render(Lnet/minecraft/client/render/RenderTickCounter;Z)V",
        at = @At("HEAD")
    )
    private void renderbridge$askForSaturation(RenderTickCounter tickCounter, boolean tick, CallbackInfo ci) {
        GameRenderer self = (GameRenderer) (Object) this;
        Identifier current = self.getPostProcessorId();
        // Either module asking is enough: the kill effect's own grade is published while its pulse is
        // running, and the pass itself multiplies the two amounts.
        boolean wants = CompatFacade.ambienceSaturation != CompatFacade.SATURATION_NEUTRAL
                || CompatFacade.riveSaturation != CompatFacade.SATURATION_NEUTRAL;

        if (wants) {
            if (current == null || SaturatePass.ID.equals(current)) {
                Access.setPostProcessor(self, SaturatePass.ID);
            }
        } else if (SaturatePass.ID.equals(current)) {
            self.clearPostProcessor();
        }
    }

    @WrapOperation(
        method = "render(Lnet/minecraft/client/render/RenderTickCounter;Z)V",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/gl/ShaderLoader;loadPostEffect(Lnet/minecraft/util/Identifier;Ljava/util/Set;)Lnet/minecraft/client/gl/PostEffectProcessor;"
        )
    )
    private PostEffectProcessor renderbridge$saturationPipeline(ShaderLoader loader, Identifier id, Set<Identifier> targets,
                                                        Operation<PostEffectProcessor> original) {
        return SaturatePass.insteadOf(loader, id, targets, original);
    }
}
