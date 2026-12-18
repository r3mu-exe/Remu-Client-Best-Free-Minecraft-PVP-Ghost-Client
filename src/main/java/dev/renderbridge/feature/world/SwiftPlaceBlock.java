package dev.renderbridge.feature.world;

import dev.renderbridge.event.events.TickListener;
import dev.renderbridge.event.events.ItemUseListener;
import dev.renderbridge.feature.FeatureCategory;
import dev.renderbridge.feature.Feature;
import dev.renderbridge.config.BooleanSettingEntry;
import dev.renderbridge.config.LegacySettingOrder;
import dev.renderbridge.config.NumberSettingEntry;
import dev.renderbridge.config.SettingEntry;
import dev.renderbridge.compat.Access;
import dev.renderbridge.util.ProtectedText;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;

import java.util.List;

/**
 * Fast Place — removes the item-use cooldown so blocks and items can be
 * placed/used back-to-back while holding right-click. Two settings control
 * which categories are affected: Items and Blocks.
 */
public final class SwiftPlaceBlock extends Feature implements TickListener, ItemUseListener {
    private final NumberSettingEntry delay = new NumberSettingEntry(ProtectedText.fromInts(new int[]{0x5a,0x72,0x60,0x64,0x7b}), 0, 10, 0, 1)
            .setDescription(ProtectedText.fromInts(new int[]{0x53,0x7e,0x62,0x6c,0x6f,0x4e,0x5d,0x9,0x52,0x36,0x37,0x26,0x39,0x63,0x1a,0x14,0x1a,0x10,0xf9,0xf0,0xfc,0xab,0xed,0xd8,0xc2,0xcc,0xcc,0xb4,0xb4,0xb4,0xe8,0xa3,0x92,0x98,0x8f,0x8e,0xc2,0x6b,0x7c,0x68,0x65,0x5a,0x59,0x48,0x44,0x57,0x2b,0x71,0x21,0x35,0x5c,0x1c,0x6,0xe,0xd,0xb9,0xe3,0xfc,0xe1,0xce,0x94}));
    private long tick;
    private long lastUse;

    // "Items"
    private final BooleanSettingEntry itemsToggle =
            new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x57,0x63,0x69,0x68,0x71}), true)
                    .setDescription(ProtectedText.fromInts(new int[]{0x5B,0x79,0x6D,0x67,0x6E,0x5E,0x10,0x4F,0x49,0x2D,0x74,0x24,0x3E,0x26,0x15,0x02}));

    // "Blocks"
    private final BooleanSettingEntry blocksToggle =
            new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x5C,0x7B,0x63,0x66,0x69,0x48}), true)
                    .setDescription(ProtectedText.fromInts(new int[]{0x5B,0x79,0x6D,0x67,0x6E,0x5E,0x10,0x4F,0x49,0x2D,0x74,0x2F,0x26,0x2C,0x1B,0x1A,0x1D}));

    public SwiftPlaceBlock() {
        super(
                // "Fast Place"
                ProtectedText.fromInts(new int[]{0x58,0x76,0x7F,0x71,0x22,0x6B,0x5C,0x48,0x45,0x3A}),
                // "Removes use delay for blocks and items"
                ProtectedText.fromInts(new int[]{0x4C,0x72,0x61,0x6A,0x74,0x5E,0x43,0x09,0x53,0x2C,0x31,0x6D,0x2E,0x26,0x14,0x10,0x17,0x47,0xFA,0xFA,0xE0,0xAB,0xE2,0xD5,0xD9,0xCC,0xCF,0xAE,0xFA,0xB2,0xA6,0xA5,0xDE,0x9E,0x98,0x80,0x8F,0x68}),
                -1, FeatureCategory.WORLD);
        addSettings(itemsToggle, blocksToggle, delay);
    }

    @Override
    public List<SettingEntry<?>> legacySettingOrder() {
        return LegacySettingOrder.build(List.of(itemsToggle, blocksToggle), getSettings(), List.of(delay));
    }

    @Override
    public void onEnable() {
        tick = 0;
        lastUse = -10;
        eventBus.add(TickListener.class, this);
        eventBus.add(ItemUseListener.class, this, -110);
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
        if (matchesHeldItem() && ready()) Access.setHandPace(mc, 0);
    }

    @Override
    public void onItemUse(ItemUseEvent event) {
        if (event.isCancelled() || !matchesHeldItem()) return;
        if (!ready()) {
            event.cancel();
            return;
        }
        lastUse = tick;
    }

    private boolean ready() {
        return tick - lastUse >= delay.getValueInt();
    }

    private boolean matchesHeldItem() {
        if (mc.world == null || mc.player == null || mc.currentScreen != null) return false;
        ItemStack stack = mc.player.getMainHandStack();
        if (stack.isEmpty()) return false;
        Item item = stack.getItem();

        if (item instanceof BlockItem) return blocksToggle.getValue();
        if (!itemsToggle.getValue()) return false;
        String id = Registries.ITEM.getId(item).getPath();
        return id.contains("experience") || id.contains("splash")
                || id.contains("lingering") || id.contains("ender_pearl");
    }
}
