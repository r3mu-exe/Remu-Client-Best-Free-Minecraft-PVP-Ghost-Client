package dev.renderbridge.util;

import net.minecraft.client.MinecraftClient;

public final class TimerUtils {
	private long lastMS;
	/** Tick the tick-based helpers were last reset on; -1 = never reset. */
	private long lastTick;

	public TimerUtils() {
		this.reset();
	}

	public long getCurrentMS() {
		return System.nanoTime() / 1000000L;
	}

	public boolean hasReached(final double milliseconds) {
		return this.getCurrentMS() - this.lastMS >= milliseconds;
	}

	public void reset() {
		this.lastMS = this.getCurrentMS();
		this.lastTick = currentTick();
	}

	public boolean delay(final float milliSec) {
		return this.getTime() - this.lastMS >= milliSec;
	}

	public long getTime() {
		return System.nanoTime() / 1000000L;
	}

	/**
	 * The tick the client is on, or 0 outside a world. Tick delays are measured against
	 * this instead of the wall clock, so a lag spike or a paused game can never make a
	 * module fire faster than the game itself ticks.
	 */
	public static long currentTick() {
		MinecraftClient client = MinecraftClient.getInstance();
		return client != null && client.player != null ? client.player.age : 0L;
	}

	/** Restarts only the tick clock, leaving the millisecond deadline alone. */
	public void resetTick() {
		this.lastTick = currentTick();
	}

	/**
	 * True once {@code ticks} full client ticks have passed since the last {@link #reset()}
	 * / {@link #resetTick()}.
	 *
	 * <p>A module that has never reset its clock does not fire: the first call arms the
	 * clock and reports {@code false}, and a tick that jumps backwards (world change, a
	 * fresh player) re-arms it instead of reporting a delay that never happened.
	 */
	public boolean hasReachedTicks(final int ticks) {
		if (ticks <= 0) return true;
		long current = currentTick();
		if (this.lastTick < 0L || current < this.lastTick) {
			this.lastTick = current;
			return false;
		}
		return current - this.lastTick >= ticks;
	}

	/** Whole ticks elapsed since the last reset, never negative. */
	public int getElapsedTicks() {
		long current = currentTick();
		return this.lastTick < 0L || current < this.lastTick ? 0 : (int) (current - this.lastTick);
	}
}
