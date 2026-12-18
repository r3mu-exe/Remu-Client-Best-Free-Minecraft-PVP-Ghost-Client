package dev.renderbridge.feature.world.silt;

import dev.renderbridge.compat.Access;
import net.minecraft.block.SlabBlock;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.BlockItem;
import net.minecraft.item.CrossbowItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.packet.c2s.play.UpdateSelectedSlotC2SPacket;
import net.minecraft.util.Hand;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

public final class Pouch {
    private static final MinecraftClient mc = MinecraftClient.getInstance();

    /** Every rail that accepts a minecart, in the order the Xbow module prefers them. */
    public static final List<Item> RAILS = List.of(
            Items.RAIL,
            Items.ACTIVATOR_RAIL,
            Items.DETECTOR_RAIL,
            Items.POWERED_RAIL
    );

    /** Where an item is: a hotbar slot in the main hand, or the offhand. */
    public record ItemSource(Hand hand, int slot) {
        public static final ItemSource NONE = new ItemSource(null, -1);

        public boolean isNone() {
            return hand == null;
        }

        public boolean offhand() {
            return hand == Hand.OFF_HAND;
        }
    }

    private Pouch() {
    }

    public static int hotbarSlot(Item item) {
        return hotbarSlotMatching(stack -> stack.isOf(item));
    }

    public static int hotbarSlotMatching(Predicate<ItemStack> predicate) {
        if (mc.player == null) {
            return -1;
        }
        PlayerInventory inventory = mc.player.getInventory();
        for (int slot = 0; slot < 9; slot++) {
            ItemStack stack = inventory.getStack(slot);
            if (!stack.isEmpty() && predicate.test(stack)) {
                return slot;
            }
        }
        return -1;
    }

    /** First hotbar slot holding any of the four rail variants. */
    public static int railSlot() {
        for (Item rail : RAILS) {
            int slot = hotbarSlot(rail);
            if (slot >= 0) {
                return slot;
            }
        }
        return -1;
    }

    public static int tntCartSlot() {
        return hotbarSlot(Items.TNT_MINECART);
    }

    public static int flintSlot() {
        return hotbarSlot(Items.FLINT_AND_STEEL);
    }

    /**
     * Where an item is held: the first hotbar slot with it, then the offhand. A cart in the offhand
     * means the main hand is free for the crossbow and the combo needs one swap fewer.
     */
    public static ItemSource source(Item item) {
        int slot = hotbarSlot(item);
        if (slot >= 0) {
            return new ItemSource(Hand.MAIN_HAND, slot);
        }
        if (offhandStack().isOf(item)) {
            return new ItemSource(Hand.OFF_HAND, -1);
        }
        return ItemSource.NONE;
    }

    /**
     * The cheapest place to hold an item for a click: the offhand costs no swap, the selected slot
     * is already in hand, and only then is another hotbar slot taken. A reactive module uses this so
     * it never spends a tick changing to an item it could already be holding.
     */
    public static ItemSource sourcePreferringOffhand(Predicate<ItemStack> predicate) {
        if (mc.player == null) {
            return ItemSource.NONE;
        }
        if (predicate.test(offhandStack())) {
            return new ItemSource(Hand.OFF_HAND, -1);
        }
        int selected = selectedSlot();
        if (selected >= 0 && predicate.test(mc.player.getInventory().getStack(selected))) {
            return new ItemSource(Hand.MAIN_HAND, selected);
        }
        int slot = hotbarSlotMatching(predicate);
        return slot >= 0 ? new ItemSource(Hand.MAIN_HAND, slot) : ItemSource.NONE;
    }

    /** Any rail variant: a hotbar rail wins over an offhand one, as before. */
    public static ItemSource railSource() {
        for (Item rail : RAILS) {
            int slot = hotbarSlot(rail);
            if (slot >= 0) {
                return new ItemSource(Hand.MAIN_HAND, slot);
            }
        }
        ItemStack offhand = offhandStack();
        for (Item rail : RAILS) {
            if (offhand.isOf(rail)) {
                return new ItemSource(Hand.OFF_HAND, -1);
            }
        }
        return ItemSource.NONE;
    }

    /**
     * The crossbow to use: a loaded one from any hotbar slot or the offhand first, then any crossbow,
     * loaded or not — the build has to run even when nothing is loaded.
     */
    public static ItemSource bowSource() {
        ItemSource charged = chargedBowSource();
        if (!charged.isNone()) {
            return charged;
        }
        int slot = hotbarSlotMatching(stack -> stack.getItem() instanceof CrossbowItem);
        if (slot >= 0) {
            return new ItemSource(Hand.MAIN_HAND, slot);
        }
        if (offhandStack().getItem() instanceof CrossbowItem) {
            return new ItemSource(Hand.OFF_HAND, -1);
        }
        return ItemSource.NONE;
    }

    public static ItemSource tntCartSource() {
        return source(Items.TNT_MINECART);
    }

    /**
     * Every TNT cart the player is carrying: each hotbar slot in order, then the offhand. Minecart
     * items do not stack, so one entry here is one cart that can be placed — which is exactly what
     * a double cart needs, from one hand and the other.
     */
    public static List<ItemSource> tntCartSources() {
        List<ItemSource> out = new ArrayList<>(2);
        if (mc.player == null) {
            return out;
        }
        PlayerInventory inventory = mc.player.getInventory();
        for (int slot = 0; slot < 9; slot++) {
            if (inventory.getStack(slot).isOf(Items.TNT_MINECART)) {
                out.add(new ItemSource(Hand.MAIN_HAND, slot));
            }
        }
        if (offhandStack().isOf(Items.TNT_MINECART)) {
            out.add(new ItemSource(Hand.OFF_HAND, -1));
        }
        return out;
    }

    /** A hotbar slot with a TNT cart, for the fallback when the offhand refuses to place one. */
    public static int hotbarCartSlot() {
        return tntCartSlot();
    }

    public static ItemSource flintSource() {
        return source(Items.FLINT_AND_STEEL);
    }

    /** Any slab, hotbar first then offhand: the shield the safe layout places. */
    public static ItemSource slabSource() {
        int slot = hotbarSlotMatching(Pouch::isSlab);
        if (slot >= 0) {
            return new ItemSource(Hand.MAIN_HAND, slot);
        }
        return isSlab(offhandStack()) ? new ItemSource(Hand.OFF_HAND, -1) : ItemSource.NONE;
    }

    /** A placeable slab item of any type. */
    public static boolean isSlab(ItemStack stack) {
        return !stack.isEmpty()
                && stack.getItem() instanceof BlockItem blockItem
                && blockItem.getBlock() instanceof SlabBlock;
    }

    public static ItemStack offhandStack() {
        return mc.player == null ? ItemStack.EMPTY : mc.player.getOffHandStack();
    }

    public static int crossbowSlot() {
        return hotbarSlotMatching(stack -> stack.getItem() instanceof CrossbowItem);
    }

    /** First hotbar slot holding a crossbow that actually has its projectiles loaded. */
    public static int chargedCrossbowSlot() {
        return hotbarSlotMatching(Pouch::isCharged);
    }

    /** A loaded crossbow where it is held: hotbar first, then the offhand. */
    public static ItemSource chargedBowSource() {
        int slot = chargedCrossbowSlot();
        if (slot >= 0) {
            return new ItemSource(Hand.MAIN_HAND, slot);
        }
        return isCharged(offhandStack()) ? new ItemSource(Hand.OFF_HAND, -1) : ItemSource.NONE;
    }

    /** The stack an item source points at, or an empty stack when it points nowhere. */
    public static ItemStack stackAt(ItemSource source) {
        if (source == null || source.isNone() || mc.player == null) {
            return ItemStack.EMPTY;
        }
        return source.offhand() ? offhandStack() : mc.player.getInventory().getStack(source.slot());
    }

    /** The hotbar slot the player is holding right now, or -1 with no player. */
    public static int selectedSlot() {
        return mc.player == null ? -1 : mc.player.getInventory().getSelectedSlot();
    }

    /** The hotbar slot the server currently believes is selected, or -1 without a player. */
    public static int serverSlot() {
        return mc.interactionManager == null ? -1 : Access.sentSlot(mc.interactionManager);
    }

    /** Selects a hotbar slot. The change reaches the server on the next player-input packet. */
    public static void select(int slot) {
        if (mc.player == null || slot < 0 || slot > 8) {
            return;
        }
        mc.player.getInventory().setSelectedSlot(slot);
    }

    /**
     * Selects a hotbar slot and tells the server in this tick. A step that changes its item can then
     * click on a later tick without a held-item change sharing the use packet's tick.
     */
    public static boolean selectNow(int slot) {
        if (slot < 0 || slot > 8 || !canChangeSlot()) {
            return false;
        }
        select(slot);
        // The game normally syncs the selected slot lazily, immediately before the next interaction.
        // Send it here instead and mark it sent, so the use that follows on the next tick carries no
        // HeldItemSlot packet (Vulcan BadPackets J / Grim's conflicting-action order).
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.getNetworkHandler() != null && client.interactionManager != null) {
            client.getNetworkHandler().sendPacket(new UpdateSelectedSlotC2SPacket(slot));
            Access.sentSlot(client.interactionManager, slot);
        }
        return true;
    }

    /**
     * Whether the hotbar may be changed right now. A change that reaches the server while a right
     * click is still being handled is the conflicting-action order PacketOrderE flags, so nothing is
     * switched until the press has been read and the use it started has finished.
     */
    public static boolean canChangeSlot() {
        return mc.player != null && !mc.player.isUsingItem() && !mc.options.useKey.isPressed()
                && !Contact.clickedThisTick();
    }

    public static ItemStack selectedStack() {
        return mc.player == null ? ItemStack.EMPTY : mc.player.getMainHandStack();
    }

    public static boolean isCrossbow(ItemStack stack) {
        return !stack.isEmpty() && stack.getItem() instanceof CrossbowItem;
    }

    /** Loaded crossbow: the projectiles have already been loaded into the stack. */
    public static boolean isCharged(ItemStack stack) {
        return isCrossbow(stack) && CrossbowItem.isCharged(stack);
    }
}
