package dev.renderbridge.feature.attack.quell.event.interaction;
import dev.renderbridge.feature.attack.quell.event.Event;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.Hand;
public class HandInteractEvent extends Event {
    public final PlayerEntity player;
    public final Hand hand;
    protected HandInteractEvent(PlayerEntity player, Hand hand) { this.player = player; this.hand = hand; }
    public static final class Pre extends HandInteractEvent {
        public Pre(PlayerEntity player, Hand hand) { super(player, hand); }
    }
}
