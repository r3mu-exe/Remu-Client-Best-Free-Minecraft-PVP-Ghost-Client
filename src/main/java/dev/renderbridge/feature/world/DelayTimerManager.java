package dev.renderbridge.feature.world;

import dev.renderbridge.event.events.TickListener;
import dev.renderbridge.engine.hit.HitTracker;
import dev.renderbridge.feature.FeatureCategory;
import dev.renderbridge.feature.Feature;
import dev.renderbridge.util.ProtectedText;

public final class DelayTimerManager extends Feature implements TickListener {
	public DelayTimerManager() {
		super(ProtectedText.fromInts(new int[]{0x50,0x78,0x2C,0x4D,0x6B,0x4F,0x10,0x6D,0x43,0x33,0x35,0x34}),
				ProtectedText.fromInts(new int[]{0x4C,0x72,0x61,0x6A,0x74,0x5E,0x43,0x09,0x52,0x37,0x31,0x6D,0x2E,0x26,0x14,0x10,0x17,0x47,0xFD,0xFB,0xF6,0xAB,0xED,0xD8,0xDD,0xCA,0xD7,0xFD,0xBB,0xBF,0xA4,0xE1,0x87,0x98,0x99,0x97,0xC2,0x73,0x79,0x7D,0x75,0x1F,0x57,0x41,0x43,0x46,0x36,0x25,0x6E,0x34,0x15,0x11,0x17}),
				-1,
				FeatureCategory.WORLD);
	}

	@Override
	public void onEnable() {
		HitTracker.client = mc;
		HitTracker.active = true;
		HitTracker.tickDelay = 0;
		eventBus.add(TickListener.class, this);
		super.onEnable();
	}

	@Override
	public void onDisable() {
		HitTracker.active = false;
		HitTracker.target = null;
		eventBus.remove(TickListener.class, this);
		super.onDisable();
	}

	@Override
	public void onTick() {
		HitTracker.tick();
	}

	@Override
	public boolean isEnabledByDefault() {
		return true;
	}
}
