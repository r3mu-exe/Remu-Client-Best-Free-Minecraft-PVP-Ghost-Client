package dev.renderbridge.feature.attack.quell.handlers.rotation;

import dev.renderbridge.feature.attack.quell.modules.Module;
import dev.renderbridge.feature.attack.quell.utils.Rotation;
import net.minecraft.entity.LivingEntity;

public record RotationState(Rotation playerRotation, Rotation currentRotation, Rotation previousRotation, boolean active, Module owner, LivingEntity target, AimState state) {
}
