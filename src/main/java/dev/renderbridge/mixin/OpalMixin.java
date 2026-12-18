package dev.renderbridge.mixin;

import dev.renderbridge.event.EventDispatcher;
import dev.renderbridge.event.events.SwingHandListener;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.Hand;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LivingEntity.class)
public abstract class OpalMixin {

    @Inject(method = "swingHand", at = @At("HEAD"))
    private void onSwingHand(Hand hand, CallbackInfo ci) {
        LivingEntity self = (LivingEntity) (Object) this;
        if (self instanceof net.minecraft.entity.player.PlayerEntity player) {
            EventDispatcher.fire(new SwingHandListener.SwingHandEvent(player, hand));
        }
    }
}
