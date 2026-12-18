package dev.renderbridge.feature.attack.quell.modules.impl.combat;

import dev.renderbridge.util.ProtectedText;

import net.minecraft.entity.LivingEntity;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.math.Vec3d;

public record RivePassTarget(LivingEntity entity, Vec3d hitPosition) {
    
    public EntityHitResult toHitResult() {
        return new EntityHitResult(entity, hitPosition);
    }
}
