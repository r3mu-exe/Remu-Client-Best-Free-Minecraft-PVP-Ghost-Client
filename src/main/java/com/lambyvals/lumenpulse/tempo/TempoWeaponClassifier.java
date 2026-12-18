package com.lambyvals.lumenpulse.tempo;

import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.registry.tag.ItemTags;

/** Recognizes the combat items accepted by CPS Only Weapon mode. */
public final class TempoWeaponClassifier {
    private TempoWeaponClassifier() {
    }

    public static boolean isWeapon(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }

        String itemPath = Registries.ITEM.getId(stack.getItem()).getPath();
        return matchesWeaponRules(
            stack.isIn(ItemTags.SWORDS),
            stack.isIn(ItemTags.AXES),
            stack.isOf(Items.MACE),
            stack.isOf(Items.TRIDENT),
            itemPath
        );
    }

    static boolean matchesWeaponRules(
        boolean swordTagged,
        boolean axeTagged,
        boolean quell,
        boolean trident,
        String itemPath
    ) {
        return swordTagged
            || axeTagged
            || quell
            || trident
            || itemPath != null && itemPath.contains("spear");
    }
}

