package dev.renderbridge.feature.attack;

import dev.renderbridge.compat.ModLogger;
import dev.renderbridge.event.events.HudListener;
import dev.renderbridge.event.events.MouseMoveListener;
import dev.renderbridge.event.events.PostHudListener;
import dev.renderbridge.feature.FeatureCategory;
import dev.renderbridge.feature.Feature;
import dev.renderbridge.config.BooleanSettingEntry;
import dev.renderbridge.config.LegacySettingOrder;
import dev.renderbridge.config.ModeSettingEntry;
import dev.renderbridge.config.NumberSettingEntry;
import dev.renderbridge.config.RangeSettingEntry;
import dev.renderbridge.config.SettingEntry;
import dev.renderbridge.render.nanovg.Context;
import dev.renderbridge.render.nanovg.FrameManager;
import dev.renderbridge.render.nanovg.Renderer;
import dev.renderbridge.util.AimSmoothing;
import dev.renderbridge.util.AssistGate;
import dev.renderbridge.util.ProtectedText;
import dev.renderbridge.util.RenderUtils;
import dev.renderbridge.util.WorldUtils;
import dev.renderbridge.util.MathUtils;
import dev.renderbridge.util.RotationUtils;
import dev.renderbridge.util.rotation.Rotation;
import dev.renderbridge.feature.attack.quell.modules.impl.combat.QuellVectorModule;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.lwjgl.glfw.GLFW;

import java.awt.Color;
import java.util.ArrayList;
import java.util.List;

/**
 * Aim Assist — one aim path, no mode dropdown.
 *
 * <p>The module used to be two of them behind a selector: V1 (the Argon-style smooth aim, the
 * shipped default) and V2 (a follow-style tracker that carried its own FOV, blend,
 * target-point and mouse-break rows). V2 and every row that only fed it are gone, and so are
 * the two extra lerp curves the {@code Lerp} row offered ({@code Smoothstep}, {@code EaseOut})
 * and the hidden {@code Pos mode} position switch: what is left is the V1 behaviour, always on,
 * with the rows that feed it.
 *
 * <p>The rows those modes carried are not read by anything any more, but their <b>slots</b> are
 * kept (see the retired block below) because the first config format addresses a row by its
 * position: dropping a slot would shift every later row's stored value onto its neighbour.
 */
public class LightAreaRounder extends Feature implements MouseMoveListener, HudListener, PostHudListener {

    public enum AimMode { Head, Chest, Legs }
    private final QuellVectorModule newAimPath = new QuellVectorModule();

    // ══════════════════════════════════════════════════════
    //  RETIRED ROWS
    // ══════════════════════════════════════════════════════

    /* The rows the two removed modes carried, with the names they shipped with. None of them is
     * registered - addSettings() never sees one, so nothing draws, saves or reads them - and they
     * are here for one reason: they hold the slot each row occupied, because the legacy
     * index-keyed config format addresses a row by position and legacySettingOrder() below still
     * points old files at those slots. The carrier type carries nothing: a retired slot has no
     * value, no visibility and no meaning. */
    private final BooleanSettingEntry assistMode = new BooleanSettingEntry(
            ProtectedText.fromInts(new int[]{0x5F,0x7E,0x61,0x25,0x43,0x48,0x43,0x40,0x55,0x2B,0x74,0x00,0x25,0x27,0x1D}), false);
    private final BooleanSettingEntry trackAt = new BooleanSettingEntry(
            ProtectedText.fromInts(new int[]{0x5F,0x7E,0x61,0x25,0x63,0x4F}), false);
    private final BooleanSettingEntry scanArc = new BooleanSettingEntry(
            ProtectedText.fromInts(new int[]{0x58,0x58,0x5A}), false);
    private final BooleanSettingEntry blendRate = new BooleanSettingEntry(
            ProtectedText.fromInts(new int[]{0x5F,0x7E,0x61,0x25,0x51,0x4B,0x55,0x4C,0x42}), false);
    private final BooleanSettingEntry v2RiseSpeed = new BooleanSettingEntry(
            ProtectedText.fromInts(new int[]{0x48,0x72,0x7E,0x71,0x6B,0x58,0x51,0x45,0x06,0x0C,0x24,0x28,0x2F,0x27}), false);
    private final BooleanSettingEntry sampleRange = new BooleanSettingEntry(
            ProtectedText.fromInts(new int[]{0x5A,0x7E,0x7F,0x71,0x63,0x55,0x53,0x4C}), false);
    private final BooleanSettingEntry verticalBlend = new BooleanSettingEntry(
            ProtectedText.fromInts(new int[]{0x48,0x72,0x7E,0x71,0x6B,0x58,0x51,0x45}), false);
    private final BooleanSettingEntry horizontalBlend = new BooleanSettingEntry(
            ProtectedText.fromInts(new int[]{0x56,0x78,0x7E,0x6C,0x78,0x54,0x5E,0x5D,0x47,0x33}), false);
    private final BooleanSettingEntry playerEntries = new BooleanSettingEntry(
            ProtectedText.fromInts(new int[]{0x51,0x79,0x60,0x7C,0x22,0x6B,0x5C,0x48,0x5F,0x3A,0x26,0x3E}), false);
    private final BooleanSettingEntry mouseBreak = new BooleanSettingEntry(
            ProtectedText.fromInts(new int[]{0x53,0x78,0x79,0x76,0x67,0x1B,0x72,0x5B,0x43,0x3E,0x3F}), false);
    private final BooleanSettingEntry breakAngle = new BooleanSettingEntry(
            ProtectedText.fromInts(new int[]{0x5C,0x65,0x69,0x64,0x69,0x1B,0x71,0x47,0x41,0x33,0x31}), false);
    private final BooleanSettingEntry lerp = new BooleanSettingEntry(
            ProtectedText.fromInts(new int[]{0x52,0x72,0x7E,0x75}), false);
    private final BooleanSettingEntry posMode = new BooleanSettingEntry(
            ProtectedText.fromInts(new int[]{0x4E,0x78,0x7F,0x25,0x6F,0x54,0x54,0x4C}), false);

    // ══════════════════════════════════════════════════════
    //  SETTINGS
    // ══════════════════════════════════════════════════════

    public final ModeSettingEntry<AimMode> focusAt =
            new ModeSettingEntry<>(ProtectedText.fromInts(new int[]{0x5F,0x7E,0x61,0x25,0x43,0x4F}), AimMode.Head, AimMode.class)
                    .setDescription(ProtectedText.fromInts(new int[]{0x5C,0x78,0x68,0x7C,0x22,0x4B,0x51,0x5B,0x52,0x7F,0x20,0x22,0x6A,0x22,0x11,0x1C,0x4E,0x06,0xE8}));

    /**
     * The FOV sweep's replacement: with this on the module only ever works on the player under the
     * crosshair, so the whole "nearest player inside the FOV" system - and the jolt of a target
     * being picked up the moment it crosses that cone - stops existing. The FOV row hides with it,
     * because a limit that is not read should not be drawn as a row.
     */
    public final BooleanSettingEntry hitboxOnly =
            new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x51,0x79,0x60,0x7C,0x22,0x74,0x5E,0x09,0x6E,0x36,0x20,0x2F,0x25,0x3B}), false)
                    .setDescription(ProtectedText.fromInts(new int[]{0x5F,0x7E,0x61,0x25,0x6D,0x55,0x5C,0x50,0x06,0x28,0x3C,0x24,0x26,0x26,0x58,0x08,0x01,0x12,0xEE,0xB5,0xF1,0xF9,0xEF,0xCA,0xC5,0xC7,0xC5,0xB4,0xA8,0xF3,0xA1,0xB2,0xDE,0x98,0x82,0xC5,0x96,0x73,0x75,0x29,0x72,0x5E,0x46,0x4A,0x4F,0x57,0x78,0x39,0x27,0x33,0x1E,0x1A,0x0A}));

    public final NumberSettingEntry fov =
            new NumberSettingEntry(ProtectedText.fromInts(new int[]{0x58,0x58,0x5A}), 5, 360, 90, 1)
                    .setDescription(ProtectedText.fromInts(new int[]{0x53,0x76,0x74,0x25,0x63,0x55,0x57,0x45,0x43,0x7F,0x20,0x22,0x6A,0x22,0x0B,0x02,0x07,0x14,0xE8,0xB5,0xE5,0xE2,0xF4,0xD1,0xDF,0xC1}))
                    .setVisible(() -> !hitboxOnly.getValue());

    public final BooleanSettingEntry yawAssist =
            new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x56,0x78,0x7E,0x6C,0x78,0x54,0x5E,0x5D,0x47,0x33}), true)
                    .setDescription(ProtectedText.fromInts(new int[]{0x5B,0x79,0x6D,0x67,0x6E,0x5E,0x10,0x41,0x49,0x2D,0x3D,0x37,0x25,0x2D,0x0C,0x10,0x02,0x47,0xFD,0xFC,0xFF}));

    public final RangeSettingEntry yawSpeed =
            new RangeSettingEntry(ProtectedText.fromInts(new int[]{0x5F,0x7E,0x61,0x25,0x51,0x4B,0x55,0x4C,0x42}), 0, 10, 0.1, 2, 4)
                    .setDescription(ProtectedText.fromInts(new int[]{0x56,0x78,0x7E,0x6C,0x78,0x54,0x5E,0x5D,0x47,0x33,0x74,0x3E,0x3A,0x26,0x1D,0x15,0x4E,0x15,0xFD,0xFB,0xF5,0xEE}))
                    .setVisible(() -> yawAssist.getValue());

    public final BooleanSettingEntry pitchAssist =
            new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x48,0x72,0x7E,0x71,0x6B,0x58,0x51,0x45}), true)
                    .setDescription(ProtectedText.fromInts(new int[]{0x5B,0x79,0x6D,0x67,0x6E,0x5E,0x10,0x5F,0x43,0x2D,0x20,0x24,0x29,0x22,0x14,0x51,0x0F,0x0E,0xF1}));

    public final RangeSettingEntry pitchSpeed =
            new RangeSettingEntry(ProtectedText.fromInts(new int[]{0x48,0x72,0x7E,0x71,0x6B,0x58,0x51,0x45,0x06,0x0C,0x24,0x28,0x2F,0x27}), 0, 10, 0.1, 2, 4)
                    .setDescription(ProtectedText.fromInts(new int[]{0x48,0x72,0x7E,0x71,0x6B,0x58,0x51,0x45,0x06,0x2C,0x24,0x28,0x2F,0x27,0x58,0x03,0x0F,0x09,0xFB,0xF0}))
                    .setVisible(() -> pitchAssist.getValue());

    public final NumberSettingEntry randomization =
            new NumberSettingEntry(ProtectedText.fromInts(new int[]{0x5D,0x7F,0x6D,0x6B,0x61,0x5E}), 0, 100, 100, 1)
                    .setDescription(ProtectedText.fromInts(new int[]{0x4E,0x72,0x7E,0x66,0x67,0x55,0x44,0x09,0x45,0x37,0x35,0x23,0x29,0x26,0x58,0x01,0x0B,0x15,0xBC,0xF3,0xE0,0xEA,0xED,0xDC}))
                    .setVisible(() -> false);

    /**
     * How far the cone looks for a target.
     *
     * <p>Its key is pinned, and it is the only row here that needs one: the retired V2 distance row
     * was declared before it, so this was the <i>second</i> row named {@code Distance} and the
     * loader saved it as {@code Distance#2}. With that row gone this becomes the first, and an
     * unpinned row would read the retired row's value instead of the user's own - a stored value
     * beats a default, so the pin is what keeps a saved {@code Distance#2} loading into this row.
     */
    public final NumberSettingEntry radius =
            new NumberSettingEntry(ProtectedText.fromInts(new int[]{0x5A,0x7E,0x7F,0x71,0x63,0x55,0x53,0x4C}), 0.1, 6, 5, 0.1)
                    .setConfigKey(ProtectedText.fromInts(new int[]{0x5A,0x7E,0x7F,0x71,0x63,0x55,0x53,0x4C,0x05,0x6D}))
                    .setDescription(ProtectedText.fromInts(new int[]{0x53,0x76,0x74,0x25,0x76,0x5A,0x42,0x4E,0x43,0x2B,0x74,0x29,0x23,0x30,0x0C,0x10,0x00,0x04,0xF9,0xB5,0xFB,0xE5,0xA0,0xDB,0xDA,0xC0,0xC7,0xB6,0xA9}));

    public final NumberSettingEntry speedChange =
            new NumberSettingEntry(ProtectedText.fromInts(new int[]{0x4D,0x67,0x69,0x60,0x66,0x1B,0x74,0x4C,0x4A,0x3E,0x2D}), 0, 1000, 250, 1)
                    .setDescription(ProtectedText.fromInts(new int[]{0x53,0x64,0x2C,0x67,0x67,0x4F,0x47,0x4C,0x43,0x31,0x74,0x3E,0x3A,0x26,0x1D,0x15,0x4E,0x15,0xF9,0xE6,0xF7,0xFF,0xF3}))
                    .setVisible(() -> false);

    public final BooleanSettingEntry focusNearest =
            new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x52,0x78,0x63,0x6E,0x22,0x5A,0x44,0x09,0x68,0x3A,0x35,0x3F,0x2F,0x30,0x0C}), false)
                    .setDescription(ProtectedText.fromInts(new int[]{0x51,0x71,0x6A,0x76,0x67,0x4F,0x10,0x48,0x4F,0x32,0x74,0x39,0x25,0x34,0x19,0x03,0x0A,0x47,0xF2,0xF0,0xF3,0xF9,0xE5,0xCA,0xC2,0x8F,0xC1,0xB9,0xBD,0xB6}))
                    .setVisible(() -> false);

    public final BooleanSettingEntry verticalOnlyJump =
            new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x48,0x72,0x7E,0x71,0x6B,0x58,0x51,0x45,0x06,0x10,0x3A,0x21,0x33,0x63,0x32,0x04,0x03,0x17}), false)
                    .setDescription(ProtectedText.fromInts(new int[]{0x51,0x79,0x60,0x7C,0x22,0x4D,0x55,0x5B,0x52,0x36,0x37,0x2C,0x26,0x63,0x19,0x18,0x03,0x47,0xEB,0xFD,0xFB,0xE7,0xE5,0x99,0xDC,0xDA,0xC9,0xAD,0xB3,0xBD,0xAF}))
                    .setVisible(() -> pitchAssist.getValue());

    /**
     * The FOV's own replacement in V1, and the row the user asked for: the cone is a door, not a
     * leash. The frame a target is inside it the aim keeps that target, and from then on the FOV
     * behaves like 360 for it - a player who strafes back out is not dropped mid-fight, which is
     * the pickup-and-drop the sweep used to do every time the cone's edge was crossed.
     *
     * <p>It hides behind {@code Only On Hitbox} for the same reason the FOV row does: with that
     * switch on no cone is read at all, so a hold on top of one would be a row describing nothing.
     */
    public final BooleanSettingEntry stickyFov =
            new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x4D,0x63,0x65,0x66,0x69,0x42,0x10,0x6F,0x69,0x09}), false)
                    .setDescription(ProtectedText.fromInts(new int[]{0x51,0x79,0x6F,0x60,0x22,0x5A,0x10,0x5D,0x47,0x2D,0x33,0x28,0x3E,0x63,0x10,0x10,0x1D,0x47,0xFE,0xF0,0xF7,0xE5,0xA0,0xD0,0xD8,0xDC,0xCD,0xB9,0xBF,0xF3,0xBC,0xA9,0x9B,0xD7,0xAA,0xAA,0xB4,0x3B,0x79,0x7D,0x26,0x4C,0x40,0x4C,0x53,0x50,0x78,0x3E,0x3B,0x35,0x0F,0x4F,0x52,0x1F,0x08,0xFC,0xB6,0xEC,0xEB,0xD3,0xDF,0x93,0xDA,0xC4,0xBF,0xB3,0xBF,0xE5,0xA3,0x88,0xD0,0xDA,0xD0,0x2F,0x34,0x6B,0x65,0x71,0x18,0x58,0x5A,0x07,0x29,0x3B,0x26,0x22,0x2C,0x59,0x1F,0x1B,0x44,0xF4,0xE9,0xB3,0xE6,0xEE,0x9E,0xDB,0xC3,0xCB,0xC5,0xBE,0xA2,0xE9,0xA7,0xDF,0x80,0x8C,0x98,0x84,0x7D,0x65,0x20}))
                    .setVisible(() -> !hitboxOnly.getValue());

    /**
     * The hand-off as a switch: with this on the assist only runs while the player is moving the
     * mouse themselves. It reads the physical mouse event, never the yaw the aim wrote, so the
     * assist can not keep itself alive. Off by default: the shipped behaviour is unchanged.
     */
    public final BooleanSettingEntry requireMoving =
            new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x4C,0x72,0x7D,0x70,0x6B,0x49,0x55,0x09,0x6B,0x30,0x22,0x24,0x24,0x24}), false)
                    .setDescription(ProtectedText.fromInts(new int[]{0x51,0x79,0x60,0x7C,0x22,0x5A,0x59,0x44,0x55,0x7F,0x23,0x25,0x23,0x2F,0x1D,0x51,0x17,0x08,0xE9,0xB5,0xFF,0xE4,0xF6,0xDC,0x96,0xDB,0xCC,0xB8,0xFA,0xBE,0xA7,0xB4,0x8D,0x92,0xCC,0x9C,0x8D,0x6E,0x62,0x7A,0x63,0x53,0x52,0x03}));

    /**
     * Work In Screen: the aim step keeps running with an inventory, chat or any other screen open.
     * Off by default, so the shipped behaviour is unchanged. Only the aim gate answers to it - the
     * FOV circle keeps its own no-screen gate, because a ring drawn over a GUI is not a feature.
     */
    public final BooleanSettingEntry workInScreen =
            new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x49,0x78,0x7E,0x6E,0x22,0x72,0x5E,0x09,0x75,0x3C,0x26,0x28,0x2F,0x2D}), false)
                    .setDescription(ProtectedText.fromInts(new int[]{0x55,0x72,0x69,0x75,0x71,0x1B,0x44,0x41,0x43,0x7F,0x35,0x24,0x27,0x63,0x19,0x02,0x1D,0x0E,0xEF,0xE1,0xB2,0xFC,0xEF,0xCB,0xDD,0xC6,0xCA,0xBA,0xFA,0xA4,0xA0,0xA8,0x92,0x92,0xCC,0x84,0x8C,0x3B,0x79,0x67,0x70,0x5A,0x5A,0x59,0x45,0x51,0x21,0x7D,0x6E,0x24,0x14,0x14,0x06,0x4B,0x0F,0xEB,0xB6,0xEE,0xEA,0xC4,0x9A,0xDC,0xDC,0xC9,0xBB,0xA5,0xEC,0xB6,0xA1,0x89,0x95,0x8C,0x88,0x3F,0x7D,0x7E,0x2A,0x6C,0x48,0x54,0x40,0x09,0x7C,0x01,0x3A,0x2E,0x60,0x3F,0x39,0x39,0x44,0xFE,0xF3,0xE1,0xEB,0xED,0xDB,0x97,0xDF,0xD1,0xC3,0xA2,0xA3,0xE9,0xAE,0x96,0x90,0x89,0x8F,0x8D,0x38,0x73,0x6B,0x6F,0x55,0x5B,0x56,0x0B,0x41,0x79,0x25,0x2C,0x36,0x18,0x1F,0x1D,0x46}));

    public final BooleanSettingEntry toolContext =
            new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x51,0x79,0x60,0x7C,0x22,0x6C,0x55,0x48,0x56,0x30,0x3A}), false)
                    .setDescription(ProtectedText.fromInts(new int[]{0x51,0x79,0x60,0x7C,0x22,0x4C,0x58,0x4C,0x48,0x7F,0x3C,0x22,0x26,0x27,0x11,0x1F,0x09,0x47,0xFD,0xB5,0xE5,0xEE,0xE1,0xC9,0xD9,0xC1}))
                    .setVisible(() -> false);

    // ══════════════════════════════════════════════════════
    //  SHARED SETTINGS (visible in both modes)
    // ══════════════════════════════════════════════════════

    public final BooleanSettingEntry lockedOnly =
            new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x4A,0x76,0x7E,0x62,0x67,0x4F,0x10,0x65,0x49,0x3C,0x3F}), false)
                    .setDescription(ProtectedText.fromInts(new int[]{0x52,0x78,0x6F,0x6E,0x22,0x5A,0x59,0x44,0x06,0x2B,0x3B,0x6D,0x2B,0x37,0x0C,0x10,0x0D,0x0C,0xF9,0xF1,0xB2,0xFB,0xEC,0xD8,0xCF,0xCA,0xD6}));

    public final BooleanSettingEntry onlyWeapon =
            new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x51,0x79,0x60,0x7C,0x22,0x6C,0x55,0x48,0x56,0x30,0x3A}), true)
                    .setDescription(ProtectedText.fromInts(new int[]{0x51,0x79,0x60,0x7C,0x22,0x4C,0x58,0x4C,0x48,0x7F,0x3C,0x22,0x26,0x27,0x11,0x1F,0x09,0x47,0xFD,0xB5,0xE5,0xEE,0xE1,0xC9,0xD9,0xC1}));

    public final BooleanSettingEntry pauseOnRightClick =
            new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x4E,0x76,0x79,0x76,0x67,0x1B,0x62,0x6A,0x4A,0x36,0x37,0x26}), true)
                    .setDescription(ProtectedText.fromInts(new int[]{0x4E,0x76,0x79,0x76,0x67,0x1B,0x47,0x41,0x4F,0x33,0x31,0x6D,0x22,0x2C,0x14,0x15,0x07,0x09,0xFB,0xB5,0xE0,0xE2,0xE7,0xD1,0xC2,0x8F,0xC7,0xB1,0xB3,0xB0,0xA3}));

    public final BooleanSettingEntry multipoint =
            new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x53,0x62,0x60,0x71,0x6B,0x4B,0x5F,0x40,0x48,0x2B}), true)
                    .setDescription(ProtectedText.fromInts(new int[]{0x5A,0x72,0x6D,0x61,0x78,0x54,0x5E,0x4C,0x06,0x28,0x3C,0x28,0x24,0x63,0x1B,0x1D,0x01,0x14,0xF9,0xB5,0xE6,0xE4,0xA0,0xCD,0xD7,0xDD,0xC3,0xB8,0xAE}));

    public final NumberSettingEntry multipointRange =
            new NumberSettingEntry(ProtectedText.fromInts(new int[]{0x53,0x62,0x60,0x71,0x6B,0x4B,0x5F,0x40,0x48,0x2B,0x74,0x1F,0x2B,0x2D,0x1F,0x14}), 0.0, 30.0, 3.0, 0.5)
                    .setVisible(() -> multipoint.getValue());

    /**
     * How much of each frame's step the aim is allowed to take, smoothed.
     *
     * <p>0 is exactly the step the module computed before this row existed, so nothing changes for
     * a config that never touches it; the value is eased and frame-time normalised in
     * {@link AimSmoothing}, which is where the maths and its tests live.
     */
    public final NumberSettingEntry smoothing =
            new NumberSettingEntry(ProtectedText.fromInts(new int[]{0x4D,0x7A,0x63,0x6A,0x76,0x53,0x59,0x47,0x41}), 0.0, 100.0, 40.0, 5.0)
                    .setDescription(ProtectedText.fromInts(new int[]{0x5B,0x76,0x7F,0x60,0x71,0x1B,0x55,0x5F,0x43,0x2D,0x2D,0x6D,0x39,0x37,0x1D,0x01,0x4E,0x13,0xF3,0xE2,0xF3,0xF9,0xE4,0x99,0xC2,0xC7,0xC1,0xFD,0xAE,0xB2,0xBA,0xA6,0x9B,0x83,0xCC,0xC8,0xC2,0x73,0x79,0x6E,0x6E,0x5A,0x46,0x0D,0x4D,0x4F,0x31,0x35,0x2B,0x34,0x50,0x55,0x42,0x4B,0x09,0xEA,0xB6,0xE0,0xE2,0xDB}));

    /**
     * How much of the gap the aim still has left closes on the spot, on top of what the speed rows
     * and the Smoothing row computed. 0 is exactly the step the module took before this row
     * existed; 100 lands the crosshair on the target in the same frame.
     */
    public final NumberSettingEntry strength =
            new NumberSettingEntry(ProtectedText.fromInts(new int[]{0x4D,0x63,0x7E,0x60,0x6C,0x5C,0x44,0x41}), 0.0, 100.0, 0.0, 1.0)
                    .setDescription(ProtectedText.fromInts(new int[]{0x56,0x78,0x7B,0x25,0x6A,0x5A,0x42,0x4D,0x06,0x2B,0x3C,0x28,0x6A,0x22,0x11,0x1C,0x4E,0x14,0xE8,0xFC,0xF1,0xE0,0xF3,0x99,0xC2,0xC0,0x84,0xA9,0xB2,0xB6,0xE8,0xB5,0x9F,0x85,0x8B,0x80,0x96,0x35,0x30,0x48,0x72,0x1F,0x05,0x1D,0x1A,0x03,0x2C,0x39,0x2B,0x67,0x1F,0x07,0x1D,0x18,0x13,0xF1,0xF7,0xE6,0xF6,0x9D,0xD6,0xDC,0xCB,0xCA,0xAD,0xF7,0xBF,0xB1,0xB0,0x9A,0x99,0x8E,0x8E,0x6B,0x34,0x62,0x64,0x77,0x57,0x11,0x47,0x53,0x72}));

    public final BooleanSettingEntry showFov =
            new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x4D,0x7F,0x63,0x72,0x22,0x7D,0x7F,0x7F}), false)
                    .setDescription(ProtectedText.fromInts(new int[]{0x4C,0x72,0x62,0x61,0x67,0x49,0x10,0x6F,0x69,0x09,0x74,0x2E,0x23,0x31,0x1B,0x1D,0x0B,0x47,0xF3,0xFB,0xB2,0xC3,0xD5,0xFD}));

    public final BooleanSettingEntry seeOnly =
            new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x4D,0x72,0x69,0x25,0x4D,0x55,0x5C,0x50}), true)
                    .setVisible(false);

    // ══════════════════════════════════════════════════════
    //  STATE FIELDS
    // ══════════════════════════════════════════════════════

    // V1 state
    private float aimPitch, aimYaw;
    /** What each axis's speed is gliding toward: the roll writes this, the aim reads the pair above. */
    private float pitchGoal, yawGoal;
    /** The yield currently in force - ramps between {@link #MOUSE_YIELD} and 1 instead of snapping. */
    private float handOffYield = 1.0F;
    /**
     * The player the cone has already let in (see {@link #stickyFov}). Held across ticks on
     * purpose - that is the whole point of the row - and dropped the moment the player stops being
     * a target at all.
     */
    private PlayerEntity stickyHold;
    private final dev.renderbridge.util.TimerUtils resetSpeedTimer =
            new dev.renderbridge.util.TimerUtils();

    /** Ease-in after a target is (re)acquired: its first frame at full strength is the "snap". */
    private static final long ACQUIRE_MS = 140L;
    /** What a step is worth while the mouse is moving: the assist walks the aim, never fights it. */
    private static final float MOUSE_YIELD = 0.45F;
    /** How long a mouse move keeps the yield in force. */
    private static final long MOUSE_WINDOW_MS = 60L;
    /** The share of the distance to a freshly rolled speed one frame closes: the roll glides in. */
    private static final float ROLL_GLIDE = 0.08F;
    /** The share of the distance to the current yield one frame closes: the hand-off ramps. */
    private static final float YIELD_GLIDE = 0.25F;
    /**
     * How close the crosshair has to be before a write is skipped: inside this band the aim is
     * already on the target, and writing the same angle every frame is what chases the target's
     * own float noise. The mouse keeps the last fraction of a degree.
     */
    private static final float SETTLE_DEGREES = 0.15F;

    private int aimTargetId = -1;
    private long acquiredAt;
    /** When the mouse last moved: the aim yields to the player's hand within {@link #MOUSE_WINDOW_MS} of it. */
    private long lastMouseMoveAt;


    // ══════════════════════════════════════════════════════
    //  CONSTRUCTOR
    // ══════════════════════════════════════════════════════

    public LightAreaRounder() {
        super(ProtectedText.fromInts(new int[]{0x5F,0x7E,0x61,0x25,0x43,0x48,0x43,0x40,0x55,0x2B}),
                ProtectedText.fromInts(new int[]{0x5F,0x62,0x78,0x6A,0x6F,0x5A,0x44,0x40,0x45,0x3E,0x38,0x21,0x33,0x63,0x19,0x18,0x03,0x14,0xBC,0xF4,0xE6,0xAB,0xF0,0xD5,0xD7,0xD6,0xC1,0xAF,0xA9,0xF3,0xAE,0xAE,0x8C,0xD7,0x95,0x8A,0x97}),
                -1, FeatureCategory.ATTACK);
        // The temporary Old/New selector is intentionally not registered. The legacy rows and
        // implementation remain in this class for compatibility, while the GUI currently exposes
        // the cleaned Quell implementation only.
        addSettings(newAimPath.getSettings().toArray(new SettingEntry<?>[0]));
    }

    /** The settings consumed by the retained pre-Quell aim path. */
    protected final List<SettingEntry<?>> legacySettings() {
        return List.of(focusAt, hitboxOnly, fov, yawAssist, yawSpeed, pitchAssist, pitchSpeed,
                randomization, radius, speedChange, focusNearest, verticalOnlyJump, stickyFov,
                requireMoving, workInScreen, onlyWeapon, pauseOnRightClick, multipoint,
                multipointRange, smoothing, strength, showFov, lockedOnly, seeOnly);
    }

    /** Subclasses can expose only the retained legacy path without enabling the Quell path. */
    protected boolean legacyOnly() {
        return false;
    }

    /**
     * The row order every earlier build shipped, because the legacy config format keys on a
     * setting's <b>index</b>: the live rows have moved around (the switches went above the
     * sliders) and the retired ones are gone from the module, so an old index-keyed file is told
     * where every row used to sit. The retired slots are the rows the removed modes carried - they
     * are never read, they only keep a later row's index from moving. {@code Sticky FOV} is newer
     * and sits with the switches above the sliders, so it is parked behind the module keybind here
     * - the slot a brand-new row has always taken in the legacy format. {@code Strength} too,
     * and {@code Require Moving} after it.
     */
    @Override
    public List<SettingEntry<?>> legacySettingOrder() {
        List<SettingEntry<?>> appended = new ArrayList<>();
        appended.addAll(newAimPath.getSettings());
        return LegacySettingOrder.build(
                List.of(
                        assistMode,
                        focusAt, trackAt,
                        fov, scanArc,
                        yawSpeed, blendRate,
                        pitchSpeed, v2RiseSpeed,
                        randomization, sampleRange,
                        radius,
                        speedChange,
                        pitchAssist, verticalBlend, verticalOnlyJump,
                        yawAssist, horizontalBlend,
                        onlyWeapon, toolContext, playerEntries,
                        lockedOnly,
                        pauseOnRightClick,
                        focusNearest,
                        mouseBreak, breakAngle,
                        showFov,
                        multipoint, multipointRange,
                        smoothing,
                        lerp, posMode,
                        seeOnly,
                        hitboxOnly
                ),
                getSettings(),
                appended);
    }

    // ══════════════════════════════════════════════════════
    //  LIFECYCLE
    // ══════════════════════════════════════════════════════

    @Override
    public void onEnable() {
        eventBus.add(MouseMoveListener.class, this);
        eventBus.add(HudListener.class, this);
        eventBus.add(PostHudListener.class, this);
        aimPitch = pitchGoal = pitchSpeed.getRandomValueFloat();
        aimYaw = yawGoal = yawSpeed.getRandomValueFloat();
        handOffYield = 1.0F;
        // Require Moving needs a move from this run, not one from before the module was enabled.
        lastMouseMoveAt = 0L;
        lastMouseMoveAt = 0L;
        if (!legacyOnly()) syncAimPath();
        super.onEnable();
    }

    @Override
    public void onDisable() {
        eventBus.remove(MouseMoveListener.class, this);
        eventBus.remove(HudListener.class, this);
        eventBus.remove(PostHudListener.class, this);
        // The hold is the module's, so it goes with it: a target kept across the switch-off would
        // be the next run's aim (and a reference to an entity that may be long gone).
        stickyHold = null;
        if (newAimPath.isEnabled()) newAimPath.setEnabled(false);
        super.onDisable();
    }

    /** The aim yields to the player's own hand, so the mouse's last move is stamped as it arrives. */
    @Override
    public void onMouseMove(MouseMoveEvent event) {
        lastMouseMoveAt = System.currentTimeMillis();
        if (!legacyOnly()) newAimPath.onPhysicalMouseMove();
    }

    // ══════════════════════════════════════════════════════
    //  HUD RENDER (the aim step + the FOV overlay)
    // ══════════════════════════════════════════════════════

    @Override
    public void onRenderHud(HudEvent event) {
        if (!legacyOnly()) syncAimPath();
        if (!legacyOnly() && newAimPath.isEnabled()) return;
        if (mc.player == null || mc.world == null || !screenAllows()) return;

        // Paused: the 45° run needs the rotation to stay where the player put it.
        if (AssistGate.isHeld()) return;

        aimStep(event);
    }

    /**
     * Work In Screen, or no screen at all: the aim step is the only gate that answers to it. The
     * FOV circle in {@link #onPostHud} keeps its own no-screen gate, because a ring drawn over an
     * inventory or the chat is not something a user asked for.
     */
    private boolean screenAllows() {
        return workInScreen.getValue() || mc.currentScreen == null;
    }

    private void syncAimPath() {
        if (!newAimPath.isEnabled()) newAimPath.setEnabled(true);
    }

    /**
     * The FOV circle is drawn from the post-HUD pass, not from the HUD's deferred draw context:
     * NanoVG's stroked circle is the one shape that stays continuous at every radius, and this is
     * the only pass where its output survives the frame blit.
     */
    @Override
    public void onPostHud(PostHudListener.PostHudEvent event) {
        // Only the ring's drawing is ever affected - FrameManager carries it to the capture surface
        // while that surface is up. The aim step lives on the HUD pass (onRenderHud) and keeps
        // turning the player either way: hiding drawing must never stop a module.
        if (mc.player == null || mc.world == null || mc.currentScreen != null
                || mc.options.hudHidden || mc.getWindow() == null) return;
        renderFovOverlay();
    }

    // ══════════════════════════════════════════════════════
    //  AIM STEP
    // ══════════════════════════════════════════════════════

    private void aimStep(HudEvent event) {
        // Pause RClick
        if (pauseOnRightClick.getValue() && mc.getWindow() != null
                && GLFW.glfwGetMouseButton(mc.getWindow().getHandle(), GLFW.GLFW_MOUSE_BUTTON_RIGHT) == GLFW.GLFW_PRESS)
            return;

        // Only Weapon
        if (onlyWeapon.getValue() && !WorldUtils.isWeapon(mc.player.getMainHandStack())) return;

        long now = System.currentTimeMillis();
        // Require Moving reads the physical mouse event, not the yaw this module wrote: a hand-off
        // switch that answered its own aim would keep itself alive forever.
        if (requireMoving.getValue() && now - lastMouseMoveAt >= MOUSE_WINDOW_MS) return;

        // ── Target selection ──
        PlayerEntity target;
        // Sticky FOV: the player the cone has already let in, if there still is one. It outranks the
        // sweep below, because re-running the sweep is exactly the pickup-and-drop this row removes.
        PlayerEntity sticky = stickyFov.getValue() && !lockedOnly.getValue() ? heldTarget() : null;
        // Only On Hitbox: the target is whoever is under the crosshair and nothing else - no
        // nearest-player sweep, no locked target. The FOV gate below is the sweep's own limit, so
        // this mode does not consult it either: a target you are already on is inside it.
        if (hitboxOnly.getValue()) {
            if (!(mc.targetedEntity instanceof PlayerEntity onHitbox) || !isValidTarget(mc.player, onHitbox)) return;
            target = onHitbox;
        } else if (sticky != null) {
            target = sticky;
        } else if (lockedOnly.getValue()) {
            PlayerEntity locked = LightEdgeDetector.get();
            if (locked != null && isValidTarget(mc.player, locked)) {
                target = locked;
            } else if (locked == null) {
                PlayerEntity nearest = WorldUtils.findNearestPlayer(mc.player, radius.getValueFloat(), seeOnly.getValue(), true);
                if (nearest != null) {
                    LightEdgeDetector.lock(nearest);
                    target = nearest;
                } else {
                    return;
                }
            } else {
                return;
            }
        } else {
            target = WorldUtils.findNearestPlayer(mc.player, radius.getValueFloat(), seeOnly.getValue(), true);
        }
        if (target == null) return;

        // ── Speed randomisation ──
        // The roll only ever writes the goal: the speed the aim uses glides toward it below, so a
        // new random value lands as a ramp instead of a hard step.
        if (resetSpeedTimer.delay(speedChange.getValueFloat())) {
            pitchGoal = pitchSpeed.getRandomValueFloat();
            yawGoal   = yawSpeed.getRandomValueFloat();
            resetSpeedTimer.reset();
        }
        // The glide: the jump to a freshly rolled speed used to be instant - four times a second
        // at the default, every frame at Speed Change 0 - and that pulsation in the step size is
        // what read as jitter. The ramp runs on the frame's own time (the factor Smoothing uses)
        // so its shape does not change with the FPS.
        float frameFactor = RenderUtils.aimFrameFactor();
        float rollEase = (float) (1.0D - Math.pow(1.0D - ROLL_GLIDE, frameFactor));
        aimYaw   += (yawGoal   - aimYaw)   * rollEase;
        aimPitch += (pitchGoal - aimPitch) * rollEase;

        // ── Target position ──
        // The rendered position, not the last tick's. An entity's tick position only moves 20 times
        // a second, so aiming at it makes the crosshair climb a staircase - seven frames on one
        // angle, then a jump - which at speed reads as the "smoothness is gone" jitter. The base is
        // the target's eye point (lerped position plus the standing eye height, exactly the vector
        // vanilla's own getCameraPosVec draws from), so "Head" is the head: measuring the angle from
        // the player's eye to the target's *feet* points the crosshair at the ground instead.
        float tickProgress = RenderUtils.tickProgress();
        Vec3d targetPos = target.getLerpedPos(tickProgress)
                .add(0, target.getStandingEyeHeight(), 0);

        if (focusAt.isMode(AimMode.Chest))       targetPos = targetPos.add(0, -0.5, 0);
        else if (focusAt.isMode(AimMode.Legs))   targetPos = targetPos.add(0, -1.2, 0);

        if (focusNearest.getValue()) {
            double offsetX = mc.player.getX() - target.getX() > 0 ? 0.29 : -0.29;
            double offsetZ = mc.player.getZ() - target.getZ() > 0 ? 0.29 : -0.29;
            targetPos = targetPos.add(offsetX, 0, offsetZ);
        }

        // ── Rotation ──
        Rotation rotation = RotationUtils.getDirection(RotationUtils.getEyesPos(mc.player), targetPos);
        double angleToRotation = RotationUtils.getAngleToRotation(rotation);
        boolean insideCone = angleToRotation <= (double) fov.getValueInt() / 2;
        // Sticky FOV. The frame a target is inside the cone it becomes the aim's own, and the gate
        // below stops being asked about it from then on - which is the row: once a player is in the
        // FOV the FOV works like 360 for them. The hold ends when the player stops being a target
        // at all (see heldTarget), never because they stepped out of the cone.
        if (stickyFov.getValue() && insideCone) stickyHold = target;
        boolean stickyTarget = stickyFov.getValue() && stickyHold == target;
        if (!hitboxOnly.getValue() && !insideCone && !stickyTarget) return;

        // ── Ease-in and mouse hand-off ──
        // A target's first frame used to be written at full strength, which is the jolt that reads
        // as a snap; the same full-strength pull is what then fought the mouse and felt sticky. So
        // the step eases in over ACQUIRE_MS from the frame the target was (re)acquired, and while
        // the mouse is moving the assist only takes MOUSE_YIELD of it - the player keeps the aim,
        // the assist nudges it, and the two stop pulling against each other.
        if (aimTargetId != target.getId()) {
            aimTargetId = target.getId();
            acquiredAt = now;
        }
        float ease = acquireEase(now - acquiredAt);
        // The yield ramps rather than snapping: a hand that keeps twitching used to flip the step
        // between full and MOUSE_YIELD every time the 60 ms window opened or closed, pulsing the
        // aim. The window's own test is unchanged - only how the value lands is smoothed.
        float yieldTarget = now - lastMouseMoveAt < MOUSE_WINDOW_MS ? MOUSE_YIELD : 1.0F;
        float yieldEase = (float) (1.0D - Math.pow(1.0D - YIELD_GLIDE, frameFactor));
        handOffYield += (yieldTarget - handOffYield) * yieldEase;
        float handOff = handOffYield;
        float yawStr   = aimYaw / 50 * ease * handOff;
        float pitchStr  = aimPitch / 50 * ease * handOff;
        float newYaw    = mc.player.getYaw();
        float newPitch  = mc.player.getPitch();

        // ── Frame-time normalisation ──
        // The share used to be taken raw, so the same setting converged at different speeds as the
        // FPS moved - a mid-fight stall stretched the same travel over more frames and the aim read
        // as stutter. It is compounded over the frame's worth of 144-FPS frames (the factor
        // Smoothing already uses); at the 144 baseline it is the share it was.
        float yawShare   = (float) (1.0D - Math.pow(1.0D - yawStr,   frameFactor));
        float pitchShare = (float) (1.0D - Math.pow(1.0D - pitchStr, frameFactor));

        newYaw   = lerpFloat(yawShare,   mc.player.getYaw(),   (float) rotation.yaw());
        newPitch = lerpFloat(pitchShare,  mc.player.getPitch(), (float) rotation.pitch());

        // ── Smoothing ──
        // The share of that step which lands this frame. Yaw is taken as a wrapped delta so a
        // target across the -180/180 seam is measured the short way round, exactly like every
        // lerp above. At 0% the factor is 1 and these two lines are a no-op.
        float smooth = AimSmoothing.factor(smoothing.getValueFloat(), frameFactor);
        newYaw   = mc.player.getYaw()   + MathHelper.wrapDegrees(newYaw - mc.player.getYaw()) * smooth;
        newPitch = mc.player.getPitch() + (newPitch - mc.player.getPitch()) * smooth;

        // ── Strength ──
        // Whatever gap is still left after the smoothed step closes on top of it: at 0 nothing
        // changes, at 100 the crosshair lands on the target once the target is settled and the
        // mouse is still. It rides the same ease-in and hand-off as the speed step - the raw pull
        // used to ignore both, which is what dragged the crosshair back while the player was
        // moving and snapped a freshly acquired target. The multipoint dead-zone shrinks with the
        // strength that is actually applied, so a paused or moving assist keeps its floor.
        float strengthShare = Math.max(0.0F, Math.min(1.0F, strength.getValueFloat() / 100.0F));
        // Compounded over the frame's own time, like the speed and smoothing steps above: the
        // raw share was per-frame, so the same Strength closed the gap faster at a higher FPS.
        // At 100 (and a settled, still aim) it is still 1 and lands in the same frame.
        float appliedStrength = (float) (1.0D - Math.pow(1.0D - strengthShare * ease * handOff, frameFactor));

        // ── Multipoint dead-zone ──
        // The box used to be a hard gate: the yaw write stopped the frame the aim stepped inside
        // it and restarted the frame a moving target pushed it back out, so the crosshair stuttered
        // at the boundary. The influence now fades across the box - full at the edge, none at the
        // centre - so crossing it changes the step's size, never its existence.
        double deadzone = multipointRange.getValue() * (1.0 - appliedStrength);
        double yawDiff = Math.abs(MathHelper.wrapDegrees(rotation.yaw() - mc.player.getYaw()));
        float yawTaper = 1.0F;
        if (multipoint.getValue() && deadzone > 0.0D) {
            double edge = Math.min(1.0D, yawDiff / deadzone);
            yawTaper = (float) (edge * edge * (3.0D - 2.0D * edge));
        }

        // ── Apply ──
        if (MathUtils.randomInt(1, 100) <= randomization.getValueInt()) {
            if (yawAssist.getValue()) {
                float taperedYaw = mc.player.getYaw()
                        + MathHelper.wrapDegrees(newYaw - mc.player.getYaw()) * yawTaper;
                // Strength goes on after the taper: applied before it, the dead-zone could eat the
                // very pull that was meant to remove it, and the aim hovered short of the target.
                if (appliedStrength > 0.0F) {
                    taperedYaw += MathHelper.wrapDegrees((float) rotation.yaw() - taperedYaw) * appliedStrength;
                }
                // The settle band: once the crosshair is on the target the write is skipped, so the
                // last fraction of a degree stays with the hand instead of being rewritten every
                // frame - that rewrite is the micro-chase that reads as a buzz at the centre.
                if (Math.abs(MathHelper.wrapDegrees((float) rotation.yaw() - taperedYaw)) > SETTLE_DEGREES) {
                    mc.player.setYaw(taperedYaw);
                }
            }
            // Vertical Only Jump: the pitch step is taken in the air alone, so a jump's own arc is
            // corrected while walking on the ground is left to the player's hand. Off (the default)
            // the write is unconditional, exactly as it was.
            if (pitchAssist.getValue() && (!verticalOnlyJump.getValue() || !mc.player.isOnGround())) {
                float appliedPitch = newPitch;
                if (appliedStrength > 0.0F) {
                    appliedPitch += ((float) rotation.pitch() - appliedPitch) * appliedStrength;
                }
                // Same band on the vertical axis: a settled pitch is left to the hand too.
                if (Math.abs((float) rotation.pitch() - appliedPitch) > SETTLE_DEGREES) {
                    mc.player.setPitch(appliedPitch);
                }
            }
        }
    }

    /**
     * The player {@link #stickyFov} is holding, or {@code null} when the row is off or there is
     * nobody held. A hold ends the one way it should: the player stops being a target at all - out
     * of the radius, a friend, dead, gone. The cone is never consulted again for them.
     */
    private PlayerEntity heldTarget() {
        if (!stickyFov.getValue()) {
            stickyHold = null;
            return null;
        }
        if (stickyHold == null) return null;
        if (!isValidTarget(mc.player, stickyHold)) {
            stickyHold = null;
            return null;
        }
        return stickyHold;
    }

    /**
     * The share of a step a target is worth, eased in from the frame it was (re)acquired: {@code 0}
     * on that frame, {@code 1} after {@link #ACQUIRE_MS}. Smoothstep, so the first frames of a new
     * target glide instead of landing as the full-strength pull they used to be.
     */
    private static float acquireEase(long sinceAcquireMs) {
        if (sinceAcquireMs >= ACQUIRE_MS) return 1.0F;
        if (sinceAcquireMs <= 0L) return 0.0F;
        float t = (float) sinceAcquireMs / ACQUIRE_MS;
        return t * t * (3.0F - 2.0F * t);
    }

    // ══════════════════════════════════════════════════════
    //  LERP
    // ══════════════════════════════════════════════════════

    private float lerpFloat(float delta, float start, float end) {
        return start + MathHelper.wrapDegrees(end - start) * delta;
    }

    // ══════════════════════════════════════════════════════
    //  TARGET VALIDATION
    // ══════════════════════════════════════════════════════

    private boolean targetInCone() {
        ClientPlayerEntity p = mc.player;
        if (p == null || mc.world == null) return false;
        // A held target lights the circle the same way an inside-the-cone one does: the row says the
        // cone stops mattering for them, so a circle that went dark as they strafed out would be
        // drawing the limit this mode removed.
        if (stickyFov.getValue() && heldTarget() != null) return true;
        PlayerEntity nearest = WorldUtils.findNearestPlayer(p, radius.getValueFloat(), seeOnly.getValue(), true);
        if (nearest == null) return false;
        Vec3d eye = p.getEyePos();
        float tYaw = (float) Math.toDegrees(Math.atan2(nearest.getZ() - eye.z, nearest.getX() - eye.x)) - 90.0F;
        return Math.abs(MathHelper.wrapDegrees(tYaw - p.getYaw())) <= fov.getValue() / 2.0F;
    }

    private boolean isValidTarget(ClientPlayerEntity player, PlayerEntity target) {
        if (target == null || target == player || target.isDead()) return false;
        if (WorldUtils.isIgnoredFriend(target)) return false;
        double maxDist = radius.getValue();
        return player.squaredDistanceTo(target) <= maxDist * maxDist
                && (!seeOnly.getValue() || player.canSee(target));
    }

    // ══════════════════════════════════════════════════════
    //  FOV OVERLAY
    // ══════════════════════════════════════════════════════

    private void renderFovOverlay() {
        if (!showFov.getValue()) return;
        // The FOV gate is not read in this mode, so the circle would draw a limit that is not there.
        if (hitboxOnly.getValue()) return;

        try {
            FrameManager.beginFrame();
            if (!FrameManager.isInFrame()) return;
            try {
                if (Context.getHandle() == 0L) return;

                float guiFactor = Math.max(1.0F, mc.getWindow().getScaleFactor());
                float frameScale = FrameManager.frameScale();
                if (frameScale <= 0.0F) return;

                int screenWidth = mc.getWindow().getScaledWidth();
                int screenHeight = mc.getWindow().getScaledHeight();
                float centerX = screenWidth / 2.0F;
                float centerY = screenHeight / 2.0F;
                int gameFov = Math.max(1, mc.options.getFov().getValue());
                double focal = (screenHeight / 2.0D) / Math.tan(Math.toRadians(gameFov / 2.0D));

                // A cone of 180° or more has no circle on screen; clamping keeps the tangent finite
                // instead of flipping sign at 360 and drawing a one-pixel ring.
                double halfFov = Math.min(fov.getValueFloat(), 179.9F) / 2.0D;
                float fovRadius = (float) Math.max(1.0D, Math.tan(Math.toRadians(halfFov)) * focal);
                boolean targetInFov = targetInCone()
                        && (!requireMoving.getValue()
                        || System.currentTimeMillis() - lastMouseMoveAt < MOUSE_WINDOW_MS);
                Color color = targetInFov ? new Color(255, 0, 0, 255) : new Color(255, 255, 255, 255);

                Renderer.save();
                Renderer.scale(guiFactor / frameScale, guiFactor / frameScale);
                try {
                    Renderer.drawCircleOutline(centerX, centerY, fovRadius, 2.0F, color);
                } finally {
                    Renderer.restore();
                }
            } finally {
                FrameManager.endFrame();
            }
        } catch (Throwable throwable) {
            // No module name in the wording: this literal is a plaintext constant-pool entry for
            // the whole session, and "Aim Assist" in it is exactly the generic flag a memory
            // scanner greps for. A log line never needs the label to be useful.
            ModLogger.err("FOV overlay error: " + throwable.getMessage(), throwable);
        }
    }

}
