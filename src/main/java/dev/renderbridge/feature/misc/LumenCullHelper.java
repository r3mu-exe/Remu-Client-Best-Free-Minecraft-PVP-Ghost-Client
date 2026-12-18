package dev.renderbridge.feature.misc;

import dev.renderbridge.feature.Feature;
import dev.renderbridge.feature.FeatureCategory;
import dev.renderbridge.feature.attack.quell.event.EventBus;
import dev.renderbridge.feature.attack.quell.event.Subscribe;
import dev.renderbridge.feature.attack.quell.event.input.HandleInputEvent;
import dev.renderbridge.feature.attack.quell.event.interaction.AttackAttemptEvent;
import dev.renderbridge.feature.attack.quell.utils.items.InventoryItems;
import dev.renderbridge.util.ProtectedText;
import net.minecraft.entity.Entity;
import net.minecraft.entity.decoration.EndCrystalEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;

/** Echo Crystal Optimizer: tracks an accepted attack and culls after its input phase. */
public final class LumenCullHelper extends Feature {
    private EndCrystalEntity trackedCrystal;

    public LumenCullHelper() {
        super(ProtectedText.fromInts(new int[]{0x5D,0x65,0x75,0x76,0x76,0x5A,0x5C,0x09,0x69,0x2F,0x20,0x24,0x27,0x2A,0x02,0x14,0x1C}),
                ProtectedText.fromInts(new int[]{0x4C,0x72,0x61,0x6A,0x74,0x5E,0x43,0x09,0x52,0x37,0x31,0x6D,0x29,0x31,0x01,0x02,0x1A,0x06,0xF0,0xB5,0xEB,0xE4,0xF5,0x99,0xD7,0xDB,0xD0,0xBC,0xB9,0xB8,0xE8,0xAE,0x90,0xD7,0x95,0x8A,0x97,0x69,0x30,0x66,0x71,0x51,0x14,0x4E,0x46,0x4A,0x3D,0x3F,0x3A}),
                -1, FeatureCategory.WORLD);
    }

    @Override
    public void onEnable() {
        EventBus.subscribe(this);
        super.onEnable();
    }

    @Override
    public void onDisable() {
        trackedCrystal = null;
        EventBus.unsubscribe(this);
        super.onDisable();
    }

    @Subscribe
    private void onAttackAttempt(AttackAttemptEvent event) {
        if (mc == null || mc.player == null || mc.world == null || mc.crosshairTarget == null
                || mc.crosshairTarget.getType() != HitResult.Type.ENTITY) return;
        if (!(mc.crosshairTarget instanceof EntityHitResult hit)
                || !(hit.getEntity() instanceof EndCrystalEntity crystal)) return;
        StatusEffectInstance weakness = mc.player.getStatusEffect(StatusEffects.WEAKNESS);
        StatusEffectInstance strength = mc.player.getStatusEffect(StatusEffects.STRENGTH);
        boolean canBreakCrystal = weakness == null
                || strength != null && strength.getAmplifier() > weakness.getAmplifier()
                || InventoryItems.holdsPickaxe() || InventoryItems.holdsSword();
        if (canBreakCrystal) trackedCrystal = crystal;
    }

    @Subscribe
    private void onInputHandled(HandleInputEvent.Post event) {
        if (trackedCrystal == null) return;
        if (!trackedCrystal.isRemoved()) {
            trackedCrystal.setRemoved(Entity.RemovalReason.KILLED);
            trackedCrystal.onRemoved();
        }
        trackedCrystal = null;
    }
}
