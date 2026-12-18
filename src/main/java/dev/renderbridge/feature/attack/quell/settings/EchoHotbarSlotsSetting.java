package dev.renderbridge.feature.attack.quell.settings;

import dev.renderbridge.config.BooleanSettingEntry;
import dev.renderbridge.config.SettingEntry;
import java.util.ArrayList;
import java.util.List;

/** Echo's independent nine-slot whitelist, not a contiguous range approximation. */
public final class EchoHotbarSlotsSetting extends Setting
        implements dev.renderbridge.feature.attack.quell.MinecraftAccess {
    private final BooleanSettingEntry[] slots = new BooleanSettingEntry[9];

    public EchoHotbarSlotsSetting(CharSequence label) {
        for (int index = 0; index < slots.length; index++) {
            slots[index] = new BooleanSettingEntry(label + " " + (index + 1), false);
            slots[index].setDescription(label);
        }
    }

    public boolean isSelected(int slot) { return slot >= 0 && slot < slots.length && slots[slot].getValue(); }
    public void select(int slot) { setSelected(slot, true); }
    public void setSelected(int slot, boolean selected) { if (slot >= 0 && slot < slots.length) slots[slot].setValue(selected); }
    public void toggle(int slot) { if (slot >= 0 && slot < slots.length) slots[slot].toggle(); }

    public boolean permitsCurrentSlot() {
        boolean any = false;
        for (BooleanSettingEntry slot : slots) any |= slot.getValue();
        return !any || CLIENT.player != null && isSelected(CLIENT.player.getInventory().getSelectedSlot());
    }

    public int chooseSelectedSlot() {
        int[] selected = new int[slots.length];
        int count = 0;
        for (int index = 0; index < slots.length; index++) if (slots[index].getValue()) selected[count++] = index;
        return count == 0 ? -1 : selected[dev.renderbridge.feature.attack.quell.utils.MathRng.randomInt(0, count)];
    }

    @Override
    public List<SettingEntry<?>> rows() {
        List<SettingEntry<?>> result = new ArrayList<>(slots.length);
        java.util.Collections.addAll(result, slots);
        return result;
    }
}
