package dev.renderbridge.feature.attack;

import dev.renderbridge.config.BooleanSettingEntry;
import dev.renderbridge.config.NumberSettingEntry;
import dev.renderbridge.event.events.PlayerTickListener;
import dev.renderbridge.feature.Feature;
import dev.renderbridge.feature.FeatureCategory;
import dev.renderbridge.util.ProtectedText;
import net.minecraft.network.packet.s2c.play.EntityVelocityUpdateS2CPacket;
import net.minecraft.network.packet.s2c.play.ExplosionS2CPacket;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Random;

/**
 * Velocity — port of the Argon client's VelocityModule.
 * Every tick (while enabled) the horizontal velocity is multiplied by
 * (Horizontal Multiplier / 10), with a per-tick Chance of applying and an
 * optional jump when on ground to further shed horizontal speed.
 * Only When Hurt (default on) keeps it from touching normal movement.
 */
public final class DriftCompensator extends Feature implements PlayerTickListener {

	private final NumberSettingEntry horizontalMultiplier = new NumberSettingEntry(
			ProtectedText.fromInts(new int[]{0x56,0x78,0x7E,0x6C,0x78,0x54,0x5E,0x5D,0x47,0x33,0x74,0x00,0x3F,0x2F,0x0C,0x18,0x1E,0x0B,0xF5,0xF0,0xE0}), 0.0, 10.0, 0.0, 0.1);

	private final NumberSettingEntry chance = new NumberSettingEntry(
			ProtectedText.fromInts(new int[]{0x5D,0x7F,0x6D,0x6B,0x61,0x5E}), 0.0, 100.0, 100.0, 1.0);

	private final BooleanSettingEntry jumpOnGround = new BooleanSettingEntry(
			ProtectedText.fromInts(new int[]{0x54,0x62,0x61,0x75,0x22,0x74,0x5E,0x09,0x61,0x2D,0x3B,0x38,0x24,0x27}), false);

	private final BooleanSettingEntry onlyWhenHurt = new BooleanSettingEntry(
			ProtectedText.fromInts(new int[]{0x51,0x79,0x60,0x7C,0x22,0x6C,0x58,0x4C,0x48,0x7F,0x1C,0x38,0x38,0x37}), true)
			.setDescription(ProtectedText.fromInts(new int[]{0x51,0x79,0x60,0x7C,0x22,0x56,0x5F,0x4D,0x4F,0x39,0x2D,0x6D,0x3C,0x26,0x14,0x1E,0x0D,0x0E,0xE8,0xEC,0xB2,0xFC,0xE8,0xDC,0xD8,0x8F,0xD6,0xB8,0xB9,0xB6,0xA6,0xB5,0x92,0x8E,0xCC,0x8D,0x97,0x69,0x64}));

	private final Random random = new Random();

	public DriftCompensator() {
		super(ProtectedText.fromInts(new int[]{0x48,0x72,0x60,0x6A,0x61,0x52,0x44,0x50}),
				ProtectedText.fromInts(new int[]{0x4C,0x72,0x68,0x70,0x61,0x5E,0x43,0x09,0x4E,0x30,0x26,0x24,0x30,0x2C,0x16,0x05,0x0F,0x0B,0xBC,0xFE,0xFC,0xE4,0xE3,0xD2,0xD4,0xCE,0xC7,0xB6,0xFA,0xA4,0xA1,0xB5,0x96,0xD7,0x8D,0xC5,0x81,0x73,0x71,0x67,0x65,0x5A,0x18,0x0D,0x40,0x56,0x35,0x21,0x3D,0x67,0x0B,0x1D,0x17,0x05,0x40,0xF6,0xF8,0xAF,0xE3,0xCF,0xD5,0xC6,0xC6,0xC5}),
				-1, FeatureCategory.ATTACK);
		chance.setDescription("Set the percentage of eligible hits that trigger the effect.");
		jumpOnGround.setDescription("Add a jump while grounded when the effect triggers.");
		addSettings(horizontalMultiplier, chance, jumpOnGround, onlyWhenHurt);
	}

	@Override
	public void onEnable() {
		eventBus.add(PlayerTickListener.class, this);
	}

	@Override
	public void onDisable() {
		eventBus.remove(PlayerTickListener.class, this);
	}

	@Override
	public void onPlayerTick() {
		if (mc == null || mc.player == null || mc.world == null) return;
		if (onlyWhenHurt.getValue() && mc.player.hurtTime <= 0) return;
		if (random.nextFloat() * 100.0F > chance.getValueFloat()) return;

		double multiplier = horizontalMultiplier.getValue() / 10.0;
		mc.player.setVelocity(
				mc.player.getVelocity().x * multiplier,
				mc.player.getVelocity().y,
				mc.player.getVelocity().z * multiplier
		);
		if (jumpOnGround.getValue() && mc.player.isOnGround()) {
			mc.player.jump();
		}
	}

	/**
	 * Kept as no-ops: the loader-jar velocity mixin still calls these through the
	 * CompatFacade reflection bridge. Packets pass through untouched — this module
	 * works per-tick on the player's velocity instead of rewriting packets.
	 */
	public void applyPacket(EntityVelocityUpdateS2CPacket packet, CallbackInfo ci) {
	}

	public void applyBoom(ExplosionS2CPacket packet, CallbackInfo ci) {
	}
}
