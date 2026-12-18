package dev.renderbridge.feature.block;

import com.lambyvals.lumenflare.ItemUseBridge;
import dev.renderbridge.config.BooleanSettingEntry;
import dev.renderbridge.config.NumberSettingEntry;
import dev.renderbridge.event.events.TickListener;
import dev.renderbridge.feature.Feature;
import dev.renderbridge.feature.FeatureCategory;
import dev.renderbridge.util.InventoryUtils;
import dev.renderbridge.util.ProtectedText;
import dev.renderbridge.util.TimerUtils;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;

/**
 * Auto Firework - one rocket after another the moment you are flying.
 *
 * <p>The request behind it is the take-off, not the flight: "jaise hi elytra pehna wa ho and
 * firework pe switch kare toh ye automatically firework kare take auto udh paye". Vanilla makes you
 * hold right-click on every single rocket; this holds it for you, at a rate you choose, and (unless
 * you turn {@code Auto Switch} off) it will pull a rocket out of the hotbar when your hand is on
 * something else.
 *
 * <p>The rules that keep it from being a nuisance:
 *
 * <ul>
 *   <li><b>An elytra has to be worn.</b> Without one a rocket is a firework on the ground, and that
 *       is not what anyone toggles this for.</li>
 *   <li><b>{@code Only While Gliding} is on by default.</b> A rocket used while standing still is
 *       launched as a plain firework; a glide-limited module can never do that by accident.</li>
 *   <li><b>It leaves rockets alone past {@code Min Rockets}.</b> A last rocket is what keeps a
 *       player in the air when they fall out of the sky, so the default keeps one.</li>
 *   <li><b>It never traps you in a slot.</b> A swapped-in rocket is put back the moment the use is
 *       over, exactly like the client's other key-triggered macros.</li>
 * </ul>
 *
 * <p>The firing rule itself ({@link #shouldFire}) is pure and lives on this class so it can be
 * pinned headlessly - a module that fires when it should not is only ever noticed mid-fall.
 */
public final class EmberBoostFeature extends Feature implements TickListener {
    private final NumberSettingEntry delay = new NumberSettingEntry(
        ProtectedText.fromInts(new int[]{0x5A,0x72,0x60,0x64,0x7B}), 50.0, 1000.0, 500.0, 10.0)
        .setDescription(ProtectedText.fromInts(new int[]{0x56,0x78,0x7B,0x25,0x6E,0x54,0x5E,0x4E,0x06,0x2B,0x3B,0x6D,0x3D,0x22,0x11,0x05,0x4E,0x05,0xF9,0xE1,0xE5,0xEE,0xE5,0xD7,0x96,0xDB,0xD3,0xB2,0xFA,0xA1,0xA7,0xA2,0x95,0x92,0x98,0x96,0xCE,0x3B,0x79,0x67,0x26,0x52,0x5D,0x41,0x46,0x4A,0x2B,0x34,0x2D,0x28,0x12,0x11,0x01}));

    private final BooleanSettingEntry switching = new BooleanSettingEntry(
        ProtectedText.fromInts(new int[]{0x5F,0x62,0x78,0x6A,0x22,0x68,0x47,0x40,0x52,0x3C,0x3C}), true)
        .setDescription(ProtectedText.fromInts(new int[]{0x4D,0x60,0x6D,0x75,0x71,0x1B,0x51,0x09,0x54,0x30,0x37,0x26,0x2F,0x37,0x58,0x18,0x00,0x13,0xF3,0xB5,0xEB,0xE4,0xF5,0xCB,0x96,0xC7,0xC5,0xB3,0xBE,0xFF,0xE8,0xB5,0x96,0x92,0x82,0xC5,0x92,0x6E,0x64,0x7A,0x26,0x46,0x5B,0x58,0x58,0x03,0x2B,0x3D,0x21,0x33,0x5C,0x17,0x13,0x08,0x0B}));

    private final BooleanSettingEntry glidingOnly = new BooleanSettingEntry(
        ProtectedText.fromInts(new int[]{0x51,0x79,0x60,0x7C,0x22,0x6C,0x58,0x40,0x4A,0x3A,0x74,0x0A,0x26,0x2A,0x1C,0x18,0x00,0x00}), true)
        .setDescription(ProtectedText.fromInts(new int[]{0x58,0x7E,0x7E,0x60,0x71,0x1B,0x5F,0x47,0x4A,0x26,0x74,0x3A,0x22,0x2A,0x14,0x14,0x4E,0x1E,0xF3,0xE0,0xB2,0xEA,0xF2,0xDC,0x96,0xCE,0xC7,0xA9,0xAF,0xB2,0xA4,0xAD,0x87,0xD7,0x8B,0x89,0x8B,0x7F,0x79,0x67,0x61}));

    private final BooleanSettingEntry osClickSim = new BooleanSettingEntry(
        ProtectedText.fromInts(new int[]{0x51,0x44,0x2C,0x46,0x6E,0x52,0x53,0x42,0x06,0x0C,0x3D,0x20}), true);

    private final NumberSettingEntry minRockets = new NumberSettingEntry(
        ProtectedText.fromInts(new int[]{0x53,0x7E,0x62,0x25,0x50,0x54,0x53,0x42,0x43,0x2B,0x27}), 0.0, 64.0, 1.0, 1.0)
        .setDescription(ProtectedText.fromInts(new int[]{0x55,0x72,0x69,0x75,0x71,0x1B,0x51,0x5D,0x06,0x33,0x31,0x2C,0x39,0x37,0x58,0x05,0x06,0x0E,0xEF,0xB5,0xFF,0xEA,0xEE,0xC0,0x96,0xDD,0xCB,0xBE,0xB1,0xB6,0xBC,0xB2,0xDE,0x9E,0x82,0xC5,0x96,0x73,0x75,0x29,0x75,0x4B,0x55,0x4E,0x41,0x03,0x3A,0x34,0x28,0x28,0x0E,0x10,0x52,0x02,0x14,0xB9,0xE5,0xFB,0xEB,0xCD,0xC9,0x93,0xCE,0xC8,0xAC,0xBE,0xA2,0xA2}));

    private final ItemUseBridge rightClicks = new ItemUseBridge("input-pulse-guard");
    private final TimerUtils fireTimer = new TimerUtils();

    public EmberBoostFeature() {
        super(
            ProtectedText.fromInts(new int[]{0x5F,0x62,0x78,0x6A,0x22,0x7D,0x59,0x5B,0x43,0x28,0x3B,0x3F,0x21}),
            ProtectedText.fromInts(new int[]{0x4B,0x64,0x69,0x76,0x22,0x5A,0x10,0x4F,0x4F,0x2D,0x31,0x3A,0x25,0x31,0x13,0x51,0x1C,0x08,0xFF,0xFE,0xF7,0xFF,0xA0,0xD8,0xC3,0xDB,0xCB,0xB0,0xBB,0xA7,0xA1,0xA2,0x9F,0x9B,0x80,0x9C,0xC2,0x6C,0x78,0x60,0x6A,0x5A,0x14,0x54,0x45,0x56,0x78,0x36,0x22,0x2E,0x18,0x10,0x48,0x4B,0x13,0xEE,0xFF,0xFB,0xE7,0xD5,0x9A,0xC7,0xC7,0x81,0xB1,0xB9,0xA9,0xE5,0xA3,0x95,0x94,0xC9,0x8F,0x6B,0x34,0x6B,0x66,0x6A,0x5D,0x42,0x0E,0x5E,0x33,0x20}),
            -1,
            FeatureCategory.AUTO
        );
        addSettings(delay, switching, glidingOnly, osClickSim, minRockets);
    }

    @Override
    public void onEnable() {
        // Enabling the module is the user asking for it now, so the first rocket is free of the
        // delay; from then on the timer paces them.
        lastFireMs = 0L;
        fireTimer.reset();
        eventBus.add(TickListener.class, this);
        super.onEnable();
    }

    @Override
    public void onDisable() {
        eventBus.remove(TickListener.class, this);
        super.onDisable();
    }

    @Override
    public void onTick() {
        if (!runtimeReady()) return;

        ItemStack held = mc.player.getMainHandStack();
        int heldRockets = held.isOf(Items.FIREWORK_ROCKET) ? held.getCount() : 0;
        int spareSlot = heldRockets > 0 ? -1 : (switching.getValue() ? findRocketSlot() : -1);
        int spareRockets = spareSlot < 0 ? 0 : mc.player.getInventory().getStack(spareSlot).getCount();

        Situation situation = new Situation(
            wearsElytra(),
            mc.player.isGliding(),
            glidingOnly.getValue(),
            heldRockets,
            spareRockets,
            minRockets.getValueInt(),
            fireTimer.getTime() - lastFireMs,
            delay.getValueInt()
        );
        if (!shouldFire(situation)) return;

        int originalSlot = mc.player.getInventory().getSelectedSlot();
        boolean switched = false;
        try {
            if (spareSlot >= 0 && spareSlot != originalSlot) {
                InventoryUtils.setInvSlot(spareSlot);
                switched = true;
            }
            if (osClickSim.getValue()) rightClicks.pulse(mc);
            ActionResult result = mc.interactionManager.interactItem(mc.player, Hand.MAIN_HAND);
            if (result.isAccepted()) mc.player.swingHand(Hand.MAIN_HAND);
        } finally {
            if (switched && mc.player != null && originalSlot >= 0 && originalSlot < 9) {
                InventoryUtils.setInvSlot(originalSlot);
            }
            // The clock restarts whether or not the use was accepted: a rocket that the game
            // refused (an item-use cooldown, a full hand) must not be retried every tick.
            lastFireMs = fireTimer.getTime();
        }
    }

    /** One tick's answer to "may a rocket go now?" - separated from the game so it can be tested. */
    public record Situation(
        boolean elytra,
        boolean gliding,
        boolean glidingOnly,
        int heldRockets,
        int spareRockets,
        int minRockets,
        long sinceLastFireMs,
        int delayMs
    ) {
    }

    /**
     * The firing rule.
     *
     * <p>{@code spareRockets} is what the caller found for a swap - the feature passes 0 when
     * {@code Auto Switch} is off, so the switch is honoured without this rule having to know about
     * it.
     */
    public static boolean shouldFire(Situation situation) {
        if (!situation.elytra()) return false;
        if (situation.glidingOnly() && !situation.gliding()) return false;
        if (situation.sinceLastFireMs() < situation.delayMs()) return false;
        return Math.max(situation.heldRockets(), situation.spareRockets()) > situation.minRockets();
    }

    /** The moment of the last attempt, on {@link TimerUtils}'s own clock. 0 = never. */
    private long lastFireMs;

    private boolean wearsElytra() {
        return mc.player.getEquippedStack(EquipmentSlot.CHEST).isOf(Items.ELYTRA);
    }

    private int findRocketSlot() {
        for (int slot = 0; slot < 9; slot++) {
            if (mc.player.getInventory().getStack(slot).isOf(Items.FIREWORK_ROCKET)) return slot;
        }
        return -1;
    }

    private boolean runtimeReady() {
        return mc != null && mc.player != null && mc.world != null
            && mc.interactionManager != null && mc.currentScreen == null && mc.getWindow() != null;
    }
}
