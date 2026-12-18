package dev.renderbridge.feature.world;

import dev.renderbridge.compat.Access;
import dev.renderbridge.config.BooleanSettingEntry;
import dev.renderbridge.config.LegacySettingOrder;
import dev.renderbridge.config.NumberSettingEntry;
import dev.renderbridge.config.SettingEntry;
import dev.renderbridge.event.events.ItemUseListener;
import dev.renderbridge.event.events.TickListener;
import dev.renderbridge.feature.Feature;
import dev.renderbridge.feature.FeatureCategory;
import dev.renderbridge.util.ProtectedText;
import net.minecraft.item.Item;

import java.util.List;

abstract class ThrowPaceFeature extends Feature implements TickListener, ItemUseListener {
    // Reserve the retired setting's position so legacy files still resolve the module keybind.
    private final BooleanSettingEntry retiredRow = new BooleanSettingEntry("", false);
	private final NumberSettingEntry delay = new NumberSettingEntry(ProtectedText.fromInts(new int[]{0x5a,0x72,0x60,0x64,0x7b}), 0, 10, 0, 1)
			.setDescription(ProtectedText.fromInts(new int[]{0x53,0x7e,0x62,0x6c,0x6f,0x4e,0x5d,0x9,0x52,0x36,0x37,0x26,0x39,0x63,0x1a,0x14,0x1a,0x10,0xf9,0xf0,0xfc,0xab,0xf4,0xd1,0xc4,0xc0,0xd3,0xae,0xf4,0xf3,0x92,0xa4,0x8c,0x98,0xcc,0x90,0x91,0x7e,0x63,0x29,0x72,0x57,0x51,0xd,0x4c,0x42,0x2b,0x25,0x2b,0x34,0x8,0x55,0x0,0xa,0x14,0xfc,0xb8}));
    private long tick;
    private long lastUse;

    protected ThrowPaceFeature(CharSequence name, CharSequence description) {
        super(name, description, -1, FeatureCategory.WORLD);
        addSettings(delay);
    }

    @Override
    public List<SettingEntry<?>> legacySettingOrder() {
        return LegacySettingOrder.build(List.of(retiredRow), getSettings(), List.of(delay));
    }

    @Override
    public void onEnable() {
        tick = 0;
        lastUse = -10;
        eventBus.add(TickListener.class, this);
        eventBus.add(ItemUseListener.class, this, -100);
        super.onEnable();
    }

    @Override
    public void onDisable() {
        eventBus.remove(TickListener.class, this);
        eventBus.remove(ItemUseListener.class, this);
        super.onDisable();
    }

    @Override
    public void onTick() {
        tick++;
        if (applies() && ready()) Access.setHandPace(mc, 0);
    }

    @Override
    public void onItemUse(ItemUseEvent event) {
        if (event.isCancelled() || !applies()) return;
        if (!ready()) {
            event.cancel();
            return;
        }
        lastUse = tick;
    }

    private boolean ready() {
        return tick - lastUse >= Math.max(1, delay.getValueInt());
    }

    private boolean applies() {
        return mc.world != null && mc.player != null && !mc.player.isDead() && mc.currentScreen == null
                && matches(mc.player.getMainHandStack().getItem());
    }

    protected abstract boolean matches(Item item);
}
