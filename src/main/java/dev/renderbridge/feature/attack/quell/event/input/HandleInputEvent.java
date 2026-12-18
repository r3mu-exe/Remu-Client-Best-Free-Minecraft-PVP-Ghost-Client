package dev.renderbridge.feature.attack.quell.event.input;

import dev.renderbridge.feature.attack.quell.event.Event;
import dev.renderbridge.feature.attack.quell.event.EventPhase;

public class HandleInputEvent extends Event {
    public HandleInputEvent(EventPhase phase) {
        super(phase);
    }

    
    public static class Pre extends HandleInputEvent {
        public Pre() {
            super(EventPhase.PRE);
        }
    }

    
    public static class Post extends HandleInputEvent {
        public Post() {
            super(EventPhase.POST);
        }
    }
}
