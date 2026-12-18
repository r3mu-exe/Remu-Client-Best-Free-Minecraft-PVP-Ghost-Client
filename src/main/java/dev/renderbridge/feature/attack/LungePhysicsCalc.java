package dev.renderbridge.feature.attack;

import com.lambyvals.lambdaclick.ConeHelper;
import dev.renderbridge.config.BooleanSettingEntry;
import dev.renderbridge.config.KeybindSettingEntry;
import dev.renderbridge.config.ModeSettingEntry;
import dev.renderbridge.config.NumberSettingEntry;
import dev.renderbridge.engine.DynamicLightingEngine;
import dev.renderbridge.event.events.AttackListener;
import dev.renderbridge.event.events.PacketSendListener;
import dev.renderbridge.event.events.TickListener;
import dev.renderbridge.feature.Feature;
import dev.renderbridge.feature.FeatureCategory;
import dev.renderbridge.util.InventoryUtils;
import dev.renderbridge.util.KeyUtils;
import dev.renderbridge.util.ProtectedText;
import dev.renderbridge.util.WorldUtils;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.Enchantments;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.play.ClientTickEndC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerActionC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerInteractBlockC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerInteractEntityC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerInteractItemC2SPacket;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;

/**
 * Spear Lunge — the spear's lunge ability, sent as the game's own STAB action.
 *
 * <p>Two ways in, the {@code Mode} row: {@code Attack} (the lunge rides the player's own hit — the
 * module stands the hit down, swaps to the lunge spear, stabs and puts the slot back a tick later)
 * and {@code Keypress} (one press of {@code Key} does the same; a press made while the lunge spear
 * is already in hand just stabs).
 *
 * <p>The cooldown gate is a row as well: {@code Vanilla} reads the attack-strength progress
 * ({@code Cooldown %}), {@code Paper} additionally refuses while the server still holds the spear
 * on its own item cooldown and needs the progress to be full.
 *
 * <p><b>Port notes.</b> Three helpers the source reached for have no counterpart here, and each is
 * answered by the thing that plays the same role in this client: the slot switch and its
 * server-side sync are {@link InventoryUtils#setInvSlot(int)} (the same selection plus the same
 * immediate slot packet), the slam hand-off reads Auto Mace's own quell stage instead of the source
 * client's {@code HitManager}, and the source's global "an action already went out this tick" flag
 * is this module's {@link #actionSentThisTick} — the packet event is fired for <b>every</b>
 * outgoing packet, not just this module's, so it sees the same thing the shared manager did.
 */
public final class LungePhysicsCalc extends Feature implements AttackListener, TickListener, PacketSendListener {

    /** {@code Attack}: the lunge rides the player's own hit. {@code Keypress}: it rides a key. */
    public enum LungeMode { Attack, Keypress }

    /** {@code Vanilla}: the attack-strength progress. {@code Paper}: plus the item cooldown. */
    public enum CooldownMode { Vanilla, Paper }

    private final ModeSettingEntry<LungeMode> mode = new ModeSettingEntry<>(
            ProtectedText.fromInts(new int[]{0x53,0x78,0x68,0x60}), LungeMode.Attack, LungeMode.class)
            .setDescription(ProtectedText.fromInts(new int[]{0x4A,0x65,0x65,0x62,0x65,0x5E,0x42,0x09,0x4A,0x2A,0x3A,0x2A,0x2F,0x63,0x17,0x1F,0x4E,0x06,0xE8,0xE1,0xF3,0xE8,0xEB,0x99,0xD9,0xDD,0x84,0xAB,0xB3,0xB2,0xE8,0xA0,0x9D,0x83,0x85,0x93,0x83,0x6F,0x75,0x29,0x6D,0x5A,0x4D}));

    /**
     * The lunge key.
     *
     * <p>Its label is the one this module shipped with ({@code Key}), not a new name: the row was
     * always the lunge key, and the registry's synthetic module keybind is appended <i>after</i> the
     * module's own settings - so a row named {@code Key} here keeps the saved layout exactly as it
     * was (this row stored as {@code Key}, the module toggle as {@code Key#2}). A new name would
     * have moved both keys and reset a bind a user had already set.
     */
    private final KeybindSettingEntry activateKey = new KeybindSettingEntry(
            ProtectedText.fromInts(new int[]{0x55,0x72,0x75}), -1, false)
            .setDescription(ProtectedText.fromInts(new int[]{0x55,0x72,0x75,0x25,0x76,0x54,0x10,0x5D,0x54,0x36,0x33,0x2A,0x2F,0x31,0x58,0x02,0x1E,0x02,0xFD,0xE7,0xB2,0xE7,0xF5,0xD7,0xD1,0xCA,0x84,0xB4,0xB4,0xF3,0x83,0xA4,0x87,0x87,0x9E,0x80,0x91,0x68,0x30,0x64,0x69,0x5B,0x51}));

    private final ModeSettingEntry<CooldownMode> cooldown = new ModeSettingEntry<>(
            ProtectedText.fromInts(new int[]{0x5D,0x78,0x63,0x69,0x66,0x54,0x47,0x47}), CooldownMode.Vanilla, CooldownMode.class)
            .setDescription(ProtectedText.fromInts(new int[]{0x5D,0x78,0x63,0x69,0x66,0x54,0x47,0x47,0x06,0x3C,0x3C,0x28,0x29,0x28,0x58,0x1D,0x01,0x00,0xF5,0xF6,0xB2,0xA3,0xD6,0xD8,0xD8,0xC6,0xC8,0xB1,0xBB,0xF3,0xA7,0xB3,0xDE,0xA7,0x8D,0x95,0x87,0x69,0x39}));

    private final NumberSettingEntry cooldownThreshold = new NumberSettingEntry(
            ProtectedText.fromInts(new int[]{0x5D,0x78,0x63,0x69,0x66,0x54,0x47,0x47,0x06,0x7A}), 0, 100, 85, 1)
            .setDescription(ProtectedText.fromInts(new int[]{0x53,0x7E,0x62,0x6C,0x6F,0x4E,0x5D,0x09,0x47,0x2B,0x20,0x2C,0x29,0x28,0x58,0x02,0x1A,0x15,0xF9,0xFB,0xF5,0xFF,0xE8,0x99,0xC6,0xDD,0xCB,0xBA,0xA8,0xB6,0xBB,0xB2,0xDE,0x85,0x89,0x94,0x97,0x72,0x62,0x6C,0x62,0x1F,0x56,0x48,0x4C,0x4C,0x2A,0x34,0x6E,0x2B,0x09,0x1B,0x15,0x02,0x0E,0xFE}));

    private final BooleanSettingEntry weaponsOnly = new BooleanSettingEntry(
            ProtectedText.fromInts(new int[]{0x49,0x72,0x6D,0x75,0x6D,0x55,0x43,0x09,0x69,0x31,0x38,0x34}), true)
            .setDescription(ProtectedText.fromInts(new int[]{0x51,0x79,0x60,0x7C,0x22,0x57,0x45,0x47,0x41,0x3A,0x74,0x3A,0x22,0x26,0x16,0x51,0x06,0x08,0xF0,0xF1,0xFB,0xE5,0xE7,0x99,0xD7,0x8F,0xD7,0xAA,0xB5,0xA1,0xAC,0xED,0xDE,0x96,0x94,0x80,0xCE,0x3B,0x7F,0x7B,0x26,0x52,0x55,0x4E,0x4F,0x03,0x31,0x3F,0x6E,0x06,0x08,0x01,0x13,0x08,0x0B,0xB9,0xFB,0xE0,0xE0,0xD8}));

    private final BooleanSettingEntry revertSlot = new BooleanSettingEntry(
            ProtectedText.fromInts(new int[]{0x4D,0x60,0x65,0x71,0x61,0x53,0x10,0x6B,0x47,0x3C,0x3F}), true)
            .setDescription(ProtectedText.fromInts(new int[]{0x4D,0x60,0x65,0x71,0x61,0x53,0x55,0x5A,0x06,0x3D,0x35,0x2E,0x21,0x63,0x0C,0x1E,0x4E,0x08,0xEE,0xFC,0xF5,0xE2,0xEE,0xD8,0xDA,0x8F,0xCC,0xB2,0xAE,0xB1,0xA9,0xB3,0xDE,0x84,0x80,0x8A,0x96,0x3B,0x71,0x6F,0x72,0x5A,0x46,0x0D,0x46,0x56,0x36,0x36,0x27,0x29,0x1B}));

    private int originalSlot = -1;
    private boolean shouldRevertSlot = false;
    private boolean keyWasDown = false;
    /**
     * Whether an action packet already left this tick — this module's or anyone else's.
     *
     * <p>The send event is fired for every outgoing packet, so this is the same global answer the
     * source client asked its antiban manager for; the tick-end packet (1.21.2+ sends one at the
     * close of every client tick) is what clears it. The head of the module's own tick clears it as
     * well, exactly as the source did.
     */
    private boolean actionSentThisTick = false;
    private int swapTick = -1;

    public LungePhysicsCalc() {
        super(
                ProtectedText.fromInts(new int[]{0x4D,0x67,0x69,0x64,0x70,0x1B,0x7C,0x5C,0x48,0x38,0x31}),
                ProtectedText.fromInts(new int[]{0x4B,0x64,0x69,0x76,0x22,0x4F,0x58,0x4C,0x06,0x2C,0x24,0x28,0x2B,0x31,0x5F,0x02,0x4E,0x0B,0xE9,0xFB,0xF5,0xEE,0xA0,0xD8,0xD4,0xC6,0xC8,0xB4,0xAE,0xAA,0xE8,0xB5,0x91,0xD7,0x81,0x8A,0x94,0x7E,0x30,0x78,0x73,0x56,0x57,0x46,0x46,0x5A}),
                -1,
                FeatureCategory.ATTACK
        );
        addSettings(mode, activateKey, cooldown, cooldownThreshold, weaponsOnly, revertSlot);
    }

    /** True while a lunge's swap is still open (the slot has not been handed back yet). */
    public boolean isLunging() {
        return shouldRevertSlot;
    }

    @Override
    public void onEnable() {
        eventBus.add(AttackListener.class, this);
        eventBus.add(TickListener.class, this);
        eventBus.add(PacketSendListener.class, this);
        resetState();
        super.onEnable();
    }

    @Override
    public void onDisable() {
        eventBus.remove(AttackListener.class, this);
        eventBus.remove(TickListener.class, this);
        eventBus.remove(PacketSendListener.class, this);

        // The run is over, so the spear slot goes back now: a switch-back left armed past the
        // switch-off would be a hotbar slot the player never chose.
        if (originalSlot != -1 && mc.player != null) {
            InventoryUtils.setInvSlot(originalSlot);
        }
        resetState();
        super.onDisable();
    }

    private void resetState() {
        originalSlot = -1;
        shouldRevertSlot = false;
        keyWasDown = false;
        actionSentThisTick = false;
        swapTick = -1;
    }

    /** The tick-end packet closes a tick's actions; an action packet opens one. */
    @Override
    public void onPacketSend(PacketSendListener.PacketSendEvent event) {
        if (mc.player == null) return;
        Packet<?> packet = event.packet;

        if (packet instanceof ClientTickEndC2SPacket) {
            actionSentThisTick = false;
        } else if (isActionPacket(packet)) {
            actionSentThisTick = true;
        }
    }

    private boolean isActionPacket(Packet<?> packet) {
        return packet instanceof PlayerInteractEntityC2SPacket
                || packet instanceof PlayerInteractBlockC2SPacket
                || packet instanceof PlayerInteractItemC2SPacket
                || packet instanceof PlayerActionC2SPacket;
    }

    /**
     * Attack mode: the player's own hit is stood down and becomes a lunge.
     *
     * <p>Every gate below is a reason to leave the hit alone rather than a reason to fail: a lunge
     * that cannot go out must never swallow the hit the player asked for.
     */
    @Override
    public void onAttack(AttackListener.AttackEvent event) {
        if (!mode.isMode(LungeMode.Attack)) return;
        if (mc.player == null || mc.world == null || mc.currentScreen != null) return;
        // The player's own click only. This client fires the same event from another module's
        // attackEntity as well (the Triggerbot, the quell and crystal macros) - and a lunge must
        // never stand down a hit some other module spent its tick on. The source client's event
        // only ever came from the click, so this is the same set of ticks.
        if (event.getTarget() != null) return;
        // Already holding the lunge spear: the hit is the lunge, so nothing to swap.
        if (isHoldingSpearWithLunge()) return;
        if (!isHoldingAllowed()) return;
        // A swap is still open: this tick's hit belongs to the run that is finishing.
        if (shouldRevertSlot) return;
        // One action a tick, ours or anyone else's.
        if (actionSentThisTick) return;
        // The slam's own hit is the tick's, so the lunge keeps out of it.
        if (slamOwnsTheTick()) return;

        int spearSlot = getSpearSlotWithLunge();
        if (spearSlot == -1) return;
        if (!isCooledDown(spearSlot)) return;

        event.cancel();

        originalSlot = mc.player.getInventory().getSelectedSlot();
        InventoryUtils.setInvSlot(spearSlot);

        sendStabPacket();

        shouldRevertSlot = true;
        swapTick = mc.player.age;
    }

    @Override
    public void onTick() {
        if (mc.player == null || mc.world == null) {
            resetState();
            return;
        }

        actionSentThisTick = false;

        // ── Switch back ── one tick after the stab, and only into a tick whose head is still
        // empty: a slot packet behind an action is the order a server reads as a switch mid-fight.
        if (shouldRevertSlot) {
            if (mc.player.age > swapTick) {
                if (!actionSentThisTick) {
                    if (revertSlot.getValue() && originalSlot >= 0 && originalSlot <= 8) {
                        InventoryUtils.setInvSlot(originalSlot);
                    }
                    originalSlot = -1;
                    shouldRevertSlot = false;
                }
            }
        }

        // ── Keypress mode ── a rising edge of the activation key is one lunge.
        if (mode.isMode(LungeMode.Keypress) && mc.currentScreen == null) {
            boolean keyDown = KeyUtils.isKeyPressed(activateKey.getKey());
            if (keyDown && !keyWasDown) {
                if (isHoldingSpearWithLunge()) {
                    if (!actionSentThisTick) {
                        sendStabPacket();
                    }
                    keyWasDown = true;
                    return;
                }

                if (!shouldRevertSlot && !actionSentThisTick) {
                    int spearSlot = getSpearSlotWithLunge();
                    if (spearSlot != -1 && isCooledDown(spearSlot) && !slamOwnsTheTick()) {
                        originalSlot = mc.player.getInventory().getSelectedSlot();
                        InventoryUtils.setInvSlot(spearSlot);

                        sendStabPacket();

                        shouldRevertSlot = true;
                        swapTick = mc.player.age;
                    }
                }
            }
            keyWasDown = keyDown;
        }
    }

    /** The lunge itself: the game's own STAB action, and the swing that goes with it. */
    private void sendStabPacket() {
        if (mc.player == null || mc.getNetworkHandler() == null) return;

        mc.getNetworkHandler().sendPacket(
                new PlayerActionC2SPacket(PlayerActionC2SPacket.Action.STAB, BlockPos.ORIGIN, Direction.DOWN)
        );
        mc.player.swingHand(Hand.MAIN_HAND);
        actionSentThisTick = true;
    }

    private boolean isCooledDown(int spearSlot) {
        if (mc.player == null) return false;
        if (cooldown.isMode(CooldownMode.Vanilla)) {
            return mc.player.getAttackCooldownProgress(0.0F) >= (cooldownThreshold.getValueFloat() / 100.0F);
        } else if (cooldown.isMode(CooldownMode.Paper)) {
            if (spearSlot != -1) {
                ItemStack spearStack = mc.player.getInventory().getStack(spearSlot);
                if (mc.player.getItemCooldownManager().isCoolingDown(spearStack)) {
                    return false;
                }
            }
            return mc.player.getAttackCooldownProgress(0.0F) >= 1.0F;
        }
        return true;
    }

    /** Weapons Only: the lunge rides a weapon, never a random item in the hand. */
    private boolean isHoldingAllowed() {
        if (mc.player == null) return false;
        if (!weaponsOnly.getValue()) return true;

        ItemStack mainHand = mc.player.getMainHandStack();
        if (mainHand.isEmpty()) return false;

        return WorldUtils.isWeapon(mainHand)
                || WorldUtils.isSword(mainHand)
                || WorldUtils.isAxe(mainHand)
                || mainHand.isOf(Items.MACE);
    }

    /** The lunge spear if the hotbar has one, otherwise the first spear it finds. */
    private int getSpearSlotWithLunge() {
        if (mc.player == null) return -1;
        int fallbackSpearSlot = -1;
        for (int i = 0; i < 9; i++) {
            ItemStack stack = mc.player.getInventory().getStack(i);
            if (isSpear(stack)) {
                if (hasLungeEnchantment(stack)) {
                    return i;
                }
                if (fallbackSpearSlot == -1) {
                    fallbackSpearSlot = i;
                }
            }
        }
        return fallbackSpearSlot;
    }

    private boolean isHoldingSpearWithLunge() {
        if (mc.player == null) return false;
        ItemStack mainHand = mc.player.getMainHandStack();
        return isSpear(mainHand) && hasLungeEnchantment(mainHand);
    }

    private boolean hasLungeEnchantment(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        for (RegistryEntry<Enchantment> enchant : stack.getEnchantments().getEnchantments()) {
            if (enchant.matchesKey(Enchantments.LUNGE)) return true;
        }
        return false;
    }

    private boolean isSpear(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        return stack.getItem().getTranslationKey().toLowerCase().contains("spear") || stack.isOf(Items.TRIDENT);
    }

    /** True while Auto Mace's own quell half of a stun slam owns the tick. */
    private boolean slamOwnsTheTick() {
        ConeHelper quell = DynamicLightingEngine.INSTANCE.getFeatureRegistry().getModule(ConeHelper.class);
        return quell != null && quell.isEnabled() && quell.slamActive();
    }
}
