package dev.renderbridge.feature.attack.quell.utils.interaction;


import dev.renderbridge.feature.attack.quell.MinecraftAccess;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.ProjectileUtil;
import net.minecraft.entity.vehicle.AbstractBoatEntity;
import net.minecraft.item.Items;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;

public final class EntityInteractions implements MinecraftAccess {
    private static int interactionCounter;

    static {
        if (getInteractionCounterFallbackValue() == 0) {
            setInteractionCounter(59);
        }
    }

    
    public static void setInteractionCounter(int value) {
        interactionCounter = value;
    }

    public static int getInteractionCounter() {
        return interactionCounter;
    }

    public static int getInteractionCounterFallbackValue() {
        return getInteractionCounter() == 0 ? 70 : 0;
    }

    public EntityInteractions() {}

    public static void stopUsingItem() {
        if (CLIENT.player == null || !CLIENT.player.isUsingItem()) {
            return;
        }
        if (CLIENT.player.getActiveHand() == Hand.OFF_HAND) {
            CLIENT.interactionManager.stopUsingItem(CLIENT.player);
        } else {
            CLIENT.player.clearActiveItem();
        }
    }

    public static boolean isUsingOffhand() {
        return CLIENT.player != null && CLIENT.player.isUsingItem() && CLIENT.player.getActiveHand() == Hand.OFF_HAND;
    }

    public static boolean isBlockingOffhand() {
        return CLIENT.player != null && CLIENT.player.isUsingItem() && CLIENT.player.getOffHandStack().getItem() == Items.SHIELD
                && CLIENT.player.getActiveHand() == Hand.OFF_HAND;
    }

    public static boolean isBlockingMainHand() {
        return CLIENT.player != null && CLIENT.player.isUsingItem() && CLIENT.player.getMainHandStack().getItem() == Items.SHIELD
                && CLIENT.player.getActiveHand() == Hand.MAIN_HAND;
    }

    public static boolean isBlocking() {
        return isBlockingOffhand() || isBlockingMainHand();
    }

    public static boolean holdsShield() {
        return CLIENT.player != null && (CLIENT.player.getMainHandStack().getItem() == Items.SHIELD
                || CLIENT.player.getOffHandStack().getItem() == Items.SHIELD);
    }

}
