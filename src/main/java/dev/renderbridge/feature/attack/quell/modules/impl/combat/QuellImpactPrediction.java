package dev.renderbridge.feature.attack.quell.modules.impl.combat;

import net.minecraft.entity.LivingEntity;

public record QuellImpactPrediction(LivingEntity target, int impactTick) {
}
