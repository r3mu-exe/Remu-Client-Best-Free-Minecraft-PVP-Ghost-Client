package dev.renderbridge.feature.attack.quell.event.interaction;

import dev.renderbridge.feature.attack.quell.event.Event;
import dev.renderbridge.feature.attack.quell.event.EventPhase;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;

/** Echo item-use event contract, including the same player, hand, stack and crosshair snapshot. */
public abstract class ItemUseEvent extends Event {
    private final PlayerEntity player;
    private final Hand hand;
    private final ItemStack stack;
    private final HitResult hit;

    private ItemUseEvent(EventPhase phase, PlayerEntity player, Hand hand, ItemStack stack, HitResult hit) {
        super(phase);
        this.player = player;
        this.hand = hand;
        this.stack = stack;
        this.hit = hit;
    }
    public PlayerEntity getPlayer() { return player; }
    public Hand getHand() { return hand; }
    public ItemStack getStack() { return stack; }
    public HitResult getHit() { return hit; }
    public boolean isBlockHit() { return hit instanceof BlockHitResult; }
    public boolean isEntityHit() { return hit instanceof EntityHitResult; }
    public BlockHitResult getBlockHit() { return hit instanceof BlockHitResult result ? result : null; }
    public EntityHitResult getEntityHit() { return hit instanceof EntityHitResult result ? result : null; }

    public static final class Pre extends ItemUseEvent {
        public Pre(PlayerEntity player, Hand hand, ItemStack stack, HitResult hit) { super(EventPhase.PRE, player, hand, stack, hit); }
    }
    public static final class Post extends ItemUseEvent {
        public Post(PlayerEntity player, Hand hand, ItemStack stack, HitResult hit) { super(EventPhase.POST, player, hand, stack, hit); }
    }
}
