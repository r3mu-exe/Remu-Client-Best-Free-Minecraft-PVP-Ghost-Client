package dev.renderbridge.feature.attack.quell.settings;

import dev.renderbridge.config.RangeSettingEntry;
import dev.renderbridge.config.SettingEntry;
import dev.renderbridge.util.ProtectedText;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/**
 * The hotbar slots a module may reach into.
 *
 * <p>The source keeps a tick list of nine slots, which the interface drew as a typed field of
 * numbers - the one row a player could not read without being told what it was. Nine boxes with a
 * "first to last" slider say the same thing with two handles, and the whole of the range is what a
 * player ever selected anyway.
 */
public final class HotbarSlotsSetting extends Setting
        implements dev.renderbridge.feature.attack.quell.MinecraftAccess {

    private static final double FIRST_SLOT = 1.0D;
    private static final double LAST_SLOT = 9.0D;

    public final RangeSettingEntry row;

    public HotbarSlotsSetting(CharSequence label) {
        row = new RangeSettingEntry(label, FIRST_SLOT, LAST_SLOT, 1.0D, FIRST_SLOT, LAST_SLOT);
        row.setDescription(ProtectedText.fromInts(new int[]{0x4a, 0x7f, 0x69, 0x25, 0x6a, 0x54, 0x44, 0x4b, 0x47, 0x2d, 0x74, 0x3e, 0x26, 0x2c, 0xc, 0x2, 0x4e, 0x13, 0xf4, 0xfc, 0xe1, 0xab, 0xed, 0xd6, 0xd2, 0xda, 0xc8, 0xb8, 0xfa, 0xbe, 0xa9, 0xb8, 0xde, 0x82, 0x9f, 0x80, 0xce, 0x3b, 0x21, 0x29, 0x72, 0x50, 0x14, 0x14, 0x4}));
    }

    /** The row names slots the way the game does, so slot zero is the first handle's slot. */
    public boolean isSelected(int slot) {
        return slot >= 0 && slot + 1 >= row.getMinInt() && slot + 1 <= row.getMaxInt();
    }

    public boolean permitsCurrentSlot() {
        return CLIENT.player != null && isSelected(CLIENT.player.getInventory().getSelectedSlot());
    }

    public int chooseSelectedSlot() {
        int lowest = (int) Math.max(FIRST_SLOT, row.getMinInt());
        int highest = (int) Math.min(LAST_SLOT, row.getMaxInt());
        if (highest < lowest) return -1;
        return lowest - 1 + ThreadLocalRandom.current().nextInt(highest - lowest + 1);
    }

    @Override
    public List<SettingEntry<?>> rows() {
        return List.of(row);
    }
}
