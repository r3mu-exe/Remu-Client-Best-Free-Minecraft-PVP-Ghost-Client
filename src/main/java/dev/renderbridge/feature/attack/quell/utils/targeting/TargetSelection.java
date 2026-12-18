package dev.renderbridge.feature.attack.quell.utils.targeting;
public final class TargetSelection implements dev.renderbridge.feature.attack.quell.MinecraftAccess {
    public static boolean isValidTarget(net.minecraft.entity.LivingEntity entity){return entity!=null && entity!=CLIENT.player && entity.isAlive() && !entity.isRemoved() && !entity.isDead() && !entity.isSpectator() && CLIENT.player!=null && (!(entity instanceof net.minecraft.entity.player.PlayerEntity player) || !dev.renderbridge.util.WorldUtils.isIgnoredFriend(player));}
    public static net.minecraft.entity.LivingEntity resolveTarget(net.minecraft.entity.LivingEntity suggested){return suggested;}
}
