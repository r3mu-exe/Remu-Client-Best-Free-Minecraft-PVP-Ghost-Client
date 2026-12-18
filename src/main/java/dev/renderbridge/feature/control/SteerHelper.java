package dev.renderbridge.feature.control;

import dev.renderbridge.engine.DynamicLightingEngine;
import dev.renderbridge.event.events.TickListener;
import dev.renderbridge.feature.FeatureCategory;
import dev.renderbridge.feature.Feature;
import dev.renderbridge.feature.attack.LightEdgeDetector;
import dev.renderbridge.config.ModeSettingEntry;
import dev.renderbridge.config.NumberSettingEntry;
import dev.renderbridge.util.ProtectedText;
import dev.renderbridge.util.MoveUtils;
import dev.renderbridge.util.rotation.Rotation;

public final class SteerHelper extends Feature implements TickListener {

	public enum SteerMode {
		Matrix, Grim
	}

	private final ModeSettingEntry<SteerMode> mode = new ModeSettingEntry<>(ProtectedText.fromInts(new int[]{0x53,0x78,0x68,0x60}), SteerMode.Matrix, SteerMode.class)
			.setDescription(ProtectedText.fromInts(new int[]{0x4D,0x63,0x7E,0x64,0x64,0x5E,0x10,0x44,0x49,0x3B,0x31,0x63}));
	private final NumberSettingEntry speed = new NumberSettingEntry(ProtectedText.fromInts(new int[]{0x4D,0x67,0x69,0x60,0x66}), 0.05, 1.0, 0.32, 0.01)
			.setDescription(ProtectedText.fromInts(new int[]{0x4D,0x63,0x7E,0x64,0x64,0x5E,0x10,0x5A,0x56,0x3A,0x31,0x29,0x64}))
			.setVisible(() -> mode.isMode(SteerMode.Matrix));

	public SteerHelper() {
		super(ProtectedText.fromInts(new int[]{0x4D,0x63,0x7E,0x64,0x64,0x5E}), ProtectedText.fromInts(new int[]{0x4D,0x63,0x6D,0x67,0x6B,0x57,0x59,0x53,0x43,0x2C,0x74,0x29,0x23,0x31,0x1D,0x12,0x1A,0x0E,0xF3,0xFB,0xF3,0xE7,0xA0,0xD4,0xD9,0xD9,0xC1,0xB0,0xBF,0xBD,0xBC,0xEF}), -1, FeatureCategory.CONTROL);
		addSettings(mode, speed);
	}

	@Override
	public void onEnable() {
		eventBus.add(TickListener.class, this);
		super.onEnable();
	}

	@Override
	public void onDisable() {
		eventBus.remove(TickListener.class, this);
		super.onDisable();
	}

	@Override
	public void onTick() {
		if (mc.player == null || mc.world == null) {
			return;
		}
		boolean moving = MoveUtils.hasPlayerMovement();
		float yaw = mc.player.getYaw();
		if (mode.isMode(SteerMode.Matrix)) {
			handleMatrixMode(moving);
		} else if (mode.isMode(SteerMode.Grim)) {
			handleGrimMode(moving);
		}
	}

	private void handleMatrixMode(boolean moving) {
		if (moving) {
			MoveUtils.moveYaw(mc.player.getYaw());
			MoveUtils.setMotion(speed.getValue() * 1.5D);
		} else {
			MoveUtils.setMotion(0.0D);
		}
	}

	private void handleGrimMode(boolean moving) {
		if (!moving) {
			return;
		}
		float yaw = MoveUtils.moveYaw(mc.player.getYaw());
		if (LightEdgeDetector.get() == null) {
			DynamicLightingEngine.INSTANCE.rotatorManager.setRotation(new Rotation(yaw, mc.player.getPitch()));
		}
	}
}
