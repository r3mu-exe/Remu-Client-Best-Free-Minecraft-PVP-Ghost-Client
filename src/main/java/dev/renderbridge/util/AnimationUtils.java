package dev.renderbridge.util;

import dev.renderbridge.feature.client.GlowOverlayFeature;

public final class AnimationUtils {
	private double value;
	private final double originalValue;
    private double endValue;

	public AnimationUtils(double value) {
		this.value = value;
		this.originalValue = value;
	}

	public double animate(double delta, double end) {
		this.endValue = end;
		if (GlowOverlayFeature.animationMode.isMode(GlowOverlayFeature.AnimationMode.Normal)) {
			value = MathUtils.goodLerp((float) delta, value, end);
		} else if (GlowOverlayFeature.animationMode.isMode(GlowOverlayFeature.AnimationMode.Positive)) {
			value = MathUtils.smoothStepLerp(delta, value, end);
		} else if (GlowOverlayFeature.animationMode.isMode(GlowOverlayFeature.AnimationMode.Off)) {
			value = end;
		}

		return value;
	}

	public double getValue() {
		return value;
	}

	public double getOriginalValue() {
		return originalValue;
	}

	public double getEndValue() {
		return endValue;
	}

	public double getAnimationProgress() {
		return value / endValue;
	}

	public void reset(double delta) {
		value = MathUtils.smoothStepLerp(delta, value, originalValue);
	}
}



