package dev.renderbridge.mixin;

import dev.renderbridge.compat.CompatFacade;
import net.minecraft.client.render.chunk.ChunkOcclusionDataBuilder;
import net.minecraft.util.math.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A chunk is not told that a block closes its faces while a detached camera is on.
 *
 * <p>The other half of {@code ChunkRenderingDataPreparerMixin}: the advanced pass reads the
 * per-chunk occlusion data this builder produces, and a section marked closed there is invisible
 * from behind it. Skipping the mark makes every section's own faces open, so a camera that has
 * travelled away keeps seeing the world it is looking at. The call is left alone entirely while the
 * flag is off, so vanilla's own occlusion data is what an ordinary game runs on.
 */
@Mixin(ChunkOcclusionDataBuilder.class)
public class CedarMixin {
	@Inject(method = "markClosed", at = @At("HEAD"), cancellable = true)
	private void renderbridge$skipClosedFaces(BlockPos pos, CallbackInfo ci) {
		if (CompatFacade.detachedView) {
			ci.cancel();
		}
	}
}
