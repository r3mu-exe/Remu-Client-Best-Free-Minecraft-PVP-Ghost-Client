package dev.renderbridge.feature.attack.quell.modules.impl.combat;

import dev.renderbridge.util.ProtectedText;

import dev.renderbridge.feature.attack.quell.event.Subscribe;
import dev.renderbridge.feature.attack.quell.event.interaction.CrosshairTargetEvent;
import dev.renderbridge.feature.attack.quell.modules.impl.combat.RivePassRay;
import dev.renderbridge.feature.attack.quell.modules.impl.combat.RivePassTarget;
import dev.renderbridge.feature.attack.quell.modules.ModuleCategory;
import dev.renderbridge.feature.attack.quell.modules.Module;
import dev.renderbridge.feature.attack.quell.modules.ModuleInfo;
import dev.renderbridge.feature.attack.quell.settings.BooleanSetting;
import dev.renderbridge.feature.attack.quell.settings.ChoiceSetting;
import dev.renderbridge.feature.attack.quell.settings.RegistryListSetting;
import dev.renderbridge.feature.attack.quell.utils.targeting.TargetSelection;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import net.minecraft.block.Block;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.predicate.entity.EntityPredicates;
import net.minecraft.registry.Registries;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;

public final class RivePassModule extends Module {
    private static final CharSequence HURT_TIME = ProtectedText.fromInts(new int[]{0x56,0x62,0x7e,0x71,0x22,0x6f,0x59,0x44,0x43});
    public static BooleanSetting blocks = new BooleanSetting(ProtectedText.fromInts(new int[]{0x5c,0x7b,0x63,0x66,0x69,0x48}), true);
    public static BooleanSetting interact = new BooleanSetting(ProtectedText.fromInts(new int[]{0x57,0x79,0x78,0x60,0x70,0x5a,0x53,0x5d}), false);
    public static ChoiceSetting sortTargetsBy = new ChoiceSetting(ProtectedText.fromInts(new int[]{0x4d,0x78,0x7e,0x71,0x22,0x6f,0x51,0x5b,0x41,0x3a,0x20,0x3e,0x6a,0x1,0x1}), HURT_TIME, new CharSequence[]{HURT_TIME, ProtectedText.fromInts(new int[]{0x56,0x72,0x6d,0x69,0x76,0x53})});
    public static RegistryListSetting<Block> holdingBlock =
            new RivePassBlocks(ProtectedText.fromInts(new int[]{0x4d,0x72,0x60,0x60,0x61,0x4f,0x10,0x6b,0x4a,0x30,0x37,0x26,0x39}), () -> Registries.BLOCK);

    
    public RivePassModule() {
        super(new ModuleInfo(ProtectedText.fromInts(new int[]{0x4e,0x7e,0x69,0x77,0x61,0x52,0x5e,0x4e}), ProtectedText.fromInts(new int[]{0x56,0x7e,0x78,0x25,0x76,0x53,0x42,0x46,0x53,0x38,0x3c,0x6d,0x2f,0x2d,0xc,0x18,0x1a,0xe,0xf9,0xe6,0xb2,0xea,0xee,0xdd,0x96,0xcd,0xc8,0xb2,0xb9,0xb8,0xbb}), dev.renderbridge.feature.attack.quell.modules.ModuleCategory.COMBAT));
        settings.addAll(java.util.List.of(blocks, interact, sortTargetsBy, holdingBlock));
        finishSettings();
    }

    
    @Override
    public void postInitialize() {
    }

    @Subscribe
    private void onCrosshairTarget(CrosshairTargetEvent event) {
        if (isOutsideWorld()) {
            return;
        }
        if (interact.getValue() && client.options.useKey.isPressed() && interactionHand() != null) {
            BlockHitResult hit = interactionBlockHit();
            if (hit != null && hit.getType() == HitResult.Type.BLOCK) {
                event.target = hit;
            }
            return;
        }
        if (client.player.isUsingItem() || client.options.useKey.isPressed()) {
            return;
        }
        RivePassRay ray = attackRay();
        if (ray == null) {
            return;
        }
        RivePassTarget target = selectTarget(ray, maximumAttackDistanceSquared(ray));
        if (target != null) {
            event.target = target.toHitResult();
        }
    }

    private Hand interactionHand() {
        Item mainItem = client.player.getMainHandStack().getItem();
        Item offhandItem = client.player.getOffHandStack().getItem();
        if (mainItem instanceof BlockItem blockItem && holdingBlock.isEntrySelected(blockItem.getBlock())) {
            return Hand.MAIN_HAND;
        }
        if (offhandItem instanceof BlockItem blockItem && holdingBlock.isEntrySelected(blockItem.getBlock())) {
            return Hand.OFF_HAND;
        }
        return null;
    }

    private RivePassTarget selectTarget(RivePassRay ray, double maximumDistanceSquared) {
        List<RivePassTarget> targets = collectTargets(ray, maximumDistanceSquared);
        return targets.isEmpty() ? null : selectBest(targets);
    }

    private RivePassRay attackRay() {
        if (isOutsideWorld()) {
            return null;
        }
        ClientPlayerEntity player = client.player;
        Vec3d eye = player.getCameraPosVec(1.0F);
        return new RivePassRay(player, eye, eye.add(player.getRotationVec(1.0F).multiply(attackRayLength(player))));
    }

    private double attackRayLength(ClientPlayerEntity player) {
        double attackReach = player.getAttackRange().getEffectiveMaxRange(player);
        return Math.max(attackReach, player.getBlockInteractionRange());
    }

    private double maximumAttackDistanceSquared(RivePassRay ray) {
        ClientPlayerEntity player = ray.player();
        double reach = player.getAttackRange().getEffectiveMaxRange(player);
        double maximum = reach * reach;
        if (blocks.getValue()) {
            return maximum;
        }
        BlockHitResult hit = raycastBlocks(ray);
        if (hit.getType() == HitResult.Type.MISS) {
            return maximum;
        }
        double hitDistance = ray.start().squaredDistanceTo(hit.getPos());
        return hitDistance < maximum ? hitDistance : maximum;
    }

    private BlockHitResult interactionBlockHit() {
        RivePassRay ray = interactionRay();
        return ray == null ? null : raycastBlocks(ray);
    }

    private RivePassRay interactionRay() {
        if (isOutsideWorld()) {
            return null;
        }
        ClientPlayerEntity player = client.player;
        Vec3d eye = player.getCameraPosVec(1.0F);
        Vec3d end = eye.add(player.getRotationVec(1.0F).multiply(player.getBlockInteractionRange()));
        return new RivePassRay(player, eye, end);
    }

    private BlockHitResult raycastBlocks(RivePassRay ray) {
        return client.world.raycast(new RaycastContext(ray.start(), ray.end(), RaycastContext.ShapeType.OUTLINE, RaycastContext.FluidHandling.NONE, ray.player()));
    }

    private List<RivePassTarget> collectTargets(RivePassRay ray, double maximumDistanceSquared) {
        List<RivePassTarget> targets = new ArrayList<>();
        Box search = ray.player().getBoundingBox().stretch(ray.end().subtract(ray.start())).expand(1.0, 1.0, 1.0);
        for (Entity entity : client.world.getOtherEntities(ray.player(), search, EntityPredicates.CAN_HIT)) {
            if (!(entity instanceof LivingEntity living) || !TargetSelection.isValidTarget(living)) {
                continue;
            }
            Box bounds = entity.getBoundingBox().expand(entity.getTargetingMargin());
            Optional<Vec3d> intersection = bounds.raycast(ray.start(), ray.end());
            if (intersection.isEmpty()) {
                continue;
            }
            Vec3d position = intersection.get();
            if (ray.start().squaredDistanceTo(position) > maximumDistanceSquared) {
                continue;
            }
            if (!ray.player().getAttackRange().isWithinRange(ray.player(), position)) {
                continue;
            }
            targets.add(new RivePassTarget(living, position));
        }
        return targets;
    }

    private RivePassTarget selectBest(List<RivePassTarget> targets) {
        if (targets.size() == 1) {
            return targets.get(0);
        }
        if (sortTargetsBy.isSelected(HURT_TIME)) {
            targets.sort(Comparator.comparingInt(target -> target.entity().hurtTime));
        } else {
            targets.sort(Comparator.comparingDouble(target -> target.entity().getHealth()));
        }
        return targets.get(0);
    }

}
