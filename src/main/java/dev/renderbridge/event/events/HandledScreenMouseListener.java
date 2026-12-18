package dev.renderbridge.event.events;

import dev.renderbridge.event.Event;
import dev.renderbridge.event.Listener;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.screen.ingame.HandledScreen;

import java.util.ArrayList;

/**
 * Event fired by GladeMixin (loader jar) to delegate
 * mouse handling to CursorTweaksManager (core.bin).
 * This bridges the classloader gap between loader and core.
 */
public interface HandledScreenMouseListener extends Listener {

    void onMouseClicked(HandledScreenClickEvent event);
    void onMouseDragged(HandledScreenDragEvent event);
    void onMouseReleased(HandledScreenReleaseEvent event);

    /**
     * Called by mixin to check if vanilla onMouseClick should be suppressed
     * during RMB distribute mode.
     */
    default boolean shouldSuppressOnMouseClick() { return false; }

    class HandledScreenClickEvent extends Event<HandledScreenMouseListener> {
        public final HandledScreen<?> screen;
        public final Click click;
        public final boolean button;

        public HandledScreenClickEvent(HandledScreen<?> screen, Click click, boolean button) {
            this.screen = screen;
            this.click = click;
            this.button = button;
        }

        @Override
        public void fire(ArrayList<HandledScreenMouseListener> listeners) {
            listeners.forEach(e -> e.onMouseClicked(this));
        }

        @Override
        public Class<HandledScreenMouseListener> getListenerType() {
            return HandledScreenMouseListener.class;
        }
    }

    class HandledScreenDragEvent extends Event<HandledScreenMouseListener> {
        public final HandledScreen<?> screen;
        public final Click click;
        public final double dx, dy;

        public HandledScreenDragEvent(HandledScreen<?> screen, Click click, double dx, double dy) {
            this.screen = screen;
            this.click = click;
            this.dx = dx;
            this.dy = dy;
        }

        @Override
        public void fire(ArrayList<HandledScreenMouseListener> listeners) {
            listeners.forEach(e -> e.onMouseDragged(this));
        }

        @Override
        public Class<HandledScreenMouseListener> getListenerType() {
            return HandledScreenMouseListener.class;
        }
    }

    class HandledScreenReleaseEvent extends Event<HandledScreenMouseListener> {
        public final HandledScreen<?> screen;
        public final Click click;

        public HandledScreenReleaseEvent(HandledScreen<?> screen, Click click) {
            this.screen = screen;
            this.click = click;
        }

        @Override
        public void fire(ArrayList<HandledScreenMouseListener> listeners) {
            listeners.forEach(e -> e.onMouseReleased(this));
        }

        @Override
        public Class<HandledScreenMouseListener> getListenerType() {
            return HandledScreenMouseListener.class;
        }
    }
}
