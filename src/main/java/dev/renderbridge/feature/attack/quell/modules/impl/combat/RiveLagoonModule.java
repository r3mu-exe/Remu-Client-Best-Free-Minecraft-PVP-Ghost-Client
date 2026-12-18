package dev.renderbridge.feature.attack.quell.modules.impl.combat;

import dev.renderbridge.event.events.GameRenderListener;
import dev.renderbridge.feature.attack.quell.event.EventPriority;
import dev.renderbridge.feature.attack.quell.event.Subscribe;
import dev.renderbridge.feature.attack.quell.event.interaction.EntityAttackEvent;
import dev.renderbridge.feature.attack.quell.event.lifecycle.WorldTickContextEvent;
import dev.renderbridge.feature.attack.quell.event.network.PacketReceiveEvent;
import dev.renderbridge.feature.attack.quell.handlers.AttackCooldownTracker;
import dev.renderbridge.feature.attack.quell.modules.Module;
import dev.renderbridge.feature.attack.quell.modules.ModuleCategory;
import dev.renderbridge.feature.attack.quell.modules.ModuleInfo;
import dev.renderbridge.feature.attack.quell.render.bridge.MinecraftRenderState;
import dev.renderbridge.feature.attack.quell.settings.FloatRangeSetting;
import dev.renderbridge.feature.attack.quell.settings.BooleanSetting;
import dev.renderbridge.feature.attack.quell.settings.IntSetting;
import dev.renderbridge.feature.attack.quell.settings.RgbaSetting;
import dev.renderbridge.feature.attack.quell.utils.CooldownTimer;
import dev.renderbridge.feature.attack.quell.utils.network.Packets;
import dev.renderbridge.feature.attack.quell.utils.network.VelocityPackets;
import dev.renderbridge.util.ProtectedText;
import dev.renderbridge.util.RenderUtils;
import java.awt.Color;
import java.util.ArrayDeque;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.s2c.common.DisconnectS2CPacket;
import net.minecraft.network.packet.s2c.play.*;
import dev.renderbridge.util.WorldUtils;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;

public final class RiveLagoonModule extends Module implements GameRenderListener {
    private static final CharSequence NAME = p(0x5c,0x76,0x6f,0x6e,0x76,0x49,0x51,0x4a,0x4d);
    private final FloatRangeSetting holdTime = new FloatRangeSetting(p(0x56,0x78,0x60,0x61,0x22,0x6f,0x59,0x44,0x43),100,100,0,500,5);
    private final IntSetting maximumHurtTime = new IntSetting(p(0x53,0x76,0x74,0x6c,0x6f,0x4e,0x5d,0x9,0x6e,0x2a,0x26,0x39,0x6a,0x17,0x11,0x1c,0xb),10,0,10);
    private final BooleanSetting onlyWeapon = new BooleanSetting(p(0x51,0x79,0x60,0x7C,0x22,0x6C,0x55,0x48,0x56,0x30,0x3A), true);
    private final RgbaSetting fillColor = new RgbaSetting(p(0x58,0x7e,0x60,0x69,0x22,0x78,0x5f,0x45,0x49,0x2d),p(0x58,0x7e,0x60,0x69,0x22,0x7a,0x5c,0x59,0x4e,0x3e),0x28007AFF);
    private final RgbaSetting outlineColor = new RgbaSetting(p(0x51,0x62,0x78,0x69,0x6b,0x55,0x55,0x9,0x65,0x30,0x38,0x22,0x38),p(0x51,0x62,0x78,0x69,0x6b,0x55,0x55,0x9,0x67,0x33,0x24,0x25,0x2b),0xFFFFFFFF);
    private final ArrayDeque<DelayedPacket> delayedPackets = new ArrayDeque<>();
    private final CooldownTimer trackingTimer = new CooldownTimer();
    private LivingEntity trackedTarget;
    private long holdMillis;
    private Vec3d serverTargetPosition, previousRenderPosition, renderPosition;

    public RiveLagoonModule() {
        super(new ModuleInfo(NAME, p(0x5f,0x63,0x78,0x64,0x61,0x50,0x43,0x9,0x52,0x3e,0x26,0x2a,0x2f,0x37,0xb,0x51,0xf,0x13,0xbc,0xe1,0xfa,0xee,0xe9,0xcb,0x96,0xdf,0xd6,0xb8,0xac,0xba,0xa7,0xb4,0x8d,0xd7,0x9c,0x8a,0x91,0x72,0x64,0x60,0x69,0x51,0x47), ModuleCategory.COMBAT));
        maximumHurtTime.row.setDescription(p(0x5f,0x74,0x78,0x6c,0x74,0x5a,0x44,0x4c,0x55,0x7f,0x23,0x25,0x2f,0x2d,0x58,0x5,0x6,0x2,0xbc,0xe1,0xf3,0xf9,0xe7,0xdc,0xc2,0x8f,0xcc,0xbc,0xa9,0xf3,0xa9,0xb5,0xde,0x9a,0x83,0x96,0x96,0x3b,0x64,0x61,0x6f,0x4c,0x14,0x40,0x4b,0x4d,0x21,0x71,0x26,0x32,0xe,0x1,0x52,0x1f,0x9,0xfa,0xfd,0xfc,0xa4,0xcf,0xdf,0xde,0xc9,0xc8,0xb0,0xbe,0xa2,0xa2,0xec));
        onlyWeapon.description(p(0x51,0x79,0x60,0x7C,0x22,0x5A,0x59,0x44,0x06,0x28,0x3C,0x24,0x26,0x26,0x58,0x19,0x01,0x0B,0xF8,0xFC,0xFC,0xEC,0xA0,0xD8,0x96,0xDC,0xD3,0xB2,0xA8,0xB7,0xE4,0xE1,0x9F,0x8F,0x89,0xC9,0xC2,0x74,0x62,0x29,0x6B,0x5E,0x57,0x48,0x04));
        settings.addAll(List.of(onlyWeapon, holdTime, maximumHurtTime, fillColor, outlineColor));
        finishSettings();
    }

    private static CharSequence p(int... value) { return ProtectedText.fromInts(value); }
    @Override public void postInitialize() {}

    @Override
    public CharSequence getHudInfo() {
        int lower = Math.round(holdTime.getLower());
        int upper = Math.round(holdTime.getUpper());
        return lower == upper ? lower + "ms" : lower + "-" + upper + "ms";
    }

    @Override public synchronized void onEnable() {
        resetTracking(false);
        eventBus.add(GameRenderListener.class, this);
        super.onEnable();
    }

    @Override public synchronized void onDisable() {
        resetTracking(true);
        eventBus.remove(GameRenderListener.class, this);
        super.onDisable();
    }

    @Subscribe private synchronized void onWorldContext(WorldTickContextEvent event) { resetTracking(false); }

    @Subscribe private synchronized void onAttack(EntityAttackEvent.Pre event) {
        if (isOutsideWorld() || MinecraftRenderState.isConnectedToLocalServer(client)) return;
        if (!(event.getTarget() instanceof LivingEntity target) || !target.isAlive()) return;
        if (trackedTarget != null) {
            if (trackedTarget == target) return;
            clearTrackedTarget();
        }
        if (onlyWeapon.getValue() && !WorldUtils.isWeapon(client.player.getMainHandStack())) return;
        if (AttackCooldownTracker.remainingAttackCooldown(target) > maximumHurtTime.getValue()) return;
        trackedTarget = target;
        trackingTimer.reset();
        holdMillis = Math.max(0L, Math.round(ThreadLocalRandom.current().nextDouble(holdTime.getLower(), Math.nextUp(holdTime.getUpper()))));
        Vec3d position = target.getTrackedPosition().getPos();
        renderPosition = previousRenderPosition = serverTargetPosition = position;
    }

    @Subscribe(priority = EventPriority.HIGHEST)
    private synchronized void onPacketReceive(PacketReceiveEvent event) {
        if (isOutsideWorld() || MinecraftRenderState.isConnectedToLocalServer(client)) return;
        Packet<?> packet = event.getPacket();
        if (packet == null) return;
        for (Packet<?> child : unpackBundle(packet)) {
            if (endsTracking(child) || (trackedTarget != null && (!isTrackedTargetValid() || removesTrackedTarget(child)))) {
                clearTrackedTarget(); return;
            }
            if (requiresImmediateReplay(child)) { replayThrough(Long.MAX_VALUE); return; }
        }
        if (trackedTarget == null) return;
        for (Packet<?> child : unpackBundle(packet)) updateServerPosition(child);
        if (isServerPositionFarther()) {
            delayedPackets.add(new DelayedPacket(packet, trackingTimer.currentMillis()));
            event.cancel();
        } else if (!delayedPackets.isEmpty()) clearTrackedTarget();
    }

    @Override public synchronized void onGameRender(GameRenderEvent event) {
        if (trackedTarget == null) return;
        if (!isTrackedTargetValid()) { clearTrackedTarget(); return; }
        updateRenderPosition();
        if (!delayedPackets.isEmpty()) replayThrough(trackingTimer.currentMillis() - holdMillis);
        if (delayedPackets.isEmpty()) return;
        Vec3d position = previousRenderPosition.lerp(renderPosition, event.delta);
        Box worldBox = trackedTarget.getBoundingBox().offset(position.subtract(trackedTarget.getEntityPos()));
        Vec3d camera = client.gameRenderer.getCamera().getCameraPos();
        Box box = worldBox.offset(-camera.x, -camera.y, -camera.z);
        var matrices = new net.minecraft.client.util.math.MatrixStack();
        var cam = client.gameRenderer.getCamera();
        matrices.multiply(net.minecraft.util.math.RotationAxis.POSITIVE_X.rotationDegrees(cam.getPitch()));
        matrices.multiply(net.minecraft.util.math.RotationAxis.POSITIVE_Y.rotationDegrees(cam.getYaw() + 180.0F));
        if (fillColor.getAlpha() > 0) RenderUtils.renderFilledBox(matrices,(float)box.minX,(float)box.minY,(float)box.minZ,(float)box.maxX,(float)box.maxY,(float)box.maxZ,new Color(fillColor.getArgb(),true));
        if (outlineColor.getAlpha() > 0) RenderUtils.renderBoxOutline(matrices, box, new Color(outlineColor.getArgb(),true), 1.0F);
    }

    private static Iterable<? extends Packet<?>> unpackBundle(Packet<?> packet) { return packet instanceof BundleS2CPacket bundle ? bundle.getPackets() : List.of(packet); }
    private boolean removesTrackedTarget(Packet<?> packet) { return packet instanceof EntitiesDestroyS2CPacket removed && removed.getEntityIds().contains(trackedTarget.getId()); }
    private boolean isTrackedTargetValid() { return trackedTarget != null && trackedTarget.isAlive() && !trackedTarget.isRemoved() && (!onlyWeapon.getValue() || WorldUtils.isWeapon(client.player.getMainHandStack())); }
    private boolean endsTracking(Packet<?> packet) { return packet instanceof DisconnectS2CPacket || packet instanceof PlayerRespawnS2CPacket || (packet instanceof HealthUpdateS2CPacket health && health.getHealth() <= 0.0F); }
    private boolean requiresImmediateReplay(Packet<?> packet) {
        if (packet instanceof PlayerPositionLookS2CPacket) return true;
        if (client.player == null) return false;
        if (packet instanceof EntityDamageS2CPacket damage && damage.entityId() == client.player.getId()) return true;
        return packet instanceof EntityVelocityUpdateS2CPacket velocity && VelocityPackets.entityId(velocity) == client.player.getId();
    }
    private void updateServerPosition(Packet<?> packet) {
        if (packet instanceof EntityS2CPacket relative && relative.isPositionChanged() && client.world != null) {
            Entity entity = relative.getEntity(client.world);
            if (entity != null && entity.getId() == trackedTarget.getId()) serverTargetPosition = new Vec3d(Packets.applyRelativeDelta(serverTargetPosition.x,relative.getDeltaX()),Packets.applyRelativeDelta(serverTargetPosition.y,relative.getDeltaY()),Packets.applyRelativeDelta(serverTargetPosition.z,relative.getDeltaZ()));
        } else if (packet instanceof EntityPositionSyncS2CPacket position && position.id() == trackedTarget.getId()) serverTargetPosition = position.values().position();
        else if (packet instanceof EntityPositionS2CPacket teleport && teleport.entityId() == trackedTarget.getId()) {
            Vec3d position = teleport.change().position();
            serverTargetPosition = new Vec3d(teleport.relatives().contains(PositionFlag.X)?serverTargetPosition.x+position.x:position.x,teleport.relatives().contains(PositionFlag.Y)?serverTargetPosition.y+position.y:position.y,teleport.relatives().contains(PositionFlag.Z)?serverTargetPosition.z+position.z:position.z);
        }
    }
    private boolean isServerPositionFarther() {
        if (client.player == null) return false;
        Vec3d eye = client.player.getEyePos(), current = trackedTarget.getTrackedPosition().getPos();
        return squaredDistanceToTargetAt(eye, serverTargetPosition) > squaredDistanceToTargetAt(eye, current);
    }
    private double squaredDistanceToTargetAt(Vec3d observer, Vec3d targetPosition) { return trackedTarget.getBoundingBox().offset(targetPosition.subtract(trackedTarget.getEntityPos())).squaredMagnitude(observer); }
    private void updateRenderPosition() { if (renderPosition.squaredDistanceTo(serverTargetPosition)>4096.0) renderPosition=serverTargetPosition; previousRenderPosition=renderPosition; renderPosition=renderPosition.lerp(serverTargetPosition,0.5); }
    private void replayThrough(long cutoffMillis) {
        ClientPlayNetworkHandler handler=client.getNetworkHandler();
        while (true) {
            DelayedPacket delayed=delayedPackets.peek();
            if (delayed==null||delayed.queuedAtMillis()>cutoffMillis) return;
            delayedPackets.poll();
            if (handler!=null) applyIgnoringFailure(handler,delayed.packet());
        }
    }
    @SuppressWarnings({"rawtypes","unchecked"}) private static void applyIgnoringFailure(ClientPlayNetworkHandler handler,Packet<?> packet){try{((Packet)packet).apply(handler);}catch(Throwable ignored){}}
    private synchronized void clearTrackedTarget(){replayThrough(Long.MAX_VALUE);trackedTarget=null;renderPosition=previousRenderPosition=serverTargetPosition=null;}
    private synchronized void resetTracking(boolean flushPending){if(!flushPending)delayedPackets.clear();clearTrackedTarget();}
    private record DelayedPacket(Packet<?> packet,long queuedAtMillis){}
}
