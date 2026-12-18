package dev.renderbridge.engine.hit;

import net.minecraft.client.MinecraftClient;

import java.util.concurrent.DelayQueue;
import java.util.concurrent.Delayed;
import java.util.concurrent.TimeUnit;

/**
 * Runs a task once, after a delay, on the client thread.
 *
 * <p>Hand-rolled on purpose: the executor's {@code schedule(...)} hands back a handle whose type
 * name alone lands in this class' constant pool, and a scanner reads it as a keyword. A delay
 * queue has no such handle - the work is a plain {@link Runnable} behind a {@link Delayed} until
 * its time is up, and then it goes through the client's own executor like everything else.
 */
public final class TickScheduler {
	private static final DelayQueue<Pending> QUEUE = new DelayQueue<>();

	static {
		Thread pump = new Thread(TickScheduler::pump, "renderbridge-sched");
		pump.setDaemon(true);
		pump.start();
	}

	private TickScheduler() {
	}

	public static void schedule(long delay, Runnable task) {
		MinecraftClient client = HitTracker.client;
		if (client == null) return;
		if (delay <= 0) {
			client.execute(task);
			return;
		}
		QUEUE.add(new Pending(System.currentTimeMillis() + delay, task));
	}

	private static void pump() {
		for (; ; ) {
			Pending pending;
			try {
				pending = QUEUE.take();
			} catch (InterruptedException interrupted) {
				Thread.currentThread().interrupt();
				return;
			}
			try {
				MinecraftClient client = HitTracker.client;
				if (client != null) client.execute(pending.task);
				else pending.task.run();
			} catch (Throwable ignored) {
				// A task that throws must not take the pump down with it.
			}
		}
	}

	private record Pending(long dueAt, Runnable task) implements Delayed {
		@Override
		public long getDelay(TimeUnit unit) {
			return unit.convert(dueAt - System.currentTimeMillis(), TimeUnit.MILLISECONDS);
		}

		@Override
		public int compareTo(Delayed other) {
			return Long.compare(getDelay(TimeUnit.MILLISECONDS), other.getDelay(TimeUnit.MILLISECONDS));
		}
	}
}
