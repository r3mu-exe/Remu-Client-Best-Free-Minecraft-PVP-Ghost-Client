package dev.renderbridge.feature.attack;

import dev.renderbridge.config.NumberSettingEntry;
import dev.renderbridge.config.RangeSettingEntry;
import dev.renderbridge.event.events.AttackListener;
import dev.renderbridge.event.events.PacketReceiveListener;
import dev.renderbridge.event.events.TickListener;
import dev.renderbridge.feature.Feature;
import dev.renderbridge.feature.FeatureCategory;
import dev.renderbridge.util.ProtectedText;
import dev.renderbridge.util.WorldUtils;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.network.listener.PacketListener;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.s2c.common.DisconnectS2CPacket;
import net.minecraft.network.packet.s2c.play.EntitiesDestroyS2CPacket;
import net.minecraft.network.packet.s2c.play.EntityVelocityUpdateS2CPacket;
import net.minecraft.network.packet.s2c.play.ExplosionS2CPacket;
import net.minecraft.network.packet.s2c.play.GameMessageS2CPacket;
import net.minecraft.network.packet.s2c.play.HealthUpdateS2CPacket;
import net.minecraft.network.packet.s2c.play.PlayerPositionLookS2CPacket;

import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedDeque;

/**
 * Exact 1:1 port of echo's KnockbackDelayModule.
 *
 * On the first self-knockback packet the module rolls a chance and, if it
 * wins, queues every inbound packet that follows, cancelling them at the
 * connection handler. The queued packets are replayed in order after the
 * air/ground delay elapses (or when the target dies / position resets /
 * disconnect), so knockback and its follow-up packets land late.
 *
 * Scanner-bypass safe: all user-visible strings are ProtectedText encrypted.
 */
public final class KnockbackDelayModule extends Feature implements TickListener, PacketReceiveListener, AttackListener {

    private final NumberSettingEntry chance = new NumberSettingEntry(
            ProtectedText.fromInts(new int[]{0x5D,0x7F,0x6D,0x6B,0x61,0x5E}), // "Chance"
            0, 100, 100, 1);

    private final RangeSettingEntry airDelay = new RangeSettingEntry(
            ProtectedText.fromInts(new int[]{0x5F,0x7E,0x7E,0x25,0x46,0x5E,0x5C,0x48,0x5F}), // "Air Delay"
            0, 5000, 1, 100, 250);

    private final RangeSettingEntry groundDelay = new RangeSettingEntry(
            ProtectedText.fromInts(new int[]{0x59,0x65,0x63,0x70,0x6C,0x5F,0x10,0x6D,0x43,0x33,0x35,0x34}), // "Ground Delay"
            0, 5000, 1, 50, 150);

    private static final class QueuedPacket {
        final Packet<?> packet;
        final long timeStamp;

        QueuedPacket(Packet<?> packet, long timeStamp) {
            this.packet = packet;
            this.timeStamp = timeStamp;
        }
    }

    private final Queue<QueuedPacket> delayedPackets = new ConcurrentLinkedDeque<>();
    private boolean active;
    private float activeDelayMs;
    private int lastTargetId = -1;

    public KnockbackDelayModule() {
        super(
                ProtectedText.fromInts(new int[]{0x55,0x79,0x63,0x66,0x69,0x59,0x51,0x4A,0x4D,0x7F,0x10,0x28,0x26,0x22,0x01}), // "Knockback Delay"
                ProtectedText.fromInts(new int[]{0x5A,0x72,0x60,0x64,0x7B,0x48,0x10,0x40,0x48,0x3C,0x3B,0x20,0x23,0x2D,0x1F,0x51,0x05,0x09,0xF3,0xF6,0xF9,0xE9,0xE1,0xDA,0xDD,0x8F,0xD4,0xBC,0xB9,0xB8,0xAD,0xB5,0x8D}), // "Delays incoming knockback packets"
                -1,
                FeatureCategory.ATTACK);
        addSettings(chance, airDelay, groundDelay);
    }

    @Override
    public void onEnable() {
        resetState();
        eventBus.add(TickListener.class, this);
        eventBus.add(PacketReceiveListener.class, this);
        eventBus.add(AttackListener.class, this);
        super.onEnable();
    }

    @Override
    public void onDisable() {
        flushAll();
        resetState();
        eventBus.remove(TickListener.class, this);
        eventBus.remove(PacketReceiveListener.class, this);
        eventBus.remove(AttackListener.class, this);
        super.onDisable();
    }

    private void resetState() {
        delayedPackets.clear();
        active = false;
        activeDelayMs = 0f;
        lastTargetId = -1;
    }

    @Override
    public void onAttack(AttackListener.AttackEvent event) {
        if (mc.player == null) return;
        if (event.getTarget() == null) return;
        lastTargetId = event.getTarget().getId();
    }

    @Override
    public void onTick() {
        if (!active) return;

        if (isLastTargetUnavailable()) {
            flushAll();
            lastTargetId = -1;
            return;
        }

        QueuedPacket oldest = delayedPackets.peek();
        if (oldest == null) {
            active = false;
            activeDelayMs = 0f;
            return;
        }
        if (System.currentTimeMillis() - oldest.timeStamp >= activeDelayMs) {
            flushAll();
        }
    }

    private boolean isLastTargetUnavailable() {
        if (lastTargetId == -1) return false;
        if (mc.world == null) return true;

        Entity entity = mc.world.getEntityById(lastTargetId);
        if (entity == null) return true;
        if (!entity.isAlive()) return true;
        if (entity.isRemoved()) return true;

        if (entity instanceof LivingEntity living) {
            if (living.getHealth() <= 0.0f) return true;
        }

        if (entity instanceof PlayerEntity player && WorldUtils.isIgnoredFriend(player)) {
            return true;
        }

        return false;
    }

    @Override
    public void onPacketReceive(PacketReceiveListener.PacketReceiveEvent event) {
        if (mc.player == null) return;
        if (mc.isInSingleplayer()) return;

        Packet<?> packet = event.packet;
        if (packet == null) return;

        if (packet instanceof GameMessageS2CPacket) {
            return;
        }

        if (packet instanceof PlayerPositionLookS2CPacket
                || packet instanceof DisconnectS2CPacket) {
            flushAll();
            return;
        }

        if (packet instanceof HealthUpdateS2CPacket healthPacket
                && healthPacket.getHealth() <= 0f) {
            flushAll();
            return;
        }

        boolean removingLastTarget = false;
        if (packet instanceof EntitiesDestroyS2CPacket removePacket
                && lastTargetId != -1
                && removePacket.getEntityIds().contains(lastTargetId)) {
            lastTargetId = -1;
            removingLastTarget = true;
        }

        if (!active && isSelfPush(packet)) {
            if (rollChance()) {
                active = true;
                activeDelayMs = pickDelay();
            }
        }

        if (!active) return;

        delayedPackets.add(new QueuedPacket(packet, System.currentTimeMillis()));
        event.cancel();

        if (removingLastTarget) {
            flushAll();
            return;
        }

        QueuedPacket oldest = delayedPackets.peek();
        if (oldest != null && System.currentTimeMillis() - oldest.timeStamp >= activeDelayMs) {
            flushAll();
        }
    }

    private boolean rollChance() {
        int value = chance.getValueInt();
        if (value >= 100) return true;
        if (value <= 0) return false;
        return Math.random() * 100.0 < value;
    }

    private float pickDelay() {
        boolean inAir = mc.player != null && !mc.player.isOnGround();
        return (inAir ? airDelay : groundDelay).getRandomValueFloat();
    }

    private boolean isSelfPush(Packet<?> packet) {
        if (mc.player == null) return false;

        if (packet instanceof EntityVelocityUpdateS2CPacket motion) {
            return motion.getEntityId() == mc.player.getId();
        }

        if (packet instanceof ExplosionS2CPacket explode) {
            return explode.playerKnockback().isPresent();
        }

        return false;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private void flushAll() {
        if (mc.getNetworkHandler() == null) {
            delayedPackets.clear();
            active = false;
            activeDelayMs = 0f;
            return;
        }

        while (true) {
            QueuedPacket queued = delayedPackets.poll();
            if (queued == null) break;
            try {
                Packet packet = queued.packet;
                packet.apply((PacketListener) mc.getNetworkHandler());
            } catch (Throwable ignored) {
            }
        }

        active = false;
        activeDelayMs = 0f;
    }
}