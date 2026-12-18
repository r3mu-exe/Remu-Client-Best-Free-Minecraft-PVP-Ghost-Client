package dev.renderbridge.feature.visual;

import dev.renderbridge.compat.CompatFacade;
import dev.renderbridge.compat.CradleHold;
import dev.renderbridge.config.ModeSettingEntry;
import dev.renderbridge.feature.Feature;
import dev.renderbridge.feature.FeatureCategory;
import dev.renderbridge.util.ProtectedText;

/**
 * Item Physics — a 1:1 port of Releon's module of the same name: dropped items stop standing on
 * their corner and settle flat on the ground, and an item thrown through the air tumbles end over
 * end instead of spinning about the vertical axis like a yoyo.
 *
 * <p><b>What came over 1:1 is the shape of the motion.</b> Releon puts all of it in a mixin on the
 * item renderer and gives the module exactly one row; the row is here, and the mixin is
 * {@code HollowMixin}, a line-for-line port of the source's own: a resting item is
 * lowered to its model's own floor ({@code -minY + 0.0625}), turned ninety degrees about x so its
 * stack lies on its back, and lifted by half its own height so the pile is not drawn through the
 * block it sits on; a flying one keeps the source's own tumble,
 * {@code (age * 15 + uniqueOffset * 360) % 360} degrees about x, on top of the vanilla spin about y.
 *
 * <p><b>And what makes it hold still is the source's memory, not the game's ground flag.</b> An item
 * is laid down while it is on the ground <i>and</i> for the eight ticks after it leaves it, and the
 * moment it moves faster than 0.08 a tick in any direction the memory is dropped. That rule lives in
 * {@link CradleHold} with the two maps the source keeps (the state being drawn, and a countdown per
 * entity), because a mixin may only carry injection handlers and private members - and because it is
 * the half of this module a copy gets wrong: a port that reads {@code onGround} alone snaps the item
 * upright for a frame every time it is nudged, and one that never expires the hold floats it flat
 * while it is falling.
 *
 * <p><b>The one row is the source's own.</b> {@code Physics} is a picker with a single entry,
 * {@code Normal}, exactly as the source declares it: the source has one physics mode and reserves
 * the row's shape for more. The module is off by default, as every module here is, and switching it
 * off writes the neutral flag back so a client that never touches the row draws vanilla's items
 * byte for byte.
 */
public final class SiltCradleFeature extends Feature {

    /** The one mode the source ships, and the only constant of its own picker. */
    public enum Physics {
        Normal
    }

    /** The source's own row, name and help, from the source's own text. */
    private final ModeSettingEntry<Physics> physics = new ModeSettingEntry<>(
        ProtectedText.fromInts(new int[]{0x4E,0x7F,0x75,0x76,0x6B,0x58,0x43}),
        Physics.Normal, Physics.class)
        .setDescription(ProtectedText.fromInts(new int[]{0x5A,0x65,0x63,0x75,0x72,0x5E,0x54,0x09,0x4F,0x2B,
            0x31,0x20,0x6A,0x33,0x10,0x08,0x1D,0x0E,0xFF,0xE6,0xB2,0xE6,0xEF,0xDD,0xD3,0x81}));

    public SiltCradleFeature() {
        super(
            ProtectedText.fromInts(new int[]{0x57,0x63,0x69,0x68,0x22,0x6B,0x58,0x50,0x55,0x36,0x37,0x3E}),
            ProtectedText.fromInts(new int[]{0x5F,0x73,0x68,0x76,0x22,0x5C,0x42,0x46,0x53,0x31,0x30,0x6D,0x3A,
                0x2B,0x01,0x02,0x07,0x04,0xEF,0xB5,0xE6,0xE4,0xA0,0xDD,0xC4,0xC0,0xD4,0xAD,0xBF,0xB7,0xE8,
                0xA8,0x8A,0x92,0x81,0x96,0xCC}),
            -1,
            FeatureCategory.VISUAL
        );
        addSettings(physics);
    }

    /* ── The bridge ── */

    /** The flag is written before anything else, so the very next item drawn is already settled. */
    @Override
    public void onEnable() {
        CompatFacade.itemPhysics = true;
        super.onEnable();
    }

    /** And the neutral value on the way out: a client with this row off draws vanilla's items. */
    @Override
    public void onDisable() {
        CompatFacade.itemPhysics = false;
        CradleHold.clear();
        super.onDisable();
    }
}
