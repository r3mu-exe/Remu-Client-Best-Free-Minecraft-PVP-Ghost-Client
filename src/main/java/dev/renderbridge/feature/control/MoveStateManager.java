package dev.renderbridge.feature.control;

import dev.renderbridge.event.events.MovementPacketListener;
import dev.renderbridge.event.events.TickListener;
import dev.renderbridge.compat.GaitCompat;
import dev.renderbridge.feature.FeatureCategory;
import dev.renderbridge.feature.Feature;
import dev.renderbridge.config.BooleanSettingEntry;
import dev.renderbridge.config.LegacySettingOrder;
import dev.renderbridge.config.ModeSettingEntry;
import dev.renderbridge.config.SettingEntry;
import dev.renderbridge.util.ProtectedText;
import java.util.List;
import net.minecraft.block.Blocks;
import net.minecraft.block.SoulSandBlock;
import net.minecraft.block.SweetBerryBushBlock;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

public final class MoveStateManager extends Feature implements TickListener, MovementPacketListener {
	private enum MoveMode { VANILLA }

	private final ModeSettingEntry<MoveMode> retiredMode = new ModeSettingEntry<>(
			ProtectedText.fromInts(new int[]{0x53,0x78,0x68,0x60}),
			MoveMode.VANILLA,
			MoveMode.class);
	private final BooleanSettingEntry itemSlow = new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x57,0x63,0x69,0x68,0x22,0x68,0x5C,0x46,0x51,0x3B,0x3B,0x3A,0x24}), true);
	private final BooleanSettingEntry cobweb = new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x5D,0x78,0x6E,0x72,0x67,0x59}), false);
	private final BooleanSettingEntry soulSand = new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x4D,0x78,0x79,0x69,0x22,0x68,0x51,0x47,0x42}), false);
	private final BooleanSettingEntry berryBush = new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x5C,0x72,0x7E,0x77,0x7B,0x1B,0x72,0x5C,0x55,0x37}), false);

	public MoveStateManager() {
		super(ProtectedText.fromInts(new int[]{0x50,0x78,0x5F,0x69,0x6D,0x4C}),
				ProtectedText.fromInts(new int[]{0x4E,0x65,0x69,0x73,0x67,0x55,0x44,0x5A,0x06,0x2C,0x38,0x22,0x3D,0x27,0x17,0x06,0x00,0x47,0xFA,0xE7,0xFD,0xE6,0xA0,0xD0,0xC2,0xCA,0xC9,0xAE,0xFA,0xB2,0xA6,0xA5,0xDE,0x92,0x82,0x93,0x8B,0x69,0x7F,0x67,0x6B,0x5A,0x5A,0x59,0x4B,0x4F,0x78,0x33,0x22,0x28,0x1F,0x1E,0x01}),
				-1,
				FeatureCategory.CONTROL);
		itemSlow.setDescription("Reduce slowdown while using an item.");
		cobweb.setDescription("Reduce slowdown from cobwebs.");
		soulSand.setDescription("Reduce slowdown from soul sand.");
		berryBush.setDescription("Reduce slowdown from sweet berry bushes.");
		addSettings(itemSlow, cobweb, soulSand, berryBush);
	}

	@Override
	public List<SettingEntry<?>> legacySettingOrder() {
		return LegacySettingOrder.build(
				List.of(retiredMode, itemSlow, cobweb, soulSand, berryBush), getSettings(), List.of());
	}

	@Override
	public void onEnable() {
		updateFlags();
		eventBus.add(TickListener.class, this);
		eventBus.add(MovementPacketListener.class, this);
		super.onEnable();
	}

	@Override
	public void onDisable() {
		eventBus.remove(TickListener.class, this);
		eventBus.remove(MovementPacketListener.class, this);
		clearFlags();
		super.onDisable();
	}

	@Override
	public void onTick() {
		if (mc.player == null || mc.world == null) return;

		updateFlags();

	}

	@Override
	public void onSendMovementPackets() {
		if (mc.player == null || mc.world == null) return;

		correctEnvironmentalMotion();
	}


	private void correctEnvironmentalMotion() {
		Vec3d vel = mc.player.getVelocity();

		if (cobweb.getValue() && isInCobweb()) {
			if (Math.abs(vel.x) > 1.0E-4 || Math.abs(vel.z) > 1.0E-4) {
				mc.player.setVelocity(vel.x / 0.25, vel.y / 0.05, vel.z / 0.25);
				vel = mc.player.getVelocity();
			}
		}

		if (soulSand.getValue() && mc.player.isOnGround() && isOnSoulSand()) {
			if (Math.abs(vel.x) > 1.0E-4 || Math.abs(vel.z) > 1.0E-4) {
				mc.player.setVelocity(vel.x / 0.4, vel.y, vel.z / 0.4);
				vel = mc.player.getVelocity();
			}
		}

		if (berryBush.getValue() && isInSweetBerryBush()) {
			if (Math.abs(vel.x) > 1.0E-4 || Math.abs(vel.z) > 1.0E-4) {
				mc.player.setVelocity(vel.x / 0.5, vel.y, vel.z / 0.5);
			}
		}
	}

	private boolean isInCobweb() {
		if (mc.player == null || mc.world == null) return false;
		BlockPos pos = mc.player.getBlockPos();
		return mc.world.getBlockState(pos).isOf(Blocks.COBWEB)
				|| mc.world.getBlockState(pos.up()).isOf(Blocks.COBWEB);
	}

	private boolean isOnSoulSand() {
		if (mc.player == null || mc.world == null) return false;
		BlockPos pos = mc.player.getBlockPos().down();
		return mc.world.getBlockState(pos).getBlock() instanceof SoulSandBlock;
	}

	private boolean isInSweetBerryBush() {
		if (mc.player == null || mc.world == null) return false;
		BlockPos pos = mc.player.getBlockPos();
		return mc.world.getBlockState(pos).getBlock() instanceof SweetBerryBushBlock;
	}

	private void updateFlags() {
		GaitCompat.gaitDrag = isEnabled() && itemSlow.getValue();
		GaitCompat.gaitWeb = isEnabled() && cobweb.getValue();
		GaitCompat.gaitSand = isEnabled() && soulSand.getValue();
		GaitCompat.gaitBerry = isEnabled() && berryBush.getValue();
	}

	private void clearFlags() {
		GaitCompat.gaitDrag = false;
		GaitCompat.gaitWeb = false;
		GaitCompat.gaitSand = false;
		GaitCompat.gaitBerry = false;
	}
}
