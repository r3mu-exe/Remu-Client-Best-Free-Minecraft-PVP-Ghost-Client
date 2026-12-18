package dev.renderbridge.feature.world;

import dev.renderbridge.event.events.HudListener;
import dev.renderbridge.event.events.PlayerTickListener;
import dev.renderbridge.feature.Feature;
import dev.renderbridge.feature.FeatureCategory;
import dev.renderbridge.util.ProtectedText;
import dev.renderbridge.util.VeilHush;
import net.minecraft.item.Items;
import net.minecraft.text.Text;

/**
 * Gap Timer - the early-gap-timer port, 1:1.
 *
 * <p>The original is a HUD mod with one row ({@code enabled}, on by default) and no other
 * configuration: while the player is eating a plain golden apple it counts back 1.6 seconds
 * (32 ticks) from the moment the use was first seen, in the middle of the screen twelve
 * pixels under the crosshair, and colours the reading by how much of the window has already
 * gone: green to a third, yellow to two thirds, red after that. The module switch is the
 * original's {@code enabled} row; nothing else is tunable, on purpose.
 *
 * <p>The tick source is the player tick rather than the client tick because the original
 * listened on {@code END_CLIENT_TICK}: {@code isUsingItem()} flips during the client tick's
 * own input handling, and the player tick runs after it, so the timer starts in the same tick
 * the use began instead of one tick late.
 */
public final class QuaffSpanFeature extends Feature implements PlayerTickListener, HudListener {
	private static final long DURATION_NS = 1_600_000_000L;
	private static final float DURATION_SECONDS = 1.6F;
	private static final float NANOS_PER_SECOND = 1.0E9F;

	private static final int COLOR_GREEN = 0xFFB0FF80;
	private static final int COLOR_YELLOW = 0xFFFFEE77;
	private static final int COLOR_RED = 0xFFFF8877;
	private static final int Y_OFFSET = 12;

	private boolean active;
	private long startTimeNs;

	public QuaffSpanFeature() {
		super(
				ProtectedText.fromInts(new int[]{0x59,0x76,0x7C,0x25,0x56,0x52,0x5D,0x4C,0x54}),
				ProtectedText.fromInts(new int[]{0x5A,0x65,0x6D,0x72,0x71,0x1B,0x51,0x09,0x17,0x71,0x62,0x6D,0x39,0x26,0x1B,0x1E,0x00,0x03,0xBC,0xF6,0xFD,0xFE,0xEE,0xCD,0xD2,0xC0,0xD3,0xB3,0xFA,0xB2,0xAA,0xAE,0x88,0x92,0xCC,0x91,0x8A,0x7E,0x30,0x6A,0x74,0x50,0x47,0x5E,0x42,0x42,0x31,0x23,0x6E,0x30,0x14,0x1C,0x1E,0x0E,0x40,0xF8,0xB6,0xE8,0xEB,0xD1,0xDE,0xD6,0xC6,0x81,0xBF,0xA7,0xBC,0xA9,0xA7,0xDB,0x99,0x9A,0xC6,0x7D,0x71,0x64,0x64,0x64,0x18,0x54,0x4F,0x53,0x39,0x3B}),
				-1,
				FeatureCategory.WORLD
		);
	}

	@Override
	public void onEnable() {
		eventBus.add(PlayerTickListener.class, this);
		eventBus.add(HudListener.class, this);
		active = false;
		super.onEnable();
	}

	@Override
	public void onDisable() {
		eventBus.remove(PlayerTickListener.class, this);
		eventBus.remove(HudListener.class, this);
		active = false;
		super.onDisable();
	}

	@Override
	public void onPlayerTick() {
		if (mc == null || mc.player == null) {
			active = false;
			return;
		}

		boolean usingGap = mc.player.isUsingItem() && mc.player.getActiveItem().isOf(Items.GOLDEN_APPLE);
		if (usingGap && !active) {
			active = true;
			startTimeNs = System.nanoTime();
		} else if (!usingGap && active) {
			active = false;
		}
	}

	@Override
	public void onRenderHud(HudListener.HudEvent event) {
		// DrawContext: stays in the game's framebuffer, so it hides locally in both modes.
		if (VeilHush.mutesNativeHud()) return;
		if (!active || !isEnabled() || mc == null || mc.textRenderer == null) {
			return;
		}

		long elapsedNs = System.nanoTime() - startTimeNs;
		float remaining = DURATION_SECONDS - (float) elapsedNs / NANOS_PER_SECOND;
		if (remaining <= 0.0F) {
			active = false;
			return;
		}

		float progress = (float) elapsedNs / (float) DURATION_NS;
		String text = String.format("%.1f s", remaining);
		int width = mc.textRenderer.getWidth(text);
		int x = mc.getWindow().getScaledWidth() / 2 - width / 2;
		int y = mc.getWindow().getScaledHeight() / 2 + Y_OFFSET;

		event.context.drawText(mc.textRenderer, Text.literal(text), x, y, switchColor(progress), true);
	}

	private static int switchColor(float progress) {
		if (progress <= 0.33F) {
			return COLOR_GREEN;
		}
		if (progress <= 0.66F) {
			return COLOR_YELLOW;
		}
		return COLOR_RED;
	}
}
