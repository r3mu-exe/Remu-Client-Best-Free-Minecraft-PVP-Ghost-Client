package dev.renderbridge;

import dev.renderbridge.bootstrap.Bootstrapper;
import net.fabricmc.api.ModInitializer;

public final class RenderBridge implements ModInitializer {
	@Override
	public void onInitialize() {
		if (!Bootstrapper.tryLoad()) {
			// The reason is a status word ("jar_tamper", "TLS pin mismatch", "dll download failed"),
			// so a support screenshot names the failing step instead of "check license".
			String reason = Bootstrapper.lastError();
			System.err.println("[RenderBridge] Failed to initialize: "
				+ (reason.isEmpty() ? "check license or server status." : reason));
		}
	}
}
