package dev.renderbridge.mixin;

import dev.renderbridge.compat.GaitCompat;
import net.minecraft.block.Blocks;
import net.minecraft.block.SweetBerryBushBlock;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Entity.class)
public class LoomMixin {
	@Inject(method = "slowMovement", at = @At("HEAD"), cancellable = true)
	private void onSlowMovement(net.minecraft.block.BlockState state, Vec3d multiplier, CallbackInfo ci) {
		if (GaitCompat.gaitWeb && state.isOf(Blocks.COBWEB)) {
			ci.cancel();
		}
		if (GaitCompat.gaitBerry && state.getBlock() instanceof SweetBerryBushBlock) {
			ci.cancel();
		}
	}
}
