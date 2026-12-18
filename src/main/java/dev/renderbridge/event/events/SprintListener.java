package dev.renderbridge.event.events;

import dev.renderbridge.event.Event;
import dev.renderbridge.event.Listener;

import java.util.ArrayList;

public interface SprintListener extends Listener {
    /**
     * Called when vanilla checks if sprint key is down.
     * Return false to prevent sprint.
     */
    void onSprintCheck(SprintEvent event);

    class SprintEvent extends Event<SprintListener> {
        private boolean shouldSprint;
        private boolean overridden;

        public SprintEvent(boolean shouldSprint) {
            this.shouldSprint = shouldSprint;
            this.overridden = false;
        }

        public boolean shouldSprint() {
            return shouldSprint;
        }

        public void setShouldSprint(boolean shouldSprint) {
            this.shouldSprint = shouldSprint;
            this.overridden = true;
        }

        public boolean isOverridden() {
            return overridden;
        }

        @Override
        public void fire(ArrayList<SprintListener> listeners) {
            for (SprintListener listener : listeners) {
                listener.onSprintCheck(this);
                if (overridden) break;
            }
        }

        @Override
        public Class<SprintListener> getListenerType() {
            return SprintListener.class;
        }
    }
}
