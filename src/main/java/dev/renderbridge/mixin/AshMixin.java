package dev.renderbridge.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.renderbridge.compat.CompatFacade;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.projectile.FireworkRocketEntity;
import net.minecraft.util.math.Vec3d;
import net.minecraft.client.MinecraftClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(FireworkRocketEntity.class)
abstract class AshMixin {
    @WrapOperation(method = "tick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/entity/LivingEntity;getRotationVector()Lnet/minecraft/util/math/Vec3d;"))
    private Vec3d renderbridge$boostDirection(LivingEntity entity, Operation<Vec3d> original) {
        if (entity != MinecraftClient.getInstance().player || CompatFacade.quellDispatch == null) {
            return original.call(entity);
        }
        float[] angles = CompatFacade.quellAngles(6, entity.getYaw(), entity.getPitch(), 1.0F);
        return Vec3d.fromPolar(angles[1], angles[0]);
    }
}
