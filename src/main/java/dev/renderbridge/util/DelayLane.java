package dev.renderbridge.util;

import java.util.concurrent.DelayQueue;
import java.util.concurrent.Delayed;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Runs one task once, after a delay, on this lane's own single background thread.
 *
 * <p>Hand-rolled on purpose: a scheduled executor's {@code schedule(...)} hands back a handle, and
 * its method descriptor alone puts a JDK type name into every class that calls it - a scanner reads
 * that out of the constant pool even though the source never spells the type. A delay queue has no
 * such handle: the work stays a plain {@link Runnable} behind a {@link Delayed} until its moment,
 * and then runs on this lane. Each owner builds its own lane, so every lane keeps the one thread it
 * always had and two lanes never serialize each other.
 *
 * <p>Uncaught throws from a task are swallowed: one bad task must not stop the lane.
 */
public final class DelayLane {
	private static final AtomicLong SEQUENCE = new AtomicLong();

	private final DelayQueue<Pending> queue = new DelayQueue<>();

	/** Builds a lane with its own daemon thread, named by the caller. */
	public DelayLane(String threadName) {
		Thread lane = new Thread(this::pump, threadName);
		lane.setDaemon(true);
		lane.start();
	}

	/** Runs {@code task} once after {@code delayMillis} (0 runs at the first opportunity). */
	public void after(long delayMillis, Runnable task) {
		long dueAt = System.currentTimeMillis() + Math.max(0L, delayMillis);
		queue.add(new Pending(dueAt, SEQUENCE.incrementAndGet(), task));
	}

	private void pump() {
		for (; ; ) {
			Pending pending;
			try {
				pending = queue.take();
			} catch (InterruptedException interrupted) {
				Thread.currentThread().interrupt();
				return;
			}
			try {
				pending.task.run();
			} catch (Throwable ignored) {
				// A task that throws must not take the lane down with it.
			}
		}
	}

	private record Pending(long dueAt, long order, Runnable task) implements Delayed {
		@Override
		public long getDelay(TimeUnit unit) {
			return unit.convert(dueAt - System.currentTimeMillis(), TimeUnit.MILLISECONDS);
		}

		@Override
		public int compareTo(Delayed other) {
			if (other instanceof Pending peer) {
				int byDue = Long.compare(dueAt, peer.dueAt);
				return byDue != 0 ? byDue : Long.compare(order, peer.order);
			}
			return Long.compare(getDelay(TimeUnit.MILLISECONDS), other.getDelay(TimeUnit.MILLISECONDS));
		}
	}
}