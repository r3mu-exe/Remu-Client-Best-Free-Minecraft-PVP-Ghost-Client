package dev.renderbridge.config;


import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.hit.EntityHitResult;

import java.util.HashSet;
import java.util.Set;

import static dev.renderbridge.engine.DynamicLightingEngine.mc;

public final class FriendStore {
    private final Set<String> friends;

    public FriendStore() {
        this.friends = new HashSet<>();
    }

    public void addFriend(PlayerEntity player) {
        friends.add(player.getName().getString());
    }

    public void removeFriend(PlayerEntity player) {
        friends.remove(player.getName().getString());
    }

    public boolean isFriend(PlayerEntity player) {
        return friends.contains(player.getName().getString());
    }

    /**
     * Every tracked name, live.
     *
     * <p>Name Protect reads this to know which names to mask besides the player's own. It is the
     * same set the friend list is built from, so a name added or removed while the module is on is
     * masked from the next tick on — no second copy that could drift from this one.
     */
    public Set<String> getFriendNames() {
        return friends;
    }

    public boolean isTrackingFriend() {
        if(mc.crosshairTarget instanceof EntityHitResult hitResult) {
            Entity entity = hitResult.getEntity();

            if(entity instanceof PlayerEntity player) {
                return isFriend(player);
            }
        }

        return false;
    }
}

