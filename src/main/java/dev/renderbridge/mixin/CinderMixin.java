package dev.renderbridge.mixin;

import dev.renderbridge.compat.CompatFacade;
import net.minecraft.client.render.ChunkRenderingDataPreparer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * While a detached camera is looking around, the sections behind the player are not culled.
 *
 * <p>The advanced culling pass decides which chunk sections are drawn from what occludes what, and
 * that answer is built around the player's body. With the camera somewhere else the pass regularly
 * decides that the very sections the camera is looking at are hidden behind the body's own
 * surroundings, so the world in front of the camera drops out. The module asks for the simple pass
 * while it is on; with the flag off this returns the game's own value untouched, so nothing about a
 * normal game changes.
 */
@Mixin(ChunkRenderingDataPreparer.class)
public class CinderMixin {
	@ModifyVariable(method = "updateSectionOcclusionGraph", at = @At("HEAD"), argsOnly = true, ordinal = 0)
	private boolean renderbridge$detachedCulling(boolean advancedCulling) {
		return CompatFacade.detachedView ? false : advancedCulling;
	}
}
