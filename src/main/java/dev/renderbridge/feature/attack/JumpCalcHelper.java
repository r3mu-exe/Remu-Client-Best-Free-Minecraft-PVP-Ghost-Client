package dev.renderbridge.feature.attack;

import dev.renderbridge.event.events.PacketReceiveListener;
import dev.renderbridge.event.events.TickListener;
import dev.renderbridge.feature.FeatureCategory;
import dev.renderbridge.feature.Feature;
import dev.renderbridge.config.BooleanSettingEntry;
import dev.renderbridge.config.NumberSettingEntry;
import dev.renderbridge.config.LegacySettingOrder;
import dev.renderbridge.config.SettingEntry;
import dev.renderbridge.util.ProtectedText;
import dev.renderbridge.util.MathUtils;
import java.util.List;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.damage.DamageTypes;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.s2c.play.BundleS2CPacket;
import net.minecraft.network.packet.s2c.play.EntityDamageS2CPacket;
import net.minecraft.network.packet.s2c.play.PlaySoundS2CPacket;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.Vec3d;
import org.lwjgl.glfw.GLFW;

public final class JumpCalcHelper extends Feature implements TickListener, PacketReceiveListener {
	public static JumpCalcHelper INSTANCE;
    private final NumberSettingEntry chance = new NumberSettingEntry(ProtectedText.fromInts(new int[]{0x5D,0x7F,0x6D,0x6B,0x61,0x5E}), 0, 100, 100, 0.01);
    private final NumberSettingEntry reactionDelay = new NumberSettingEntry(ProtectedText.fromInts(new int[]{0x4C,0x72,0x6D,0x66,0x76,0x52,0x5F,0x47,0x06,0x1B,0x31,0x21,0x2B,0x3A}), 0, 4, 0, 1);
    private final NumberSettingEntry cooldown = new NumberSettingEntry(ProtectedText.fromInts(new int[]{0x5D,0x78,0x63,0x69,0x66,0x54,0x47,0x47}), 0, 20, 0, 1);
    private final BooleanSettingEntry clickOverride = new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x51,0x44,0x2C,0x46,0x6E,0x52,0x53,0x42,0x06,0x0C,0x3D,0x20}), true)
            .setDescription(ProtectedText.fromInts(new int[]{0x4D,0x7E,0x61,0x70,0x6E,0x5A,0x44,0x4C,0x06,0x3E,0x74,0x3F,0x2F,0x22,0x14,0x51,0x05,0x02,0xE5,0xF7,0xFD,0xEA,0xF2,0xDD,0x96,0xDF,0xD6,0xB8,0xA9,0xA0,0xE8,0xA7,0x91,0x85,0xCC,0x91,0x8A,0x7E,0x30,0x63,0x73,0x52,0x44}));
    private final BooleanSettingEntry whileEating = new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x49,0x7F,0x65,0x69,0x67,0x1B,0x75,0x48,0x52,0x36,0x3A,0x2A}), false)
            .setDescription(ProtectedText.fromInts(new int[]{0x5F,0x7B,0x60,0x6A,0x75,0x1B,0x5A,0x5C,0x4B,0x2F,0x74,0x3F,0x2F,0x30,0x1D,0x05,0x4E,0x10,0xF4,0xFC,0xFE,0xEE,0xA0,0xDC,0xD7,0xDB,0xCD,0xB3,0xBD,0xF3,0xA7,0xB3,0xDE,0x82,0x9F,0x8C,0x8C,0x7C,0x30,0x60,0x72,0x5A,0x59,0x5E}));
    private final BooleanSettingEntry whileAir = new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x49,0x7F,0x65,0x69,0x67,0x1B,0x71,0x40,0x54}), false)
            .setDescription(ProtectedText.fromInts(new int[]{0x5F,0x7B,0x60,0x6A,0x75,0x1B,0x5A,0x5C,0x4B,0x2F,0x74,0x3F,0x2F,0x30,0x1D,0x05,0x4E,0x10,0xF4,0xFC,0xFE,0xEE,0xA0,0xD0,0xD8,0x8F,0xD0,0xB5,0xBF,0xF3,0xA9,0xA8,0x8C}));

    private final BooleanSettingEntry sprintOnly = new BooleanSettingEntry(
            ProtectedText.fromInts(new int[]{0x4D,0x67,0x7E,0x6C,0x6C,0x4F,0x10,0x61,0x4F,0x2B,0x27,0x6D,0x05,0x2D,0x14,0x08}), false)
            .setDescription(ProtectedText.fromInts(new int[]{0x4C,0x72,0x7F,0x60,0x76,0x1B,0x5F,0x47,0x4A,0x26,0x74,0x22,0x24,0x63,0x19,0x51,0x0D,0x08,0xF2,0xF3,0xFB,0xF9,0xED,0xDC,0xD2,0x8F,0xC0,0xB4,0xA8,0xB6,0xAB,0xB5,0xDE,0x84,0x9C,0x97,0x8B,0x75,0x64,0x29,0x6E,0x56,0x40,0x0D,0x4C,0x51,0x37,0x3C,0x6E,0x26,0x12,0x1A,0x06,0x03,0x05,0xEB,0xB6,0xFF,0xE8,0xDC,0xC3,0xD6,0xDA,0x8F}));

    private static final int CUE_LIFETIME_TICKS = 2;
    private static final double CUE_DISTANCE_SQUARED = 1.0;
    private volatile boolean trackingImpact;
    private ClientWorld observedWorld;
    private ClientPlayerEntity observedPlayer;
    private int tick;
    private ImpactCue impactCue;
    private Hit incomingHit = Hit.NONE;

    private enum Hit { NONE, OTHER, SPRINT }

    private record ImpactCue(Vec3d position, int tick) {
        double distanceTo(PlayerEntity player) {
            return Math.min(position.squaredDistanceTo(player.getEntityPos()),
                    position.squaredDistanceTo(player.getTrackedPosition().getPos()));
        }
    }

    private int lastHurtTime;
    private int pendingDelay = -1;
    private int cooldownTicks;
    private int releaseJumpTicks = -1;
    private Vec3d lastMotion;

    public JumpCalcHelper() {
        super(ProtectedText.fromInts(new int[]{0x54,0x62,0x61,0x75,0x22,0x69,0x55,0x5A,0x43,0x2B}),
                ProtectedText.fromInts(new int[]{0x2F,0x27,0x3C,0x20,0x22,0x5A,0x53,0x4A,0x53,0x2D,0x35,0x39,0x2F,0x63,0x12,0x04,0x03,0x17,0xBC,0xE7,0xF7,0xF8,0xE5,0xCD,0x96,0x82,0x84,0xBE,0xBB,0xA7,0xAB,0xA9,0x9B,0x84,0xCC,0x80,0x94,0x7E,0x62,0x70,0x26,0x57,0x5D,0x59}),
                -1,
                FeatureCategory.ATTACK);
        INSTANCE = this;
        addSettings(whileEating, whileAir, sprintOnly, chance, reactionDelay, cooldown);
    }

    @Override
    public List<SettingEntry<?>> legacySettingOrder() {
        return LegacySettingOrder.build(
                List.of(chance, reactionDelay, cooldown, clickOverride, whileEating, whileAir),
                getSettings(), List.of(sprintOnly));
    }

    @Override
    public void onEnable() {
        resetState();
        trackingImpact = sprintOnly.getValue();
        eventBus.add(TickListener.class, this);
        eventBus.add(PacketReceiveListener.class, this);
        super.onEnable();
    }

    @Override
    public void onDisable() {
        trackingImpact = false;
        eventBus.remove(PacketReceiveListener.class, this);
        eventBus.remove(TickListener.class, this);
        releaseSyntheticJump();
        resetState();
        super.onDisable();
    }

    @Override
    public void onTick() {
        updateContext();
        if (mc.player == null || mc.world == null) return;
        tick++;
        boolean filtered = sprintOnly.getValue();
        if (trackingImpact != filtered) {
            clearImpact();
            cancelPending();
            trackingImpact = filtered;
        }
        Hit hit = incomingHit;
        incomingHit = Hit.NONE;
        tickSyntheticJump();
        if (cooldownTicks > 0) cooldownTicks--;

        if (mc.currentScreen != null || (!whileEating.getValue() && mc.player.isUsingItem())) {
            clearImpact();
            cancelPending();
            lastHurtTime = mc.player.hurtTime;
            return;
        }

        if (filtered) {
            if (hit == Hit.SPRINT) scheduleReset();
            else if (hit == Hit.OTHER) cancelPending();
        } else if (isFreshHit() || isMotionHit()) {
            scheduleReset();
        }

        tickPendingReset();
        lastHurtTime = mc.player.hurtTime;
        lastMotion = mc.player.getVelocity();
    }

    @Override
    public void onPacketReceive(PacketReceiveEvent event) {
        if (!trackingImpact || event.isCancelled()) return;
        if (event.packet instanceof BundleS2CPacket bundle) {
            for (Packet<?> packet : bundle.getPackets()) enqueueImpact(packet);
        } else {
            enqueueImpact(event.packet);
        }
    }

    private void enqueueImpact(Packet<?> packet) {
        if (packet instanceof PlaySoundS2CPacket sound && sound.getCategory() == SoundCategory.PLAYERS) {
            var id = sound.getSound().value().id();
            boolean sprint = id.equals(SoundEvents.ENTITY_PLAYER_ATTACK_KNOCKBACK.id());
            if (sprint || id.equals(SoundEvents.ENTITY_PLAYER_ATTACK_NODAMAGE.id())
                    || id.equals(SoundEvents.ENTITY_PLAYER_ATTACK_CRIT.id())
                    || id.equals(SoundEvents.ENTITY_PLAYER_ATTACK_SWEEP.id())) {
                mc.execute(() -> recordCue(sound, sprint));
            }
        } else if (packet instanceof EntityDamageS2CPacket damage) {
            mc.execute(() -> recordDamage(damage));
        }
    }

    private void recordCue(PlaySoundS2CPacket sound, boolean sprint) {
        if (!trackingImpact) return;
        updateContext();
        if (mc.player == null || mc.world == null) return;
        var position = new Vec3d(sound.getX(), sound.getY(), sound.getZ());
        if (sprint) {
            impactCue = new ImpactCue(position, tick);
        } else if (impactCue != null && impactCue.position().squaredDistanceTo(position) <= CUE_DISTANCE_SQUARED) {
            impactCue = null;
        }
    }

    private void recordDamage(EntityDamageS2CPacket damage) {
        if (!trackingImpact) return;
        updateContext();
        if (mc.player == null || mc.world == null) return;
        boolean local = damage.entityId() == mc.player.getId();
        if (local) incomingHit = Hit.OTHER;

        // The sound precedes damage in vanilla. Damage supplies the victim and direct attacker.
        ImpactCue cue = impactCue;
        if (cue == null || tick - cue.tick() > CUE_LIFETIME_TICKS
                || damage.sourceCauseId() != damage.sourceDirectId()
                || !damage.sourceType().matchesKey(DamageTypes.PLAYER_ATTACK)
                || !(mc.world.getEntityById(damage.sourceCauseId()) instanceof PlayerEntity attacker)
                || !matchesAttacker(cue, attacker)) return;

        // A sprint attack against somebody else spends this sound too.
        impactCue = null;
        if (local && attacker != mc.player) incomingHit = Hit.SPRINT;
    }

    private boolean matchesAttacker(ImpactCue cue, PlayerEntity attacker) {
        double distance = cue.distanceTo(attacker);
        if (distance > CUE_DISTANCE_SQUARED) return false;
        // Position-based sound packets carry no entity ID. Reject ambiguous matches.
        for (var player : mc.world.getPlayers()) {
            if (player != attacker && cue.distanceTo(player) <= distance) return false;
        }
        return true;
    }

    private void updateContext() {
        if (observedWorld == mc.world && observedPlayer == mc.player) return;
        if (releaseJumpTicks >= 0) releaseSyntheticJump();
        resetState();
        observedWorld = mc.world;
        observedPlayer = mc.player;
    }

    private void clearImpact() {
        impactCue = null;
        incomingHit = Hit.NONE;
    }

    private boolean isFreshHit() {
        return mc.player.hurtTime > 0 && (lastHurtTime == 0 || mc.player.hurtTime > lastHurtTime);
    }

    private boolean isMotionHit() {
        if (lastMotion == null) return false;
        Vec3d vel = mc.player.getVelocity();
        double dx = Math.abs(vel.x - lastMotion.x);
        double dz = Math.abs(vel.z - lastMotion.z);
        return (dx > 0.3 || dz > 0.3) && mc.player.isOnGround();
    }

    private void scheduleReset() {
        cancelPending();
        if (!whileAir.getValue() && !mc.player.isOnGround()) return;
        if (MathUtils.randomInt(1, 101) > chance.getValue()) return;
        pendingDelay = reactionDelay.getValueInt();
    }

    private void tickPendingReset() {
        if (pendingDelay < 0) return;
        if (cooldownTicks > 0) return;
        if (pendingDelay > 0) {
            pendingDelay--;
            return;
        }
        if (!whileAir.getValue() && !mc.player.isOnGround()) {
            cancelPending();
            return;
        }
        cancelJump();
    }

    private void cancelJump() {
        mc.options.jumpKey.setPressed(true);
        releaseJumpTicks = 1;
        cooldownTicks = Math.max(cooldown.getValueInt(), 1);
        cancelPending();
    }

    private void tickSyntheticJump() {
        if (releaseJumpTicks < 0) return;
        if (releaseJumpTicks-- > 0) return;
        releaseSyntheticJump();
    }

    private void releaseSyntheticJump() {
        if (mc.options != null && !physicalSpaceHeld()) {
            mc.options.jumpKey.setPressed(false);
        }
        releaseJumpTicks = -1;
    }

    private boolean physicalSpaceHeld() {
        return mc.getWindow() != null && GLFW.glfwGetKey(mc.getWindow().getHandle(), GLFW.GLFW_KEY_SPACE) == GLFW.GLFW_PRESS;
    }

    private void cancelPending() {
        pendingDelay = -1;
    }

    private void resetState() {
        observedWorld = null;
        observedPlayer = null;
        tick = 0;
        clearImpact();
        lastHurtTime = 0;
        pendingDelay = -1;
        cooldownTicks = 0;
        releaseJumpTicks = -1;
        lastMotion = null;
    }
}
