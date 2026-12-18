package dev.renderbridge.feature.attack.quell.settings;

import dev.renderbridge.config.ChoiceSettingEntry;
import dev.renderbridge.config.SettingEntry;
import dev.renderbridge.feature.attack.quell.utils.items.ItemGroups;
import dev.renderbridge.util.ProtectedText;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;

/**
 * Which main-hand item the module is allowed to work with.
 *
 * <p>The source ships a tick list of every item in the registry; a text list of four hundred
 * names is not a control a player can use, and a stored id is not a thing they can read back. The
 * question the module really asks is "may I act while this is in the hand", and every answer it
 * has ever shipped is one of five - so the row is one choice, and nothing about the modules'
 * behaviour moves with it.
 */
public final class ItemListSetting extends Setting
        implements dev.renderbridge.feature.attack.quell.MinecraftAccess {

    private static final CharSequence HELD_ANY = ProtectedText.fromInts(new int[]{0x5f, 0x79, 0x75});
    private static final CharSequence HELD_EDGE = ProtectedText.fromInts(new int[]{0x4d, 0x60, 0x63, 0x77, 0x66});
    private static final CharSequence HELD_CLEAVE = ProtectedText.fromInts(new int[]{0x5f, 0x6f, 0x69});
    private static final CharSequence HELD_PAIR = ProtectedText.fromInts(
            new int[]{0x4d, 0x60, 0x63, 0x77, 0x66, 0x1b, 0x1b, 0x9, 0x67, 0x27, 0x31});
    private static final CharSequence HELD_QUAKE = ProtectedText.fromInts(new int[]{0x53, 0x76, 0x6f, 0x60});

    private static final int CHOICE_ANY = 0;
    private static final int CHOICE_EDGE = 1;
    private static final int CHOICE_CLEAVE = 2;
    private static final int CHOICE_PAIR = 3;
    private static final int CHOICE_QUAKE = 4;
    private static final int CHOICE_CRYSTAL = 5;

    public final ChoiceSettingEntry row;

    public ItemListSetting(CharSequence label) {
        row = new ChoiceSettingEntry(label,
                new CharSequence[]{HELD_ANY, HELD_EDGE, HELD_CLEAVE, HELD_PAIR, HELD_QUAKE,
                        ProtectedText.fromInts(new int[]{0x5D,0x65,0x75,0x76,0x76,0x5A,0x5C,0x09})}, CHOICE_ANY);
        row.setDescription(ProtectedText.fromInts(new int[]{0x49, 0x7f, 0x65, 0x66, 0x6a, 0x1b, 0x5d, 0x48, 0x4f, 0x31, 0x74, 0x25, 0x2b, 0x2d, 0x1c, 0x51, 0x7, 0x13, 0xf9, 0xf8, 0xb2, 0xff, 0xe8, 0xd0, 0xc5, 0x8f, 0xc9, 0xb2, 0xbe, 0xa6, 0xa4, 0xa4, 0xde, 0x80, 0x83, 0x97, 0x89, 0x68, 0x30, 0x7e, 0x6f, 0x4b, 0x5c, 0x3, 0xa, 0x62, 0x36, 0x28, 0x6e, 0x34, 0x17, 0x1c, 0x2, 0x18, 0x40, 0xed, 0xfe, 0xea, 0xa4, 0xde, 0xd2, 0xd6, 0xcb, 0xca, 0xf0}));
    }

    /** Zero is the "no condition" answer the modules test for, so it keeps that meaning. */
    public int getSelectedCount() {
        return row.index() == CHOICE_ANY ? 0 : 1;
    }

    public boolean isEntrySelected(Item item) {
        return matches(item);
    }

    /** Source compatibility hook used by Echo Auto Crystal's default crystal-only selection. */
    public void setEntrySelected(Item item, boolean selected) {
        if (item == Items.END_CRYSTAL && selected) row.select(CHOICE_CRYSTAL);
        else if (item == Items.END_CRYSTAL && !selected && row.index() == CHOICE_CRYSTAL) row.select(CHOICE_ANY);
    }

    public boolean acceptsHeldItem() {
        if (row.index() == CHOICE_ANY) return true;
        if (CLIENT.player == null) return false;
        ItemStack stack = CLIENT.player.getMainHandStack();
        return !stack.isEmpty() && matches(stack.getItem());
    }

    private boolean matches(Item item) {
        if (item == null) return false;
        return switch (row.index()) {
            case CHOICE_EDGE -> ItemGroups.swords().matches(item);
            case CHOICE_CLEAVE -> ItemGroups.axes().matches(item);
            case CHOICE_PAIR -> ItemGroups.swords().matches(item) || ItemGroups.axes().matches(item);
            case CHOICE_QUAKE -> item == Items.MACE;
            case CHOICE_CRYSTAL -> item == Items.END_CRYSTAL;
            default -> true;
        };
    }

    @Override
    public java.util.List<SettingEntry<?>> rows() {
        return java.util.List.of(row);
    }
}
