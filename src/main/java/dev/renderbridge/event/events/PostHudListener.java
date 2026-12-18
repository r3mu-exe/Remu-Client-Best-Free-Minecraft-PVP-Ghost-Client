package dev.renderbridge.event.events;

import dev.renderbridge.event.Event;
import dev.renderbridge.event.Listener;

import java.util.ArrayList;

/**
 * Fired once per frame after the game has finished the frame and blitted it, i.e. from
 * {@code RenderSystem.flipFrame} (see {@code NookMixin}).
 *
 * <p>It is the only point at which a raw-GL overlay can be seen. 1.21 draws everything through
 * deferred render passes: {@code InGameHud.render} and the screens queue their quads into a
 * {@code GuiRenderState}, {@code GuiRenderer.render} flushes them into the game's own framebuffer at
 * the end of {@code GameRenderer.render}, and {@code MinecraftClient.render} then calls
 * {@code Framebuffer.blitToScreen()} - which paints over the window's back buffer. A NanoVG frame
 * opened before that blit (from {@code HudListener}, or from the return of {@code GameRenderer.render},
 * which is where this event used to be fired) is drawn into that back buffer and wiped a few
 * instructions later. The settings screens have always drawn from {@code flipFrame} for the same
 * reason.
 *
 * <p>While a Remu screen is open the event is not fired at all: the interface is drawn from the same
 * hook, and an on-screen list belongs behind its panel rather than over it.
 */
public interface PostHudListener extends Listener {
	void onPostHud(PostHudEvent event);

	class PostHudEvent extends Event<PostHudListener> {
		@Override
		public void fire(ArrayList<PostHudListener> listeners) {
			// No overlay-family gate here on purpose: this interface ships in the LOADER jar (see
			// loaderJar's includes), and the hide switches live in the core - a loader -> core
			// call is a NoClassDefFoundError. Each core listener gates its own draw instead.
			listeners.forEach(e -> e.onPostHud(this));
		}

		@Override
		public Class<PostHudListener> getListenerType() {
			return PostHudListener.class;
		}
	}
}
