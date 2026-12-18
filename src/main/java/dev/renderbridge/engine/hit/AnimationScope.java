package dev.renderbridge.engine.hit;

import net.minecraft.entity.damage.DamageSource;

public final class AnimationScope extends DamageSource {
	public final DamageSource wrapped;

	public AnimationScope(DamageSource wrapped) {
		super(wrapped.getTypeRegistryEntry());
		this.wrapped = wrapped;
	}
}
