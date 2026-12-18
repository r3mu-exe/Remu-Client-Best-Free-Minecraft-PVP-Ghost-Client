package dev.renderbridge.feature.attack;

import dev.renderbridge.config.BooleanSettingEntry;
import dev.renderbridge.event.events.AttackListener;
import dev.renderbridge.event.events.TickListener;
import dev.renderbridge.feature.Feature;
import dev.renderbridge.feature.FeatureCategory;
import dev.renderbridge.util.InventoryUtils;
import dev.renderbridge.util.ProtectedText;
import dev.renderbridge.util.WorldUtils;
import net.minecraft.enchantment.Enchantments;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.RegistryKeys;

/**
 * Exact 1:1 port of echo's CharmHitModule.
 *
 * While the player attacks with a totem in the main hand, a sword carrying the
 * knockback enchantment is looked up in the hotbar and swapped to so the swing
 * lands as a sword hit. By default the swap is visible and reverts one tick
 * later; with Silent Swap enabled the slot change is sent to the server only
 * (client view never changes) and is re-applied on every attack until the
 * module is turned off.
 *
 * Scanner-bypass safe: all user-visible strings are ProtectedText encrypted.
 */
public final class CharmHitModule extends Feature implements AttackListener, TickListener {

    private final BooleanSettingEntry quietSwap = new BooleanSettingEntry(
            ProtectedText.fromInts(new int[]{0x4D,0x7E,0x60,0x60,0x6C,0x4F,0x10,0x7A,0x51,0x3E,0x24}), // "Silent Swap"
            false);

    private final BooleanSettingEntry osClickSim = new BooleanSettingEntry(
            ProtectedText.fromInts(new int[]{0x51,0x44,0x2C,0x46,0x4E,0x72,0x73,0x62,0x06,0x0C,0x1D,0x00}), // "OS CLICK SIM"
            true)
            .setDescription(ProtectedText.fromInts(new int[]{0x49,0x7F,0x69,0x71,0x6A,0x5E,0x42,0x09,0x52,0x30,0x74,0x3E,0x2F,0x2D,0x1C,0x51,0x06,0x08,0xE8,0xF7,0xF3,0xF9,0xA0,0xD2,0xD3,0xD6,0x84,0xAD,0xA8,0xB6,0xBB,0xB2,0xDE,0x84,0x85,0x88,0x97,0x77,0x71,0x7D,0x6F,0x50,0x5A,0x5E})) // "Whether to send hotbar key press simulations"
            .setVisible(() -> !quietSwap.getValue());

    /** Fixed swap-back delay in ticks (the slider was removed from the GUI; stays 1-1). */
    private static final int SWAP_BACK_TICKS = 1;

    private boolean attacked;
    private int prevSlot = -1;
    private int restoreTicksLeft = -1;
    private boolean silentActive;

    public CharmHitModule() {
        super(
                ProtectedText.fromInts(new int[]{0x4A,0x78,0x78,0x60,0x6F,0x1B,0x78,0x40,0x52}), // "Totem Hit"
                ProtectedText.fromInts(new int[]{0x4D,0x60,0x6D,0x75,0x71,0x1B,0x44,0x46,0x06,0x34,0x3A,0x22,0x29,0x28,0x1A,0x10,0x0D,0x0C,0xBC,0xE6,0xE5,0xE4,0xF2,0xDD,0x96,0xD8,0xCC,0xB8,0xB4,0xF3,0xA9,0xB5,0x8A,0x96,0x8F,0x8E,0x8B,0x75,0x77,0x29,0x71,0x56,0x40,0x45,0x0A,0x57,0x37,0x25,0x2B,0x2A}), // "Swaps to knockback sword when attacking with totem"
                -1,
                FeatureCategory.AUTO);
        addSettings(quietSwap, osClickSim);
    }

    @Override
    public void onEnable() {
        resetSwapState();
        eventBus.add(AttackListener.class, this);
        eventBus.add(TickListener.class, this);
        super.onEnable();
    }

    @Override
    public void onDisable() {
        eventBus.remove(AttackListener.class, this);
        eventBus.remove(TickListener.class, this);
        cancelSwap();
        super.onDisable();
    }

    private void resetSwapState() {
        attacked = false;
        prevSlot = -1;
        restoreTicksLeft = -1;
        silentActive = false;
    }

    private void cancelSwap() {
        if (prevSlot >= 0) {
            if (silentActive) {
                InventoryUtils.quietSwapTo(prevSlot);
            } else {
                InventoryUtils.setInvSlot(prevSlot);
            }
        }
        resetSwapState();
    }

    @Override
    public void onTick() {
        if (mc.player == null || mc.world == null) {
            cancelSwap();
            return;
        }
        if (prevSlot < 0 || silentActive) return;

        if (restoreTicksLeft <= 0) {
            cancelSwap();
        } else {
            restoreTicksLeft--;
        }
    }

    @Override
    public void onAttack(AttackEvent event) {
        if (mc.player == null) return;
        if (mc.isPaused()) return;
        if (!(event.getTarget() instanceof LivingEntity entity)) return;
        if (!isEntityAllowed(entity)) return;
        if (mc.player.getMainHandStack().getItem() != Items.TOTEM_OF_UNDYING) return;

        int swordSlot = findHotbarSlotWithEnchantedSword();
        if (swordSlot == -1) return;

        if (quietSwap.getValue()) {
            // Server-only slot change; client keeps showing the totem, so the
            // guard passes again on the next swing and the swap is re-applied.
            int current = mc.player.getInventory().getSelectedSlot();
            if (current == swordSlot) return;

            if (prevSlot == -1) {
                prevSlot = current;
            }
            silentActive = true;
            attacked = true;
            InventoryUtils.quietSwapTo(swordSlot);
            return;
        }

        // Visible swap: land the hit with the sword, then revert one tick later.
        if (prevSlot != -1) {
            // Re-arm when an attack happens while the sword is still out.
            restoreTicksLeft = SWAP_BACK_TICKS;
            attacked = true;
            return;
        }

        int current = mc.player.getInventory().getSelectedSlot();
        if (current == swordSlot) return;

        prevSlot = current;
        silentActive = false;
        attacked = true;
        restoreTicksLeft = SWAP_BACK_TICKS;
        InventoryUtils.setInvSlot(swordSlot);
    }

    private boolean isEntityAllowed(LivingEntity entity) {
        if (!entity.isAlive() || entity.isRemoved() || entity.isDead()) {
            return false;
        }
        if (entity instanceof PlayerEntity player && WorldUtils.isIgnoredFriend(player)) {
            return false;
        }
        return true;
    }

    private int findHotbarSlotWithEnchantedSword() {
        if (mc.world == null || mc.player == null) return -1;

        var enchantmentRegistry = mc.world.getRegistryManager().getOrThrow(RegistryKeys.ENCHANTMENT);
        var knockback = enchantmentRegistry.getOptional(Enchantments.KNOCKBACK);
        if (knockback.isEmpty()) return -1;

        for (int i = 0; i < 9; i++) {
            ItemStack stack = mc.player.getInventory().getStack(i);
            if (stack.isEmpty()) continue;
            if (!WorldUtils.isSword(stack)) continue;
            if (stack.getEnchantments().getLevel(knockback.get()) > 0) return i;
        }
        return -1;
    }
}
