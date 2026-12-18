package dev.renderbridge.feature.attack.quell.modules.impl.combat;

import dev.renderbridge.util.ProtectedText;

import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.util.math.Vec3d;

public record RivePassRay(ClientPlayerEntity player, Vec3d start, Vec3d end) {
}
