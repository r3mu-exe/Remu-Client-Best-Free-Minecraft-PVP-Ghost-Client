package dev.renderbridge.engine.hit;

import net.minecraft.entity.damage.DamageSource;

public final class AnimationLock extends DamageSource {
	public final DamageSource wrapped;

	public AnimationLock(DamageSource wrapped) {
		super(wrapped.getTypeRegistryEntry());
		this.wrapped = wrapped;
	}
}
