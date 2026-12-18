package dev.renderbridge.util;

import dev.renderbridge.feature.client.GlowOverlayFeature;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.entity.Entity;

import java.awt.*;

import static dev.renderbridge.engine.DynamicLightingEngine.mc;

public final class Utils {

	public static Color getMainColor(int alpha, int increment) {
		int red = GlowOverlayFeature.red.getValueInt();
		int green = GlowOverlayFeature.green.getValueInt();
		int blue = GlowOverlayFeature.blue.getValueInt();

		if (GlowOverlayFeature.rainbow.getValue()) {
			return ColorUtils.getBreathingRGBColor(increment, alpha);
		} else {
			if (GlowOverlayFeature.breathing.getValue()) {
				return ColorUtils.getMainColor(new Color(red, green, blue, alpha), increment, 20);
			} else {
				return new Color(red, green, blue, alpha);
			}
		}
	}

	public static int getPing(Entity player) {
		if (mc.getNetworkHandler().getConnection() == null) return 0;

		PlayerListEntry playerListEntry = mc.getNetworkHandler().getPlayerListEntry((player.getUuid()));
		if (playerListEntry == null) return 0;
		return playerListEntry.getLatency();
	}
}
