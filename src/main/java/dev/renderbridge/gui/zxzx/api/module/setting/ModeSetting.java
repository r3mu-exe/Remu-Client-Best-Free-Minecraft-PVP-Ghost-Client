package dev.renderbridge.gui.zxzx.api.module.setting;

import dev.renderbridge.util.ProtectedText;
import lombok.Getter;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Supplier;

@Getter
public class ModeSetting extends Setting<CharSequence> {
    private final List<CharSequence> modes = new ArrayList<>();

    public interface NamedChoice {
        CharSequence getName();
    }

    public ModeSetting(CharSequence name) {
        super(name);
    }

    public ModeSetting values(CharSequence... values) {
        modes.addAll(Arrays.asList(values));
        if (value == null && !modes.isEmpty()) {
            value = modes.getFirst();
        }
        return this;
    }

    public ModeSetting values(Enum<?>... enums) {
        modes.addAll(Arrays.stream(enums).map(ModeSetting::labelFor).toList());
        if (value == null && !modes.isEmpty()) {
            value = modes.getFirst();
        }
        return this;
    }

    public ModeSetting value(Enum<?> e) {
        return value(e != null ? labelFor(e) : null);
    }

    public boolean is(Enum<?> e) {
        if (e == null) return false;
        return is(labelFor(e));
    }

    @Override
    public ModeSetting value(CharSequence value) {
        setValue(value);
        return this;
    }

    @Override
    public void setValue(CharSequence value) {
        if (sameValue(value)) return;
        super.setValue(value);
        runAction();
    }

    @Override
    public ModeSetting setVisible(Supplier<Boolean> condition) {
        return (ModeSetting) super.setVisible(condition);
    }

    @Override
    public ModeSetting onAction(Runnable action) {
        return (ModeSetting) super.onAction(action);
    }

    public boolean is(CharSequence value) {
        return ProtectedText.equalsIgnoreCase(getValue(), value);
    }

    /** Index of a mode label without materialising either side. */
    public int indexOf(CharSequence value) {
        for (int i = 0; i < modes.size(); i++) {
            if (ProtectedText.equalsIgnoreCase(modes.get(i), value)) return i;
        }
        return -1;
    }

    private static CharSequence labelFor(Enum<?> e) {
        if (e instanceof NamedChoice choice) return choice.getName();
        return ProtectedText.encode(e.name());
    }
}
