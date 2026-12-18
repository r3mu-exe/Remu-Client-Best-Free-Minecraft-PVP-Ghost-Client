package dev.renderbridge.mixin;

import dev.renderbridge.compat.CompatFacade;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(World.class)
public abstract class ClientWeatherVisualMixin {
    @Inject(method = "getTimeOfDay", at = @At("HEAD"), cancellable = true)
    private void overrideTime(CallbackInfoReturnable<Long> cir) {
        long time = CompatFacade.visualTime;
        if (time >= 0 && (Object) this instanceof ClientWorld) cir.setReturnValue(time);
    }

    @Inject(method = "getRainGradient", at = @At("HEAD"), cancellable = true)
    private void overrideRain(float delta, CallbackInfoReturnable<Float> cir) {
        if (!((Object) this instanceof ClientWorld)) return;
        int precipitation = CompatFacade.ambiencePrecipitation;
        if (precipitation != CompatFacade.SKY_NOT_FORCED) {
            cir.setReturnValue(precipitation == CompatFacade.SKY_NONE ? 0f : 1f);
        }
    }

    @Inject(method = "getThunderGradient", at = @At("HEAD"), cancellable = true)
    private void overrideThunder(float delta, CallbackInfoReturnable<Float> cir) {
        if ((Object) this instanceof ClientWorld
                && CompatFacade.ambiencePrecipitation != CompatFacade.SKY_NOT_FORCED) {
            cir.setReturnValue(CompatFacade.visualThunder ? 1f : 0f);
        }
    }
}
