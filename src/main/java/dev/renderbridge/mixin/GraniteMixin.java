package dev.renderbridge.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.renderbridge.compat.CompatFacade;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.item.HeldItemRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Arm;
import net.minecraft.util.Hand;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(HeldItemRenderer.class)
public abstract class GraniteMixin {
    /** How long FastGap's bite travels from the hand to the mouth, in ticks (20 ticks = 1s). */
    private static final float renderbridge$ARRIVAL_TICKS = 1.5F;

    @Unique private boolean renderbridge$customSwing;

    @Inject(method = "renderItem(FLnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/command/OrderedRenderCommandQueue;Lnet/minecraft/client/network/ClientPlayerEntity;I)V", at = @At("HEAD"))
    private void renderbridge$glassPre(float tickProgress, MatrixStack matrices, OrderedRenderCommandQueue queue,
                               ClientPlayerEntity player, int light, CallbackInfo ci) {
        CompatFacade.glassHandPreRender();
    }

    @Inject(method = "renderItem(FLnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/command/OrderedRenderCommandQueue;Lnet/minecraft/client/network/ClientPlayerEntity;I)V", at = @At("TAIL"))
    private void renderbridge$glassPost(float tickProgress, MatrixStack matrices, OrderedRenderCommandQueue queue,
                                ClientPlayerEntity player, int light, CallbackInfo ci) {
        CompatFacade.glassHandPostRender();
    }

    @Inject(method = "renderFirstPersonItem", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/util/math/MatrixStack;push()V", shift = At.Shift.AFTER))
    private void renderbridge$viewModel(AbstractClientPlayerEntity player, float tickDelta, float pitch, Hand hand,
                                float swingProgress, ItemStack stack, float equipProgress, MatrixStack matrices,
                                OrderedRenderCommandQueue queue, int light, CallbackInfo ci) {
        CompatFacade.applyViewModel(matrices, stack, hand);
    }

    @WrapOperation(method = "renderFirstPersonItem", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/item/HeldItemRenderer;applyEquipOffset(Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/util/Arm;F)V"))
    private void renderbridge$swingTransform(HeldItemRenderer instance, MatrixStack matrices, Arm arm, float equipProgress,
                                     Operation<Void> original,
                                     @Local(ordinal = 0, argsOnly = true) AbstractClientPlayerEntity player,
                                     @Local(ordinal = 0, argsOnly = true) Hand hand,
                                     @Local(ordinal = 2, argsOnly = true) float swingProgress) {
        if (player.isUsingItem() && player.getActiveHand() == hand) {
            renderbridge$customSwing = false;
            original.call(instance, matrices, arm, equipProgress);
            return;
        }
        renderbridge$customSwing = CompatFacade.applySwing(matrices, hand, swingProgress);
        if (!renderbridge$customSwing) original.call(instance, matrices, arm, equipProgress);
    }

    /**
     * FastGap: the gapple is at the mouth almost as soon as the bite starts.
     *
     * <p>Vanilla's {@code applyEatOrDrinkTransformation} builds the first-person pose from the
     * bite progress {@code g}:
     * <ol>
     *   <li>the chew bob — once roughly 20% of the bite has elapsed ({@code g < 0.8F}) it nudges
     *       the item up by {@code |cos(f / 4 * PI) * 0.1|}, which oscillates about four times per
     *       bite (the up-down motion while chewing);</li>
     *   <li>the lift — {@code h = 1 - g^27} ramps the translate and the three rotations in as the
     *       bite runs. That ramp *is* the smooth travel up to the mouth;</li>
     *   <li>the mouth pose itself — translate {@code h * 0.6 * side, h * -0.5} and the Y/X/Z
     *       rotations {@code side * h * 90}, {@code h * 10}, {@code side * h * 30}.</li>
     * </ol>
     *
     * <p>Two things are wrong with that ramp for a "fast" eat. {@code g} is slightly above 1 on
     * the first frame of a bite (the use timer has not ticked down yet), so {@code g^27 > 1} and
     * {@code h} starts *negative* — a visible wobble backwards before the lift even begins
     * ({@code h = -1.3} on frame one, i.e. the apple is thrown a hand's width up and sideways) —
     * and reaching the mouth then takes five to eight ticks. Pinning {@code h} to 1 removes both,
     * but it makes the apple cut from the hand to the mouth inside a single frame, which reads as
     * a glitch rather than as eating.
     *
     * <p>So this replays steps 1 and 3 with {@code h} ramped from 0 to 1 over
     * {@link #renderbridge$ARRIVAL_TICKS} ticks, with an ease-out curve. The travel is measured in
     * elapsed ticks plus the frame's own {@code tickProgress}, so it advances smoothly within a
     * tick instead of stepping once per tick, and it is already most of the way to the mouth on
     * the first frame the bite renders. The result is a raise quick enough to read as instant
     * (well under a tenth of a second) that is still continuous — no wobble, no cut, and no
     * frame or two parked down at the hand. The chew and the bite itself still play out exactly
     * as vanilla does, and the use action, its duration, the sound, the particles, the extra
     * hunger and the swing path are all untouched.
     */
    @WrapOperation(method = "renderFirstPersonItem", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/item/HeldItemRenderer;applyEatOrDrinkTransformation(Lnet/minecraft/client/util/math/MatrixStack;FLnet/minecraft/util/Arm;Lnet/minecraft/item/ItemStack;Lnet/minecraft/entity/player/PlayerEntity;)V"))
    private void renderbridge$quaffStill(HeldItemRenderer instance, MatrixStack matrices, float tickProgress, Arm arm,
                                 ItemStack stack, PlayerEntity player, Operation<Void> original) {
        if (!CompatFacade.quaffStill) {
            original.call(instance, matrices, tickProgress, arm, stack, player);
            return;
        }
        // Vanilla's steps 1 and 3, copied 1:1 (same float order), with h ramped fast instead
        // of the vanilla 1 - g^27 (which dips negative first and takes ~5 ticks to arrive).
        float remaining = (float) player.getItemUseTimeLeft() - tickProgress + 1.0F;
        float maxUseTime = (float) stack.getMaxUseTime(player);
        float progress = remaining / maxUseTime;
        if (progress < 0.8F) {
            float bob = MathHelper.abs(MathHelper.cos(remaining / 4.0F * (float) Math.PI) * 0.1F);
            matrices.translate(0.0F, bob, 0.0F);
        }
        // maxUseTime - remaining is -1 on the first frame of a bite (vanilla's +1 above) and
        // gains one tick per tick after that; +1 turns it into "ticks of bite elapsed", and
        // tickProgress is already inside it, so the ramp moves frame by frame.
        float ramp = MathHelper.clamp((maxUseTime - remaining + 1.0F) / renderbridge$ARRIVAL_TICKS, 0.0F, 1.0F);
        float h = 1.0F - (1.0F - ramp) * (1.0F - ramp);
        int side = arm == Arm.RIGHT ? 1 : -1;
        matrices.translate(h * 0.6F * (float) side, h * -0.5F, h * 0.0F);
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees((float) side * h * 90.0F));
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(h * 10.0F));
        matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees((float) side * h * 30.0F));
    }

    @WrapOperation(method = "renderFirstPersonItem", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/item/HeldItemRenderer;swingArm(FLnet/minecraft/client/util/math/MatrixStack;ILnet/minecraft/util/Arm;)V"))
    private void renderbridge$skipVanillaSwing(HeldItemRenderer instance, float swingProgress, MatrixStack matrices,
                                      int armX, Arm arm, Operation<Void> original) {
        if (!renderbridge$customSwing) original.call(instance, swingProgress, matrices, armX, arm);
    }
}
