package dev.renderbridge.feature.attack.quell.utils.network;

import net.minecraft.network.packet.s2c.play.EntityVelocityUpdateS2CPacket;

public final class VelocityPackets {
    private VelocityPackets() {}
    public static int entityId(EntityVelocityUpdateS2CPacket packet) { return packet.getEntityId(); }
}
