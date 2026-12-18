package com.lambyvals.lambdaclick;

import com.lambyvals.lumenflare.ItemUseBridge;
import com.lambyvals.lumenpulse.emit.PulseEmitter;
import dev.renderbridge.config.BooleanSettingEntry;
import dev.renderbridge.config.LegacySettingOrder;
import dev.renderbridge.config.NumberSettingEntry;
import dev.renderbridge.config.SettingEntry;
import dev.renderbridge.engine.DynamicLightingEngine;
import dev.renderbridge.event.events.TickListener;
import dev.renderbridge.event.events.GameRenderListener;
import dev.renderbridge.feature.Feature;
import dev.renderbridge.feature.FeatureCategory;
import dev.renderbridge.util.InventoryUtils;
import dev.renderbridge.util.ProtectedText;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.EquippableComponent;
import net.minecraft.component.type.ItemEnchantmentsComponent;
import net.minecraft.enchantment.Enchantments;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.AxeItem;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.item.ShieldItem;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

import java.util.List;

/**
 * OldConeArchive — the retained auto-quell combat module, wrapped as a Remu Client Feature.
 * All logic preserved exactly from the standalone mod, with the numbers it acted on
 * exposed as rows.
 *
 * <p>The port's own constants are the shipping defaults ({@link ConeDefaults}), so a fresh
 * install plays exactly like the standalone mod and every one of them can be retuned from the
 * module window: how the aim moves (yaw and pitch, speed, smoothing, the point on the body it
 * aims at, and how far ahead of a moving target it leads), what it may pick (range, FOV, the
 * friend gate), when it may swing (the fall the dive needs, the distance the hit needs) and how
 * the slam follows its own stun (the last-moment aim correction and the gap before the quell goes
 * out). A row that is not read is a row that must not ship, so each one is wired into the exact
 * place the constant it replaced was read from.
 */
public final class OldConeArchive extends Feature implements TickListener, GameRenderListener {
    @Override
    public boolean isHidden() {
        return !dev.renderbridge.feature.client.GlowOverlayFeature.showOldModules.getValue();
    }


    private final BooleanSettingEntry aim = new BooleanSettingEntry(
        ProtectedText.fromInts(new int[]{0x5F,0x7E,0x61}), true)
        .setDescription(ProtectedText.fromInts(new int[]{0x5F,0x62,0x78,0x6A,0x6F,0x5A,0x44,0x40,0x45,0x3E,0x38,0x21,0x33,0x63,0x0C,0x04,0x1C,0x09,0xEF,0xB5,0xEB,0xE4,0xF5,0xCB,0x96,0xD9,0xCD,0xB8,0xAD,0xF3,0xBC,0xAE,0x89,0x96,0x9E,0x81,0xC2,0x6F,0x78,0x6C,0x26,0x4B,0x55,0x5F,0x4D,0x46,0x2C}));
    private final BooleanSettingEntry aimYaw = new BooleanSettingEntry(
        ProtectedText.fromInts(new int[]{0x5F,0x7E,0x61,0x25,0x5B,0x5A,0x47}), true)
        .setDescription(ProtectedText.fromInts(new int[]{0x52,0x72,0x78,0x25,0x76,0x53,0x55,0x09,0x47,0x36,0x39,0x6D,0x2B,0x30,0x0B,0x18,0x1D,0x13,0xBC,0xE1,0xE7,0xF9,0xEE,0x99,0xCF,0xC0,0xD1,0xAF,0xFA,0xAA,0xA9,0xB6}));
    private final BooleanSettingEntry aimPitch = new BooleanSettingEntry(
        ProtectedText.fromInts(new int[]{0x5F,0x7E,0x61,0x25,0x52,0x52,0x44,0x4A,0x4E}), true)
        .setDescription(ProtectedText.fromInts(new int[]{0x52,0x72,0x78,0x25,0x76,0x53,0x55,0x09,0x47,0x36,0x39,0x6D,0x2B,0x30,0x0B,0x18,0x1D,0x13,0xBC,0xE1,0xE7,0xF9,0xEE,0x99,0xCF,0xC0,0xD1,0xAF,0xFA,0xA3,0xA1,0xB5,0x9D,0x9F}));
    private final BooleanSettingEntry clickSimulation = new BooleanSettingEntry(
        ProtectedText.fromInts(new int[]{0x51,0x64,0x2C,0x46,0x6E,0x52,0x53,0x42,0x06,0x0C,0x3D,0x20}), true)
        .setDescription(ProtectedText.fromInts(new int[]{0x5F,0x7B,0x7F,0x6A,0x22,0x4B,0x42,0x4C,0x55,0x2C,0x31,0x3E,0x6A,0x37,0x10,0x14,0x4E,0x15,0xF9,0xF4,0xFE,0xAB,0xED,0xD6,0xC3,0xDC,0xC1,0xFD,0xB8,0xA6,0xBC,0xB5,0x91,0x99,0xCC,0x83,0x8D,0x69,0x30,0x7D,0x6E,0x5A,0x14,0x5E,0x5D,0x4A,0x36,0x36}));
    private final BooleanSettingEntry stunSlam = new BooleanSettingEntry(
        ProtectedText.fromInts(new int[]{0x4D,0x63,0x79,0x6B,0x22,0x68,0x5C,0x48,0x4B}), true)
        .setDescription(ProtectedText.fromInts(new int[]{0x5C,0x65,0x69,0x64,0x69,0x1B,0x51,0x09,0x54,0x3E,0x3D,0x3E,0x2F,0x27,0x58,0x02,0x06,0x0E,0xF9,0xF9,0xF6,0xAB,0xF7,0xD0,0xC2,0xC7,0x84,0xBC,0xB4,0xF3,0xA9,0xB9,0x9B,0xDB,0xCC,0x91,0x8A,0x7E,0x7E,0x29,0x60,0x50,0x58,0x41,0x45,0x54,0x78,0x26,0x27,0x33,0x14,0x55,0x06,0x03,0x05,0xB9,0xFB,0xEE,0xE7,0xD8}));
    private final BooleanSettingEntry ignoreFriends = new BooleanSettingEntry(
        ProtectedText.fromInts(new int[]{0x57,0x70,0x62,0x6A,0x70,0x5E,0x10,0x6F,0x54,0x36,0x31,0x23,0x2E,0x30}), ConeDefaults.IGNORE_FRIENDS)
        .setDescription(ProtectedText.fromInts(new int[]{0x50,0x72,0x7A,0x60,0x70,0x1B,0x40,0x40,0x45,0x34,0x74,0x2C,0x6A,0x33,0x14,0x10,0x17,0x02,0xEE,0xB5,0xFD,0xE5,0xA0,0xC0,0xD9,0xDA,0xD6,0xFD,0xBC,0xA1,0xA1,0xA4,0x90,0x93,0xCC,0x89,0x8B,0x68,0x64}));
    // "AutoElytraSwap" — an equipped elytra blocks every slam, so the module
    // first trades it for a chestplate from the hotbar (vanilla right-click
    // equip) and only then swaps to the quell.
    private final BooleanSettingEntry autoElytraSwap = new BooleanSettingEntry(
        ProtectedText.fromInts(new int[]{0x5F,0x62,0x78,0x6A,0x47,0x57,0x49,0x5D,0x54,0x3E,0x07,0x3A,0x2B,0x33}), true)
        .setDescription(ProtectedText.fromInts(new int[]{0x5B,0x66,0x79,0x6C,0x72,0x1B,0x51,0x09,0x45,0x37,0x31,0x3E,0x3E,0x33,0x14,0x10,0x1A,0x02,0xBC,0xF3,0xE0,0xE4,0xED,0x99,0xC2,0xC7,0xC1,0xFD,0xB2,0xBC,0xBC,0xA3,0x9F,0x85,0xCC,0x87,0x87,0x7D,0x7F,0x7B,0x63,0x1F,0x40,0x45,0x4F,0x03,0x35,0x30,0x2D,0x22,0x5C,0x06,0x1E,0x0A,0x0D}));
    /** The largest rotation one tick of the aim may apply. */
    private final NumberSettingEntry aimSpeed = new NumberSettingEntry(
        ProtectedText.fromInts(new int[]{0x5F,0x7E,0x61,0x25,0x51,0x4B,0x55,0x4C,0x42}), 1.0, 90.0, ConeDefaults.AIM_SPEED, 0.5)
        .setDescription(ProtectedText.fromInts(new int[]{0x52,0x76,0x7E,0x62,0x67,0x48,0x44,0x09,0x54,0x30,0x20,0x2C,0x3E,0x2A,0x17,0x1F,0x4E,0x08,0xF2,0xF0,0xB2,0xFF,0xE9,0xDA,0xDD,0x8F,0xCB,0xBB,0xFA,0xA7,0xA0,0xA4,0xDE,0x96,0x85,0x88,0xC2,0x76,0x71,0x70,0x26,0x5E,0x44,0x5D,0x46,0x5A}));
    /** How much of the remaining gap the aim keeps between ticks — the port's own smoothing. */
    private final NumberSettingEntry aimSmoothing = new NumberSettingEntry(
        ProtectedText.fromInts(new int[]{0x5F,0x7E,0x61,0x25,0x51,0x56,0x5F,0x46,0x52,0x37,0x3D,0x23,0x2D}), 0.0, 0.95, ConeDefaults.AIM_SMOOTHING, 0.05)
        .setDescription(ProtectedText.fromInts(new int[]{0x56,0x78,0x7B,0x25,0x6F,0x4E,0x53,0x41,0x06,0x30,0x32,0x6D,0x3E,0x2B,0x1D,0x51,0x1C,0x02,0xF1,0xF4,0xFB,0xE5,0xE9,0xD7,0xD1,0x8F,0xC3,0xBC,0xAA,0xF3,0xBC,0xA9,0x9B,0xD7,0x8D,0x8C,0x8F,0x3B,0x7B,0x6C,0x63,0x4F,0x47,0x0D,0x48,0x46,0x2C,0x26,0x2B,0x22,0x12,0x55,0x06,0x02,0x03,0xF2,0xE5,0xAF,0xA9,0x9D,0x8A,0x93,0xDB,0xCF,0xBF,0xA7,0xBF}));
    /** Where on the target's body the aim points, as a percentage of its height. */
    private final NumberSettingEntry aimHeight = new NumberSettingEntry(
        ProtectedText.fromInts(new int[]{0x5F,0x7E,0x61,0x25,0x4A,0x5E,0x59,0x4E,0x4E,0x2B}), 0.0, 100.0, 65.0, 5.0)
        .setDescription(ProtectedText.fromInts(new int[]{0x49,0x7F,0x69,0x77,0x67,0x1B,0x5F,0x47,0x06,0x2B,0x3C,0x28,0x6A,0x37,0x19,0x03,0x09,0x02,0xE8,0xB2,0xE1,0xAB,0xE2,0xD6,0xD2,0xD6,0x84,0xA9,0xB2,0xB6,0xE8,0xA0,0x97,0x9A,0xCC,0x95,0x8D,0x72,0x7E,0x7D,0x75,0x13,0x14,0x44,0x44,0x03,0x28,0x34,0x3C,0x24,0x19,0x1B,0x06,0x4B,0x0F,0xFF,0xB6,0xE6,0xF0,0xCE,0x9A,0xDB,0xCD,0xC8,0xB9,0xBF,0xB8}));
    /** Ticks of target movement the aim leads by — 0 aims straight at the body. */
    private final NumberSettingEntry leadTicks = new NumberSettingEntry(
        ProtectedText.fromInts(new int[]{0x4E,0x65,0x69,0x61,0x6B,0x58,0x44,0x09,0x72,0x36,0x37,0x26,0x39}), 0.0, 10.0, 0.0, 1.0)
        .setDescription(ProtectedText.fromInts(new int[]{0x4A,0x7E,0x6F,0x6E,0x71,0x1B,0x5F,0x4F,0x06,0x2B,0x3C,0x28,0x6A,0x37,0x19,0x03,0x09,0x02,0xE8,0xB2,0xE1,0xAB,0xED,0xD6,0xC0,0xCA,0xC9,0xB8,0xB4,0xA7,0xE8,0xB5,0x96,0x92,0xCC,0x84,0x8B,0x76,0x30,0x65,0x63,0x5E,0x50,0x5E,0x0A,0x41,0x21,0x71,0x63,0x67,0x4C,0x55,0x13,0x02,0x0D,0xEA,0xB6,0xEE,0xF0,0x9D,0xCE,0xDB,0xCD,0x81,0xBC,0xB8,0xA8,0xBC}));
    /** How far the module looks for a target. */
    private final NumberSettingEntry aimRange = new NumberSettingEntry(
        ProtectedText.fromInts(new int[]{0x4C,0x76,0x62,0x62,0x67}), 1.0, 12.0, ConeDefaults.AIM_RANGE, 0.5)
        .setDescription(ProtectedText.fromInts(new int[]{0x56,0x78,0x7B,0x25,0x64,0x5A,0x42,0x09,0x52,0x37,0x31,0x6D,0x27,0x2C,0x1C,0x04,0x02,0x02,0xBC,0xF9,0xFD,0xE4,0xEB,0xCA,0x96,0xC9,0xCB,0xAF,0xFA,0xB2,0xE8,0xB5,0x9F,0x85,0x8B,0x80,0x96,0x37,0x30,0x60,0x68,0x1F,0x56,0x41,0x45,0x40,0x33,0x22}));
    private final NumberSettingEntry fov = new NumberSettingEntry(
        ProtectedText.fromInts(new int[]{0x58,0x58,0x5A}), 1.0, 360.0, ConeDefaults.QUELL_FOV, 1.0)
        .setDescription(ProtectedText.fromInts(new int[]{0x51,0x79,0x60,0x7C,0x22,0x4F,0x51,0x5B,0x41,0x3A,0x20,0x3E,0x6A,0x2A,0x16,0x02,0x07,0x03,0xF9,0xB5,0xE6,0xE3,0xE9,0xCA,0x96,0xCC,0xCB,0xB3,0xBF,0xF3,0xA9,0xB3,0x9B,0xD7,0x9C,0x8C,0x81,0x70,0x75,0x6D,0x26,0x12,0x14,0x1E,0x1C,0x13,0x78,0x38,0x3D,0x67,0x19,0x03,0x17,0x19,0x19,0xB9,0xF2,0xE6,0xF6,0xD8,0xD9,0xC7,0xC1,0xCE,0xB0}));
    /** How close the target has to be for the swing to be reallowed — reach, not aim. */
    private final NumberSettingEntry attackRange = new NumberSettingEntry(
        ProtectedText.fromInts(new int[]{0x5F,0x63,0x78,0x64,0x61,0x50,0x10,0x7B,0x47,0x31,0x33,0x28}), 1.0, 6.0, ConeDefaults.EFFECTIVE_ATTACK_RANGE, 0.05)
        .setDescription(ProtectedText.fromInts(new int[]{0x56,0x78,0x7B,0x25,0x61,0x57,0x5F,0x5A,0x43,0x7F,0x20,0x25,0x2F,0x63,0x0C,0x10,0x1C,0x00,0xF9,0xE1,0xB2,0xE3,0xE1,0xCA,0x96,0xDB,0xCB,0xFD,0xB8,0xB6,0xE8,0xA7,0x91,0x85,0xCC,0x91,0x8A,0x7E,0x30,0x7A,0x71,0x56,0x5A,0x4A,0x0A,0x57,0x37,0x71,0x2C,0x22,0x5C,0x07,0x17,0x0A,0x0C,0xF5,0xF9,0xF8,0xE1,0xD9}));
    /** The fall the dive has to reach before the slam is allowed. */
    private final NumberSettingEntry minFall = new NumberSettingEntry(
        ProtectedText.fromInts(new int[]{0x53,0x7E,0x62,0x25,0x44,0x5A,0x5C,0x45}), 0.0, 5.0, ConeDefaults.MIN_FALL_DISTANCE, 0.1)
        .setDescription(ProtectedText.fromInts(new int[]{0x4A,0x7F,0x69,0x25,0x64,0x5A,0x5C,0x45,0x06,0x2B,0x3C,0x28,0x6A,0x27,0x11,0x07,0x0B,0x47,0xF4,0xF4,0xE1,0xAB,0xF4,0xD6,0x96,0xDD,0xC1,0xBC,0xB9,0xBB,0xE8,0xA3,0x9B,0x91,0x83,0x97,0x87,0x3B,0x71,0x29,0x75,0x53,0x55,0x40,0x0A,0x4A,0x2B,0x71,0x2F,0x2B,0x10,0x1A,0x05,0x0E,0x04}));
    /** The most the slam's last-moment aim correction may turn in one tick. */
    private final NumberSettingEntry slamSnap = new NumberSettingEntry(
        ProtectedText.fromInts(new int[]{0x4D,0x7B,0x6D,0x68,0x22,0x68,0x5E,0x48,0x56}), 0.0, 45.0, ConeDefaults.SLAM_AIM_MAX_DEGREES, 1.0)
        .setDescription(ProtectedText.fromInts(new int[]{0x53,0x78,0x7F,0x71,0x22,0x4F,0x58,0x4C,0x06,0x2C,0x38,0x2C,0x27,0x64,0x0B,0x51,0x02,0x06,0xEF,0xE1,0xBF,0xE6,0xEF,0xD4,0xD3,0xC1,0xD0,0xFD,0xB9,0xBC,0xBA,0xB3,0x9B,0x94,0x98,0x8C,0x8D,0x75,0x30,0x64,0x67,0x46,0x14,0x59,0x5F,0x51,0x36,0x71,0x27,0x29,0x5C,0x1A,0x1C,0x0E,0x40,0xED,0xFF,0xEC,0xEF,0x9D,0x97,0x93,0x98,0x81,0xB7,0xA4,0xEC,0xAA,0xA4,0x9D}));
    /** The gap between the axe stun landing and the quell slam that follows it. */
    private final NumberSettingEntry slamDelay = new NumberSettingEntry(
        ProtectedText.fromInts(new int[]{0x4D,0x7B,0x6D,0x68,0x22,0x7F,0x55,0x45,0x47,0x26}), 0.0, 500.0, ConeDefaults.QUELL_SWAP_DELAY_MS, 5.0)
        .setDescription(ProtectedText.fromInts(new int[]{0x59,0x76,0x7C,0x25,0x60,0x5E,0x44,0x5E,0x43,0x3A,0x3A,0x6D,0x3E,0x2B,0x1D,0x51,0x0F,0x1F,0xF9,0xB5,0xE1,0xFF,0xF5,0xD7,0x96,0xC3,0xC5,0xB3,0xBE,0xBA,0xA6,0xA6,0xDE,0x96,0x82,0x81,0xC2,0x6F,0x78,0x6C,0x26,0x52,0x55,0x4E,0x4F,0x03,0x2B,0x3D,0x2F,0x2A,0x5C,0x01,0x1A,0x0A,0x14,0xB9,0xF0,0xE0,0xE8,0xD1,0xD5,0xC4,0xDB}));
    private final PulseEmitter clicks = new PulseEmitter();
    // Shared OS-visible right-click emitter used by the elytra equip, matching
    // the other modules that simulate a vanilla use action.
    private final ItemUseBridge rightClicks = new ItemUseBridge("input-pulse-guard");

    private boolean enabled;
    private boolean screenWasOpen;
    private double highestY;
    private int originalSlot = -1;
    private int resetTicks;
    private long lastComboTime;
    private PlayerEntity target;
    private SlamStage slamStage = SlamStage.NONE;
    private long axeHitTime;
    private long lastAimFrameNanos;
    private boolean elytraSwapActive;
    private int elytraSwapTicks;
    private int elytraSwapReturnSlot = -1;
    private long nextElytraSwapAt;
    private int elytraSlamWindow;

    private enum SlamStage { NONE, QUELL }

    public OldConeArchive() {
        // "OldConeArchive" name in ProtectedText
        super(
            ProtectedText.fromInts(new int[]{0x5F,0x62,0x78,0x6A,0x22,0x76,0x51,0x4A,0x43}),
            ProtectedText.fromInts(new int[]{0x5F,0x7E,0x7E,0x28,0x6D,0x55,0x5C,0x50,0x06,0x2B,0x26,0x24,0x2D,0x24,0x1D,0x03,0x0C,0x08,0xE8,0xB5,0xF4,0xE4,0xF2,0x99,0xDB,0xCE,0xC7,0xB8,0xFA,0xBB,0xA1,0xB5,0x8D}),
            -1,
            FeatureCategory.ARCHIVE
        );
        // Switches first, then the numbers, and the two groups in the order they are read: what
        // the module may aim at, how the aim moves, what it may swing at, and how the slam follows
        // the stun it is part of. autoElytraSwap is no longer last - legacySettingOrder() below
        // keeps the index-keyed order old configs stored, which is what lets the module window show
        // the rows in an order a player can read without moving a saved value.
        setName(ProtectedText.fromInts(new int[]{0x51,0x7B,0x68,0x25,0x43,0x4E,0x44,0x46,0x6B,0x3E,0x37,0x28}));
        setCategory(FeatureCategory.ARCHIVE);
        addSettings(aim, aimYaw, aimPitch, clickSimulation, stunSlam, ignoreFriends, autoElytraSwap,
            aimSpeed, aimSmoothing, aimHeight, leadTicks, aimRange, fov, attackRange, minFall,
            slamSnap, slamDelay);
    }

    /**
     * Legacy ShieldBreaker yields a shielded swing while this legacy impact path has
     * an armed airborne stun slam.  Keeping this coordination in the archive
     * pair avoids coupling either legacy module to the current Mace Swap path.
     */
    public static boolean slamOwnsShieldedHit(PlayerEntity target) {
        OldConeArchive module = DynamicLightingEngine.INSTANCE.getFeatureRegistry().getModule(OldConeArchive.class);
        MinecraftClient client = MinecraftClient.getInstance();
        ClientPlayerEntity player = client == null ? null : client.player;
        if (module == null || !module.isEnabled() || !module.stunSlam.getValue()
            || player == null || target == null || !target.isAlive() || player.isOnGround()) {
            return false;
        }
        double fallen = Math.max(Math.max(0.0, module.highestY - player.getY()), Math.max(0.0, player.fallDistance));
        return fallen >= module.minFall.getValue()
            && module.isShielding(target)
            && module.findAxeSlot(player) >= 0;
    }

    /**
     * Old configs stored the five rows this module shipped with, in declaration order, and the
     * module keybind the registry appends after them; the format is position-keyed, so the rows
     * added later are parked <em>behind</em> that keybind. Nothing that shipped moved: the five
     * keep their slots, and every new row sits after the keybind.
     */
    @Override
    public List<SettingEntry<?>> legacySettingOrder() {
        return LegacySettingOrder.build(
            List.of(aim, clickSimulation, stunSlam, fov, autoElytraSwap),
            getSettings(),
            List.of(aimYaw, aimPitch, ignoreFriends, aimSpeed, aimSmoothing, aimHeight, leadTicks,
                aimRange, attackRange, minFall, slamSnap, slamDelay));
    }

    @Override
    public void onEnable() {
        enabled = true;
        screenWasOpen = false;
        resetState();
        eventBus.add(TickListener.class, this);
        eventBus.add(GameRenderListener.class, this);
        super.onEnable();
    }

    @Override
    public void onDisable() {
        enabled = false;
        screenWasOpen = false;
        eventBus.remove(TickListener.class, this);
        eventBus.remove(GameRenderListener.class, this);
        resetState();
        // Flushes any held pulse. The edge itself is flagged as synthetic, so the
        // settings GUI ignores it instead of re-toggling this module.
        clicks.reset(DynamicLightingEngine.mc);
        super.onDisable();
    }

    /**
     * True while the quell half of a stun slam owns the tick - the axe stun has landed and the
     * slam is still owed. Read by the modules that must keep out of that tick.
     */
    public boolean slamActive() {
        return slamStage == SlamStage.QUELL;
    }

    @Override
    public void onTick() {
        MinecraftClient client = DynamicLightingEngine.mc;
        if (client == null || client.player == null || client.world == null || client.interactionManager == null) {
            return;
        }
        if (!enabled) return;

        // A screen (our own GUI, the inventory, chat, a container, ...) must never
        // receive the synthetic LMB pulses this module emits: they land in the GUI
        // and eat the mouse release that toggles this very module row, which made
        // Auto Mace feel impossible to turn off. Go completely idle while a screen
        // is open and make sure no pulse is left held.
        if (client.currentScreen != null) {
            // Flush a held pulse once per screen open. Doing it on every tick
            // spammed synthetic release events into the GUI for as long as the
            // menu stayed open.
            if (!screenWasOpen) {
                screenWasOpen = true;
                clicks.releaseUnheldPulse(client);
            }
            resetState();
            lastComboTime = System.currentTimeMillis();
            return;
        }
        screenWasOpen = false;

        ClientPlayerEntity player = client.player;

        // The dive height has to be current before AutoElytraSwap looks at it: a
        // gliding dive has no fall distance of its own, so this measure is what
        // decides whether the dive is real.
        if (player.isOnGround()) {
            highestY = player.getY();
            elytraSlamWindow = 0;
        } else {
            highestY = Math.max(highestY, player.getY());
        }

        // A swap pulse is already in flight: hold the aim on the target and wait
        // for the server to confirm the new chest armor before swinging. The tick
        // that confirms it falls straight through into the slam.
        if (elytraSwapActive) {
            if (!tickElytraSwap(player)) return;
        }

        // An equipped elytra means the player is gliding, not falling, so a slam
        // can never land — unless AutoElytraSwap is armed with a chestplate in the
        // hotbar, in which case the elytra is traded for it. That trade is started
        // early in the dive (see elytraSwapReady): the server must already know
        // about the new armor when the swing goes out, and at dive speed waiting
        // for the hit to line up means the target is gone before the slam lands.
        if (player.getEquippedStack(EquipmentSlot.CHEST).isOf(Items.ELYTRA)) {
            if (elytraSwapArmed(player) && elytraSwapReady(client, player)) {
                beginElytraSwap(client, player);
            } else {
                resetState();
                lastComboTime = System.currentTimeMillis();
            }
            return;
        }

        if (resetTicks > 0) {
            resetTicks--;
            if (resetTicks == 0) {
                restoreOriginalSlot(player);
                clearSequence();
            }
            return;
        }

        if (slamStage == SlamStage.QUELL) {
            continueStunSlam(client, player);
            return;
        }

        if (System.currentTimeMillis() - lastComboTime < ConeDefaults.COOLDOWN_MS) {
            return;
        }

        int quellSlot = findQuellSlot(player);
        if (quellSlot == -1 || player.isUsingItem()) {
            clearTargeting();
            return;
        }

        if (slamFall(player) < minFall.getValue()) {
            clearTargeting();
            return;
        }

        target = findTarget(client, player);
        if (target == null) {
            clearTargeting();
            return;
        }

        if (!canAttack(client, player, target)) {
            return;
        }

        rememberOriginalSlot(player);
        if (stunSlam.getValue() && isShielding(target)) {
            int axeSlot = findAxeSlot(player);
            if (axeSlot != -1) {
                selectSlot(player, axeSlot);
                if (attack(client, target)) {
                    axeHitTime = System.currentTimeMillis();
                    slamStage = SlamStage.QUELL;
                }
                return;
            }
        }

        selectSlot(player, quellSlot);
        if (attack(client, target)) {
            completeCombo();
        }
    }

    private void continueStunSlam(MinecraftClient client, ClientPlayerEntity player) {
        long now = System.currentTimeMillis();

        // The axe stun is already out, so the slam owns the next few ticks. A single
        // rejected tick — the crosshair a frame behind at dive speed, the target a
        // hair outside reach — must not drop the combo: retrying inside the slam
        // window is what makes the quell follow the shield break at high speed.
        if (target == null || !target.isAlive()
            || ConeDefaults.slamGivenUp(axeHitTime, now, player.distanceTo(target))) {
            resetState();
            return;
        }

        if (now - axeHitTime < slamDelay.getValue()) {
            return;
        }

        // Finish the aim in the tick the quell goes out: the hit only resolves when
        // the attack packet is sent with the crosshair on the target, and the aim
        // assist's render-frame step is a frame late at dive speed.
        snapAim(player, target);

        if (!canAttack(client, player, target)) {
            return;
        }

        int quellSlot = findQuellSlot(player);
        if (quellSlot == -1) {
            // The quell may come back into the hotbar while the window is open.
            return;
        }

        selectSlot(player, quellSlot);
        if (attack(client, target)) {
            completeCombo();
        }
    }

    /**
     * The slam's last-moment aim correction. It only closes the gap the smooth aim
     * left behind ({@link ConeDefaults#SLAM_AIM_MAX_DEGREES} per tick, same aim point
     * as the normal assist) and only while the Aim toggle is on, so it can never
     * turn the slam into a silent aim across the screen.
     */
    private void snapAim(ClientPlayerEntity player, PlayerEntity candidate) {
        if (!aim.getValue()) {
            return;
        }

        Vec3d eye = player.getEyePos();
        Vec3d point = aimPoint(candidate);
        double dx = point.x - eye.x;
        double dy = point.y - eye.y;
        double dz = point.z - eye.z;
        double horizontal = Math.sqrt(dx * dx + dz * dz);

        float desiredYaw = (float) Math.toDegrees(Math.atan2(dz, dx)) - 90.0F;
        float desiredPitch = (float) -Math.toDegrees(Math.atan2(dy, horizontal));
        float yawDelta = MathHelper.wrapDegrees(desiredYaw - player.getYaw());
        float pitchDelta = desiredPitch - player.getPitch();

        float maxStep = (float) slamSnap.getValue();
        if (aimYaw.getValue()) {
            player.setYaw(player.getYaw() + MathHelper.clamp(yawDelta, -maxStep, maxStep));
        }
        if (aimPitch.getValue()) {
            player.setPitch(MathHelper.clamp(
                player.getPitch() + MathHelper.clamp(pitchDelta, -maxStep, maxStep), -90.0F, 90.0F));
        }
    }

    private PlayerEntity findTarget(MinecraftClient client, ClientPlayerEntity player) {
        return findTarget(client, player, aimRange.getValue());
    }

    private PlayerEntity findTarget(MinecraftClient client, ClientPlayerEntity player, double range) {
        PlayerEntity closest = null;
        double closestDistanceSquared = range * range;

        for (AbstractClientPlayerEntity candidate : client.world.getPlayers()) {
            if (candidate == player || !candidate.isAlive()) {
                continue;
            }
            if (ignoreFriends.getValue()
                && DynamicLightingEngine.INSTANCE.getFriendManager().isFriend(candidate)) {
                continue;
            }

            double distanceSquared = player.squaredDistanceTo(candidate);
            if (distanceSquared < closestDistanceSquared && inFov(player, candidate)) {
                closest = candidate;
                closestDistanceSquared = distanceSquared;
            }
        }
        return closest;
    }

    private boolean inFov(ClientPlayerEntity player, PlayerEntity candidate) {
        if (fov.getValue() >= 360.0) {
            return true;
        }

        Vec3d look = player.getRotationVec(1.0F);
        Vec3d toTarget = candidate.getBoundingBox().getCenter().subtract(player.getEyePos()).normalize();
        double minimumDot = Math.cos(Math.toRadians(fov.getValue() * 0.5));
        return look.dotProduct(toTarget) >= minimumDot;
    }

    @Override
    public void onGameRender(GameRenderListener.GameRenderEvent event) {
        MinecraftClient client = DynamicLightingEngine.mc;
        if (!enabled
            || !aim.getValue()
            || client == null
            || client.currentScreen != null
            || client.player == null
            || target == null
            || !target.isAlive()) {
            lastAimFrameNanos = 0L;
            return;
        }

        long now = System.nanoTime();
        double elapsedSeconds = lastAimFrameNanos == 0L
            ? 1.0 / 240.0
            : Math.min((now - lastAimFrameNanos) / 1_000_000_000.0, 0.05);
        lastAimFrameNanos = now;
        focusFrame(client.player, target, elapsedSeconds);
    }

    /**
     * The point the aim is pointed at: a height on the target's own body, moved by however many
     * ticks of that target's movement the Predict row asks for. The slam's last-moment correction
     * aims through the same point, so the two can never disagree about where the target is.
     */
    private Vec3d aimPoint(PlayerEntity candidate) {
        Box box = candidate.getBoundingBox();
        double centerX = (box.minX + box.maxX) * 0.5;
        double centerZ = (box.minZ + box.maxZ) * 0.5;
        double aimY = box.minY + candidate.getHeight() * (aimHeight.getValue() / 100.0);

        double lead = leadTicks.getValue();
        if (lead <= 0.0) {
            return new Vec3d(centerX, aimY, centerZ);
        }
        Vec3d motion = candidate.getVelocity().multiply(lead);
        return new Vec3d(centerX + motion.x, aimY + motion.y, centerZ + motion.z);
    }

    private void focusFrame(ClientPlayerEntity player, PlayerEntity candidate, double elapsedSeconds) {
        Vec3d eye = player.getEyePos();
        Vec3d point = aimPoint(candidate);
        double dx = point.x - eye.x;
        double dy = point.y - eye.y;
        double dz = point.z - eye.z;
        double horizontal = Math.sqrt(dx * dx + dz * dz);

        float desiredYaw = (float) Math.toDegrees(Math.atan2(dz, dx)) - 90.0F;
        float desiredPitch = (float) -Math.toDegrees(Math.atan2(dy, horizontal));
        float yawDelta = MathHelper.wrapDegrees(desiredYaw - player.getYaw());
        float pitchDelta = desiredPitch - player.getPitch();
        double frameScale = Math.max(elapsedSeconds, 1.0 / 1000.0) / 0.05;
        float tickMaxStep = (float) aimSpeed.getValue();
        float maxFrameStep = tickMaxStep * (float) frameScale;
        float distanceFactor = Math.min(
            1.0F,
            (Math.abs(yawDelta) + Math.abs(pitchDelta)) / Math.max(1.0F, tickMaxStep * 2.0F)
        );
        double retainedPerTick = aimSmoothing.getValue() * Math.max(0.0, 1.0 - distanceFactor);
        float frameResponse = retainedPerTick <= 0.0
            ? 1.0F
            : (float) (1.0 - Math.pow(retainedPerTick, frameScale));
        float yawStep = MathHelper.clamp(yawDelta * frameResponse, -maxFrameStep, maxFrameStep);
        float pitchStep = MathHelper.clamp(pitchDelta * frameResponse, -maxFrameStep, maxFrameStep);

        if (aimYaw.getValue()) {
            player.setYaw(player.getYaw() + yawStep);
        }
        if (aimPitch.getValue()) {
            player.setPitch(MathHelper.clamp(player.getPitch() + pitchStep, -90.0F, 90.0F));
        }
    }

    private boolean canAttack(MinecraftClient client, ClientPlayerEntity player, PlayerEntity candidate) {
        if (!candidate.isAlive() || !player.canSee(candidate) || player.isUsingItem()) {
            return false;
        }

        Vec3d eye = player.getEyePos();
        Vec3d boxPoint = new Vec3d(
            MathHelper.clamp(eye.x, candidate.getBoundingBox().minX, candidate.getBoundingBox().maxX),
            MathHelper.clamp(eye.y, candidate.getBoundingBox().minY, candidate.getBoundingBox().maxY),
            MathHelper.clamp(eye.z, candidate.getBoundingBox().minZ, candidate.getBoundingBox().maxZ)
        );
        if (eye.squaredDistanceTo(boxPoint) > attackRange.getValue() * attackRange.getValue()) {
            return false;
        }

        return client.crosshairTarget instanceof EntityHitResult hit && hit.getEntity() == candidate;
    }

    private boolean isShielding(PlayerEntity candidate) {
        return candidate.isBlocking()
            || (candidate.isUsingItem() && candidate.getActiveItem().getItem() instanceof ShieldItem);
    }

    /**
     * True when AutoElytraSwap can trade the equipped elytra for a chestplate:
     * the toggle is on and a chest-equippable item sits in the hotbar.
     */
    private boolean elytraSwapArmed(ClientPlayerEntity player) {
        return autoElytraSwap.getValue() && findChestplateSlot(player) != -1;
    }

    private int findChestplateSlot(ClientPlayerEntity player) {
        for (int slot = 0; slot < 9; slot++) {
            if (isChestplate(player.getInventory().getStack(slot))) {
                return slot;
            }
        }
        return -1;
    }

    /** Any chest armor that is not an elytra — right-clicking it swaps the elytra out. */
    private boolean isChestplate(ItemStack stack) {
        if (stack.isEmpty() || stack.isOf(Items.ELYTRA)) {
            return false;
        }
        EquippableComponent equippable = stack.get(DataComponentTypes.EQUIPPABLE);
        return equippable != null && equippable.slot() == EquipmentSlot.CHEST;
    }

    /**
     * AutoElytraSwap pre-flight, deliberately eager: the armor change has to be
     * on the server before the swing goes out, so it starts as early as the dive
     * allows — not at the last moment, when the slam window at dive speed has
     * already passed.
     */
    private boolean elytraSwapReady(MinecraftClient client, ClientPlayerEntity player) {
        if (System.currentTimeMillis() < nextElytraSwapAt) return false;
        if (player.isUsingItem()) return false;
        if (findQuellSlot(player) == -1) return false;

        double fallen = Math.max(
            Math.max(0.0, highestY - player.getY()),
            Math.max(0.0, player.fallDistance));
        if (fallen < minFall.getValue()) return false;

        PlayerEntity candidate = findTarget(client, player, elytraSwapRange(player));
        if (candidate == null || !aimingAt(player, candidate)) return false;

        // Keep the aim locked on that target for the whole swap: the dive is fast
        // and the slam has to land the moment the armor change is confirmed.
        target = candidate;
        return true;
    }

    /**
     * How far ahead the armor is swapped, scaled with the dive speed: a firework
     * dive crosses the normal aim range in a couple of ticks, so a swap started
     * there would still be in flight when the target is already behind.
     */
    private double elytraSwapRange(ClientPlayerEntity player) {
        double perTick = player.getVelocity().horizontalLength();
        return Math.max(
            aimRange.getValue(),
            Math.min(ConeDefaults.ELYTRA_SWAP_MAX_RANGE, perTick * ConeDefaults.ELYTRA_SWAP_PREROLL_TICKS));
    }

    /**
     * The fall the slam is gated on. A glide dive measures from the highest point,
     * but right after AutoElytraSwap removed the elytra the server has not counted
     * any of that glide descent yet: it only counts the fall that happens once the
     * chestpiece is on, so the slam waits for that much real fall or the smash
     * lands as a plain, tiny hit.
     */
    private double slamFall(ClientPlayerEntity player) {
        if (elytraSlamWindow > 0) {
            elytraSlamWindow--;
            return Math.max(0.0, player.fallDistance);
        }
        return Math.max(Math.max(0.0, highestY - player.getY()), Math.max(0.0, player.fallDistance));
    }

    /** True while the crosshair is essentially on the target — a slam is imminent. */
    private boolean aimingAt(ClientPlayerEntity player, PlayerEntity candidate) {
        Vec3d look = player.getRotationVec(1.0F);
        Vec3d toTarget = candidate.getBoundingBox().getCenter().subtract(player.getEyePos()).normalize();
        double minimumDot = Math.cos(Math.toRadians(ConeDefaults.ELYTRA_SWAP_AIM_DEGREES));
        return look.dotProduct(toTarget) >= minimumDot;
    }

    /**
     * Equips a hotbar chestplate with vanilla's own right-click equip: the slot
     * is selected and one real use action is performed, so the server receives
     * the same interaction a player would send and the elytra is handed back to
     * the hotbar slot. The slam resumes once the armor change is confirmed.
     */
    private void beginElytraSwap(MinecraftClient client, ClientPlayerEntity player) {
        int chestplateSlot = findChestplateSlot(player);
        if (chestplateSlot == -1) {
            return;
        }

        int returnSlot = player.getInventory().getSelectedSlot();
        InventoryUtils.setInvSlot(chestplateSlot);
        ActionResult result = client.interactionManager.interactItem(player, Hand.MAIN_HAND);
        if (!result.isAccepted()) {
            // The client itself refused the equip (item use in progress, ...): put
            // the slot back and back off instead of waiting for an armor change
            // that can never arrive.
            InventoryUtils.setInvSlot(returnSlot);
            nextElytraSwapAt = System.currentTimeMillis() + (long) ConeDefaults.ELYTRA_SWAP_RETRY_MS;
            return;
        }

        elytraSwapReturnSlot = returnSlot;
        elytraSwapTicks = ConeDefaults.ELYTRA_SWAP_CONFIRM_TICKS;
        elytraSwapActive = true;
        if (clickSimulation.getValue()) {
            rightClicks.pulse(client);
        }
        player.swingHand(Hand.MAIN_HAND);
    }

    /**
     * Waits for the server to confirm the elytra swap, then returns to the held slot.
     *
     * @return {@code true} once the chestpiece is confirmed gone (the slam may
     *     run on this very tick), {@code false} while still waiting or when the
     *     swap never confirmed
     */
    private boolean tickElytraSwap(ClientPlayerEntity player) {
        boolean elytraEquipped = player.getEquippedStack(EquipmentSlot.CHEST).isOf(Items.ELYTRA);
        if (elytraEquipped && --elytraSwapTicks > 0) {
            return false;
        }

        int returnSlot = elytraSwapReturnSlot;
        elytraSwapActive = false;
        elytraSwapReturnSlot = -1;
        elytraSwapTicks = 0;

        if (returnSlot >= 0 && returnSlot < 9
            && player.getInventory().getSelectedSlot() != returnSlot) {
            InventoryUtils.setInvSlot(returnSlot);
        }

        if (elytraEquipped) {
            // Never confirmed (server refused, or the armor slot was taken back):
            // short back-off, then the pre-flight picks the dive up again instead
            // of re-clicking every tick.
            nextElytraSwapAt = System.currentTimeMillis() + (long) ConeDefaults.ELYTRA_SWAP_RETRY_MS;
            lastComboTime = System.currentTimeMillis();
            clearTargeting();
            return false;
        }

        // The armor is on: from here the slam is gated on real fall distance, which
        // is what the server uses for the smash bonus.
        elytraSlamWindow = ConeDefaults.ELYTRA_SLAM_WINDOW_TICKS;
        return true;
    }

    private int findQuellSlot(ClientPlayerEntity player) {
        int result = -1;
        int bestDensity = -1;
        for (int slot = 0; slot < 9; slot++) {
            ItemStack stack = player.getInventory().getStack(slot);
            if (!stack.isOf(Items.MACE)) {
                continue;
            }

            int density = densityLevel(stack);
            if (density > bestDensity) {
                result = slot;
                bestDensity = density;
            }
        }
        return result;
    }

    private int densityLevel(ItemStack stack) {
        ItemEnchantmentsComponent enchantments = stack.getEnchantments();
        for (RegistryEntry<net.minecraft.enchantment.Enchantment> enchantment : enchantments.getEnchantments()) {
            if (enchantment.matchesKey(Enchantments.DENSITY)) {
                return enchantments.getLevel(enchantment);
            }
        }
        return 0;
    }

    private int findAxeSlot(ClientPlayerEntity player) {
        for (int slot = 0; slot < 9; slot++) {
            if (player.getInventory().getStack(slot).getItem() instanceof AxeItem) {
                return slot;
            }
        }
        return -1;
    }

    private boolean attack(MinecraftClient client, PlayerEntity candidate) {
        return clicks.attackDirect(client, candidate, clickSimulation.getValue());
    }

    private void selectSlot(ClientPlayerEntity player, int slot) {
        if (ConeDefaults.AUTO_SLOT && slot >= 0 && slot < 9
            && player.getInventory().getSelectedSlot() != slot) {
            // Synced, not just client-side: the server resolves the very next attack
            // packet with the slot it knows about, and at slam speed that packet
            // leaves in the same tick as this switch.
            InventoryUtils.setInvSlot(slot);
        }
    }

    private void rememberOriginalSlot(ClientPlayerEntity player) {
        if (originalSlot == -1) {
            originalSlot = player.getInventory().getSelectedSlot();
        }
    }

    private void completeCombo() {
        lastComboTime = System.currentTimeMillis();
        slamStage = SlamStage.NONE;
        resetTicks = 5;
    }

    private void restoreOriginalSlot(ClientPlayerEntity player) {
        if (ConeDefaults.SWAP_BACK && originalSlot >= 0 && originalSlot < 9) {
            player.getInventory().setSelectedSlot(originalSlot);
        }
        originalSlot = -1;
    }

    private void resetState() {
        MinecraftClient client = DynamicLightingEngine.mc;
        if (client != null && client.player != null && ConeDefaults.SWAP_BACK) {
            // An interrupted elytra swap owns the slot selection, not the combo.
            int restoreSlot = elytraSwapActive ? elytraSwapReturnSlot : originalSlot;
            if (restoreSlot >= 0 && restoreSlot < 9) {
                client.player.getInventory().setSelectedSlot(restoreSlot);
            }
        }
        clearSequence();
    }

    private void clearSequence() {
        resetTicks = 0;
        slamStage = SlamStage.NONE;
        originalSlot = -1;
        elytraSwapActive = false;
        elytraSwapTicks = 0;
        elytraSwapReturnSlot = -1;
        clearTargeting();
    }

    private void clearTargeting() {
        target = null;
        lastAimFrameNanos = 0L;
    }
}


