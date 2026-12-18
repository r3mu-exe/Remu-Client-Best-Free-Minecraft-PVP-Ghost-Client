package dev.renderbridge.mixin;

import dev.renderbridge.compat.CompatFacade;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.biome.Biome;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Ambience's forced sky, answered from the <b>biome</b>.
 *
 * <p>The level's own rain and thunder gradients decide whether it is raining; what decides whether the
 * falling particles are <b>rain or snow</b> is the biome the player stands in. That is why the port's
 * {@code Snow} value cannot be done from the world alone, and why these four answers live in the loader:
 * a biome is asked what it precipitates, whether it precipitates at all, and whether it is cold enough
 * to snow rather than warm enough to rain.
 *
 * <ul>
 *   <li>{@code hasPrecipitation()} - true unless the sky is forced clear. {@code Sunny} answering a real
 *       {@code false} is the point: it stops a snowy biome from snowing through a clear sky.</li>
 *   <li>{@code getPrecipitation(BlockPos, int)} - the precipitation itself, which is what the particle
 *       and the sound pick their kind from.</li>
 *   <li>{@code isCold(BlockPos, int)} - vanilla's {@code coldEnoughToSnow}: forced true for
 *       {@code Snow}, forced false for rain and for a clear sky.</li>
 *   <li>{@code doesNotSnow(BlockPos, int)} - vanilla's {@code warmEnoughToRain}: the exact complement,
 *       forced the other way. The two are separate methods in vanilla and a mixin of one is not a mixin
 *       of the other, so both are answered.</li>
 * </ul>
 *
 * <p>{@link CompatFacade#SKY_NOT_FORCED} - which is what the bridge holds whenever the module is off -
 * makes every handler fall straight through to vanilla, so nothing here is observable for a player who
 * has not turned the module on.
 */
@Mixin(Biome.class)
public abstract class AmberMixin {

    @Inject(method = "hasPrecipitation", at = @At("HEAD"), cancellable = true)
    private void renderbridge$hasPrecipitation(CallbackInfoReturnable<Boolean> cir) {
        Biome.Precipitation forced = renderbridge$forced();
        if (forced != null) {
            cir.setReturnValue(forced != Biome.Precipitation.NONE);
        }
    }

    @Inject(
        method = "getPrecipitation(Lnet/minecraft/util/math/BlockPos;I)Lnet/minecraft/world/biome/Biome$Precipitation;",
        at = @At("HEAD"),
        cancellable = true
    )
    private void renderbridge$getPrecipitation(BlockPos pos, int seaLevel, CallbackInfoReturnable<Biome.Precipitation> cir) {
        Biome.Precipitation forced = renderbridge$forced();
        if (forced != null) {
            cir.setReturnValue(forced);
        }
    }

    @Inject(method = "isCold(Lnet/minecraft/util/math/BlockPos;I)Z", at = @At("HEAD"), cancellable = true)
    private void renderbridge$coldEnoughToSnow(BlockPos pos, int seaLevel, CallbackInfoReturnable<Boolean> cir) {
        Biome.Precipitation forced = renderbridge$forced();
        if (forced == Biome.Precipitation.SNOW) {
            cir.setReturnValue(true);
        } else if (forced == Biome.Precipitation.RAIN || forced == Biome.Precipitation.NONE) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "doesNotSnow(Lnet/minecraft/util/math/BlockPos;I)Z", at = @At("HEAD"), cancellable = true)
    private void renderbridge$warmEnoughToRain(BlockPos pos, int seaLevel, CallbackInfoReturnable<Boolean> cir) {
        Biome.Precipitation forced = renderbridge$forced();
        if (forced == Biome.Precipitation.SNOW) {
            cir.setReturnValue(false);
        } else if (forced == Biome.Precipitation.RAIN) {
            cir.setReturnValue(true);
        }
    }

    /** The precipitation being forced, or {@code null} when the sky is the server's own. */
    private static Biome.Precipitation renderbridge$forced() {
        return switch (CompatFacade.ambiencePrecipitation) {
            case CompatFacade.SKY_NONE -> Biome.Precipitation.NONE;
            case CompatFacade.SKY_RAIN -> Biome.Precipitation.RAIN;
            case CompatFacade.SKY_SNOW -> Biome.Precipitation.SNOW;
            default -> null;
        };
    }
}
