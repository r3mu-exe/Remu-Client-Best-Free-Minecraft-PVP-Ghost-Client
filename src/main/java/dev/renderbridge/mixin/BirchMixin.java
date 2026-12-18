package dev.renderbridge.mixin;

import dev.renderbridge.compat.CompatFacade;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.math.MathHelper;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.state.EntityRenderState;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(EntityRenderer.class)
abstract class BirchMixin {
    @Inject(method = "getAndUpdateRenderState", at = @At("RETURN"))
    private void replaceLabel(Entity entity, float tickDelta, CallbackInfoReturnable<EntityRenderState> result) {
        if (!(result.getReturnValue() instanceof PlayerEntityRenderState state)) return;
        if (CompatFacade.customPlayerLabel.test(entity)) {
            state.displayName = null;
            state.playerName = null;
        }

        var client = MinecraftClient.getInstance();
        if (entity != client.player || client.options.getPerspective().isFirstPerson()
                || CompatFacade.quellDispatch == null) return;

        // Apply the existing HEAD, BODY and RENDER_PITCH queries to the local model only.
        float head = state.bodyYaw + state.relativeHeadYaw;
        float newHead = CompatFacade.quellAngles(1, head, state.pitch, tickDelta)[0];
        float newBody = CompatFacade.quellAngles(2, state.bodyYaw, state.pitch, tickDelta)[0];
        if (newHead != head || newBody != state.bodyYaw) {
            state.bodyYaw = newBody;
            state.relativeHeadYaw = MathHelper.wrapDegrees(newHead - newBody);
        }
        state.pitch = CompatFacade.quellAngles(4, newHead, state.pitch, tickDelta)[1];
    }
}
