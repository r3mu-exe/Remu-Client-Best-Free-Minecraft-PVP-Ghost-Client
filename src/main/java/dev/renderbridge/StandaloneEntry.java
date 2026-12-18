package dev.renderbridge;

import dev.renderbridge.engine.DynamicLightingEngine;
import net.fabricmc.api.ClientModInitializer;

/**
 * TESTING ONLY - standalone entrypoint. Loads the full client directly without
 * license verification or core download. Never shipped to customers.
 */
public final class StandaloneEntry implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		// Exercise the same constructor-time lifecycle guard as the licensed bootstrap.
			try {
				z0.Bridge.boot(StandaloneEntry.class.getClassLoader());
				System.out.println("[RenderBridge] Standalone bootstrap accepted.");
			} catch (Exception e) {
				System.err.println("[RenderBridge] Standalone init failed: " + e);
				e.printStackTrace();
			}
	}
}
