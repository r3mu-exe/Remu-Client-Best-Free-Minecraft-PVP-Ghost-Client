package dev.renderbridge.feature.attack.quell.settings;

import java.util.function.Function;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;

/** Direct Echo item-list semantics: no selected entries means every held item is permitted. */
public final class EchoItemListSetting extends RegistryListSetting<Item>
        implements dev.renderbridge.feature.attack.quell.MinecraftAccess {
    public EchoItemListSetting(CharSequence label) {
        super(label, () -> Registries.ITEM);
    }

    @Override
    public Function<Item, String> getEntryLabel() {
        return item -> new ItemStack(item).getName().getString();
    }

    public boolean acceptsHeldItem() {
        if (getSelectedCount() == 0) return true;
        if (CLIENT.player == null) return false;
        ItemStack stack = CLIENT.player.getMainHandStack();
        return isEntrySelected(stack.isEmpty() ? Items.AIR : stack.getItem());
    }
}
