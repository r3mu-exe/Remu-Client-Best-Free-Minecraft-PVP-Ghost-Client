package dev.renderbridge.event.events;

import dev.renderbridge.event.Event;
import dev.renderbridge.event.Listener;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.Hand;

import java.util.ArrayList;

public interface SwingHandListener extends Listener {
    void onSwingHand(SwingHandEvent event);

    class SwingHandEvent extends Event<SwingHandListener> {
        private final PlayerEntity player;
        private final Hand hand;

        public SwingHandEvent(PlayerEntity player, Hand hand) {
            this.player = player;
            this.hand = hand;
        }

        public PlayerEntity getPlayer() {
            return player;
        }

        public Hand getHand() {
            return hand;
        }

        @Override
        public void fire(ArrayList<SwingHandListener> listeners) {
            listeners.forEach(e -> e.onSwingHand(this));
        }

        @Override
        public Class<SwingHandListener> getListenerType() {
            return SwingHandListener.class;
        }
    }
}
