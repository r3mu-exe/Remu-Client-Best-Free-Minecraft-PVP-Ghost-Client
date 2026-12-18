package dev.renderbridge.feature.attack;

import com.lambyvals.lambdaclick.ConeDefaults;
import com.lambyvals.lambdaclick.OldConeArchive;
import com.lambyvals.lumenpulse.emit.PulseEmitter;
import dev.renderbridge.config.BooleanSettingEntry;
import dev.renderbridge.config.ModeSettingEntry;
import dev.renderbridge.config.NumberSettingEntry;
import dev.renderbridge.engine.DynamicLightingEngine;
import dev.renderbridge.event.events.AttackListener;
import dev.renderbridge.event.events.TickListener;
import dev.renderbridge.feature.Feature;
import dev.renderbridge.feature.FeatureCategory;
import dev.renderbridge.compat.Access;
import dev.renderbridge.util.InventoryUtils;
import dev.renderbridge.util.NativeMouse;
import dev.renderbridge.util.ProtectedText;
import dev.renderbridge.util.WorldUtils;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.util.InputUtil;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ShieldItem;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

/**
 * ShieldBreaker — takes the shield of the player you are looking at, on your own
 * hit (Manual) or by itself (Auto).
 *
 * <p>In Manual the player's swing is the hit and the module never swings on its
 * own. When that swing lands on a player who is blocking with a shield, the axe
 * in the hotbar is selected exactly the way Mace Swap selects its quell
 * (client-side selection, synced by vanilla right before the attack packet), so
 * the same swing is resolved by the server as an axe hit and takes the shield
 * out of the fight. No quell swap and no follow-up hit; after the Delay the item
 * that was held comes back.
 *
 * <p>In Auto the crosshair is the hit: Auto Mace's own hit pipeline runs with the
 * axe in its quell's place — its target test (alive, visible, inside its effective
 * attack range, under the crosshair), its hotbar selection and its click pulse —
 * so the shield goes down without the player clicking. Both modes go through the
 * same buffered swap, restore after the same Delay, and leave an airborne stun
 * slam (Mace Swap) to the shielded hits it owns.
 *
 * <p>The axe goes out on the hit itself, never ahead of it: every swing — the
 * player's own click and a triggerbot's swing alike — arrives as an attack event
 * before anything is sent, and the slot selected there is the one vanilla syncs
 * with the attack packet. Nothing is pre-swapped or waited on, so a triggerbot's
 * own timing can never hand the swing back a different item.
 */
public final class OldShieldArchive extends Feature implements AttackListener, TickListener {
    @Override
    public boolean isHidden() {
        return !dev.renderbridge.feature.client.GlowOverlayFeature.showOldModules.getValue();
    }


    /** Attack charge Auto waits for — a half-charged hit is reduced or dropped. */
    private static final float AUTO_CHARGE = 0.9F;

    /** Ticks the OS hotbar key press gets to land before the switch is dropped. */
    private static final int HOTBAR_SWITCH_TICKS = 4;

    private int prevSlot = -1;
    private int cooldown;

    /** Auto's own hit: one logical click pulse at a time, never a stuck press. */
    private final PulseEmitter clicks = new PulseEmitter();

    // ── Auto's hotbar switch ───────────────────────────────────────────────
    // The axe is switched to with the player's own hotbar key through the client's
    // OS input path, so the hotbar moves to the axe the way it does for a real
    // player. That press lands a tick later, so the hit waits for it: until then
    // no swap is buffered (prevSlot stays -1) and the Mace Swap protocol never sees
    // a slot this module has not actually switched.
    private PlayerEntity switchTarget;
    private int switchWeaponSlot = -1;
    private int switchReturnSlot = -1;
    private int switchTicks;

    /** "Auto" / "Manual" — who brings the hit that takes the shield down. */
    private enum ShieldMode { Auto, Manual }

    // "Mode"
    private final ModeSettingEntry<ShieldMode> mode = new ModeSettingEntry<>(
            ProtectedText.fromInts(new int[]{0x53,0x78,0x68,0x60}), ShieldMode.Auto, ShieldMode.class)
            // "Auto breaks the shield of the player you look at, Manual breaks it on your own hit"
            .setDescription(ProtectedText.fromInts(new int[]{0x5F,0x62,0x78,0x6A,0x22,0x59,0x42,0x4C,0x47,0x34,0x27,0x6D,0x3E,0x2B,0x1D,0x51,0x1D,0x0F,0xF5,0xF0,0xFE,0xEF,0xA0,0xD6,0xD0,0x8F,0xD0,0xB5,0xBF,0xF3,0xB8,0xAD,0x9F,0x8E,0x89,0x97,0xC2,0x62,0x7F,0x7C,0x26,0x53,0x5B,0x42,0x41,0x03,0x39,0x25,0x62,0x67,0x31,0x14,0x1C,0x1E,0x01,0xF5,0xB6,0xED,0xF6,0xD8,0xDB,0xD8,0xDB,0x81,0xB7,0xA3,0xEC,0xAA,0xAC,0xDB,0x89,0x86,0x93,0x6D,0x34,0x62,0x7D,0x6D,0x18,0x59,0x47,0x53}));

    // "Delay" — ticks the axe stays out before the held item comes back. Manual mode
    // starts at 1: that hit is the player's own swing, which still has to be resolved
    // with the axe, so the item may not come back before the hit is out. Auto brings
    // its own hit and keeps the 0 its pulse does not need.
    private final NumberSettingEntry delay = new NumberSettingEntry(
            ProtectedText.fromInts(new int[]{0x5A,0x72,0x60,0x64,0x7B}), 0, 10, 3, 1)
            .setDescription(ProtectedText.fromInts(new int[]{0x4A,0x7E,0x6F,0x6E,0x71,0x1B,0x44,0x41,0x43,0x7F,0x35,0x35,0x2F,0x63,0x0B,0x05,0x0F,0x1E,0xEF,0xB5,0xFD,0xFE,0xF4,0x99,0xD4,0xCA,0xC2,0xB2,0xA8,0xB6,0xE8,0xB5,0x96,0x92,0xCC,0x8D,0x87,0x77,0x74,0x29,0x6F,0x4B,0x51,0x40,0x0A,0x40,0x37,0x3C,0x2B,0x34,0x5C,0x17,0x13,0x08,0x0B}))
            .setMin(() -> mode.getMode() == ShieldMode.Manual ? 1 : 0);

    // "Only Weapons" — only act while a sword or an axe is held
    private final BooleanSettingEntry onlyWeapons = new BooleanSettingEntry(
            ProtectedText.fromInts(new int[]{0x51,0x79,0x60,0x7C,0x22,0x6C,0x55,0x48,0x56,0x30,0x3A,0x3E}), true)
            .setDescription(ProtectedText.fromInts(new int[]{0x51,0x79,0x60,0x7C,0x22,0x59,0x42,0x4C,0x47,0x34,0x27,0x6D,0x39,0x2B,0x11,0x14,0x02,0x03,0xEF,0xB5,0xE5,0xE3,0xE9,0xD5,0xD3,0x8F,0xC5,0xFD,0xA9,0xA4,0xA7,0xB3,0x9A,0xD7,0x83,0x97,0xC2,0x7A,0x7E,0x29,0x67,0x47,0x51,0x0D,0x43,0x50,0x78,0x39,0x2B,0x2B,0x18}));

    // "Click Sim" — Auto Mace's own switch for the OS-visible click its hit emits
    private final BooleanSettingEntry clickSim = new BooleanSettingEntry(
            ProtectedText.fromInts(new int[]{0x51,0x44,0x2C,0x46,0x6E,0x52,0x53,0x42,0x06,0x0C,0x3D,0x20}), true);

    public OldShieldArchive() {
        // "ShieldBreaker"
        super(
                ProtectedText.fromInts(new int[]{0x4D,0x7F,0x65,0x60,0x6E,0x5F,0x72,0x5B,0x43,0x3E,0x3F,0x28,0x38}),
                // "Breaks the shield of the player you hit"
                ProtectedText.fromInts(new int[]{0x5C,0x65,0x69,0x64,0x69,0x48,0x10,0x5D,0x4E,0x3A,0x74,0x3E,0x22,0x2A,0x1D,0x1D,0x0A,0x47,0xF3,0xF3,0xB2,0xFF,0xE8,0xDC,0x96,0xDF,0xC8,0xBC,0xA3,0xB6,0xBA,0xE1,0x87,0x98,0x99,0xC5,0x8A,0x72,0x64}),
                -1,
                FeatureCategory.ARCHIVE);
        setName(ProtectedText.fromInts(new int[]{0x51,0x7B,0x68,0x25,0x51,0x53,0x59,0x4C,0x4A,0x3B,0x16,0x3F,0x2F,0x22,0x13,0x14,0x1C}));
        setCategory(FeatureCategory.ARCHIVE);
        addSettings(mode, onlyWeapons, clickSim, delay);
    }

    @Override
    public void onEnable() {
        eventBus.add(AttackListener.class, this);
        eventBus.add(TickListener.class, this);
        reset();
        super.onEnable();
    }

    @Override
    public void onDisable() {
        eventBus.remove(AttackListener.class, this);
        eventBus.remove(TickListener.class, this);
        reset();
        clicks.reset(mc);
        super.onDisable();
    }

    private void reset() {
        // A switch that never delivered its hit still has to give the hotbar back.
        if (switchTarget != null) {
            goBackToHeldSlot();
        }
        restore();
    }

    /** Puts the recorded item back in hand and clears the buffered swap. */
    private void restore() {
        if (prevSlot >= 0 && mc.player != null) {
            InventoryUtils.setInvSlot(prevSlot);
        }
        prevSlot = -1;
        cooldown = 0;
    }

    @Override
    public void onTick() {
        if (mc.player == null || mc.world == null || mc.interactionManager == null) return;

        if (prevSlot >= 0) {
            if (cooldown > 0) {
                cooldown--;
            } else if (mode.getMode() == ShieldMode.Auto && pressHotbarKey(prevSlot)) {
                // Auto switches back the way it switched out: the hotbar key of the
                // item that was held, not a slot write.
                prevSlot = -1;
                cooldown = 0;
            } else {
                // Nothing else may own this hit (Mace Swap stands down for
                // shield-owned ones), so the held item always comes back —
                // unconditionally.
                restore();
            }
        }

        if (mode.getMode() == ShieldMode.Auto) {
            autoBreak();
        }
    }

    /**
     * Auto mode: the player under the crosshair is the hit. A player who is
     * holding a shield up gets one axe swing — Auto Mace's own target test, its
     * hotbar selection and its click pulse, with the axe in the quell's place — so
     * the shield goes down without the player ever clicking.
     */
    private void autoBreak() {
        // A switch is already on its way to the axe: the hit waits for it.
        if (switchTarget != null) {
            tickHotbarSwitch();
            return;
        }
        // One buffered swap at a time, exactly like the manual path.
        if (prevSlot != -1) return;
        if (mc.currentScreen != null) return;
        if (mc.player.isUsingItem() || mc.player.isBlocking()) return;
        if (mc.player.getHealth() <= 0.0F) return;
        if (clicks.isSyntheticClickInProgress()) return;
        // Auto Mace pulses on its own clock; the shield hit keeps the charge gate
        // as well, so the shield only goes down on a hit the server resolves.
        if (mc.player.getAttackCooldownProgress(0.5F) < AUTO_CHARGE) return;

        PlayerEntity target = chosenFoe();
        if (target == null || !isShielding(target)) return;
        if (onlyWeapons.getValue() && !isHoldingWeapon()) return;
        // Same deference the manual path makes: an airborne stun slam (Mace Swap)
        // owns shielded hits and brings its own axe hit — two modules buffering
        // one swing are what left the axe in hand.
        if (OldConeArchive.slamOwnsShieldedHit(target)) return;

        int axeSlot = findAxeSlot();
        if (axeSlot < 0) return;

        int heldSlot = mc.player.getInventory().getSelectedSlot();
        if (axeSlot == heldSlot) {
            // The axe is already in hand: nothing to switch, the hit goes out now.
            swing(target, heldSlot);
            return;
        }

        if (!pressHotbarKey(axeSlot)) {
            // That slot has no hotbar key the OS input path can send (it is bound
            // to a mouse button, ...): Auto Mace's own selection still takes the
            // shield, or nothing would happen at all.
            InventoryUtils.setInvSlot(axeSlot);
            swing(target, heldSlot);
            return;
        }

        // The press is on its way; the hit follows as soon as the hotbar moved.
        switchTarget = target;
        switchWeaponSlot = axeSlot;
        switchReturnSlot = heldSlot;
        switchTicks = HOTBAR_SWITCH_TICKS;
    }

    /**
     * Waits for the hotbar key press to land, then takes the hit. The switch is
     * put back the moment the hit stops making sense, so a stale target can never
     * leave the axe in hand.
     */
    private void tickHotbarSwitch() {
        PlayerEntity target = switchTarget;
        boolean landed = mc.player.getInventory().getSelectedSlot() == switchWeaponSlot;

        if (!landed && --switchTicks > 0) return;

        if (!landed
                || target == null
                || !target.isAlive()
                || !isShielding(target)
                || chosenFoe() != target) {
            goBackToHeldSlot();
            return;
        }

        // The press reached this client; the server is told about the new slot
        // before the hit, or the swing would still be resolved with the old item.
        InventoryUtils.setInvSlot(switchWeaponSlot);
        int returnSlot = switchReturnSlot;
        clearSwitch();
        swing(target, returnSlot);
    }

    /** One hit with the axe out: the held slot is remembered for the switch back. */
    private void swing(PlayerEntity target, int heldSlot) {
        prevSlot = heldSlot;
        cooldown = delay.getValueInt();
        // Auto Mace's own hit: one logical pulse — OS-visible click plus the entity
        // hit — which can never leave a queued vanilla attack behind.
        if (!clicks.attackDirect(mc, target, clickSim.getValue())) {
            // Refused (the crosshair moved mid-tick): a refused hit must never
            // leave the axe out.
            restore();
        }
    }

    /**
     * Hands an in-flight Auto switch over to the manual path: once the hotbar has
     * actually moved to the axe, the held slot becomes the one the Delay puts back;
     * before that the hotbar is put back and the swing is negotiated from scratch.
     */
    private void settleSwitchForManualHit() {
        if (switchTarget == null) return;
        int returnSlot = switchReturnSlot;
        boolean landed = mc.player.getInventory().getSelectedSlot() == switchWeaponSlot;
        clearSwitch();

        if (!landed) {
            if (returnSlot >= 0 && !pressHotbarKey(returnSlot)) {
                InventoryUtils.setInvSlot(returnSlot);
            }
            return;
        }

        // The axe is out because of the switch, so this module still owes the
        // hotbar its held slot back after the Delay.
        prevSlot = returnSlot;
        cooldown = delay.getValueInt();
    }

    /** Puts the held slot back after a switch that never delivered its hit. */
    private void goBackToHeldSlot() {
        int returnSlot = switchReturnSlot;
        int current = mc.player.getInventory().getSelectedSlot();
        clearSwitch();
        // Nothing to undo when the player took the hotbar over themselves, and
        // nothing to do when the axe never left the held slot.
        if (returnSlot < 0 || returnSlot == current) return;
        if (!pressHotbarKey(returnSlot)) {
            InventoryUtils.setInvSlot(returnSlot);
        }
    }

    private void clearSwitch() {
        switchTarget = null;
        switchWeaponSlot = -1;
        switchReturnSlot = -1;
        switchTicks = 0;
    }

    /**
     * Presses the player's own hotbar key for that slot through the client's OS
     * input path, so the switch is a real key press (the in-game key binding is
     * used when no OS input backend is available).
     *
     * @return {@code false} when that slot has no keyboard key to press
     */
    private boolean pressHotbarKey(int slot) {
        if (mc.options == null || slot < 0 || slot >= 9) return false;
        InputUtil.Key bound = Access.boundKey(mc.options.hotbarKeys[slot]);
        if (bound == null || bound.getCategory() != InputUtil.Type.KEYSYM) return false;
        NativeMouse.keyClick(bound.getCode(), 35);
        return true;
    }

    /**
     * Auto Mace's target test, exactly as {@code OldConeArchive.canAttack} runs it
     * before it sends a hit: the entity under the crosshair has to be an alive
     * player the client can see, inside Auto Mace's effective attack range.
     */
    private PlayerEntity chosenFoe() {
        if (!(mc.crosshairTarget instanceof EntityHitResult hit)) return null;
        if (!(hit.getEntity() instanceof PlayerEntity target) || target == mc.player) return null;
        if (!target.isAlive() || !mc.player.canSee(target)) return null;
        if (WorldUtils.isIgnoredFriend(target)) return null;

        // Closest point of the target's box to the eye, the way Auto Mace measures
        // it — the swing is refused past its effective attack range.
        Vec3d eye = mc.player.getEyePos();
        Box box = target.getBoundingBox();
        Vec3d boxPoint = new Vec3d(
                MathHelper.clamp(eye.x, box.minX, box.maxX),
                MathHelper.clamp(eye.y, box.minY, box.maxY),
                MathHelper.clamp(eye.z, box.minZ, box.maxZ));
        if (eye.squaredDistanceTo(boxPoint)
                > ConeDefaults.EFFECTIVE_ATTACK_RANGE * ConeDefaults.EFFECTIVE_ATTACK_RANGE) {
            return null;
        }
        return target;
    }

    @Override
    public void onAttack(AttackEvent event) {
        if (mc.player == null || mc.world == null || mc.interactionManager == null) return;
        // One buffered swap at a time: the hit that lands while the axe is out is
        // the hit it was selected for.
        if (prevSlot != -1) return;
        if (!(event.getTarget() instanceof PlayerEntity target)) return;
        if (!target.isAlive()) return;
        // The player's own swing decides this hit: an Auto switch this module had
        // in flight is handed over instead of fighting it for the hotbar.
        settleSwitchForManualHit();
        if (prevSlot != -1) return;

        // This event fires at the head of attackEntity, before the swing is sent,
        // so selecting the axe here makes this very hit an axe hit. A triggerbot
        // swing arrives the same way as the player's own click — no pre-swap is
        // needed and its attack timing cannot slip past the axe.
        bufferShieldBreak(target, true);
    }

    /**
     * True when this module would take a hit on that target: enabled, the target
     * is holding a shield up, an axe is in the hotbar and Only Weapons allows the
     * item currently in hand. Mace Swap asks this before buffering a quell swap, so
     * only one module ever moves the slot for a hit.
     */
    public static boolean canBreak(Entity target) {
        OldShieldArchive module = DynamicLightingEngine.INSTANCE
                .getFeatureRegistry()
                .getModule(OldShieldArchive.class);
        if (module == null || !module.isEnabled()) return false;
        // The axe is already out for a break (or waiting for its hit): this module
        // owns the slot until it puts the held item back, so nothing else may
        // buffer a swap on top of it.
        if (module.prevSlot != -1) return true;
        if (!(target instanceof PlayerEntity playerTarget) || !playerTarget.isAlive()) return false;
        if (!module.isShielding(playerTarget)) return false;
        if (module.onlyWeapons.getValue() && !module.isHoldingWeapon()) return false;

        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null || client.player == null) return false;

        int axeSlot = module.findAxeSlot(client.player);
        return axeSlot >= 0 && axeSlot != client.player.getInventory().getSelectedSlot();
    }

    /**
     * Puts the axe in hand so the incoming swing breaks the shield instead of being
     * blocked.
     *
     * @param slamMayOwn {@code true} for a real swing, where an airborne stun slam
     *     (Mace Swap) owns shielded targets
     */
    private void bufferShieldBreak(PlayerEntity target, boolean slamMayOwn) {
        if (prevSlot != -1) return;
        if (!isShielding(target)) return;
        if (slamMayOwn && OldConeArchive.slamOwnsShieldedHit(target)) return;
        if (onlyWeapons.getValue() && !isHoldingWeapon()) return;

        // Every swing gets its own axe: a shield that is not down yet has to be hit
        // with the axe, and the client cannot see a disabled shield's cooldown, so
        // a "recently broken" memory only ever skipped real hits.
        int axeSlot = findAxeSlot();
        if (axeSlot < 0 || axeSlot == mc.player.getInventory().getSelectedSlot()) return;

        prevSlot = mc.player.getInventory().getSelectedSlot();
        cooldown = delay.getValueInt();
        // Mace Swap's / Auto Mace's own slot selection: vanilla syncs it right
        // before the attack packet, so the swing is resolved with the axe.
        mc.player.getInventory().setSelectedSlot(axeSlot);
    }

    /** A shield that is actually held up — the same test Mace Swap uses. */
    private boolean isShielding(PlayerEntity candidate) {
        return candidate.isBlocking()
            || (candidate.isUsingItem() && candidate.getActiveItem().getItem() instanceof ShieldItem);
    }

    /** Only Weapons → a shield is only broken while a sword or an axe is held. */
    private boolean isHoldingWeapon() {
        ItemStack held = mc.player.getMainHandStack();
        return held.isIn(ItemTags.SWORDS) || held.isIn(ItemTags.AXES);
    }

    private int findAxeSlot() {
        return findAxeSlot(mc.player);
    }

    private static int findAxeSlot(ClientPlayerEntity player) {
        for (int slot = 0; slot < 9; slot++) {
            if (player.getInventory().getStack(slot).isIn(ItemTags.AXES)) {
                return slot;
            }
        }
        return -1;
    }
}


