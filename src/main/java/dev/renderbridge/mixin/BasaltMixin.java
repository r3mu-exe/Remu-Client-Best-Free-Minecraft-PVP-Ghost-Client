package dev.renderbridge.mixin;

import dev.renderbridge.compat.CompatFacade;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.network.ClientPlayerInteractionManager;
import net.minecraft.client.network.SequencedPacketCreator;
import net.minecraft.network.packet.c2s.play.PlayerInteractItemC2SPacket;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Items;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Fast Break's two hooks, in the loader jar because the break meter they touch is private.
 *
 * <p>A one-to-one port of the source's two event handlers: both sit at the HEAD of the call that
 * drives the break ({@code attackBlock} for the press that starts one, {@code
 * updateBlockBreakingProgress} for every tick of it), and both do the same three things the source
 * does — zero the per-tick delay, ask the block for its own breaking delta, and add the extra
 * progress a {@code Multiplier} worth of that delta would have made on top of the meter. Vanilla
 * then finishes the call as it always does and breaks the block when the meter reaches 1.0.
 *
 * <p>With nothing forcing anything ({@link CompatFacade#PACE_NEUTRAL}, or a multiplier of exactly
 * 1.0) the hooks return on the first line: no field is read, no field is written, and the break
 * sequence is the vanilla one down to the byte.
 *
 * <p>The delay is zeroed <b>before</b> the meter is bumped, in that order, exactly as the source
 * does it: {@code updateBlockBreakingProgress} returns early for the whole tick while the delay is
 * positive, so a delay left standing would swallow the progress this hook just added.
 */
@Mixin(ClientPlayerInteractionManager.class)
public class BasaltMixin {
    /** The source's {@code destroyProgress}: the client's own break meter, 0.0-1.0. */
    @Shadow
    private float currentBreakingProgress;

    /** The source's {@code destroyDelay}: ticks the next break call is held off for. */
    @Shadow
    private int blockBreakingCooldown;

    @ModifyArg(method = "interactItem", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/network/ClientPlayerInteractionManager;sendSequencedPacket(Lnet/minecraft/client/world/ClientWorld;Lnet/minecraft/client/network/SequencedPacketCreator;)V"),
        index = 1)
    private SequencedPacketCreator renderbridge$cellPacket(SequencedPacketCreator original) {
        return sequence -> {
            var packet = original.predict(sequence);
            if (packet instanceof PlayerInteractItemC2SPacket interaction) {
                float[] angles = CompatFacade.quellAngles(5, interaction.getYaw(), interaction.getPitch(), 1.0F);
                return new PlayerInteractItemC2SPacket(interaction.getHand(), sequence, angles[0], angles[1]);
            }
            return packet;
        };
    }

    @Inject(method = "interactBlock", at = @At("HEAD"))
    private void renderbridge$beforeCellBlock(ClientPlayerEntity player, Hand hand, BlockHitResult hit,
                                     CallbackInfoReturnable<ActionResult> cir) {
        renderbridge$beforeCellUse(player, hand);
    }

    @Inject(method = "interactBlock", at = @At("RETURN"))
    private void renderbridge$afterCellBlock(ClientPlayerEntity player, Hand hand, BlockHitResult hit,
                                    CallbackInfoReturnable<ActionResult> cir) {
        renderbridge$afterCellUse(player);
    }

    @Inject(method = "interactItem", at = @At("HEAD"), cancellable = true)
    private void renderbridge$beforeCellItem(PlayerEntity player, Hand hand, CallbackInfoReturnable<ActionResult> cir) {
        if (Boolean.TRUE.equals(CompatFacade.quell(18, player, hand))) {
            cir.setReturnValue(ActionResult.PASS);
            return;
        }
        renderbridge$beforeCellUse(player, hand);
    }

    @Inject(method = "interactItem", at = @At("RETURN"))
    private void renderbridge$afterCellItem(PlayerEntity player, Hand hand, CallbackInfoReturnable<ActionResult> cir) {
        renderbridge$afterCellUse(player);
    }

    @Unique
    private static void renderbridge$beforeCellUse(PlayerEntity player, Hand hand) {
        var listener = CompatFacade.beforeCellUse;
        if (listener == null) return;
        var stack = player.getStackInHand(hand);
        if (stack.isOf(Items.WATER_BUCKET) || stack.isOf(Items.LAVA_BUCKET)) {
            listener.accept(player);
        }
    }

    @Unique
    private static void renderbridge$afterCellUse(PlayerEntity player) {
        var listener = CompatFacade.afterCellUse;
        if (listener != null) listener.accept(player);
    }

    @Inject(method = "attackBlock", at = @At("HEAD"))
    private void pace$onAttackBlock(BlockPos pos, Direction direction, CallbackInfoReturnable<Boolean> cir) {
        pace$addProgress(pos);
    }

    @Inject(method = "updateBlockBreakingProgress", at = @At("HEAD"))
    private void pace$onContinueBreaking(BlockPos pos, Direction direction, CallbackInfoReturnable<Boolean> cir) {
        pace$addProgress(pos);
    }

    @Unique
    private void pace$addProgress(BlockPos pos) {
        float pace = CompatFacade.strataTempo;
        if (pace <= 1.0F) {
            return;
        }
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || client.world == null) {
            return;
        }
        BlockState state = client.world.getBlockState(pos);
        if (state.isAir()) {
            return;
        }

        this.blockBreakingCooldown = 0;
        float delta = state.calcBlockBreakingDelta(client.player, client.world, pos);
        this.currentBreakingProgress = CompatFacade.acceleratedProgress(
            this.currentBreakingProgress, delta, pace);
    }
}
