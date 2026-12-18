package dev.renderbridge.mixin;

import dev.renderbridge.compat.CompatFacade;
import dev.renderbridge.compat.CradleHold;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.entity.ItemEntityRenderer;
import net.minecraft.client.render.entity.state.ItemEntityRenderState;
import net.minecraft.client.render.entity.state.ItemStackEntityRenderState;
import net.minecraft.client.render.state.CameraRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.ItemEntity;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Item Physics' half of the item renderer, ported from the source's
 * {@code MixinItemEntityRenderer}.
 *
 * <h2>Why the source's origin redirect is gone (2026-10-11)</h2>
 *
 * <p>The port used to carry the source's <b>second</b> redirect as well: a {@code @Redirect} on the
 * {@code translate(x, y, z)} the vanilla renderer performs on the item's own origin, which put a
 * resting item on the block face instead of the game's hovering one. It worked - and it black-screened
 * every customer who ran the client inside Lunar Client, on the launch itself.
 *
 * <p>Lunar's own item-renderer mixin, {@code lunar$onInitialTranslate$v1_21_9} from
 * {@code mixins.modern_lunar_combined.json}, redirects <b>that same instruction</b>. A redirect
 * consumes the instruction it claims, so whichever mixin applies second finds nothing to claim and
 * Mixin aborts the whole class transform:
 *
 * <pre>
 * Caused by: org.spongepowered.asm.mixin.injection.throwables.InjectionError:
 *     Critical injection failure: Redirector lunar$onInitialTranslate$v1_21_9(...)
 * Caused by: com.moonsworth.lunar.ichor.util.FatalIchorError:
 *     [Genesis] Failed to transform net.minecraft.class_916   // class_916 = ItemEntityRenderer
 * </pre>
 *
 * <p>That failure surfaces while the game builds its own renderer registry
 * ({@code EntityRendererFactories.<clinit>} loads {@code ItemEntityRenderer} during client start), so
 * the launch dies before anything is drawn and all the user sees is a black window.
 *
 * <p><b>So the origin is not touched any more.</b> The resting height is reached at the call that
 * <i>draws</i> the stack instead - a different instruction, which nobody else claims - and it is
 * arithmetic-equivalent. Vanilla puts the model at {@code y = bob + flatOffset(minY)}, where
 * {@code bob = sin(age / 10 + uniqueOffset) * 0.1 + 0.1} and {@code flatOffset(minY) = -minY + 0.0625}
 * is the very lift the source wants; the handler below translates by {@code -bob} in the same frame,
 * leaving exactly {@code flatOffset(minY)} - the position the old redirect wrote. The correction is
 * applied before the yaw rotation and a rotation about y does not move the y axis, so the two
 * translations still compose the way the redirect did.
 *
 * <p><b>The memory behind the flag is {@link CradleHold}'s.</b> The state extracted this frame is
 * remembered when it <i>is</i> extracted - the renderer's own {@code updateRenderState} - because the
 * redirect below only ever sees the state, never the entity it came from, and the source keys its
 * hold on the entity's id for that reason. An item that is resting <b>or</b> whose module is on is
 * drawn by the source's own layout: the flat position is what the item would settle into, so a held
 * item that is already flat is not snapped upright when the module is switched off.
 *
 * <p>{@code require = 0} on both: the item renderer is a moving target, and a client that cannot find
 * one of these hooks must still start - a mixin that fails to apply is a crash on launch, which is a
 * far worse outcome than an item that draws the vanilla way.
 */
@Mixin(ItemEntityRenderer.class)
public abstract class HollowMixin {

    /** Remembers whether the item behind this frame's state is resting, before it is drawn. */
    @Inject(method = "updateRenderState(Lnet/minecraft/entity/ItemEntity;Lnet/minecraft/client/render/entity/state/ItemEntityRenderState;F)V",
            at = @At("HEAD"), require = 0)
    private void renderbridge$captureGroundState(ItemEntity entity, ItemEntityRenderState state, float tickDelta,
                                         CallbackInfo ci) {
        if (entity == null || state == null) {
            return;
        }
        Vec3d motion = entity.getVelocity();
        CradleHold.captureGroundState(state, entity.getId(), entity.isOnGround(),
                motion.x, motion.y, motion.z);
    }

    /**
     * The stack itself: where it sits, the source's own quarter turn while it is resting, its own
     * tumble while it is in the air, and the vanilla call either way.
     */
    @Redirect(method = "render(Lnet/minecraft/client/render/entity/state/ItemEntityRenderState;Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/command/OrderedRenderCommandQueue;Lnet/minecraft/client/render/state/CameraRenderState;)V",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/render/entity/ItemEntityRenderer;render(Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/command/OrderedRenderCommandQueue;ILnet/minecraft/client/render/entity/state/ItemStackEntityRenderState;Lnet/minecraft/util/math/random/Random;Lnet/minecraft/util/math/Box;)V"),
            require = 0)
    private void renderbridge$tumble(MatrixStack matrices, OrderedRenderCommandQueue queue, int light,
                             ItemStackEntityRenderState stackState, Random random, Box box,
                             ItemEntityRenderState state, MatrixStack enclosingMatrices,
                             OrderedRenderCommandQueue enclosingQueue, CameraRenderState cameraState) {
        if (state != null) {
            boolean resting = CradleHold.isResting(state);
            if (CompatFacade.itemPhysics || resting) {
                // Vanilla's own origin this frame is (0, bob + flatOffset(minY), 0); taking the bob
                // back out here leaves the resting height the source wants. Same arithmetic the
                // removed origin redirect did - see the class doc for why it cannot live there any
                // more: that translate belongs to whichever mixin claims it first.
                float bob = MathHelper.sin(state.age / 10.0F + state.uniqueOffset) * 0.1F + 0.1F;
                matrices.translate(0.0F, -bob, 0.0F);
            }
            if (CompatFacade.itemPhysics) {
                float age = state.age;
                float offset = state.uniqueOffset;
                matrices.multiply(RotationAxis.POSITIVE_Y.rotation(-ItemEntity.getRotation(age, offset)));
                if (resting) {
                    matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(90.0F));
                    matrices.translate(0.0F, CradleHold.stackOffset((float) box.getLengthY()), 0.0F);
                } else {
                    matrices.multiply(RotationAxis.POSITIVE_X
                            .rotationDegrees(CradleHold.tumbleDegrees(age, offset)));
                }
            }
        }
        ItemEntityRenderer.render(matrices, queue, light, stackState, random, box);
    }
}
