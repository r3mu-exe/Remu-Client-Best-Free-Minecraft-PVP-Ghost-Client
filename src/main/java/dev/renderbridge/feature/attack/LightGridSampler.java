package dev.renderbridge.feature.attack;

import dev.renderbridge.event.events.GameRenderListener;
import dev.renderbridge.event.events.HudListener;
import dev.renderbridge.event.events.MouseMoveListener;
import dev.renderbridge.feature.FeatureCategory;
import dev.renderbridge.feature.Feature;
import dev.renderbridge.config.BooleanSettingEntry;
import dev.renderbridge.config.ModeSettingEntry;
import dev.renderbridge.config.NumberSettingEntry;
import dev.renderbridge.util.ProtectedText;
import dev.renderbridge.util.NativeMouse;
import dev.renderbridge.util.RenderUtils;
import dev.renderbridge.util.VeilHush;
import dev.renderbridge.util.WorldUtils;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.RaycastContext;
import org.lwjgl.glfw.GLFW;

import java.util.Comparator;
import java.util.Random;

public final class LightGridSampler extends Feature implements GameRenderListener, MouseMoveListener, HudListener {
	private final ModeSettingEntry<TrackTarget> trackAt = new ModeSettingEntry<>(ProtectedText.fromInts(new int[]{0x5F,0x7E,0x61,0x25,0x63,0x4F}), TrackTarget.HEAD, TrackTarget.class);
	private final NumberSettingEntry scanArc = new NumberSettingEntry(ProtectedText.fromInts(new int[]{0x58,0x58,0x5A}), 0.0, 360.0, 120.0, 1.0);
	private final NumberSettingEntry lateralSpeed = new NumberSettingEntry(ProtectedText.fromInts(new int[]{0x56,0x78,0x7E,0x6C,0x78,0x54,0x5E,0x5D,0x47,0x33,0x74,0x1E,0x3A,0x26,0x1D,0x15}), 0.0, 30.0, 5.0, 0.1);
	private final BooleanSettingEntry verticalBlend = new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x48,0x72,0x7E,0x71,0x6B,0x58,0x51,0x45}), true);
	private final NumberSettingEntry riseSpeed = new NumberSettingEntry(ProtectedText.fromInts(new int[]{0x48,0x72,0x7E,0x71,0x6B,0x58,0x51,0x45,0x06,0x0C,0x24,0x28,0x2F,0x27}), 0.0, 30.0, 5.0, 0.1)
			.setVisible(() -> verticalBlend.getValue());
	private final NumberSettingEntry snapSpeed = new NumberSettingEntry(ProtectedText.fromInts(new int[]{0x4D,0x79,0x6D,0x75,0x22,0x68,0x40,0x4C,0x43,0x3B}), 0.0, 30.0, 12.0, 0.1)
			.setDescription(ProtectedText.fromInts(new int[]{0x5B,0x6F,0x78,0x77,0x63,0x1B,0x43,0x44,0x49,0x30,0x20,0x25,0x6A,0x33,0x0D,0x1D,0x02,0x47,0xEF,0xE5,0xF7,0xEE,0xE4,0x99,0xC4,0xC6,0xC3,0xB5,0xAE,0xF3,0xA9,0xA7,0x8A,0x92,0x9E,0xC5,0x8E,0x7E,0x76,0x7D,0x26,0x5C,0x58,0x44,0x49,0x48,0x78,0x38,0x3D,0x67,0x0C,0x07,0x17,0x18,0x13,0xFC,0xF2}));
	private final NumberSettingEntry sampleRange = new NumberSettingEntry(ProtectedText.fromInts(new int[]{0x5A,0x7E,0x7F,0x71,0x63,0x55,0x53,0x4C}), 1.0, 20.0, 8.0, 0.1);
	private final BooleanSettingEntry verticalOnlyJump = new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x48,0x72,0x7E,0x71,0x6B,0x58,0x51,0x45,0x06,0x10,0x3A,0x21,0x33,0x63,0x32,0x04,0x03,0x17}), false)
			.setVisible(() -> verticalBlend.getValue());
	private final BooleanSettingEntry horizontalBlend = new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x56,0x78,0x7E,0x6C,0x78,0x54,0x5E,0x5D,0x47,0x33}), true);
	private final BooleanSettingEntry seeOnly = new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x4D,0x72,0x69,0x25,0x4D,0x55,0x5C,0x50}), true);
	private final BooleanSettingEntry toolContext = new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x51,0x79,0x60,0x7C,0x22,0x6C,0x55,0x48,0x56,0x30,0x3A}), true);
	private final BooleanSettingEntry lockedOnly = new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x4A,0x76,0x7E,0x62,0x67,0x4F,0x10,0x65,0x49,0x3C,0x3F}), false);
	private final BooleanSettingEntry showFov = new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x4D,0x7F,0x63,0x72,0x22,0x7D,0x7F,0x7F}), false)
			.setDescription(ProtectedText.fromInts(new int[]{0x4D,0x7F,0x63,0x72,0x71,0x1B,0x51,0x09,0x45,0x36,0x26,0x2E,0x26,0x26,0x58,0x1E,0x00,0x47,0xEF,0xF6,0xE0,0xEE,0xE5,0xD7,0x96,0xC6,0xCA,0xB9,0xB3,0xB0,0xA9,0xB5,0x97,0x99,0x8B,0xC5,0x96,0x73,0x75,0x29,0x40,0x70,0x62,0x0D,0x58,0x42,0x36,0x36,0x2B}));
	private final BooleanSettingEntry multipoint = new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x53,0x62,0x60,0x71,0x6B,0x4B,0x5F,0x40,0x48,0x2B}), true);
	private final NumberSettingEntry multipointRange = new NumberSettingEntry(ProtectedText.fromInts(new int[]{0x53,0x62,0x60,0x71,0x6B,0x4B,0x5F,0x40,0x48,0x2B,0x74,0x1F,0x2B,0x2D,0x1F,0x14}), 0.0, 30.0, 3.0, 0.5)
			.setVisible(() -> multipoint.getValue());
	/**
	 * How much of the gap the aim still has left closes on the spot, on top of whatever the speed
	 * rows and the snap boost computed. 0 is exactly the step the module took before this row
	 * existed; 100 lands the crosshair on the target in the same frame - the same row Aim Assist
	 * carries, so the expectation does not change when the module does.
	 */
	private final NumberSettingEntry strength = new NumberSettingEntry(ProtectedText.fromInts(new int[]{0x4D,0x63,0x7E,0x60,0x6C,0x5C,0x44,0x41}), 0.0, 100.0, 0.0, 5.0)
			.setDescription(ProtectedText.fromInts(new int[]{0x56,0x78,0x7B,0x25,0x6A,0x5A,0x42,0x4D,0x06,0x2B,0x3C,0x28,0x6A,0x22,0x11,0x1C,0x4E,0x14,0xE8,0xFC,0xF1,0xE0,0xF3,0x99,0xC2,0xC0,0x84,0xA9,0xB2,0xB6,0xE8,0xB5,0x9F,0x85,0x8B,0x80,0x96,0x35,0x30,0x48,0x72,0x1F,0x05,0x1D,0x1A,0x03,0x2C,0x39,0x2B,0x67,0x1F,0x07,0x1D,0x18,0x13,0xF1,0xF7,0xE6,0xF6,0x9D,0xD6,0xDC,0xCB,0xCA,0xAD,0xF7,0xBF,0xB1,0xB0,0x9A,0x99,0x8E,0x8E,0x6B,0x34,0x62,0x64,0x77,0x57,0x11,0x47,0x53,0x72}));
	private final Random antiRand = new Random();
	private Entity currentTarget;
	private float lastYawDiff;
	private boolean mouseMovedThisTick;
	private boolean wasAttackPressed;
	private long snapStartedAt;
	private long randomRefreshAt;
	private double cachedRandomY;
	private int cachedRandomEntity;

	public LightGridSampler() {
		super(ProtectedText.fromInts(new int[]{0x5D,0x7B,0x65,0x66,0x69,0x1B,0x71,0x40,0x4B,0x1E,0x27,0x3E,0x23,0x30,0x0C}), ProtectedText.fromInts(new int[]{0x5F,0x7E,0x61,0x25,0x63,0x48,0x43,0x40,0x55,0x2B,0x74,0x39,0x22,0x22,0x0C,0x51,0x0F,0x04,0xE8,0xFC,0xE4,0xEA,0xF4,0xDC,0xC5,0x8F,0xD3,0xB5,0xB3,0xBF,0xAD,0xE1,0x92,0x92,0x8A,0x91,0xC2,0x78,0x7C,0x60,0x65,0x54,0x5D,0x43,0x4D,0x03,0x75,0x71,0x3D,0x2A,0x13,0x1A,0x06,0x03,0x0C,0xE0,0xB6,0xFF,0xF1,0xD1,0xD6,0xC0,0x88,0xD8,0xB1,0xA2,0xBE,0xE5,0xA1,0x89,0x9F,0x9A,0x95,0x77,0x75,0x64,0x78,0x23,0x4C,0x5E,0x59,0x46,0x2E,0x31,0x72,0x3F,0x28,0x1C,0x56,0x1B,0x05,0xEF,0xFD,0xF6,0xFC}), -1, FeatureCategory.ATTACK);
		addSettings(trackAt, scanArc, lateralSpeed, riseSpeed, snapSpeed, sampleRange, verticalBlend,
				verticalOnlyJump, horizontalBlend, toolContext, lockedOnly, showFov, multipoint, multipointRange,
				strength);
	}

	@Override
	public void onEnable() {
		eventBus.add(GameRenderListener.class, this);
		eventBus.add(MouseMoveListener.class, this);
		eventBus.add(HudListener.class, this);
		resetState();
		super.onEnable();
	}

	@Override
	public void onDisable() {
		eventBus.remove(GameRenderListener.class, this);
		eventBus.remove(MouseMoveListener.class, this);
		eventBus.remove(HudListener.class, this);
		resetState();
		super.onDisable();
	}

	@Override
	public void onMouseMove(MouseMoveEvent event) {
		mouseMovedThisTick = true;
	}

	@Override
	public void onGameRender(GameRenderEvent event) {
		if (mc.player == null || mc.world == null || mc.currentScreen != null || mc.options == null) {
			resetState();
			return;
		}

		boolean attackPressed = mc.options.attackKey.isPressed()
				|| NativeMouse.isMouseButtonPressed(GLFW.GLFW_MOUSE_BUTTON_LEFT);
		if (!attackPressed) {
			resetState();
			return;
		}
		if (!wasAttackPressed) {
			snapStartedAt = System.currentTimeMillis();
		}
		wasAttackPressed = true;

		if (toolContext.getValue() && !WorldUtils.isWeapon(mc.player.getMainHandStack())) {
			currentTarget = null;
			mouseMovedThisTick = false;
			return;
		}

		if (lockedOnly.getValue()) {
			PlayerEntity locked = LightEdgeDetector.get();
			if (locked != null && isValidTarget(locked)
					&& mc.player.distanceTo(locked) <= sampleRange.getValue()
					&& (currentTarget == locked || isWithinFov(locked))) {
				currentTarget = locked;
			} else {
				// Locked target invalid/out of range/out of FOV, or no lock yet — do not aim
				currentTarget = null;
				lastYawDiff = 0.0F;
				mouseMovedThisTick = false;
				return;
			}
		} else {
			if (currentTarget != null
					&& (!isValidTarget(currentTarget) || mc.player.distanceTo(currentTarget) > sampleRange.getValue())) {
				currentTarget = null;
			}

			if (currentTarget == null) {
				currentTarget = findBestTarget();
			}
		}

		if (currentTarget == null) {
			lastYawDiff = 0.0F;
			mouseMovedThisTick = false;
			return;
		}

		trackAt(currentTarget);
		mouseMovedThisTick = false;
	}

	@Override
	public void onRenderHud(HudEvent event) {
		// DrawContext: stays in the game's framebuffer, so it hides locally in both modes.
		if (VeilHush.mutesNativeHud()) return;
		if (!showFov.getValue() || mc.player == null || mc.world == null) return;

		DrawContext context = event.context;
		int centerX = context.getScaledWindowWidth() / 2;
		int centerY = context.getScaledWindowHeight() / 2;
		int gameFov = Math.max(1, mc.options.getFov().getValue());
		double focal = (context.getScaledWindowHeight() / 2.0) / Math.tan(Math.toRadians(gameFov / 2.0));
		int radius = (int) Math.max(1, Math.tan(Math.toRadians(scanArc.getValueFloat() / 2.0)) * focal);

		boolean targetInFov = findBestTarget() != null;
		int color = targetInFov ? 0xFFFF0000 : 0xFFFFFFFF;
		RenderUtils.renderCircleOutline(context, color, centerX, centerY, radius, 2.0);
	}

	private Entity findBestTarget() {
		return mc.world.getPlayers().stream()
				.filter(this::isValidTarget)
				.filter(this::isWithinFov)
				.filter(entity -> mc.player.distanceTo(entity) <= sampleRange.getValue())
				.min(Comparator.comparingDouble(entity -> mc.player.distanceTo(entity)))
				.orElse(null);
	}

	private boolean isValidTarget(Entity entity) {
		if (entity == null || entity == mc.player || !(entity instanceof PlayerEntity player)) return false;
		if (!player.isAlive() || player.isSpectator()) return false;
		if (WorldUtils.isIgnoredFriend(player)) return false;
		return !seeOnly.getValue() || canSee(player);
	}

	private boolean isWithinFov(Entity entity) {
		Rotation rotation = targetRotation(entity);
		float yawDiff = Math.abs(MathHelper.wrapDegrees(rotation.yaw - mc.player.getYaw()));
		float pitchDiff = Math.abs(rotation.pitch - mc.player.getPitch());
		return yawDiff <= scanArc.getValueFloat() / 2.0F && pitchDiff <= scanArc.getValueFloat() / 2.0F;
	}

	private void trackAt(Entity entity) {
		Rotation rotation = targetRotation(entity);
		float frameFactor = RenderUtils.aimFrameFactor();
		// Strength: the share of the still-open gap that closes on the spot, and the share every
		// dead-zone below gives up so a lock at 100 is not held a degree short of the target.
		// Compounded over the frame's own time, like the speed step: the raw share was per-frame,
		// so the same Strength closed the gap faster at a higher FPS.
		float strengthShare = Math.max(0.0F, Math.min(1.0F, strength.getValueFloat() / 100.0F));
		float appliedStrength = (float) (1.0D - Math.pow(1.0D - strengthShare, frameFactor));
		float multipointDeadzone = multipointRange.getValueFloat() * (1.0F - appliedStrength);
		if (multipoint.getValue() && multipointDeadzone > 0.0F) {
			float yawDiffToCenter = Math.abs(MathHelper.wrapDegrees(rotation.yaw - mc.player.getYaw()));
			if (yawDiffToCenter <= multipointDeadzone) {
				rotation = new Rotation(mc.player.getYaw(), rotation.pitch);
			}
		}
		float yawDelta = MathHelper.wrapDegrees(rotation.yaw - mc.player.getYaw());
		float pitchDelta = rotation.pitch - mc.player.getPitch();
		lastYawDiff = Math.abs(yawDelta);
		float yawSpeed = lateralSpeed.getValueFloat() / 10.0F;
		float pitchSpeed = riseSpeed.getValueFloat() / 10.0F;
		float boost = snapBoost();

		if (Math.abs(yawDelta) <= 1.0F * (1.0F - appliedStrength) && Math.abs(pitchDelta) <= 0.5F * (1.0F - appliedStrength)) return;

		float nextYaw = mc.player.getYaw() + yawDelta * MathHelper.clamp((yawSpeed * 0.1F + boost) * frameFactor, 0.0F, 0.95F);
		float nextPitch = mc.player.getPitch() + pitchDelta * MathHelper.clamp((pitchSpeed * 0.1F + boost * 0.85F) * frameFactor, 0.0F, 0.9F);
		if (appliedStrength > 0.0F) {
			nextYaw = nextYaw + MathHelper.wrapDegrees(rotation.yaw - nextYaw) * appliedStrength;
			nextPitch = nextPitch + (rotation.pitch - nextPitch) * appliedStrength;
		}
		if (horizontalBlend.getValue()) mc.player.setYaw(nextYaw);
		if (verticalBlend.getValue() && (!verticalOnlyJump.getValue() || !mc.player.isOnGround())) {
			mc.player.setPitch(MathHelper.clamp(nextPitch, -90.0F, 90.0F));
		}
	}

	private float snapBoost() {
		if (snapStartedAt <= 0L || snapSpeed.getValue() <= 0.0D) return 0.0F;
		float age = MathHelper.clamp((System.currentTimeMillis() - snapStartedAt) / 180.0F, 0.0F, 1.0F);
		float fade = 1.0F - age * age * (3.0F - 2.0F * age);
		return MathHelper.clamp(snapSpeed.getValueFloat() / 30.0F * 0.72F * fade, 0.0F, 0.72F);
	}

	private Rotation targetRotation(Entity entity) {
		double targetY = switch (trackAt.getMode()) {
			case CHEST -> entity.getY() + entity.getHeight() * 0.55D;
			case LEGS -> entity.getY() + entity.getHeight() * 0.28D;
			case FEET -> entity.getY() + 0.08D;
			case RANDOM -> randomPointY(entity);
			default -> entity.getY() + entity.getHeight() * 0.9D;
		};
		double dx = entity.getX() - mc.player.getX();
		double dy = targetY - mc.player.getEyeY();
		double dz = entity.getZ() - mc.player.getZ();
		double horizontalDistance = Math.sqrt(dx * dx + dz * dz);
		float yaw = (float) (MathHelper.atan2(dz, dx) * 57.29577951308232D) - 90.0F;
		float pitch = (float) (-(MathHelper.atan2(dy, horizontalDistance) * 57.29577951308232D));
		return new Rotation(yaw, pitch);
	}

	private double randomPointY(Entity entity) {
		long now = System.currentTimeMillis();
		if (cachedRandomEntity != entity.getId() || now >= randomRefreshAt) {
			double minY = entity.getY() + 0.08D;
			double maxY = entity.getY() + entity.getHeight() * 0.95D;
			cachedRandomY = minY + Math.random() * (maxY - minY);
			cachedRandomEntity = entity.getId();
			randomRefreshAt = now + 100L;
		}
		return cachedRandomY;
	}

	private boolean canSee(PlayerEntity target) {
		var result = mc.world.raycast(new RaycastContext(
				mc.player.getEyePos(),
				target.getEyePos(),
				RaycastContext.ShapeType.COLLIDER,
				RaycastContext.FluidHandling.NONE,
				mc.player));
		return result.getType() == HitResult.Type.MISS;
	}

	private void resetState() {
		currentTarget = null;
		lastYawDiff = 0.0F;
		mouseMovedThisTick = false;
		wasAttackPressed = false;
		snapStartedAt = 0L;
	}

	public enum TrackTarget {
		HEAD,
		CHEST,
		LEGS,
		FEET,
		RANDOM
	}

	private record Rotation(float yaw, float pitch) {
	}
}
