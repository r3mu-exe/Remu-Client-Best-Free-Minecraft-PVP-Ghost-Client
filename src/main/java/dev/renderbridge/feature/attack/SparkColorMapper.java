package dev.renderbridge.feature.attack;

import dev.renderbridge.engine.DynamicLightingEngine;
import dev.renderbridge.event.events.TickListener;
import dev.renderbridge.compat.PaleCompat;
import dev.renderbridge.feature.FeatureCategory;
import dev.renderbridge.feature.Feature;
import dev.renderbridge.config.BooleanSettingEntry;
import dev.renderbridge.config.ModeSettingEntry;
import dev.renderbridge.config.NumberSettingEntry;
import dev.renderbridge.config.RangeSettingEntry;
import dev.renderbridge.config.LegacySettingOrder;
import dev.renderbridge.config.SettingEntry;
import dev.renderbridge.compat.Access;
	import dev.renderbridge.util.ProtectedText;
	import dev.renderbridge.util.NativeMouse;
import dev.renderbridge.util.Utils;
	import dev.renderbridge.util.WorldUtils;
import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.EntityHitResult;	import net.minecraft.util.hit.HitResult;
	import net.minecraft.util.math.BlockPos;
	import net.minecraft.util.math.Box;
	import net.minecraft.util.math.MathHelper;
	import net.minecraft.util.math.Vec3d;
	import net.minecraft.world.RaycastContext;
	import org.lwjgl.glfw.GLFW;

import java.util.List;

public final class SparkColorMapper extends Feature implements TickListener {
	private static final double ENGAGEMENT_RISE = 0.70;
	private static final double ENGAGEMENT_FALL = 0.15;
	private static final double ENGAGEMENT_JITTER = 0.18;
	/* Fake miss - the ported source's own constants. */
	private static final double VEIL_HIT_REACH = 2.95;
	private static final long CLICK_SUPPRESS_MS = 180L;
	private static final long MIN_RELEASE_MS = 50L;
	private int landedTicks;

	/* â”€â”€ Mode â”€â”€ */
	private enum SparkMode { Priority, Moving, Always }
	private final ModeSettingEntry<SparkMode> mode = new ModeSettingEntry<>(
			ProtectedText.fromInts(new int[]{0x53,0x78,0x68,0x60}), SparkMode.Priority, SparkMode.class
	).setDescription(ProtectedText.fromInts(new int[]{0x4E,0x65,0x65,0x6A,0x70,0x52,0x44,0x40,0x5C,0x3A,0x74,0x0E,0x38,0x2A,0x0C,0x02,0x54,0x47,0xFF,0xE7,0xFB,0xFF,0xA0,0xCE,0xDF,0xC1,0xC0,0xB2,0xAD,0xFD,0xE8,0x92,0x8E,0x85,0x85,0x8B,0x96,0x30,0x53,0x7B,0x6F,0x4B,0x47,0x17,0x0A,0x50,0x28,0x23,0x27,0x29,0x08,0x5E,0x11,0x19,0x09,0xED,0xB6,0xF8,0xED,0xD3,0xDE,0xDC,0xDF,0x8F,0xFE,0x96,0xA0,0xB2,0xA3,0x82,0x83,0xD3,0xC6,0x71,0x7B,0x2D,0x78,0x66,0x4B,0x45,0x5C,0x4E,0x3F,0x21,0x3B,0x24,0x2E,0x0A,0x58}));

	/* â”€â”€ Weapon â”€â”€ */
	private final BooleanSettingEntry weapon = new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x51,0x79,0x60,0x7C,0x22,0x6C,0x55,0x48,0x56,0x30,0x3A}), true)
			.setDescription(ProtectedText.fromInts(new int[]{0x51,0x79,0x60,0x7C,0x22,0x5A,0x44,0x5D,0x47,0x3C,0x3F,0x6D,0x3D,0x2A,0x0C,0x19,0x4E,0x14,0xEB,0xFA,0xE0,0xEF,0xA0,0xD6,0xC4,0x8F,0xC5,0xA5,0xBF}));

	/* â”€â”€ Pause â”€â”€ */
	private final BooleanSettingEntry pauseRClick = new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x4E,0x76,0x79,0x76,0x67,0x1B,0x62,0x6A,0x4A,0x36,0x37,0x26}), true)
			.setDescription(ProtectedText.fromInts(new int[]{0x4E,0x76,0x79,0x76,0x67,0x1B,0x47,0x41,0x4F,0x33,0x31,0x6D,0x22,0x2C,0x14,0x15,0x07,0x09,0xFB,0xB5,0xE0,0xE2,0xE7,0xD1,0xC2,0x8F,0xC7,0xB1,0xB3,0xB0,0xA3}));
	private final BooleanSettingEntry pauseLClick = new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x4E,0x76,0x79,0x76,0x67,0x1B,0x7C,0x6A,0x4A,0x36,0x37,0x26}), true)
			.setDescription(ProtectedText.fromInts(new int[]{0x4E,0x76,0x79,0x76,0x67,0x1B,0x47,0x41,0x4F,0x33,0x31,0x6D,0x27,0x22,0x16,0x04,0x0F,0x0B,0xF0,0xEC,0xB2,0xE3,0xEF,0xD5,0xD2,0xC6,0xCA,0xBA,0xFA,0xBF,0xAD,0xA7,0x8A,0xD7,0x8F,0x89,0x8B,0x78,0x7B}));

	/* ── Fake Swing (retired) ── */
	/* The ported fake swing is gone; the three rows stay declared so the positional
	 * config format keeps every later slot where old files stored it (see
	 * legacySettingOrder()). They are never registered, so the GUI does not draw them. */
	private final BooleanSettingEntry veilSwing = new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x58,0x76,0x67,0x60,0x22,0x68,0x47,0x40,0x48,0x38}), false)
			.setDescription(ProtectedText.fromInts(new int[]{0x4C,0x72,0x6D,0x69,0x22,0x5A,0x44,0x5D,0x47,0x3C,0x3F,0x3E,0x6A,0x37,0x10,0x10,0x1A,0x47,0xF4,0xFC,0xE6,0xAB,0xEF,0xCB,0x96,0xC2,0xCD,0xAE,0xA9,0xF3,0xA6,0xA4,0x9F,0x85,0xCC,0x95,0x8E,0x7A,0x69,0x6C,0x74,0x4C}));
	private final NumberSettingEntry veilSwingRange = new NumberSettingEntry(ProtectedText.fromInts(new int[]{0x58,0x76,0x67,0x60,0x22,0x68,0x47,0x40,0x48,0x38,0x74,0x1F,0x2B,0x2D,0x1F,0x14}), 3, 10, 5, 0.5)
			.setDescription(ProtectedText.fromInts(new int[]{0x5A,0x7E,0x7F,0x71,0x63,0x55,0x53,0x4C,0x06,0x2B,0x3C,0x3F,0x2F,0x30,0x10,0x1E,0x02,0x03,0xBC,0xF3,0xFD,0xF9,0xA0,0xDF,0xD7,0xC4,0xC1,0xFD,0xA9,0xA4,0xA1,0xAF,0x99,0x84}))
			.setVisible(() -> veilSwing.getValue());
	private final NumberSettingEntry veilSwingChance = new NumberSettingEntry(ProtectedText.fromInts(new int[]{0x58,0x76,0x67,0x60,0x22,0x68,0x47,0x40,0x48,0x38,0x74,0x0E,0x22,0x22,0x16,0x12,0x0B}), 0, 100, 30, 1)
			.setDescription(ProtectedText.fromInts(new int[]{0x5D,0x7F,0x6D,0x6B,0x61,0x5E,0x10,0x5D,0x49,0x7F,0x32,0x2C,0x21,0x26,0x58,0x02,0x19,0x0E,0xF2,0xF2,0xB2,0xE2,0xEE,0xCA,0xC2,0xCA,0xC5,0xB9,0xFA,0xBC,0xAE,0xE1,0x96,0x9E,0x98,0x91,0x8B,0x75,0x77}))
			.setVisible(() -> veilSwing.getValue());

	/* ── Fake Miss ── */
	/* The ported source's V2 shape. It is the same module's step because the client ships one
	 * triggerbot: the source's Version cycle selected V1's swing or V2's hit, and the swing is
	 * retired while this step keeps its own switch. The three modes and every number are the
	 * source's own. The label reads Fake Miss; every row pins the config key it shipped with
	 * (Fake Hit …), because a stored value beats a default and an unpinned rename would reset
	 * every config that already holds one. */
	private enum VeilMode { Dynamic, Bait, Whiff }
	private final BooleanSettingEntry veilHit = new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x58,0x76,0x67,0x60,0x22,0x76,0x59,0x5A,0x55}), true)
			.setConfigKey(ProtectedText.fromInts(new int[]{0x58,0x76,0x67,0x60,0x22,0x73,0x59,0x5D}))
			.setDescription(ProtectedText.fromInts(new int[]{0x4D,0x60,0x65,0x6B,0x65,0x48,0x10,0x48,0x52,0x7F,0x24,0x21,0x2B,0x3A,0x1D,0x03,0x1D,0x47,0xF3,0xE0,0xE6,0xF8,0xE9,0xDD,0xD3,0x8F,0xD6,0xB8,0xBB,0xB0,0xA0,0xE1,0x8A,0x98,0xCC,0x87,0x83,0x72,0x64,0x29,0x67,0x1F,0x46,0x48,0x5A,0x4F,0x21}));
	private final ModeSettingEntry<VeilMode> veilHitMode = new ModeSettingEntry<>(ProtectedText.fromInts(new int[]{0x58,0x76,0x67,0x60,0x22,0x76,0x59,0x5A,0x55,0x7F,0x19,0x22,0x2E,0x26}), VeilMode.Dynamic, VeilMode.class)
			.setConfigKey(ProtectedText.fromInts(new int[]{0x58,0x76,0x67,0x60,0x22,0x73,0x59,0x5D,0x06,0x12,0x3B,0x29,0x2F}))
			.setDescription(ProtectedText.fromInts(new int[]{0x4E,0x7E,0x6F,0x6E,0x71,0x1B,0x58,0x46,0x51,0x7F,0x20,0x25,0x2F,0x63,0x1E,0x10,0x05,0x02,0xBC,0xFD,0xFB,0xFF,0xA0,0xCB,0xD3,0xCE,0xC0,0xAE,0xFA,0xA7,0xA7,0xE1,0x8A,0x9F,0x89,0xC5,0x87,0x75,0x75,0x64,0x7F}))
			.setVisible(() -> veilHit.getValue());
	private final NumberSettingEntry veilHitRange = new NumberSettingEntry(ProtectedText.fromInts(new int[]{0x58,0x76,0x67,0x60,0x22,0x76,0x59,0x5A,0x55,0x7F,0x06,0x2C,0x24,0x24,0x1D}), 3.0, 5.0, 3.8, 0.1)
			.setConfigKey(ProtectedText.fromInts(new int[]{0x58,0x76,0x67,0x60,0x22,0x73,0x59,0x5D,0x06,0x0D,0x35,0x23,0x2D,0x26}))
			.setDescription(ProtectedText.fromInts(new int[]{0x56,0x78,0x7B,0x25,0x64,0x5A,0x42,0x09,0x52,0x37,0x31,0x6D,0x2C,0x22,0x13,0x14,0x4E,0x0F,0xF5,0xE1,0xB2,0xF9,0xE5,0xD8,0xD5,0xC7,0xC1,0xAE}))
			.setVisible(() -> veilHit.getValue());
	private final NumberSettingEntry veilHitChance = new NumberSettingEntry(ProtectedText.fromInts(new int[]{0x58,0x76,0x67,0x60,0x22,0x76,0x59,0x5A,0x55,0x7F,0x17,0x25,0x2B,0x2D,0x1B,0x14}), 0, 100, 35, 1)
			.setConfigKey(ProtectedText.fromInts(new int[]{0x58,0x76,0x67,0x60,0x22,0x73,0x59,0x5D,0x06,0x1C,0x3C,0x2C,0x24,0x20,0x1D}))
			.setDescription(ProtectedText.fromInts(new int[]{0x5D,0x7F,0x6D,0x6B,0x61,0x5E,0x10,0x46,0x40,0x7F,0x35,0x6D,0x2C,0x22,0x13,0x14,0x4E,0x0F,0xF5,0xE1,0xB2,0xFB,0xE5,0xCB,0x96,0xCE,0xD0,0xA9,0xBF,0xBE,0xB8,0xB5}))
			.setVisible(() -> veilHit.getValue());
	private final NumberSettingEntry veilHitMinCd = new NumberSettingEntry(ProtectedText.fromInts(new int[]{0x58,0x76,0x67,0x60,0x22,0x76,0x59,0x5A,0x55,0x7F,0x19,0x24,0x24,0x63,0x3B,0x35}), 0.50, 1.00, 0.90, 0.01)
			.setConfigKey(ProtectedText.fromInts(new int[]{0x58,0x76,0x67,0x60,0x22,0x73,0x59,0x5D,0x06,0x12,0x3D,0x23,0x6A,0x00,0x3C}))
			.setDescription(ProtectedText.fromInts(new int[]{0x4D,0x7F,0x63,0x77,0x76,0x5E,0x43,0x5D,0x06,0x3C,0x3B,0x22,0x26,0x27,0x17,0x06,0x00,0x47,0xFE,0xF0,0xE6,0xFC,0xE5,0xDC,0xD8,0x8F,0xC2,0xBC,0xB1,0xB6,0xE8,0xA9,0x97,0x83,0x9F}))
			.setVisible(() -> veilHit.getValue());

	/* â”€â”€ Combat â”€â”€ */
	private final BooleanSettingEntry same = new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x4A,0x76,0x7E,0x62,0x67,0x4F,0x10,0x65,0x49,0x3C,0x3F}), false)
			.setDescription(ProtectedText.fromInts(new int[]{0x51,0x79,0x60,0x7C,0x22,0x5A,0x44,0x5D,0x47,0x3C,0x3F,0x6D,0x26,0x2C,0x1B,0x1A,0x0B,0x03,0xBC,0xE1,0xF3,0xF9,0xE7,0xDC,0xC2}));

	/* Air W guard — inverted switch: ON lets the hit out while W is held airborne
	 * (the guard is off), OFF skips those airborne W hits (the guard is on). */
	private final BooleanSettingEntry allowUppercut = new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x5F,0x7B,0x60,0x6A,0x75,0x1B,0x65,0x59,0x56,0x3A,0x26,0x2E,0x3F,0x37}), false)
			.setDescription(ProtectedText.fromInts(new int[]{0x52,0x72,0x78,0x76,0x22,0x42,0x5F,0x5C,0x54,0x7F,0x3C,0x24,0x3E,0x63,0x1F,0x1E,0x4E,0x08,0xE9,0xE1,0xB2,0xFC,0xE8,0xD0,0xDA,0xCA,0x84,0xA4,0xB5,0xA6,0xE8,0xA9,0x91,0x9B,0x88,0xC5,0xB5,0x3B,0x79,0x67,0x26,0x4B,0x5C,0x48,0x0A,0x42,0x31,0x23,0x60,0x67,0x33,0x13,0x14,0x51,0x40,0xF8,0xFF,0xFD,0xE6,0xD2,0xC8,0xDD,0xCD,0x81,0x89,0xF7,0xA4,0xAC,0xB6,0x88,0xD0,0x88,0x94,0x7A,0x34,0x7E,0x61,0x6A,0x48,0x41,0x4B,0x43,0x72}));

	/* Hurttime Check — the wasted-swing guard. Lives with the other toggles above the
	 * sliders; legacySettingOrder() below keeps the old index-based config format
	 * pointing at the right settings (the two hidden axe sliders included). */
	private final BooleanSettingEntry smartHits = new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x56,0x62,0x7E,0x71,0x76,0x52,0x5D,0x4C,0x06,0x1C,0x3C,0x28,0x29,0x28}), false)
			.setConfigKey(ProtectedText.fromInts(new int[]{0x4D,0x7A,0x6D,0x77,0x76,0x1B,0x78,0x40,0x52,0x2C}))
			.setDescription(ProtectedText.fromInts(new int[]{0x4D,0x7C,0x65,0x75,0x71,0x1B,0x51,0x09,0x4E,0x36,0x20,0x6D,0x3D,0x2B,0x11,0x1D,0x0B,0x47,0xE8,0xFD,0xF7,0xAB,0xF4,0xD8,0xC4,0xC8,0xC1,0xA9,0xFD,0xA0,0xE8,0xA9,0x8B,0x85,0x98,0xC5,0x96,0x72,0x7D,0x6C,0x26,0x56,0x47,0x0D,0x59,0x57,0x31,0x3D,0x22,0x67,0x0E,0x00,0x1C,0x05,0x09,0xF7,0xF1,0xA3,0xA4,0xCE,0xD5,0x93,0xCD,0xC0,0xBD,0xBF,0xEC,0xB6,0xB5,0x92,0x9E,0x8E,0xC6,0x7C,0x75,0x63,0x2A,0x6F,0x59,0x5F,0x4A,0x09,0x7C,0x05,0x3B,0x25,0x27,0x59,0x17,0x18,0x05,0xEF,0xFF,0xBD,0xA8,0xCE,0xD8,0xD1,0x96,0x85,0xC3,0xAF,0xA4,0xA8,0xA5,0x94,0x87,0xCD,0x8B,0x90,0x38,0x62,0x61,0x68,0x52,0x15,0x53,0x58,0x00,0x2D,0x3E,0x2A,0x64,0x19,0x1F,0x1F,0x09,0x18,0xBE,0xF6,0xE0,0xE9,0xED,0xCC,0xC3,0x87}));

	private final BooleanSettingEntry axe = new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x5F,0x6F,0x69}), true);

	/* â”€â”€ Delay â”€â”€ */
	private final NumberSettingEntry delay = new NumberSettingEntry(ProtectedText.fromInts(new int[]{0x5D,0x78,0x63,0x69,0x66,0x54,0x47,0x47}), 0.85, 1.00, 0.91, 0.01)
			.setDescription(ProtectedText.fromInts(new int[]{0x53,0x7E,0x62,0x25,0x63,0x4F,0x44,0x48,0x45,0x34,0x74,0x29,0x2F,0x2F,0x19,0x08,0x4E,0x4F,0xF0,0xFA,0xE5,0xEE,0xF2,0x99,0x8B,0x8F,0xC2,0xBC,0xA9,0xA7,0xAD,0xB3,0xD7}));
	private final NumberSettingEntry random = new NumberSettingEntry(ProtectedText.fromInts(new int[]{0x4C,0x76,0x62,0x61,0x6D,0x56,0x59,0x53,0x47,0x2B,0x3D,0x22,0x24}), 0.01, 0.20, 0.05, 0.01)
			.setDescription(ProtectedText.fromInts(new int[]{0x4C,0x76,0x62,0x61,0x6D,0x56,0x10,0x4D,0x43,0x33,0x35,0x34,0x6A,0x22,0x1C,0x15,0x0B,0x03,0xBC,0xE1,0xFD,0xAB,0xE5,0xD8,0xD5,0xC7,0x84,0xBC,0xAE,0xA7,0xA9,0xA2,0x95}))
			.setVisible(() -> !this.smartCooldown.getValue());
	/* Smart Cooldown: a second, top end for the cooldown. On, the old blind Random row hides
	 * and the pick is made inside [Cooldown, Max Cooldown]: urgent fights get the quick end,
	 * a calm approach the patient end, and two swings never carry the same value. Off is the
	 * old Delay + Random behaviour, unchanged. */
	private final BooleanSettingEntry smartCooldown = new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x4D,0x7A,0x6D,0x77,0x76,0x1B,0x73,0x46,0x49,0x33,0x30,0x22,0x3D,0x2D}), false)
			.setDescription(ProtectedText.fromInts(new int[]{0x4B,0x65,0x6B,0x60,0x6C,0x4F,0x10,0x4F,0x4F,0x38,0x3C,0x39,0x39,0x63,0x08,0x18,0x0D,0x0C,0xBC,0xE1,0xFA,0xEE,0xA0,0xD5,0xD9,0xD8,0x84,0xB8,0xB4,0xB7,0xE8,0xAE,0x98,0xD7,0x98,0x8D,0x87,0x3B,0x72,0x68,0x68,0x5B,0x18,0x0D,0x49,0x42,0x34,0x3C,0x6E,0x28,0x12,0x10,0x01,0x4B,0x14,0xF1,0xF3,0xAF,0xEC,0xD4,0xDD,0xDB,0x88,0xC4,0xB0,0xB3,0xE0,0xE5,0xA3,0x95,0x94,0xC9,0x92,0x68,0x7B,0x2D,0x79,0x74,0x51,0x5F,0x49,0x54,0x7C,0x3B,0x37,0x3D,0x25,0x0B,0x56,0x1C,0x0C,0xFC,0xE8,0xF6,0xA8,0xF5,0xD6,0xD2,0x8C,0xD6,0xC3,0xB6,0xB5,0xE9,0xB0,0x9E,0x98,0x98,0x8F,0xCD}));
	private final NumberSettingEntry cooldownMax = new NumberSettingEntry(ProtectedText.fromInts(new int[]{0x53,0x76,0x74,0x25,0x41,0x54,0x5F,0x45,0x42,0x30,0x23,0x23}), 0.85, 1.00, 0.95, 0.01)
			.setMin(() -> delay.getValue())
			.setDescription(ProtectedText.fromInts(new int[]{0x4A,0x78,0x7C,0x25,0x6D,0x5D,0x10,0x5D,0x4E,0x3A,0x74,0x1E,0x27,0x22,0x0A,0x05,0x4E,0x24,0xF3,0xFA,0xFE,0xEF,0xEF,0xCE,0xD8,0x8F,0xC6,0xBC,0xB4,0xB7,0xF3,0xE1,0xBD,0x98,0x83,0x89,0x86,0x74,0x67,0x67,0x26,0x56,0x47,0x0D,0x5E,0x4B,0x3D,0x71,0x2C,0x28,0x08,0x01,0x1D,0x06,0x4E}))
			.setVisible(() -> smartCooldown.getValue());

	/* Axe timings: the sliders were removed from the GUI, so their values are fixed
	 * behaviour now (see onEnable). They stay registered — hidden — so saved configs
	 * keep resolving by name and legacy index-keyed ones by position. */
	private static final double HEWN_DELAY = 0.90;
	private static final double AXE_RANDOM = 0.01;
	private final NumberSettingEntry hewnDelay = new NumberSettingEntry(ProtectedText.fromInts(new int[]{0x5F,0x6F,0x69,0x25,0x46,0x5E,0x5C,0x48,0x5F}), 0.50, 1.00, HEWN_DELAY, 0.01)
			.setDescription(ProtectedText.fromInts(new int[]{0x5F,0x6F,0x69,0x25,0x6F,0x52,0x5E,0x09,0x47,0x2B,0x20,0x2C,0x29,0x28,0x58,0x15,0x0B,0x0B,0xFD,0xEC})).setVisible(false);
	private final NumberSettingEntry axeRandom = new NumberSettingEntry(ProtectedText.fromInts(new int[]{0x5F,0x6F,0x69,0x25,0x50,0x5A,0x5E,0x4D,0x49,0x32}), 0.00, 0.20, AXE_RANDOM, 0.01)
			.setDescription(ProtectedText.fromInts(new int[]{0x5F,0x6F,0x69,0x25,0x70,0x5A,0x5E,0x4D,0x49,0x32,0x74,0x29,0x2F,0x2F,0x19,0x08})).setVisible(false);
	/* Smart Crit Fall: the single slider is the simple default, and this switch turns the row
	 * into the two-slider range. The pick is taken once per tick and every crit gate of that tick
	 * reads it, so the hand-off CritAssist asks for and the hit it guards always agree. The pick
	 * rides the quick end of the range in a trade and the deep end when the fight is calm. */
	private final BooleanSettingEntry randomizeFall = new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x4D,0x7A,0x6D,0x77,0x76,0x1B,0x73,0x5B,0x4F,0x2B,0x74,0x0B,0x2B,0x2F,0x14}), false)
			.setConfigKey(ProtectedText.fromInts(new int[]{0x4C,0x76,0x62,0x61,0x6D,0x56,0x59,0x53,0x43,0x7F,0x17,0x3F,0x23,0x37,0x58,0x37,0x0F,0x0B,0xF0}))
			.setDescription(ProtectedText.fromInts(new int[]{0x53,0x78,0x7A,0x60,0x71,0x1B,0x44,0x41,0x43,0x7F,0x37,0x3F,0x23,0x37,0x58,0x17,0x0F,0x0B,0xF0,0xB5,0xE1,0xFB,0xE5,0xDC,0xD2,0x8F,0xD3,0xB4,0xAE,0xBB,0xE8,0xB5,0x96,0x92,0xCC,0x83,0x8B,0x7C,0x78,0x7D,0x3C,0x1F,0x47,0x45,0x4B,0x4F,0x34,0x3E,0x39,0x67,0x1A,0x1A,0x00,0x4B,0x06,0xF8,0xE5,0xFB,0xA4,0xDE,0xC8,0xDA,0xDC,0xD2,0xFE,0xBE,0xA2,0xE5,0xA3,0xDB,0x84,0x9B,0x87,0x7B,0x71,0x21,0x2A,0x67,0x5D,0x54,0x5E,0x42,0x2E,0x75,0x33,0x25,0x24,0x59,0x18,0x0E,0x10,0xE8,0xE8,0xF2,0xE4,0xA1,0xC9,0xDF,0xC9,0xCB,0x82,0xB8,0xB1,0xA5,0xAB,0xD1,0xD4,0xB8,0x99,0x86,0x6B,0x31,0x7A,0x6F,0x59,0x15,0x71,0x59,0x49,0x2D,0x76,0x09,0x25,0x11,0x16,0x53,0x3A,0x00,0xF0,0xF0,0xE9,0xA5,0xEA,0xDA,0xDE,0xCD,0xCA,0xBA,0xA7,0xE3}));
	private final NumberSettingEntry fall = new NumberSettingEntry(ProtectedText.fromInts(new int[]{0x5D,0x65,0x65,0x71,0x22,0x7D,0x51,0x45,0x4A}), -1.00, 0.00, -0.03, 0.01)
			.setDescription(ProtectedText.fromInts(new int[]{0x58,0x76,0x60,0x69,0x22,0x48,0x40,0x4C,0x43,0x3B,0x74,0x23,0x2F,0x26,0x1C,0x14,0x0A,0x47,0xE8,0xFA,0xB2,0xF8,0xF4,0xD8,0xC4,0xDB,0x84,0xBC,0xFA,0xB0,0xBA,0xA8,0x8A,0xD9,0xCC,0xA6,0x8E,0x74,0x63,0x6C,0x74,0x1F,0x40,0x42,0x0A,0x13,0x76,0x61,0x7E,0x67,0x10,0x10,0x06,0x18,0x40,0xED,0xFE,0xEA,0xA4,0xD5,0xD3,0xC7,0x88,0xC6,0xB1,0xF7,0xBF,0xAA,0xAD,0x95,0x95,0x9B,0xDD,0x3F,0x78,0x62,0x7D,0x66,0x4A,0x11,0x58,0x46,0x30,0x20,0x37,0x38,0x60,0x0E,0x17,0x06,0x10,0xBD,0xFC,0xFC,0xFA,0xA1,0xDF,0x97,0xC8,0xC0,0xC7,0xAB,0xB5,0xBB,0xE6,0x99,0x95,0x81,0x86,0xCD}))
			.setVisible(() -> !randomizeFall.getValue());
	private final RangeSettingEntry fallRange = new RangeSettingEntry(ProtectedText.fromInts(new int[]{0x5D,0x65,0x65,0x71,0x22,0x7D,0x51,0x45,0x4A,0x7F,0x06,0x2C,0x24,0x24,0x1D}), -1.00, 0.00, 0.01, -0.05, -0.01)
			.setDescription(ProtectedText.fromInts(new int[]{0x4A,0x7F,0x69,0x25,0x76,0x4C,0x5F,0x09,0x4A,0x36,0x39,0x24,0x3E,0x30,0x58,0x22,0x03,0x06,0xEE,0xE1,0xB2,0xC8,0xF2,0xD0,0xC2,0x8F,0xE2,0xBC,0xB6,0xBF,0xE8,0xAC,0x91,0x81,0x89,0x96,0xC2,0x79,0x75,0x7D,0x71,0x5A,0x51,0x43,0x10,0x03,0x2C,0x39,0x2B,0x67,0x09,0x05,0x02,0x0E,0x12,0xB9,0xFE,0xEE,0xEA,0xD9,0xD6,0xD6,0x88,0xC8,0xAD,0xF7,0xB8,0xAD,0xA7,0xDB,0x96,0x88,0x95,0x6B,0x34,0x79,0x78,0x62,0x5C,0x54,0x0E,0x42,0x32,0x31,0x7E,0x6B,0x34,0x11,0x13,0x4F,0x08,0xF2,0xED,0xF6,0xFA,0xA1,0xD6,0xD6,0xC2,0xC1,0xCE,0xBE,0xF0,0xA0,0xB5,0xDF,0x80,0x85,0x8F,0xC3,0x7B,0x70,0x62,0x6A,0x10,0x15,0x5C,0x4A,0x54,0x2C,0x24,0x2E,0x28,0x5D,0x1C,0x12,0x04,0x0D,0xB0}))
			.setVisible(() -> randomizeFall.getValue());
	private final NumberSettingEntry release = new NumberSettingEntry(ProtectedText.fromInts(new int[]{0x4C,0x72,0x60,0x60,0x63,0x48,0x55}), 0, 250, 85, 1)
			.setDescription(ProtectedText.fromInts(new int[]{0x5D,0x7B,0x65,0x66,0x69,0x1B,0x42,0x4C,0x4A,0x3A,0x35,0x3E,0x2F,0x63,0x0B,0x01,0x0B,0x02,0xF8,0xB5,0xBA,0xE6,0xF3,0x90}));
	private final BooleanSettingEntry clickSim = new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x51,0x44,0x2C,0x46,0x6E,0x52,0x53,0x42,0x06,0x0C,0x3D,0x20}), true);
	/* Work In Screen: keep hitting with an inventory, chat or any other screen open. Off by
	 * default, so the shipped behaviour is unchanged. The simulated OS click stays behind the
	 * no-screen gate below: a click sent while a screen is open would land on the screen. */
	private final BooleanSettingEntry workInScreen = new BooleanSettingEntry(
			ProtectedText.fromInts(new int[]{0x49,0x78,0x7E,0x6E,0x22,0x72,0x5E,0x09,0x75,0x3C,0x26,0x28,0x2F,0x2D}), false)
			.setDescription(ProtectedText.fromInts(new int[]{0x55,0x72,0x69,0x75,0x71,0x1B,0x44,0x41,0x43,0x7F,0x20,0x3F,0x23,0x24,0x1F,0x14,0x1C,0x05,0xF3,0xE1,0xB2,0xFC,0xEF,0xCB,0xDD,0xC6,0xCA,0xBA,0xFA,0xA4,0xA0,0xA8,0x92,0x92,0xCC,0x84,0x8C,0x3B,0x79,0x67,0x70,0x5A,0x5A,0x59,0x45,0x51,0x21,0x7D,0x6E,0x24,0x14,0x14,0x06,0x4B,0x0F,0xEB,0xB6,0xEE,0xEA,0xC4,0x9A,0xDC,0xDC,0xC9,0xBB,0xA5,0xEC,0xB6,0xA1,0x89,0x95,0x8C,0x88,0x3F,0x7D,0x7E,0x2A,0x6C,0x48,0x54,0x40,0x09}));
	private final BooleanSettingEntry swordCrit = new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x4D,0x60,0x63,0x77,0x66,0x1B,0x73,0x5B,0x4F,0x2B}), false);
	private final BooleanSettingEntry axeCrit = new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x5F,0x6F,0x69,0x25,0x41,0x49,0x59,0x5D}), false);

	/* Retired positional config slot. It is deliberately unregistered and never read. */
	private final BooleanSettingEntry retiredCritGate = new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x5D,0x65,0x65,0x71,0x22,0x68,0x49,0x47,0x45}), false)
			.setConfigKey(ProtectedText.fromInts(new int[]{0x49,0x76,0x65,0x71,0x22,0x7D,0x5F,0x5B,0x06,0x1C,0x26,0x24,0x3E}));

	private long nextAttackAt;
	private long nextVeilHitAt;
	private long lastAttackTick = -1L;
	private double nextCooldownThreshold;
	/** The last Smart Cooldown pick, so the next swing can never reuse the same value. */
	private double lastSmartCooldown = -1.0D;
	private boolean wasPressingForwardOnGround;
	private int groundTicks;
	private boolean wasInAir;
	/** This tick's Crit Fall, when {@link #randomizeFall} is on. */
	private double critFall;
	private double engagement;

	public SparkColorMapper() {
		super(
				ProtectedText.fromInts(new int[]{0x4A,0x65,0x65,0x62,0x65,0x5E,0x42,0x4B,0x49,0x2B}),
				ProtectedText.fromInts(new int[]{0x4D,0x63,0x7E,0x6C,0x69,0x5E,0x43,0x09,0x52,0x37,0x31,0x6D,0x27,0x2C,0x15,0x14,0x00,0x13,0xBC,0xEC,0xFD,0xFE,0xF2,0x99,0xD5,0xDD,0xCB,0xAE,0xA9,0xBB,0xA9,0xA8,0x8C,0xD7,0x80,0x84,0x8C,0x7F,0x63,0x29,0x69,0x51,0x14,0x4C,0x44,0x03,0x3D,0x3F,0x2B,0x2A,0x05,0x55,0x5F,0x4B,0x09,0xF7,0xE5,0xFB,0xE5,0xD3,0xCE,0x93,0xC0,0xC8,0xAA,0xA4,0xEC,0xB2,0xAB,0x8F,0x98,0xC9,0x87,0x76,0x66,0x2D,0x7A,0x71,0x57,0x45,0x4B,0x44,0x28,0x3C,0x3D,0x25}),
				-1,
				FeatureCategory.ATTACK
		);
		addSettings(
				mode,
				weapon,
				pauseRClick, pauseLClick,
				same,
				allowUppercut,
				smartHits,
				clickSim,
				workInScreen,
				veilHit,
				randomizeFall,
				veilHitMode, veilHitRange, veilHitChance, veilHitMinCd,
				delay, smartCooldown, cooldownMax, random, hewnDelay, axeRandom, fall, fallRange
		);
	}

	/**
	 * The retired positional slot stays in the old sequence so index-keyed configs still load
	 * subsequent settings correctly.
	 */
	@Override
	public List<SettingEntry<?>> legacySettingOrder() {
		return LegacySettingOrder.build(
				List.of(
						mode,
						weapon,
						pauseRClick, pauseLClick,
						same,
						allowUppercut,
						clickSim,
						veilSwing, veilSwingRange, veilSwingChance,
						delay, random, hewnDelay, axeRandom, fall,
						smartHits, retiredCritGate
				),
				getSettings(),
				List.of(randomizeFall, fallRange, workInScreen,
						veilHit, veilHitMode, veilHitRange, veilHitChance, veilHitMinCd,
						smartCooldown, cooldownMax));
	}

	@Override
	public void onEnable() {
		// Axe Delay / Axe Random have no slider any more: a config saved while they
		// still had one would otherwise keep the old cadence alive forever.
		hewnDelay.setValue(HEWN_DELAY);
		axeRandom.setValue(AXE_RANDOM);
		nextAttackAt = 0L;
		nextVeilHitAt = 0L;
		lastAttackTick = -1L;
		lastSmartCooldown = -1.0D;
		nextCooldownThreshold = smartCooldown.getValue() ? smartCooldownPick(null) : delay.getValue();
		wasPressingForwardOnGround = false;
		groundTicks = 0;
		landedTicks = 0;
		wasInAir = false;
		critFall = fall.getValue();
		engagement = 0.0;
		eventBus.add(TickListener.class, this);
		super.onEnable();
	}

	@Override
	public void onTick() {
		PlayerEntity target;
		if (mc == null || mc.player == null || mc.world == null || mc.interactionManager == null) return;

		/* The game's own raycast runs later in MinecraftClient.tick, so at this point
		 * mc.crosshairTarget still belongs to the previous tick. The server judges a hit
		 * against the look it last received, so the target must be the one under the look
		 * this tick is about to send - reading last tick's crosshair can name an entity the
		 * player has already moved off, which reads as an attack without a matching look.
		 * This is the same call the game makes, made once more with the current rotation:
		 * it writes no packet and changes no timing, it only makes the target current. */
		mc.gameRenderer.updateCrosshairTarget(mc.getRenderTickCounter().getTickProgress(true));

		// Smart Crit Fall: one pick a tick, so every gate of this tick reads the same value.
		if (randomizeFall.getValue()) critFall = adaptiveCritFall(target());

		/* Fake Miss: the ported V2 step. It only goes out when no real target can be struck and
		 * never while a player is inside reach (a webbed enemy is the exception), and its children
		 * only exist in the GUI while the switch is on. */
		tickVeilHit();

		boolean isOnGround = mc.player.isOnGround();
		boolean forwardPressed = mc.options != null && mc.options.forwardKey.isPressed();

		/* â”€â”€ Ground tracking â”€â”€ */
		if (isOnGround) {
			groundTicks++;
			if (groundTicks >= 2) wasPressingForwardOnGround = forwardPressed;
			// Landing from air? Set landing buffer to prevent instant airborne hits
			if (wasInAir) {
				landedTicks = 4;
				wasInAir = false;
			} else if (landedTicks > 0) {
				landedTicks--;
			}
		} else {
			groundTicks = 0;
			wasInAir = true;
			landedTicks = 0;
			if (!forwardPressed) wasPressingForwardOnGround = false;
		}

		if (!screenAllows()
				|| mc.player.isBlocking()
				|| mc.player.isUsingItem()
				|| airWBlocked()
				|| mc.player.getHealth() <= 0.0F
				|| (weapon.getValue() && !WorldUtils.isWeapon(mc.player.getMainHandStack()))
				|| (!axe.getValue() && WorldUtils.isAxe(mc.player.getMainHandStack()))
				|| (pauseLClick.getValue() && manualAttackHeld())
				|| (pauseRClick.getValue() && rightClickHeld())
				|| (mc.player.isOnGround() && mode.getMode() == SparkMode.Moving && !isMoving())
				|| (target = target()) == null
				|| !lockedOnlyAllowed(target)
				|| (mc.player.getAttackCooldownProgress(0.5F) < nextCooldownThreshold)) {
			return;
		}

		long now = System.currentTimeMillis();
		/* A swing inside the target's hurt window is discarded server-side: it shows the
		 * animation but deals no damage, so it is never worth sending. The window is only
		 * waited out as far as the ping makes it real — see AirWCritGate.canLand(). */
		boolean hurtTimeReady = !AirWCritGate.blocked(smartHits.getValue(), target.hurtTime, ownPingMs());
		if (now >= nextAttackAt && hurtTimeReady && canAttackInCritWindow() && critOnlyAllowed()) {
			PaleCompat.setPaleHold(true);

			ShieldCleanLighting breaker = DynamicLightingEngine.INSTANCE.getFeatureRegistry().getModule(ShieldCleanLighting.class);
			boolean shieldPrepared = false;
			try {
				if (breaker != null && breaker.isEnabled()) {
					if (!breaker.prepareExternalAttack(target)) return;
					shieldPrepared = true;
				}
				// Work In Screen: with a screen open the direct attack still goes out, but the
				// simulated OS click does not - that click would land on the screen itself.
				if (clickSim.getValue() && mc.currentScreen == null) {
					NativeMouse.suppressNextVanillaAttack(180L);
					NativeMouse.mouseClick(GLFW.GLFW_MOUSE_BUTTON_LEFT);
				}
				mc.interactionManager.attackEntity(mc.player, target);
				mc.player.swingHand(Hand.MAIN_HAND);
				lastAttackTick = mc.player.age;
				BufferSwapHelper glowSwap = DynamicLightingEngine.INSTANCE.getFeatureRegistry().getModule(BufferSwapHelper.class);
				if (glowSwap != null && glowSwap.isOperational()) {
					glowSwap.onAttackSwing(target);
				}
				if (shieldPrepared) breaker.finishExternalAttack();
			} finally {
				if (shieldPrepared) breaker.finishExternalAttack();
				PaleCompat.setPaleHold(false);
			}
			nextAttackAt = now + Math.max(release.getValueLong(), 250L);
			nextCooldownThreshold = sampleCooldown(target);
		}
	}

	public static boolean cancelMoveNextAttack() {
		return false;
	}

	@Override
	public boolean isEnabledByDefault() {
		return true;
	}

	@Override
	public void onDisable() {
		eventBus.remove(TickListener.class, this);
		wasPressingForwardOnGround = false;
		groundTicks = 0;
		landedTicks = 0;
		wasInAir = false;
		engagement = 0.0;
		nextAttackAt = 0L;
		nextVeilHitAt = 0L;
		lastAttackTick = -1L;
		lastSmartCooldown = -1.0D;
		super.onDisable();
	}

	private boolean canCritNow() {
		return !mc.player.isOnGround()
				&& mc.player.fallDistance > 0.0F
				&& !mc.player.isClimbing()
				&& !mc.player.isSubmergedInWater()
				&& !mc.player.hasStatusEffect(StatusEffects.BLINDNESS);
	}

	private boolean canAttackInCritWindow() {
		return mode.getMode() == SparkMode.Always || mc.player.isOnGround() || isFallingForCrit();
	}

    @Override
    public CharSequence getHudInfo() {
        double low = delay.getValue();
        double high = smartCooldown.getValue()
                ? Math.max(low, Math.min(1.0D, cooldownMax.getValue()))
                : Math.min(1.0D, low + random.getValue());
        return String.format(java.util.Locale.ROOT, "%.2f - %.2f", low, high);
    }

    private double sampleCooldown(PlayerEntity target) {
        if (smartCooldown.getValue()) return smartCooldownPick(target);
        if (WorldUtils.isAxe(mc.player.getMainHandStack())) {
            return Math.min(1.0D, hewnDelay.getValue() + (Math.random() * axeRandom.getValue()));
        }
        return Math.min(1.0D, delay.getValue() + (Math.random() * random.getValue()));
    }

    /**
     * One pick from the Smart Cooldown band ({@code Cooldown} .. {@code Max Cooldown}).
     *
     * <p>The urgency of the exchange decides where in the band the pick lands: a trade
     * where the enemy is on us, we are closing in or our health is low gets the quick end,
     * because the hit cannot wait; a calm approach gets the patient end, because a full
     * cooldown is worth it there. The pick is then wandered a little inside the band and
     * pushed away from the previous pick, so two swings never carry the same cooldown
     * value - a fixed value is exactly the pattern a check can see.
     */
    private double smartCooldownPick(PlayerEntity target) {
        double low = Math.min(delay.getValue(), cooldownMax.getValue());
        double high = Math.max(delay.getValue(), cooldownMax.getValue());
        double band = high - low;
        double urgency = target == null ? 0.35D : AirWCritGate.combatUrgency(
                mc.player.distanceTo(target), enemyIsOnUs(target), closingIn(target),
                mc.player.getHealth() + mc.player.getAbsorptionAmount() <= 10.0F);
        double pick = high - band * urgency;
        if (band > 0.0D) {
            pick += (Math.random() * 0.30D - 0.15D) * band;
            pick = Math.max(low, Math.min(high, pick));
            double gap = Math.min(0.02D, band * 0.30D);
            if (Math.abs(pick - lastSmartCooldown) < gap) {
                double middle = (low + high) * 0.5D;
                pick = pick <= middle ? pick + gap : pick - gap;
                pick = Math.max(low, Math.min(high, pick));
            }
        }
        lastSmartCooldown = pick;
        return Math.min(1.0D, pick);
    }

	private boolean critOnlyAllowed() {
		boolean isAxe = WorldUtils.isAxe(mc.player.getMainHandStack());
		if (isAxe && !axeCrit.getValue()) return true;
		if (!isAxe && !swordCrit.getValue()) return true;
		return isFallingForCrit();
	}

	private boolean isFallingForCrit() {
		return AirWCritGate.critWindowOpen(!mc.player.isOnGround(), mc.player.fallDistance,
				mc.player.getVelocity().y, critFallThreshold());
	}

	/** The fall speed a crit has to be under: the single slider, or this tick's adaptive pick. */
	private double critFallThreshold() {
		return randomizeFall.getValue() ? critFall : fall.getValue();
	}

	private double adaptiveCritFall(PlayerEntity target) {
		double natural = Math.min(fallRange.getMinValue(), fallRange.getMaxValue());
		double urgent = Math.max(fallRange.getMinValue(), fallRange.getMaxValue());
		double wanted = target == null ? 0.0 : AirWCritGate.combatUrgency(
				mc.player.distanceTo(target), enemyIsOnUs(target), closingIn(target),
				mc.player.getHealth() + mc.player.getAbsorptionAmount() <= 10.0F);
		engagement += (wanted - engagement) * (wanted > engagement ? ENGAGEMENT_RISE : ENGAGEMENT_FALL);
		double value = AirWCritGate.adaptiveFallThreshold(natural, urgent, engagement);
		double band = urgent - natural;
		if (band > 0.0) value += Math.random() * band * ENGAGEMENT_JITTER;
		return Math.min(urgent, Math.max(natural, value));
	}

	private boolean closingIn(PlayerEntity target) {
		double x = mc.player.getX() - target.getX();
		double z = mc.player.getZ() - target.getZ();
		double length = Math.sqrt(x * x + z * z);
		if (length < 0.001) return true;
		Vec3d velocity = target.getVelocity().subtract(mc.player.getVelocity());
		return (velocity.x * x + velocity.z * z) / length > 0.08;
	}

	private boolean lockedOnlyAllowed(PlayerEntity target) {
		return LightEdgeDetector.allowed(target, same.getValue());
	}

	private boolean isMoving() {
		return mc.player != null && mc.player.isSprinting();
	}

	/**
	 * Air W guard: while airborne with the forward key held, don't start a hit. It is
	 * armed whenever Allow Uppercut is off — the toggle is the inverted switch the
	 * player sees. The held key is the blocker, so CritAssist releases it for the
	 * swings it wants to crit instead of the guard being relaxed
	 * (see {@link #airWReleaseWanted()}).
	 */
	private boolean airWBlocked() {
		return mc.player != null && mc.options != null
				&& AirWCritGate.guardArmed(!allowUppercut.getValue(), !mc.player.isOnGround(), mc.options.forwardKey.isPressed());
	}

	/**
	 * Called by CritAssist on its own tick (registered first, so normally the tick before
	 * this feature's attack step): true when
	 * the airborne-forward guard is the ONLY thing refusing the hit this tick. CritAssist
	 * then releases the forward key (a real key release, so vanilla stops the forward
	 * input and the outgoing movement packet agrees), the guard sees no held key and the
	 * attack goes through as a crit — the guard itself is never weakened.
	 *
	 * <p>Every other gate the attack step applies is mirrored here, so the hand-off
	 * happens for exactly the swings that will actually be sent.
	 */
	boolean airWReleaseWanted() {
		if (!isEnabled() || mc == null || mc.player == null || mc.world == null
				|| mc.interactionManager == null || mc.options == null || !screenAllows()) {
			return false;
		}
		// The PHYSICAL key state: once the key is handed off, isPressed() reads false, so
		// the request has to stay true for as long as the real key is still held.
		boolean armed = AirWCritGate.guardArmed(!allowUppercut.getValue(), !mc.player.isOnGround(), physicallyHoldingForward());
		if (!armed) {
			return false;
		}
		return AirWCritGate.handOffForward(armed, isFallingForCrit(), swingReady());
	}

	/** Mirrors the gates of the attack step in {@link #onTick()}. */
	private boolean swingReady() {
		if (mc.player.isBlocking()
				|| mc.player.isUsingItem()
				|| mc.player.getHealth() <= 0.0F
				|| (weapon.getValue() && !WorldUtils.isWeapon(mc.player.getMainHandStack()))
				|| (!axe.getValue() && WorldUtils.isAxe(mc.player.getMainHandStack()))
				|| (pauseLClick.getValue() && manualAttackHeld())
				|| (pauseRClick.getValue() && rightClickHeld())
				|| (mc.player.isOnGround() && mode.getMode() == SparkMode.Moving && !isMoving())) {
			return false;
		}
		PlayerEntity candidate = target();
		if (candidate == null || !lockedOnlyAllowed(candidate)) {
			return false;
		}
		if (!canAttackInCritWindow() || !critOnlyAllowed()) {
			return false;
		}
		if (AirWCritGate.blocked(smartHits.getValue(), candidate.hurtTime, ownPingMs())) {
			return false;
		}
		if (System.currentTimeMillis() < nextAttackAt) {
			return false;
		}
		return mc.player.getAttackCooldownProgress(0.5F) >= nextCooldownThreshold;
	}

	/**
	 * Our own round trip to the server in ms (0 when unknown). The hurt window is
	 * observed this much late, so it is only worth waiting out for that long.
	 */
	private int ownPingMs() {
		if (mc.getNetworkHandler() == null || mc.player == null) {
			return 0;
		}
		return Utils.getPing(mc.player);
	}

	/** The real, physical W state — unaffected by CritAssist's temporary release. */
	private boolean physicallyHoldingForward() {
		return mc.options.forwardKey != null && Access.isActuallyPressed(mc.options.forwardKey);
	}

	/**
	 * The player's own left mouse button, read from the physical state.
	 *
	 * <p>This guard exists to pause the module while the player is attacking by hand, so it has to
	 * answer "is the player attacking", never "is the attack button down". {@code isPressed()}
	 * answers the second question, and a click this client simulated reads as down for as long as its
	 * pair lasts - so with Click Sim on the module saw its own click as the player's finger and
	 * paused itself, which is the "OS Click Sim does nothing" report. {@code isActuallyPressed()} is
	 * the raw GLFW state (the same read {@link #physicallyHoldingForward()} uses for W), so a
	 * simulated press can never silence the module that made it.
	 */
	/**
	 * True while the enemy is swinging at us or has just landed one: their own animation window,
	 * plus the ticks the game keeps us hurt for after their hit.
	 */
	private boolean enemyIsOnUs(PlayerEntity enemy) {
		return mc.player.hurtTime > 0 || enemy.handSwinging || enemy.handSwingTicks > 0;
	}

	private boolean manualAttackHeld() {
		return mc != null
				&& mc.options != null
				&& mc.options.attackKey != null
				&& Access.isActuallyPressed(mc.options.attackKey);
	}

	private boolean rightClickHeld() {
		return mc.getWindow() != null && GLFW.glfwGetMouseButton(mc.getWindow().getHandle(), GLFW.GLFW_MOUSE_BUTTON_RIGHT) == GLFW.GLFW_PRESS;
	}

	private PlayerEntity target() {
		if (!(mc.crosshairTarget instanceof EntityHitResult entityHitResult) || mc.crosshairTarget.getType() != HitResult.Type.ENTITY) return null;
		if (!(entityHitResult.getEntity() instanceof PlayerEntity player) || player == mc.player) return null;
		if (!player.isAlive() || player.getHealth() <= 0.0F) return null;
		/* The reference client never strikes beyond the server's three blocks, however far a
		 * Reach setting pushes the crosshair: the extra blocks are refused server-side and
		 * only read as a ghost hit. */
		if (entityHitResult.getPos().squaredDistanceTo(mc.player.getEyePos()) > 9.0D) return null;
		if (WorldUtils.isIgnoredFriend(player)) return null;
		return player;
	}

	/**
	 * True when a screen may not stop the hit: {@link #workInScreen}, or no screen at all.
	 *
	 * <p>Only the direct attack is let through. The simulated OS click at the strike stays
	 * behind the no-screen gate, because a click sent while a screen is open is a click on that
	 * screen - it would move items instead of hitting.
	 */
	private boolean screenAllows() {
		return workInScreen.getValue() || mc.currentScreen == null;
	}

	/**
	 * Fake Miss, ported 1:1 from the source's V2 step.
	 *
	 * <p>It only runs once the real attack cannot: anything inside reach suppresses it outright
	 * (a webbed enemy is left out of that count, the source's bait), the weapon cooldown must be
	 * above {@code Fake Miss Min CD}, the crit conditions must hold while airborne, and the three
	 * modes decide what a candidate has to look like. One press is one swing: the next attempt is
	 * 450-800 ms away, so the cadence reads like a hand rather than a machine.
	 */
	private void tickVeilHit() {
		if (!veilHit.getValue() || mc.currentScreen != null) return;
		// A swing (fake or not) has no business leaving while the player is using something:
		// the eat/use starts inside this tick, so isUsingItem() is still false on its first
		// tick - the held use key is what catches that window.
		if (mc.player.isUsingItem() || mc.player.isBlocking()
				|| (mc.options != null && mc.options.useKey.isPressed())) return;
		if (!isInCobweb(mc.player) && !mc.player.isOnGround() && !canFallCrit()) return;
		if (!fakeWeaponAllowed()) return;
		if (mc.player.getAttackCooldownProgress(0.5F) < veilHitMinCd.getValue()) return;

		long now = System.currentTimeMillis();
		if (now < nextVeilHitAt || now < nextAttackAt) return;
		if (lastAttackTick == mc.player.age) return;

		if (isAnyEnemyInRange(VEIL_HIT_REACH, true)) {
			return;
		}

		Vec3d eye = mc.player.getEyePos();
		Vec3d lookVec = mc.player.getRotationVec(1.0F).normalize();
		double fakeRange = veilHitRange.getValue();

		PlayerEntity candidate = null;
		double bestDist = fakeRange;

		for (PlayerEntity p : mc.world.getPlayers()) {
			if (p == mc.player || !p.isAlive() || p.isSpectator()) continue;
			if (!lockedOnlyAllowed(p)) continue;
			if (evaluateVeilCandidate(eye, lookVec, p, VEIL_HIT_REACH, fakeRange)) {
				double d = mc.player.distanceTo(p);
				if (d < bestDist) {
					bestDist = d;
					candidate = p;
				}
			}
		}

		if (candidate == null) return;
		if (Math.random() * 100.0 >= veilHitChance.getValue()) return;

		// The source's exact path: a plain swing when the crosshair holds nothing (or holds
		// something outside the server's reach), vanilla's own doAttack otherwise - a natural
		// miss, never a block break, and never a strike the server will refuse.
		if (mc.crosshairTarget == null || mc.crosshairTarget.getType() == HitResult.Type.BLOCK) {
			mc.player.swingHand(Hand.MAIN_HAND);
		} else if (mc.crosshairTarget instanceof EntityHitResult hit
				&& hit.getPos().squaredDistanceTo(mc.player.getEyePos()) > 9.0D) {
			mc.player.swingHand(Hand.MAIN_HAND);
		} else {
			Access.attack(mc);
		}
		if (clickSim.getValue()) {
			// Armed *after* the swing, never before: our own doAttack goes through the same
			// handler the window cancels, so arming first would swallow the fake hit itself.
			NativeMouse.suppressNextVanillaAttack(CLICK_SUPPRESS_MS);
			NativeMouse.mouseClick(GLFW.GLFW_MOUSE_BUTTON_LEFT);
		}

		// Realistic hand recovery and cadence jitter (450-800 ms).
		nextVeilHitAt = now + 450L + (long) (Math.random() * 350.0);
		nextAttackAt = now + Math.max(release.getValueLong(), MIN_RELEASE_MS);
	}

	/**
	 * The three mode shapes, exactly as the source scores a candidate: the minimum of the angle
	 * to the head and to the box centre, measured only after line of sight is clear, with the
	 * cobweb allowances the source gives each mode.
	 */
	private boolean evaluateVeilCandidate(Vec3d eye, Vec3d lookVec, PlayerEntity target,
										  double realReach, double fakeRange) {
		boolean inWeb = isInCobweb(target);
		Box box = target.getBoundingBox().expand(target.getTargetingMargin());
		double distSq = distanceSqToBox(eye, box);

		if (!inWeb) {
			// Strictly out of reach: by feet distance and by box distance.
			if (mc.player.distanceTo(target) <= realReach) return false;
			if (distSq <= realReach * realReach) return false;
			if (distSq > fakeRange * fakeRange) return false;
		} else if (distSq > fakeRange * fakeRange) {
			// Webbed: allowed inside reach, but still inside the fake range.
			return false;
		}

		if (!hasLineOfSight(eye, box)) return false;

		Vec3d headPos = new Vec3d(target.getX(), target.getEyeY(), target.getZ());
		double angleToHead = angleTo(eye, lookVec, headPos);
		double angleToCenter = angleTo(eye, lookVec, box.getCenter());
		double minAngle = Math.min(angleToHead, angleToCenter);
		double dist = Math.sqrt(distSq);

		VeilMode mode = veilHitMode.getMode();
		if (mode == VeilMode.Bait) {
			if (inWeb) return minAngle <= 30.0;
			Vec3d relativeVel = target.getVelocity().subtract(mc.player.getVelocity());
			Vec3d playerPos = new Vec3d(mc.player.getX(), mc.player.getY(), mc.player.getZ());
			Vec3d targetPos = new Vec3d(target.getX(), target.getY(), target.getZ());
			boolean closingIn = relativeVel.dotProduct(playerPos.subtract(targetPos)) > 0.05;
			boolean airborne = !target.isOnGround();
			return minAngle <= 25.0 && (closingIn || airborne || dist >= 2.9);
		}
		if (mode == VeilMode.Whiff) {
			if (inWeb) return minAngle <= 20.0;
			return minAngle <= 14.0 && dist > realReach;
		}

		// Dynamic: a three-block attempt, plus the wider bait angle.
		if (inWeb) return minAngle <= 30.0;
		boolean threeBlockAttempt = minAngle <= 14.0 && dist > realReach;
		boolean baitClosing = minAngle <= 26.0 && dist > realReach;
		return threeBlockAttempt || baitClosing;
	}

	private static double angleTo(Vec3d eye, Vec3d lookVec, Vec3d point) {
		Vec3d to = point.subtract(eye);
		double dot = Math.max(-1.0, Math.min(1.0, lookVec.dotProduct(to.normalize())));
		return Math.toDegrees(Math.acos(dot));
	}

	/** The source's weapon gate for the fake hit, on this module's own Weapon/Axe switches. */
	private boolean fakeWeaponAllowed() {
		if (weapon.getValue() && !WorldUtils.isWeapon(mc.player.getMainHandStack())) return false;
		return axe.getValue() || !WorldUtils.isAxe(mc.player.getMainHandStack());
	}

	/**
	 * The fall-crit shape the source uses to decide whether an airborne fake hit is allowed at
	 * all: the player must be able to crit (no vehicle, water, lava, climb, blindness, levitation,
	 * slow falling or elytra) and be falling under the module's own Fall row.
	 */
	private boolean canFallCrit() {
		if (!canEverCrit()) return false;
		if (mc.player.isOnGround()) return false;
		return mc.player.fallDistance > 0.0F && mc.player.getVelocity().y <= fall.getValue();
	}

	private boolean canEverCrit() {
		PlayerEntity p = mc.player;
		if (p == null || p.hasVehicle()) return false;
		if (p.isTouchingWater() || p.isInLava()) return false;
		if (p.isClimbing()) return false;
		if (p.hasStatusEffect(StatusEffects.BLINDNESS)) return false;
		if (p.hasStatusEffect(StatusEffects.LEVITATION)) return false;
		if (p.hasStatusEffect(StatusEffects.SLOW_FALLING)) return false;
		return !p.isGliding();
	}

	/** The source's line-of-sight test: the block hit must be at least as far as the box. */
	private boolean hasLineOfSight(Vec3d eye, Box box) {
		HitResult blockHit = mc.world.raycast(new RaycastContext(
				eye, box.getCenter(),
				RaycastContext.ShapeType.COLLIDER,
				RaycastContext.FluidHandling.NONE,
				mc.player));
		if (blockHit == null || blockHit.getType() == HitResult.Type.MISS) return true;
		return eye.squaredDistanceTo(blockHit.getPos()) >= distanceSqToBox(eye, box);
	}

	/** Is this entity's bounding box touching a cobweb block? The source's own walk. */
	private static boolean isInCobweb(Entity entity) {
		if (entity == null || entity.getEntityWorld() == null) return false;
		Box box = entity.getBoundingBox();
		int minX = MathHelper.floor(box.minX);
		int maxX = MathHelper.floor(box.maxX);
		int minY = MathHelper.floor(box.minY - 0.1);
		int maxY = MathHelper.floor(box.maxY);
		int minZ = MathHelper.floor(box.minZ);
		int maxZ = MathHelper.floor(box.maxZ);

		BlockPos.Mutable pos = new BlockPos.Mutable();
		for (int x = minX; x <= maxX; x++) {
			for (int y = minY; y <= maxY; y++) {
				for (int z = minZ; z <= maxZ; z++) {
					pos.set(x, y, z);
					if (entity.getEntityWorld().getBlockState(pos).isOf(Blocks.COBWEB)) {
						return true;
					}
				}
			}
		}
		return false;
	}

	/**
	 * True while a player is inside {@code reach} - by feet distance or by box distance. A
	 * player in a cobweb is skipped when {@code ignoreCobweb} is set, because the source lets
	 * a fake swing go out at a webbed enemy even in reach.
	 */
	private boolean isAnyEnemyInRange(double reach, boolean ignoreCobweb) {
		if (mc.player == null || mc.world == null) return false;
		Vec3d eye = mc.player.getEyePos();
		double reachSq = reach * reach;

		for (Entity entity : mc.world.getEntities()) {
			if (!(entity instanceof PlayerEntity living) || entity == mc.player || !living.isAlive()) continue;
			if (living.isSpectator()) continue;
			if (ignoreCobweb && isInCobweb(living)) continue;

			if (mc.player.distanceTo(living) <= reach
					|| distanceSqToBox(eye, living.getBoundingBox().expand(living.getTargetingMargin())) <= reachSq) {
				return true;
			}
		}
		return false;
	}

	/** Squared distance from a point to a box; zero inside it. The source's own measure. */
	private static double distanceSqToBox(Vec3d eye, Box box) {
		double dx = Math.max(0.0, Math.max(box.minX - eye.x, eye.x - box.maxX));
		double dy = Math.max(0.0, Math.max(box.minY - eye.y, eye.y - box.maxY));
		double dz = Math.max(0.0, Math.max(box.minZ - eye.z, eye.z - box.maxZ));
		return dx * dx + dy * dy + dz * dz;
	}
}
