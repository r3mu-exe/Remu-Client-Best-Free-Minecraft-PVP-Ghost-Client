package com.lambyvals.lumenpulse.arc;

import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.AttackRangeComponent;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.tag.ItemTags;

public final class ArcSupport {
    private ArcSupport() {
    }

    public static int findSpearSlot(ClientPlayerEntity player) {
        for (int slot = 0; slot < 9; slot++) {
            if (player.getInventory().getStack(slot).isIn(ItemTags.SPEARS)) {
                return slot;
            }
        }
        return -1;
    }

    public static double maximumRange(ItemStack spear, ClientPlayerEntity player, double fallback) {
        AttackRangeComponent range = spear.get(DataComponentTypes.ATTACK_RANGE);
        return range == null ? fallback : range.getEffectiveMaxRange(player);
    }
}

