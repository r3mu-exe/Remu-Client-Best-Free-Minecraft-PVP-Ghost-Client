package dev.renderbridge.feature.movement;

import dev.renderbridge.compat.GaitCompat;
import dev.renderbridge.event.events.TickListener;
import dev.renderbridge.feature.Feature;
import dev.renderbridge.feature.FeatureCategory;
import dev.renderbridge.compat.Access;
import dev.renderbridge.util.ProtectedText;

/**
 * No Jump Delay — 1:1 port of DostiMostClient's NoJumpDelay.
 *
 * Every tick the local player's jump cooldown is zeroed (same behaviour as
 * DostiMostClient's module), and the exact same reset is re-applied at the tail of
 * {@code LivingEntity.jump()} through {@link dev.renderbridge.mixin.KelpMixin},
 * so the vanilla cooldown that a jump writes can never survive the tick it was written in.
 */
public final class GlowHoverFeature extends Feature implements TickListener {

    public GlowHoverFeature() {
        super(
            ProtectedText.fromInts(new int[]{0x50,0x78,0x2C,0x4F,0x77,0x56,0x40,0x09,0x62,0x3A,0x38,0x2C,0x33}),
            ProtectedText.fromInts(new int[]{0x52,0x72,0x78,0x76,0x22,0x42,0x5F,0x5C,0x06,0x35,0x21,0x20,0x3A,0x63,0x1E,0x10,0x1D,0x13,0xF9,0xE7,0xBE,0xAB,0xF2,0xDC,0xDB,0xC0,0xD2,0xB4,0xB4,0xB4,0xE8,0xB5,0x96,0x92,0xCC,0x81,0x87,0x77,0x71,0x70}),
            -1,
            FeatureCategory.CONTROL
        );
    }

    @Override
    public void onEnable() {
        eventBus.add(TickListener.class, this);
        GaitCompat.gaitJump = true;
        super.onEnable();
    }

    @Override
    public void onDisable() {
        eventBus.remove(TickListener.class, this);
        GaitCompat.gaitJump = false;
        super.onDisable();
    }

    @Override
    public void onTick() {
        if (mc.player == null || mc.world == null) return;
        Access.jumpingCooldown(mc.player, 0);
    }
}
