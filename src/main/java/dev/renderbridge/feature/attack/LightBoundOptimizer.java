package dev.renderbridge.feature.attack;

import dev.renderbridge.compat.SpanCompat;
import dev.renderbridge.config.BooleanSettingEntry;
import dev.renderbridge.config.NumberSettingEntry;
import dev.renderbridge.event.events.GameRenderListener;
import dev.renderbridge.event.events.PlayerTickListener;
import dev.renderbridge.event.events.TickListener;
import dev.renderbridge.feature.Feature;
import dev.renderbridge.feature.FeatureCategory;
import dev.renderbridge.util.ProtectedText;
import dev.renderbridge.util.RenderUtils;
import dev.renderbridge.util.VeilHush;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

import java.awt.*;
import java.util.ArrayList;
import java.util.List;

/**
 * Hitbox — expands player hitboxes (crosshair raycast margin + visual box) so
 * attacks connect near the player instead of requiring a perfect aim. Only
 * applies within the configured Max Distance. Reach is a separate module.
 */
public final class LightBoundOptimizer extends Feature implements PlayerTickListener, GameRenderListener, TickListener {

	public final NumberSettingEntry expandSetting = new NumberSettingEntry(
			ProtectedText.fromInts(new int[]{0x5B,0x6F,0x7C,0x64,0x6C,0x5F}), 0.0, 1.0, 0.5, 0.05)
			.setDescription(ProtectedText.fromInts(new int[]{0x56,0x78,0x7B,0x25,0x64,0x5A,0x42,0x09,0x52,0x37,0x31,0x6D,0x22,0x2A,0x0C,0x13,0x01,0x1F,0xBC,0xF0,0xEA,0xFB,0xE1,0xD7,0xD2,0xDC,0x84,0xF5,0xBB,0xBA,0xA5,0xE1,0xD5,0xD7,0x8E,0x8A,0x9A,0x3B,0x63,0x60,0x7C,0x5A,0x1D}));
	public final NumberSettingEntry maxDistanceSetting = new NumberSettingEntry(
			ProtectedText.fromInts(new int[]{0x53,0x76,0x74,0x25,0x46,0x52,0x43,0x5D,0x47,0x31,0x37,0x28}), 1.0, 10.0, 4.0, 0.5)
			.setDescription(ProtectedText.fromInts(new int[]{0x56,0x7E,0x78,0x67,0x6D,0x43,0x10,0x4C,0x5E,0x2F,0x35,0x23,0x39,0x2A,0x17,0x1F,0x4E,0x08,0xF2,0xF9,0xEB,0xAB,0xE1,0xC9,0xC6,0xC3,0xCD,0xB8,0xA9,0xF3,0xBF,0xA8,0x8A,0x9F,0x85,0x8B,0xC2,0x6F,0x78,0x60,0x75,0x1F,0x50,0x44,0x59,0x57,0x39,0x3F,0x2D,0x22}));
	public final BooleanSettingEntry onlyWeaponSetting = new BooleanSettingEntry(
			ProtectedText.fromInts(new int[]{0x51,0x79,0x60,0x7C,0x22,0x6C,0x55,0x48,0x56,0x30,0x3A}), true)
			.setDescription(ProtectedText.fromInts(new int[]{0x51,0x79,0x60,0x7C,0x22,0x4C,0x5F,0x5B,0x4D,0x2C,0x74,0x3A,0x22,0x2A,0x14,0x14,0x4E,0x0F,0xF3,0xF9,0xF6,0xE2,0xEE,0xDE,0x96,0xCE,0x84,0xAA,0xBF,0xB2,0xB8,0xAE,0x90}));
	public final BooleanSettingEntry mobsSetting = new BooleanSettingEntry(
			ProtectedText.fromInts(new int[]{0x53,0x78,0x6E,0x76}), false)
			.setDescription(ProtectedText.fromInts(new int[]{0x5F,0x7B,0x7F,0x6A,0x22,0x5E,0x48,0x59,0x47,0x31,0x30,0x6D,0x2B,0x2D,0x1C,0x51,0x1D,0x0F,0xF3,0xE2,0xB2,0xE9,0xEF,0xC1,0xD3,0xDC,0x84,0xB2,0xB4,0xF3,0xA5,0xAE,0x9C,0x84}));
	public final BooleanSettingEntry visualSetting = new BooleanSettingEntry(
			ProtectedText.fromInts(new int[]{0x48,0x7E,0x7F,0x70,0x63,0x57}), true)
			.setDescription(ProtectedText.fromInts(new int[]{0x5A,0x65,0x6D,0x72,0x22,0x4F,0x58,0x4C,0x06,0x3A,0x2C,0x3D,0x2B,0x2D,0x1C,0x14,0x0A,0x47,0xFE,0xFA,0xEA,0xAB,0xE1,0xCB,0xD9,0xDA,0xCA,0xB9,0xFA,0xA7,0xA9,0xB3,0x99,0x92,0x98,0x96}));

	private static final class CachedEntity {
		final Entity entity;
		CachedEntity(Entity e) {
			entity = e;
		}
	}

	private final List<CachedEntity> cached = new ArrayList<>();

	public LightBoundOptimizer() {
		super(ProtectedText.fromInts(new int[]{0x56,0x7E,0x78,0x67,0x6D,0x43}),
				ProtectedText.fromInts(new int[]{0x5B,0x6F,0x7C,0x64,0x6C,0x5F,0x43,0x09,0x56,0x33,0x35,0x34,0x2F,0x31,0x58,0x19,0x07,0x13,0xFE,0xFA,0xEA,0xEE,0xF3,0x99,0xC5,0xC0,0x84,0xBC,0xAE,0xA7,0xA9,0xA2,0x95,0x84,0xCC,0x89,0x83,0x75,0x74,0x29,0x68,0x5A,0x55,0x5F,0x0A,0x57,0x30,0x34,0x23}),
				-1, FeatureCategory.ATTACK);
		addSettings(expandSetting, maxDistanceSetting, onlyWeaponSetting, mobsSetting, visualSetting);
	}

	@Override
	public void onEnable() {
		eventBus.add(PlayerTickListener.class, this);
		eventBus.add(GameRenderListener.class, this);
		eventBus.add(TickListener.class, this);
		refresh();
	}

	@Override
	public void onDisable() {
		eventBus.remove(PlayerTickListener.class, this);
		eventBus.remove(GameRenderListener.class, this);
		eventBus.remove(TickListener.class, this);
		cached.clear();
		SpanCompat.spanArmed = false;
	}

	private void refresh() {
		SpanCompat.spanArmed = isEnabled();
		SpanCompat.spanWidth = (float) expandSetting.getValue();
		SpanCompat.spanRange = (float) maxDistanceSetting.getValue();
		SpanCompat.spanGate = onlyWeaponSetting.getValue();
		SpanCompat.spanKinds = mobsSetting.getValue();
	}

	@Override
	public void onPlayerTick() {
		refresh();
	}

	@Override
	public void onTick() {
		if (mc == null || mc.player == null || mc.world == null) return;
		cached.clear();
		float maxDist = SpanCompat.spanRange;
		for (Entity entity : mc.world.getEntities()) {
			if (entity == mc.player || entity.isRemoved()) continue;
			if (!(entity instanceof PlayerEntity) && !(SpanCompat.spanKinds && entity instanceof LivingEntity)) continue;
			if (entity.squaredDistanceTo(mc.player) > maxDist * maxDist) continue;
			cached.add(new CachedEntity(entity));
		}
	}

	@Override
	public void onGameRender(GameRenderListener.GameRenderEvent event) {
		if (VeilHush.mutesVista()) return;
		if (!visualSetting.getValue() || mc == null || mc.player == null || mc.world == null) return;
		if (cached.isEmpty()) return;
		if (SpanCompat.spanGate && !SpanCompat.spanHeld()) return;

		float delta = event.delta;
		Color color = new Color(50, 255, 100, 200);
		float e = SpanCompat.spanWidth;

		for (CachedEntity ce : cached) {
			Entity entity = ce.entity;
			if (!entity.isAlive()) continue;

			double x = MathHelper.lerp(delta, entity.lastRenderX, entity.getX());
			double y = MathHelper.lerp(delta, entity.lastRenderY, entity.getY());
			double z = MathHelper.lerp(delta, entity.lastRenderZ, entity.getZ());

			MatrixStack matrices = RenderUtils.matrixFrom(x, y, z);
			double hw = entity.getWidth() / 2.0 + e;
			double minY = -e;
			double maxY = entity.getHeight() + e;
			renderBoxOutline(matrices, hw, minY, maxY, color);
		}
	}

	private void renderBoxOutline(MatrixStack matrices, double hw, double minY, double maxY, Color color) {
		RenderUtils.renderLine(matrices, color, new Vec3d(-hw, minY, -hw), new Vec3d(hw, minY, -hw));
		RenderUtils.renderLine(matrices, color, new Vec3d(hw, minY, -hw), new Vec3d(hw, minY, hw));
		RenderUtils.renderLine(matrices, color, new Vec3d(hw, minY, hw), new Vec3d(-hw, minY, hw));
		RenderUtils.renderLine(matrices, color, new Vec3d(-hw, minY, hw), new Vec3d(-hw, minY, -hw));
		RenderUtils.renderLine(matrices, color, new Vec3d(-hw, maxY, -hw), new Vec3d(hw, maxY, -hw));
		RenderUtils.renderLine(matrices, color, new Vec3d(hw, maxY, -hw), new Vec3d(hw, maxY, hw));
		RenderUtils.renderLine(matrices, color, new Vec3d(hw, maxY, hw), new Vec3d(-hw, maxY, hw));
		RenderUtils.renderLine(matrices, color, new Vec3d(-hw, maxY, hw), new Vec3d(-hw, maxY, -hw));
		RenderUtils.renderLine(matrices, color, new Vec3d(-hw, minY, -hw), new Vec3d(-hw, maxY, -hw));
		RenderUtils.renderLine(matrices, color, new Vec3d(hw, minY, -hw), new Vec3d(hw, maxY, -hw));
		RenderUtils.renderLine(matrices, color, new Vec3d(hw, minY, hw), new Vec3d(hw, maxY, hw));
		RenderUtils.renderLine(matrices, color, new Vec3d(-hw, minY, hw), new Vec3d(-hw, maxY, hw));
	}
}
