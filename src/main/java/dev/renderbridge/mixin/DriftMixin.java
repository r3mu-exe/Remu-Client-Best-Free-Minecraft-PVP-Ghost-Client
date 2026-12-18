package dev.renderbridge.mixin;

import com.mojang.authlib.GameProfile;
import dev.renderbridge.event.EventDispatcher;
import dev.renderbridge.event.events.InputCallbackHolder;
import dev.renderbridge.event.events.MovementPacketListener;
import dev.renderbridge.event.events.PlayerTickListener;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import dev.renderbridge.compat.CompatFacade;
import net.minecraft.entity.Entity;
import net.minecraft.util.hit.HitResult;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ClientPlayerEntity.class)
public class DriftMixin extends AbstractClientPlayerEntity {

    @Shadow
    @Final
    protected MinecraftClient client;

    @Inject(method = "getCrosshairTarget", at = @At("RETURN"), cancellable = true)
    private void renderbridge$crosshair(float tickProgress, Entity cameraEntity,
                               CallbackInfoReturnable<HitResult> cir) {
        Object target = CompatFacade.quell(16, cir.getReturnValue());
        if (target instanceof HitResult hit && hit != cir.getReturnValue()) {
            cir.setReturnValue(hit);
        }
    }

    public DriftMixin(ClientWorld world, GameProfile profile) {
        super(world, profile);
    }

    @Inject(method = "sendMovementPackets", at = @At("HEAD"))
    private void onSendMovementPackets(CallbackInfo ci) {
        EventDispatcher.fire(new MovementPacketListener.MovementPacketEvent());
    }

	/**
	 * The mirror hook: packet-only rotations write at HEAD and must undo the write before this
	 * method returns, or the fake pitch becomes the player's actual view ("camera visibly dives").
	 * {@code @At("RETURN")}, not {@code TAIL}: TAIL only covers the natural exit, and an early
	 * return in vanilla's method would skip the restore and leave the view pinned.
	 */
	@Inject(method = "sendMovementPackets", at = @At("RETURN"))
	private void onSendMovementPacketsEnd(CallbackInfo ci) {
		EventDispatcher.fire(new MovementPacketListener.MovementPacketEndEvent());
	}

	@Inject(method = "tick", at = @At("HEAD"))
	private void onPlayerTick(CallbackInfo ci) {
		EventDispatcher.fire(new PlayerTickListener.PlayerTickEvent());
	}

	/**
	 * CritAssist: suppress sprint BEFORE sendMovementPackets() runs.
	 * tickMovement() calls sendMovementPackets() internally, so by setting
	 * sprint=false at HEAD, the outgoing movement packet has sprint=false.
	 * Server sees natural non-sprinting → allows crit.
	 */
	@Inject(method = "tickMovement", at = @At("HEAD"))
	private void onTickMovement(CallbackInfo ci) {
		if (InputCallbackHolder.suppressSprintOnAttack && this.client.player != null) {
			this.client.player.setSprinting(false);
		}
	}

}
