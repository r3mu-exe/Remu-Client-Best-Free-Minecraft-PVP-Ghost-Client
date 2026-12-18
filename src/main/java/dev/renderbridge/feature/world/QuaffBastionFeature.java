package dev.renderbridge.feature.world;

import dev.renderbridge.config.BooleanSettingEntry;
import dev.renderbridge.config.NumberSettingEntry;
import dev.renderbridge.config.SettingEntry;
import dev.renderbridge.compat.Access;
import dev.renderbridge.compat.PointerCapture;
import dev.renderbridge.event.events.TickListener;
import dev.renderbridge.event.events.GameRenderListener;
import dev.renderbridge.event.events.ItemUseListener;
import dev.renderbridge.feature.Feature;
import dev.renderbridge.feature.FeatureCategory;
import dev.renderbridge.feature.attack.quell.render.bridge.MinecraftRenderState;
import dev.renderbridge.feature.attack.quell.settings.ChoiceSetting;
import dev.renderbridge.feature.attack.quell.utils.inventory.InventoryScreenSlots;
import dev.renderbridge.feature.attack.quell.utils.items.InventoryItems;
import dev.renderbridge.util.ProtectedText;
import dev.renderbridge.util.KeyUtils;
import net.minecraft.client.util.Window;
import net.minecraft.enchantment.Enchantments;
import net.minecraft.entity.ExperienceOrbEntity;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.screen.slot.Slot;
import net.minecraft.screen.slot.SlotActionType;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public final class QuaffBastionFeature extends Feature implements TickListener, GameRenderListener, ItemUseListener {
    private static final CharSequence SILENT_MODE = ProtectedText.fromInts(new int[]{0x4D,0x7E,0x60,0x60,0x6C,0x4F});
    private static final CharSequence CURSOR_MODE = ProtectedText.fromInts(new int[]{0x5D,0x62,0x7E,0x76,0x6D,0x49,0x10,0x7A,0x4F,0x32,0x21,0x21,0x2B,0x37,0x11,0x1E,0x00});
    private static final long CURSOR_MIN_MILLIS = 24L;
    private static final long CURSOR_MAX_MILLIS = 80L;
    private static final long CURSOR_HANDOFF_NANOS = 50_000_000L;
    private static final long RESTORE_SETTLE_NANOS = 75_000_000L;
    private static final long XP_CLICK_GRACE_NANOS = 650_000_000L;
    // A single vanilla bottle can repair up to 22 durability on a Mending piece.
    private static final int FINAL_XP_DEFICIT = 22;
    private static final long FINAL_XP_SPACING_NANOS = 100_000_000L;
    private static final long INCOMING_XP_SPACING_NANOS = 150_000_000L;

    private enum CursorPhase { IDLE, OPEN, SOURCE, TARGET, HANDOFF }

    private final ChoiceSetting mode = new ChoiceSetting(
            ProtectedText.fromInts(new int[]{0x53,0x78,0x68,0x60}), CURSOR_MODE,
            new CharSequence[]{SILENT_MODE, CURSOR_MODE});

    private final NumberSettingEntry lowThreshold = new NumberSettingEntry(
            ProtectedText.fromInts(new int[]{0x52,0x78,0x7B,0x25,0x56,0x53,0x42,0x4C,0x55,0x37,0x3B,0x21,0x2E}),
            0, 600, 383, 1)
            .setDescription(ProtectedText.fromInts(new int[]{0x5F,0x37,0x7C,0x6C,0x67,0x58,0x55,0x09,0x4F,0x2C,
                    0x74,0x3D,0x3F,0x37,0x58,0x13,0x0F,0x04,0xF7,0xB5,0xFD,0xE5,0xA0,0xD6,0xD8,0xC3,0xDD,0xFD,
                    0xAD,0xBB,0xAD,0xAF,0xDE,0x9E,0x98,0x96,0xC2,0x69,0x75,0x64,0x67,0x56,0x5A,0x44,0x44,0x44,
                    0x78,0x35,0x3B,0x35,0x1D,0x17,0x1B,0x07,0x09,0xED,0xEF,0xAF,0xED,0xCE,0x9A,0xD2,0xDC,0x81,
                    0xB2,0xB2,0xAD,0xB6,0xB6,0xDB,0x84,0x81,0x8F,0x6C,0x3A}));

    private final NumberSettingEntry highThreshold = new NumberSettingEntry(
            ProtectedText.fromInts(new int[]{0x56,0x7E,0x6B,0x6D,0x22,0x6F,0x58,0x5B,0x43,0x2C,0x3C,0x22,0x26,0x27}),
            0, 600, 400, 1)
            .setDescription(ProtectedText.fromInts(new int[]{0x5F,0x37,0x7C,0x6C,0x67,0x58,0x55,0x09,0x4F,0x2C,
                    0x74,0x39,0x2B,0x28,0x1D,0x1F,0x4E,0x08,0xFA,0xF3,0xB2,0xE4,0xEE,0xDA,0xD3,0x8F,0xCD,0xA9,
                    0xA9,0xF3,0xBA,0xA4,0x93,0x96,0x85,0x8B,0x8B,0x75,0x77,0x29,0x62,0x4A,0x46,0x4C,0x48,0x4A,
                    0x34,0x38,0x3A,0x3E,0x5C,0x1C,0x01,0x4B,0x01,0xED,0xB6,0xE3,0xE1,0xDC,0xC9,0xC7,0x88,0xD5,
                    0xB6,0xBE,0xBF,0xEB}));

    private final NumberSettingEntry actionDelay = new NumberSettingEntry(
            ProtectedText.fromInts(new int[]{0x5F,0x74,0x78,0x6C,0x6D,0x55,0x10,0x6D,0x43,0x33,0x35,0x34}),
            0, 1000, 0, 1)
            .setDescription(ProtectedText.fromInts(new int[]{0x53,0x7E,0x62,0x6C,0x6F,0x4E,0x5D,0x09,0x42,0x3A,
                    0x38,0x2C,0x33,0x63,0x1A,0x14,0x1A,0x10,0xF9,0xF0,0xFC,0xAB,0xED,0xD6,0xC0,0xC6,0xCA,0xBA,
                    0xFA,0xB2,0xBA,0xAC,0x91,0x85,0xCC,0x95,0x8B,0x7E,0x73,0x6C,0x75,0x13,0x14,0x44,0x44,0x03,
                    0x35,0x38,0x22,0x2B,0x15,0x06,0x17,0x08,0x0F,0xF7,0xF2,0xFC,0xAA}));

    private final BooleanSettingEntry requireXpBottle = new BooleanSettingEntry(
            ProtectedText.fromInts(new int[]{0x4C,0x72,0x7D,0x70,0x6B,0x49,0x55,0x09,0x7E,0x0F,0x74,0x0F,0x25,0x37,
                    0x0C,0x1D,0x0B}),
            true)
            .setDescription(ProtectedText.fromInts(new int[]{0x51,0x79,0x60,0x7C,0x22,0x56,0x55,0x47,0x42,0x2C,
                    0x74,0x3A,0x22,0x2A,0x14,0x14,0x4E,0x06,0xF2,0xB5,0xCA,0xDB,0xA0,0xDB,0xD9,0xDB,0xD0,0xB1,
                    0xBF,0xF3,0xA1,0xB2,0xDE,0x9F,0x89,0x89,0x86,0x3B,0x71,0x67,0x62,0x1F,0x40,0x45,0x4F,0x03,
                    0x2D,0x22,0x2B,0x67,0x17,0x10,0x0B,0x4B,0x09,0xEA,0xB6,0xEB,0xEB,0xCA,0xD4,0x9D}));

    private final BooleanSettingEntry helmet = new BooleanSettingEntry(
            ProtectedText.fromInts(new int[]{0x56,0x72,0x60,0x68,0x67,0x4F}), true)
            .setDescription(ProtectedText.fromInts(new int[]{0x57,0x79,0x6F,0x69,0x77,0x5F,0x55,0x09,0x52,0x37,
                    0x31,0x6D,0x22,0x26,0x14,0x1C,0x0B,0x13,0xB2}));

    private final BooleanSettingEntry chestplate = new BooleanSettingEntry(
            ProtectedText.fromInts(new int[]{0x5D,0x7F,0x69,0x76,0x76,0x4B,0x5C,0x48,0x52,0x3A}), true)
            .setDescription(ProtectedText.fromInts(new int[]{0x57,0x79,0x6F,0x69,0x77,0x5F,0x55,0x09,0x52,0x37,
                    0x31,0x6D,0x29,0x2B,0x1D,0x02,0x1A,0x17,0xF0,0xF4,0xE6,0xEE,0xAE}));

    private final BooleanSettingEntry leggings = new BooleanSettingEntry(
            ProtectedText.fromInts(new int[]{0x52,0x72,0x6B,0x62,0x6B,0x55,0x57,0x5A}), true)
            .setDescription(ProtectedText.fromInts(new int[]{0x57,0x79,0x6F,0x69,0x77,0x5F,0x55,0x09,0x52,0x37,
                    0x31,0x6D,0x26,0x26,0x1F,0x16,0x07,0x09,0xFB,0xE6,0xBC}));

    private final BooleanSettingEntry boots = new BooleanSettingEntry(
            ProtectedText.fromInts(new int[]{0x5C,0x78,0x63,0x71,0x71}), true)
            .setDescription(ProtectedText.fromInts(new int[]{0x57,0x79,0x6F,0x69,0x77,0x5F,0x55,0x09,0x52,0x37,
                    0x31,0x6D,0x28,0x2C,0x17,0x05,0x1D,0x49}));

    private final BooleanSettingEntry predictXp = new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x46,0x47,0x2c,0x55,0x70,0x5e,0x54,0x40,0x45,0x2b,0x3d,0x22,0x24}), true)
            .setDescription(ProtectedText.fromInts(new int[]{0x57,0x79,0x6f,0x69,0x77,0x5f,0x55,0x9,0x48,0x3a,0x35,0x3f,0x28,0x3a,0x58,0x29,0x3e,0x47,0xf3,0xe7,0xf0,0xf8,0xa0,0xce,0xde,0xca,0xca,0xfd,0xbf,0xa0,0xbc,0xa8,0x93,0x96,0x98,0x8c,0x8c,0x7c,0x30,0x7b,0x63,0x52,0x55,0x44,0x44,0x4a,0x36,0x36,0x6e,0x35,0x19,0x5,0x13,0x2,0x12,0xea,0xb8}));
    private final BooleanSettingEntry balanceRepairs = new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x5c,0x76,0x60,0x64,0x6c,0x58,0x55,0x9,0x74,0x3a,0x24,0x2c,0x23,0x31,0xb}), true)
            .setDescription(ProtectedText.fromInts(new int[]{0x4d,0x7f,0x6d,0x77,0x67,0x1b,0x5c,0x40,0x4b,0x36,0x20,0x28,0x2e,0x63,0x20,0x21,0x4e,0x6,0xff,0xe7,0xfd,0xf8,0xf3,0x99,0xd3,0xc1,0xc5,0xbf,0xb6,0xb6,0xac,0xe1,0x9f,0x85,0x81,0x8a,0x90,0x3b,0x72,0x6c,0x60,0x50,0x46,0x48,0xa,0x42,0x31,0x3c,0x27,0x29,0x1b,0x55,0x14,0x4,0x12,0xb9,0xe2,0xe7,0xe1,0x9d,0xdc,0xc6,0xc4,0xcd,0xfe,0xb3,0xb9,0xb7,0xa3,0x99,0x99,0x85,0x8f,0x6b,0x6d,0x2d,0x7e,0x62,0x4a,0x56,0x4b,0x53,0x72}));
    private final BooleanSettingEntry protectArmor = new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x5d,0x78,0x61,0x67,0x63,0x4f,0x10,0x79,0x54,0x30,0x20,0x28,0x29,0x37,0x11,0x1e,0x0}), true)
            .setDescription(ProtectedText.fromInts(new int[]{0x4c,0x72,0x21,0x60,0x73,0x4e,0x59,0x59,0x6,0x2f,0x35,0x3f,0x21,0x26,0x1c,0x51,0xf,0x15,0xf1,0xfa,0xe0,0xab,0xe9,0xdf,0x96,0xd6,0xcb,0xa8,0xfa,0xa7,0xa9,0xaa,0x9b,0xd7,0x88,0x84,0x8f,0x7a,0x77,0x6c,0x26,0x48,0x5c,0x44,0x46,0x46,0x78,0x3c,0x2b,0x29,0x18,0x1c,0x1c,0xc,0x4e}));
    private final NumberSettingEntry orbRadius = new NumberSettingEntry(ProtectedText.fromInts(new int[]{0x51,0x65,0x6e,0x25,0x51,0x58,0x51,0x47,0x6,0xd,0x35,0x29,0x23,0x36,0xb}), 1, 16, 8, 1)
            .setDescription(ProtectedText.fromInts(new int[]{0x53,0x76,0x74,0x6c,0x6f,0x4e,0x5d,0x9,0x42,0x36,0x27,0x39,0x2b,0x2d,0x1b,0x14,0x4e,0x13,0xf3,0xb5,0xf1,0xe4,0xf5,0xd7,0xc2,0x8f,0xca,0xb8,0xbb,0xa1,0xaa,0xb8,0xde,0xaf,0xbc,0xc5,0x8d,0x69,0x72,0x7a,0x28}));

    private final BooleanSettingEntry strictDurability = new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x4d,0x63,0x7e,0x6c,0x61,0x4f,0x10,0x6d,0x53,0x2d,0x35,0x2f,0x23,0x2f,0x11,0x5,0x17}), true)
            .setDescription(ProtectedText.fromInts(new int[]{0x4b,0x64,0x69,0x25,0x63,0x58,0x44,0x5c,0x47,0x33,0x74,0x29,0x3f,0x31,0x19,0x13,0x7,0xb,0xf5,0xe1,0xeb,0xab,0xf4,0xd1,0xc4,0xca,0xd7,0xb5,0xb5,0xbf,0xac,0xb2,0xde,0x96,0x82,0x81,0xc2,0x6b,0x71,0x6a,0x63,0x1f,0x6c,0x7d,0xa,0x4d,0x3d,0x30,0x3c,0x67,0x8,0x1d,0x17,0x4b,0x14,0xf8,0xe4,0xe8,0xe1,0xc9,0x94,0x93,0xea,0xc0,0xb2,0xb6,0xa2,0xa6,0xa7,0xdb,0xa2,0x8c,0x96,0x7e,0x7d,0x7f,0x79,0x23,0x59,0x41,0x5e,0x4b,0x35,0x30,0x21,0x6b,0x37,0x11,0x13,0x1,0x44,0xe9,0xf2,0xfa,0xfb,0xa1,0xd7,0xc4,0x8c,0xca,0xc4,0xbd,0xfe}));

    private final boolean[] pendingSlots = new boolean[4];
    private final ItemStack[] parkedPieces = new ItemStack[4];
    private final boolean[] doneSlots = new boolean[4];
    private final long[] equipCheckUntil = new long[4];
    private long lastActionNanos;
    private long restoreAfter;
    private long xpActiveUntil;
    private long lastXpUse;
    private int cycleGoal = -1;
    private ClientPlayerEntity cyclePlayer;
    private long hurtUntil;
    private int lastHurt;
    private boolean protecting;
    private CursorPhase cursorPhase = CursorPhase.IDLE;
    private int cursorSource = -1;
    private int cursorTarget = -1;
    private int cursorGoal;
    private ItemStack cursorPiece = ItemStack.EMPTY;
    private long cursorStartedAt;
    private long cursorHandoffAt;
    private long cursorDuration;
    private double cursorStartX;
    private double cursorStartY;
    private double cursorEndX;
    private double cursorEndY;
    private MendInventoryScreen cursorScreen;

    public QuaffBastionFeature() {
        super(
                ProtectedText.fromInts(new int[]{0x4D,0x7A,0x6D,0x77,0x76,0x76,0x55,0x47,0x42}),
                ProtectedText.fromInts(new int[]{0x55,0x72,0x69,0x75,0x71,0x1B,0x5E,0x4C,0x52,0x37,0x31,0x3F,
                        0x23,0x37,0x1D,0x51,0x0F,0x15,0xF1,0xFA,0xE0,0xAB,0xED,0xDC,0xD8,0xCB,0xC1,0xB9,0xE0,
                        0xF3,0xBC,0xA0,0x95,0x92,0x9F,0xC5,0x83,0x3B,0x60,0x60,0x63,0x5C,0x51,0x0D,0x45,0x45,
                        0x3E,0x71,0x39,0x2F,0x15,0x19,0x17,0x4B,0x15,0xEA,0xFF,0xE1,0xE3,0x9D,0xE2,0xE3,0x88,
                        0xC3,0xB1,0xA3,0xB8,0xA9,0xA7,0x88,0xD0,0x88,0x88,0x7B,0x34,0x7D,0x7F,0x77,0x4B,0x11,
                        0x47,0x53,0x7C,0x37,0x33,0x28,0x2B,0x59,0x01,0x07,0x01,0xF3,0xBA,0xFA,0xFC,0xA1,0xD7,
                        0xC4,0x8C,0xD7,0xC7,0xBA,0xB4,0xB0,0xE8}),
                -1,
                FeatureCategory.AUTO
        );
        // Mode is appended: existing positional profiles retain every shipped setting value.
        addSettings(lowThreshold, highThreshold, actionDelay, requireXpBottle,
                helmet, chestplate, leggings, boots, mode.row);
        orbRadius.setVisible(predictXp::getValue);
        addSettings(predictXp, orbRadius, balanceRepairs, protectArmor);
        addSettings(strictDurability);
    }

    @Override
    public List<SettingEntry<?>> legacySettingOrder() {
        List<SettingEntry<?>> rows = new ArrayList<>(getSettings());
        List<SettingEntry<?>> added = List.of(predictXp, orbRadius, balanceRepairs, protectArmor, strictDurability);
        rows.removeAll(added);
        rows.addAll(added);
        return rows;
    }

    @Override
    public void onEnable() {
        eventBus.add(TickListener.class, this);
        eventBus.add(GameRenderListener.class, this);
        eventBus.add(ItemUseListener.class, this, -90);
        resetCycle();
        super.onEnable();
    }

    private void resetCycle() {
        Arrays.fill(pendingSlots, false);
        Arrays.fill(parkedPieces, ItemStack.EMPTY);
        Arrays.fill(doneSlots, false);
        Arrays.fill(equipCheckUntil, 0L);
        lastActionNanos = 0L;
        restoreAfter = 0L;
        xpActiveUntil = 0L;
        lastXpUse = 0L;
        cycleGoal = -1;
        cyclePlayer = null;
        hurtUntil = 0L;
        lastHurt = 0;
        protecting = false;
        resetCursorTransfer();
    }

    @Override
    public void onDisable() {
        eventBus.remove(TickListener.class, this);
        eventBus.remove(GameRenderListener.class, this);
        eventBus.remove(ItemUseListener.class, this);
        if (ownsCursorScreen() && mc.player != null && mc.interactionManager != null
                && mc.player.currentScreenHandler == mc.player.playerScreenHandler) {
            if (cursorPhase == CursorPhase.HANDOFF) finishCursorHandoff();
            else {
                returnCursorPiece();
                finishCursorTransfer();
            }
        }
        resetCycle();
        super.onDisable();
    }

    @Override
    public void onTick() {
        if (mc.player == null || mc.player.isDead() || mc.world == null || mc.interactionManager == null) {
            if (cyclePlayer != null) resetCycle();
            return;
        }
        if (cyclePlayer != mc.player) {
            resetCycle();
            cyclePlayer = mc.player;
        }
        if (mc.currentScreen == null && quaffHasXpBottle()
                && (quaffXpHeld() || Access.getTimesPressed(mc.options.useKey) > 0)) {
            xpActiveUntil = System.nanoTime() + XP_CLICK_GRACE_NANOS;
        }
        protecting = quaffDanger();

        if (cursorPhase != CursorPhase.IDLE) {
            return;
        }
        if (mc.player.currentScreenHandler != mc.player.playerScreenHandler
                || !mc.player.playerScreenHandler.getCursorStack().isEmpty()) return;

        quaffSeals();
        if (!hasParkedArmor()) cycleGoal = -1;
        boolean mending = quaffXpActive();

        if (!quaffCadence()) return;
        if (protecting) {
            quaffDon(0);
            return;
        }
        // An interrupted XP supply pauses the cycle with its armor and goal intact.
        if (!mending && cycleGoal < 0) return;

        int incoming = mending && predictXp.getValue() ? quaffIncomingXp() : 0;
        int goal = cycleGoal >= 0 ? cycleGoal
                : !strictDurability.getValue() && balanceRepairs.getValue()
                        ? quaffBalancedGoal(incoming) : lowThreshold.getValueInt();
        if (quaffWhole(goal)) {
            if (System.nanoTime() >= restoreAfter) quaffDon(goal);
        } else if (mending) {
            quaffShed(goal, incoming);
        }
    }

    @Override
    public void onItemUse(ItemUseEvent event) {
        if (event.isCancelled() || protecting || mc.player == null
                || mc.world == null || mc.currentScreen != null) return;
        ItemStack main = mc.player.getMainHandStack();
        if (!main.isOf(Items.EXPERIENCE_BOTTLE)
                && !(main.isEmpty() && mc.player.getOffHandStack().isOf(Items.EXPERIENCE_BOTTLE))) return;

        int nearestDeficit = Integer.MAX_VALUE;
        boolean hasMendingArmor = false;
        boolean strict = strictDurability.getValue();
        int goal = cycleGoal >= 0 ? cycleGoal : lowThreshold.getValueInt();
        int parkingGoal = strict ? Math.max(goal, highThreshold.getValueInt()) : goal;
        for (int index = 0; index < pendingSlots.length; index++) {
            if (!quaffLive(index)) continue;
            ItemStack worn = quaffWorn(index);
            if (!isMendingArmor(worn)) continue;
            hasMendingArmor = true;
            int deficit = Math.min(parkingGoal, worn.getMaxDamage()) - quaffCharge(worn);
            if (deficit > 0) nearestDeficit = Math.min(nearestDeficit, deficit);
            else if (strict && !doneSlots[index] && !quaffFull(worn)
                    && mc.player.playerScreenHandler.getSlot(5 + index).canTakeItems(mc.player)) {
                // Let the tick or cursor transfer move this ready piece before it gets more XP.
                event.cancel();
                return;
            }
        }
        if (!hasMendingArmor) return;
        if (strict && quaffWhole(goal)) {
            event.cancel();
            return;
        }
        long now = System.nanoTime();
        if (nearestDeficit <= FINAL_XP_DEFICIT) {
            long spacing = predictXp.getValue() && quaffIncomingXp() >= nearestDeficit
                    ? INCOMING_XP_SPACING_NANOS : FINAL_XP_SPACING_NANOS;
            if (lastXpUse != 0L && now - lastXpUse < spacing) {
                event.cancel();
                return;
            }
        }
        lastXpUse = now;
    }

    private boolean quaffXpHeld() {
        return KeyUtils.isActivationPhysicallyHeld(Access.boundKey(mc.options.useKey).getCode());
    }

    private boolean quaffHasXpBottle() {
        ItemStack main = mc.player.getMainHandStack();
        return main.isOf(Items.EXPERIENCE_BOTTLE)
                || (main.isEmpty() && mc.player.getOffHandStack().isOf(Items.EXPERIENCE_BOTTLE));
    }

    private boolean quaffXpActive() {
        return !requireXpBottle.getValue()
                || (quaffHasXpBottle() && (quaffXpHeld() || System.nanoTime() < xpActiveUntil));
    }

    private boolean hasParkedArmor() {
        for (boolean pending : pendingSlots) {
            if (pending) return true;
        }
        return false;
    }

    private void quaffParked(int index, int goal, ItemStack piece) {
        pendingSlots[index] = true;
        parkedPieces[index] = piece.copy();
        cycleGoal = goal;
        restoreAfter = System.nanoTime() + RESTORE_SETTLE_NANOS;
    }

    @Override
    public void onGameRender(GameRenderEvent event) {
        if (cursorPhase != CursorPhase.IDLE) advanceCursorTransfer();
    }

    private void quaffSeals() {
        for (int index = 0; index < pendingSlots.length; index++) {
            if (!quaffLive(index)) continue;
            ItemStack stack = quaffWorn(index);
            if (!quaffWard(stack)) continue;
            if (equipCheckUntil[index] != 0L) {
                if (System.nanoTime() < equipCheckUntil[index]) continue;
                equipCheckUntil[index] = 0L;
                doneSlots[index] = quaffCharge(stack) >= lowThreshold.getValueInt();
            }
            // An unequip that was reverted must be eligible again.
            pendingSlots[index] = false;
            parkedPieces[index] = ItemStack.EMPTY;
            if (quaffCharge(stack) < lowThreshold.getValueInt()) {
                doneSlots[index] = false;
            }
        }
    }

    private boolean quaffShed(int goal, int incoming) {
        int wornCount = 0;
        for (int index = 0; index < pendingSlots.length; index++) {
            if (quaffLive(index) && repairCandidate(quaffWorn(index))) wornCount++;
        }
        for (int slot = 5; slot <= 8; slot++) {
            int index = slot - 5;
            if (!quaffLive(index) || doneSlots[index]) continue;

            ItemStack stack = quaffVessel(slot);
            if (!repairCandidate(stack)) continue;
            if (!mc.player.playerScreenHandler.getSlot(slot).canTakeItems(mc.player)) continue;

            if (quaffFull(stack)) {
                doneSlots[index] = true;
                continue;
            }

            if (!pendingSlots[index] && canParkArmor(quaffCharge(stack), stack.getMaxDamage(), goal,
                    lowThreshold.getValueInt(), highThreshold.getValueInt(),
                    incoming / Math.max(1, wornCount), strictDurability.getValue())) {
                if (usesCursorSimulation()) {
                    int destination = quaffEmptyStorageSlot();
                    if (destination == -1 || !queueCursorTransfer(slot, destination)) return false;
                    cursorGoal = goal;
                } else {
                    ItemStack piece = stack.copy();
                    quaffShift(slot);
                    if (quaffWorn(index).isEmpty()) quaffParked(index, goal, piece);
                }
                return true;
            }
        }
        return false;
    }

    static boolean canParkArmor(int actual, int maximum, int goal, int low,
                                int high, int predictedRepair, boolean strict) {
        int cutoff = strict ? Math.max(low, high) : Math.max(goal, high - (low - goal));
        int observed = strict ? actual : actual + predictedRepair;
        return actual >= Math.min(goal, maximum) && observed >= Math.min(cutoff, maximum);
    }

    private void quaffDon(int minimum) {
        for (int index = 0; index < pendingSlots.length; index++) {
            if (!pendingSlots[index] || !quaffLive(index)) continue;

            ItemStack worn = quaffWorn(index);
            if (!worn.isEmpty()) continue;

            int readySlot = quaffSeek(index, minimum);
            if (readySlot == -1) continue;

            if (usesCursorSimulation()) {
                if (!queueCursorTransfer(readySlot, 5 + index)) return;
            } else {
                quaffShift(readySlot);
                quaffCompleteEquip(index);
            }
            return;
        }
    }

    private boolean quaffWhole(int goal) {
        for (int index = 0; index < pendingSlots.length; index++) {
            if (!quaffLive(index)) continue;

            ItemStack stack = quaffWorn(index);
            if (repairCandidate(stack) && quaffCharge(stack) < Math.min(goal, stack.getMaxDamage())) return false;
        }
        return true;
    }

    private int quaffSeek(int quaffKind, int minimum) {
        int bestSlot = -1;
        int bestCharge = -1;
        for (int slot = 9; slot <= 44; slot++) {
            ItemStack stack = quaffVessel(slot);
            if (!quaffWard(stack)) continue;
            if (quaffKind(stack) != quaffKind) continue;
            ItemStack parked = parkedPieces[quaffKind];
            if (parked != null && !parked.isEmpty() && !sameArmor(parked, stack)) continue;
            int charge = quaffCharge(stack);
            if (charge >= Math.min(minimum, stack.getMaxDamage()) && charge > bestCharge) {
                bestCharge = charge;
                bestSlot = slot;
            }
        }
        return bestSlot;
    }

    private boolean quaffDanger() {
        if (!protectArmor.getValue()) return false;
        int hurt = mc.player.hurtTime;
        long now = System.nanoTime();
        if (hurt > lastHurt) hurtUntil = now + 2_000_000_000L;
        lastHurt = hurt;
        return now < hurtUntil;
    }

    private int quaffIncomingXp() {
        double radius = orbRadius.getValueInt();
        int repair = 0;
        for (ExperienceOrbEntity orb : mc.world.getEntitiesByClass(ExperienceOrbEntity.class,
                mc.player.getBoundingBox().expand(radius),
                entity -> entity.isAlive() && mc.player.squaredDistanceTo(entity) <= radius * radius)) {
            repair += 2 * orb.getValue();
        }
        return repair;
    }

    private int quaffBalancedGoal(int incoming) {
        int budget = incoming;
        for (int slot = 36; slot <= 45; slot++) {
            ItemStack stack = quaffVessel(slot);
            if (stack.isOf(Items.EXPERIENCE_BOTTLE)) budget += 14 * stack.getCount();
        }

        int[] durability = new int[pendingSlots.length];
        int[] maximum = new int[pendingSlots.length];
        for (int index = 0; index < pendingSlots.length; index++) {
            if (!quaffLive(index)) continue;
            ItemStack piece = quaffWorn(index);
            if (!quaffWard(piece) && pendingSlots[index]) {
                int slot = quaffSeek(index, 0);
                if (slot >= 0) piece = quaffVessel(slot);
            }
            if (!quaffWard(piece)) continue;
            durability[index] = quaffCharge(piece);
            maximum[index] = piece.getMaxDamage();
        }
        return affordableGoal(lowThreshold.getValueInt(), budget, durability, maximum);
    }

    static int affordableGoal(int goal, int budget, int[] durability, int[] maximum) {
        int low = 0;
        while (low < goal) {
            int candidate = (low + goal + 1) / 2;
            int cost = 0;
            for (int i = 0; i < durability.length; i++) {
                cost += Math.max(0, Math.min(candidate, maximum[i]) - durability[i]);
            }
            if (cost <= budget) low = candidate;
            else goal = candidate - 1;
        }
        return low;
    }

    private boolean quaffLive(int index) {
        return switch (index) {
            case 0 -> helmet.getValue();
            case 1 -> chestplate.getValue();
            case 2 -> leggings.getValue();
            case 3 -> boots.getValue();
            default -> false;
        };
    }

    private void quaffShift(int slot) {
        lastActionNanos = System.nanoTime();
        mc.interactionManager.clickSlot(mc.player.playerScreenHandler.syncId, slot, 0,
                SlotActionType.QUICK_MOVE, mc.player);
    }

    /** A visible inventory transaction: open screen, glide to source, pick up, glide to target, drop. */
    private boolean queueCursorTransfer(int source, int target) {
        if (cursorPhase != CursorPhase.IDLE || source < 0 || target < 0) return false;
        if (MinecraftRenderState.getScreen() != null) return false;
        cursorSource = source;
        cursorTarget = target;
        cursorPiece = quaffVessel(source).copy();
        cursorScreen = new MendInventoryScreen(mc.player);
        cursorPhase = CursorPhase.OPEN;
        cursorScreen.takeInput(mc.mouse.getX(), mc.mouse.getY());
        try {
            MinecraftRenderState.setScreen(cursorScreen);
        } catch (RuntimeException e) {
            resetCursorTransfer();
            throw e;
        }
        if (!ownsCursorScreen()) {
            resetCursorTransfer();
            return false;
        }
        cursorScreen.hideNativePointer(mc.getWindow());
        lastActionNanos = System.nanoTime();
        return true;
    }

    private boolean ownsCursorScreen() {
        return cursorScreen != null && MinecraftRenderState.getScreen() == cursorScreen;
    }

    private void advanceCursorTransfer() {
        if (mc.player == null || mc.player.isDead() || mc.interactionManager == null
                || mc.player.currentScreenHandler != mc.player.playerScreenHandler
                || !ownsCursorScreen()) {
            resetCursorTransfer();
            return;
        }
        if (cursorPhase == CursorPhase.HANDOFF) {
            if (System.nanoTime() >= cursorHandoffAt) finishCursorHandoff();
            return;
        }
        if (protecting && cursorSource < 9) {
            returnCursorPiece();
            finishCursorTransfer();
            return;
        }
        if (cursorSource < 9 && cursorPhase != CursorPhase.TARGET && !quaffXpActive()) {
            finishCursorTransfer();
            return;
        }
        if (cursorPhase == CursorPhase.OPEN) {
            cursorPhase = CursorPhase.SOURCE;
            startCursorLeg(cursorSource);
            return;
        }
        long elapsed = (System.nanoTime() - cursorStartedAt) / 1_000_000L;
        double fraction = Math.max(0.0, Math.min(1.0, (double) elapsed / Math.max(1L, cursorDuration)));
        double eased = fraction * fraction * (3.0 - 2.0 * fraction);
        cursorScreen.movePointer(
                cursorStartX + (cursorEndX - cursorStartX) * eased,
                cursorStartY + (cursorEndY - cursorStartY) * eased);
        if (fraction < 1.0) return;
        if (cursorPhase == CursorPhase.SOURCE) {
            ItemStack source = quaffVessel(cursorSource);
            if (!mc.player.playerScreenHandler.getCursorStack().isEmpty()
                    || !sameArmor(cursorPiece, source)
                    || (strictDurability.getValue() && cursorSource < 9
                        && !canParkArmor(quaffCharge(source), source.getMaxDamage(), cursorGoal,
                                lowThreshold.getValueInt(), highThreshold.getValueInt(), 0, true))
                    || !quaffVessel(cursorTarget).isEmpty()) {
                finishCursorTransfer();
                return;
            }
            cursorPiece = source.copy();
            quaffPickup(cursorSource);
            if (!sameArmor(cursorPiece, mc.player.playerScreenHandler.getCursorStack())) {
                finishCursorTransfer();
                return;
            }
            cursorPhase = CursorPhase.TARGET;
            startCursorLeg(cursorTarget);
            return;
        }
        if (sameArmor(cursorPiece, mc.player.playerScreenHandler.getCursorStack())) {
            if (quaffVessel(cursorTarget).isEmpty()) quaffPickup(cursorTarget);
            returnCursorPiece();
            if (mc.player.playerScreenHandler.getCursorStack().isEmpty()
                    && sameArmor(cursorPiece, quaffVessel(cursorTarget))) {
                // Keep owning the screen while the drop settles. Move the virtual pointer
                // off the destination so it cannot be handed back on top of the armor.
                cursorScreen.movePointerOffSlots(mc.getWindow());
                cursorHandoffAt = System.nanoTime() + CURSOR_HANDOFF_NANOS;
                cursorPhase = CursorPhase.HANDOFF;
                return;
            }
        }
        finishCursorTransfer();
    }

    private void finishCursorHandoff() {
        // Recover only our piece if a late input or inventory correction put it back
        // on the cursor. The original destination has to be empty before putting it down.
        if (sameArmor(cursorPiece, mc.player.playerScreenHandler.getCursorStack())
                && quaffVessel(cursorTarget).isEmpty()) quaffPickup(cursorTarget);
        if (mc.player.playerScreenHandler.getCursorStack().isEmpty()
                && sameArmor(cursorPiece, quaffVessel(cursorTarget))) {
            if (cursorSource < 9) quaffParked(cursorSource - 5, cursorGoal, cursorPiece);
            else quaffCompleteEquip(cursorTarget - 5);
        }
        finishCursorTransfer();
    }

    private void returnCursorPiece() {
        if (cursorPhase == CursorPhase.TARGET
                && sameArmor(cursorPiece, mc.player.playerScreenHandler.getCursorStack())
                && quaffVessel(cursorSource).isEmpty()) quaffPickup(cursorSource);
    }

    private void quaffCompleteEquip(int index) {
        ItemStack worn = quaffWorn(index);
        if (quaffKind(worn) != index) return;
        // Keep the restore pending briefly so an inventory correction can retry it.
        equipCheckUntil[index] = System.nanoTime() + 500_000_000L;
    }

    private void quaffPickup(int slot) {
        PointerCapture.clickOwnedSlot(cursorScreen, mc.interactionManager, mc.player, slot);
    }

    private void finishCursorTransfer() {
        boolean close = ownsCursorScreen() && mc.player.playerScreenHandler.getCursorStack().isEmpty();
        if (close) {
            // Dispose of queued inventory-era use input while the screen still owns
            // mouse events. Restore only the genuinely held action in the game world.
            Access.setTimesPressed(mc.options.useKey, 0);
            mc.options.useKey.setPressed(false);
            try {
                mc.player.closeHandledScreen();
            } finally {
                resetCursorTransfer();
            }
            // Opening our inventory can release the game's use binding even while held.
            if (mc.currentScreen == null && requireXpBottle.getValue() && quaffHasXpBottle() && quaffXpHeld()) {
                mc.options.useKey.setPressed(true);
            }
        } else {
            resetCursorTransfer();
        }
    }

    private void startCursorLeg(int screenSlot) {
        var slots = cursorScreen.getScreenHandler().slots;
        Window window = mc.getWindow();
        int left = cursorScreen.left();
        int top = cursorScreen.top();
        double[] center = InventoryScreenSlots.centerInWindow(slots.get(screenSlot), left, top, window);
        cursorStartX = cursorScreen.pointerX();
        cursorStartY = cursorScreen.pointerY();
        cursorEndX = center[0];
        cursorEndY = center[1];
        double maximum = InventoryScreenSlots.farthestDistance(slots, true, left, top, window, cursorStartX, cursorStartY);
        cursorDuration = InventoryScreenSlots.cursorTravelDuration(
                Math.hypot(cursorEndX - cursorStartX, cursorEndY - cursorStartY), maximum,
                CURSOR_MIN_MILLIS, CURSOR_MAX_MILLIS);
        cursorStartedAt = System.nanoTime();
    }

    private int quaffEmptyStorageSlot() {
        for (int slot = 9; slot <= 44; slot++) if (quaffVessel(slot).isEmpty()) return slot;
        return -1;
    }

    private boolean usesCursorSimulation() { return mode.isSelected(CURSOR_MODE); }

    private void resetCursorTransfer() {
        if (cursorScreen != null) cursorScreen.releaseInput(mc.getWindow());
        cursorScreen = null;
        cursorPhase = CursorPhase.IDLE;
        cursorSource = -1;
        cursorTarget = -1;
        cursorPiece = ItemStack.EMPTY;
        cursorStartedAt = 0L;
        cursorHandoffAt = 0L;
        cursorDuration = 0L;
    }

    private ItemStack quaffWorn(int index) {
        return quaffVessel(5 + index);
    }

    private ItemStack quaffVessel(int slot) {
        if (mc.player == null) return ItemStack.EMPTY;
        Slot handlerSlot = mc.player.playerScreenHandler.getSlot(slot);
        return handlerSlot == null ? ItemStack.EMPTY : handlerSlot.getStack();
    }

    private boolean quaffCadence() {
        return System.nanoTime() - lastActionNanos >= actionDelay.getValueInt() * 1_000_000L;
    }

    private static boolean sameArmor(ItemStack expected, ItemStack actual) {
        if (expected.isEmpty() || !actual.isOf(expected.getItem())) return false;
        if (ItemStack.areEqual(expected, actual)) return true;
        ItemStack normalized = actual.copy();
        normalized.setDamage(expected.getDamage());
        return ItemStack.areEqual(expected, normalized);
    }

    private static int quaffCharge(ItemStack stack) {
        if (stack.isEmpty() || stack.getMaxDamage() <= 0) return -1;
        return stack.getMaxDamage() - stack.getDamage();
    }

    private static boolean quaffFull(ItemStack stack) {
        return stack.getDamage() <= 0;
    }

    private static boolean quaffWard(ItemStack stack) {
        if (stack.isEmpty()) return false;
        Item item = stack.getItem();
        return item == Items.NETHERITE_HELMET
                || item == Items.NETHERITE_CHESTPLATE
                || item == Items.NETHERITE_LEGGINGS
                || item == Items.NETHERITE_BOOTS;
    }

    private boolean repairCandidate(ItemStack stack) {
        return strictDurability.getValue() ? isMendingArmor(stack) : quaffWard(stack);
    }

    private static boolean isMendingArmor(ItemStack stack) {
        return quaffWard(stack) && InventoryItems.getEnchantmentLevel(stack, Enchantments.MENDING) > 0;
    }

    private static int quaffKind(ItemStack stack) {
        Item item = stack.getItem();
        if (item == Items.NETHERITE_HELMET) return 0;
        if (item == Items.NETHERITE_CHESTPLATE) return 1;
        if (item == Items.NETHERITE_LEGGINGS) return 2;
        if (item == Items.NETHERITE_BOOTS) return 3;
        return -1;
    }
}
