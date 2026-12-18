package dev.renderbridge.feature.world;

import net.minecraft.entity.Entity;
import net.minecraft.entity.projectile.ProjectileUtil;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.World;

/**
 * Pearl trajectory simulator — exact port from pearlcatchmacro.
 */
public final class PearlSim {
    private static final double GRAVITY = 0.03;
    private static final double INERTIA = 0.99;
    private static final double WATER_INERTIA = 0.8;
    private static final double ENTITY_CHECK_MARGIN = 1.0;

    private final World world;
    private final Entity source;
    private Vec3d position;
    private Vec3d velocity;
    private boolean leftOwner;
    private boolean hit;

    public PearlSim(World world, Vec3d position, Vec3d velocity, Entity source) {
        this.world = world;
        this.position = position;
        this.velocity = velocity;
        this.source = source;
        this.leftOwner = source == null;
    }

    public void simulateTick() {
        if (this.hit || this.world == null) return;

        boolean inWater = !this.world.getBlockState(BlockPos.ofFloored(this.position)).getFluidState().isEmpty();
        this.velocity = this.velocity.add(0.0, GRAVITY, 0.0);
        this.velocity = this.velocity.multiply(inWater ? WATER_INERTIA : INERTIA);

        Vec3d nextPos = this.position.add(this.velocity);
        this.updateLeftOwner(nextPos);

        BlockHitResult blockHit = this.world.raycast(new RaycastContext(
                this.position, nextPos,
                RaycastContext.ShapeType.OUTLINE,
                RaycastContext.FluidHandling.NONE,
                this.source));

        EntityHitResult entityHit = this.raycastEntity(nextPos);

        if (entityHit != null && (blockHit.getType() == HitResult.Type.MISS
                || this.position.distanceTo(entityHit.getPos()) <= this.position.distanceTo(blockHit.getPos()))) {
            this.position = entityHit.getPos();
            this.hit = true;
            return;
        }

        if (blockHit.getType() != HitResult.Type.MISS) {
            this.position = blockHit.getPos();
            this.hit = true;
            return;
        }

        this.position = nextPos;
    }

    private EntityHitResult raycastEntity(Vec3d nextPos) {
        if (this.source == null) return null;
        Box searchBox = new Box(this.position, nextPos).expand(1.0);
        return ProjectileUtil.raycast(this.source, this.position, nextPos, searchBox,
                this::canHitEntity, this.position.distanceTo(nextPos));
    }

    private boolean canHitEntity(Entity entity) {
        if (!entity.isAlive()) return false;
        return this.source == null || this.leftOwner || !this.source.getBoundingBox().intersects(entity.getBoundingBox());
    }

    private void updateLeftOwner(Vec3d nextPos) {
        if (this.leftOwner || this.source == null) return;
        Box ownerCheckBox = new Box(this.position, nextPos).expand(1.0);
        if (!ownerCheckBox.intersects(this.source.getBoundingBox())) {
            this.leftOwner = true;
        }
    }

    public Vec3d getPosition() {
        return this.position;
    }

    public boolean hasHit() {
        return this.hit;
    }
}
