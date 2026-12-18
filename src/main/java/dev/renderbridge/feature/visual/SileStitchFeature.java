package dev.renderbridge.feature.visual;

import dev.renderbridge.config.BooleanSettingEntry;
import dev.renderbridge.config.ModeSettingEntry;
import dev.renderbridge.config.NumberSettingEntry;
import dev.renderbridge.event.events.AttackListener;
import dev.renderbridge.event.events.HudListener;
import dev.renderbridge.event.events.PacketReceiveListener;
import dev.renderbridge.event.events.TickListener;
import dev.renderbridge.feature.Feature;
import dev.renderbridge.feature.FeatureCategory;
import dev.renderbridge.util.ProjectionUtils;
import dev.renderbridge.util.ProtectedText;
import dev.renderbridge.util.VeilHush;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.Enchantments;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.network.packet.s2c.play.EntityStatusS2CPacket;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Queue;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * Armor Durability - the IndianBattles Durability Overlay resource pack, rebuilt as a module.
 *
 * <p><b>What the pack did, and why it only worked sometimes.</b> The pack ships eleven recoloured
 * armor textures and eleven {@code equipment} definitions ({@code netherite5} ... {@code netherite90})
 * and leaves the choice to <b>Variants-CIT</b>, a separate client mod: that mod reads the wearer's
 * durability and swaps the armor layer to the matching colour (green at 90 % left, stepping through
 * yellow/orange/red/purple down to blue at 5 %). Without that mod installed - and the pack's own
 * description says "Requires Variants-CIT" - nothing swaps at all, which is the "some servers me kaam
 * nahi karta" report: it is not the server, it is the missing client mod.
 *
 * <p><b>So this module draws the answer itself.</b> No resource pack, no second mod, no texture swap:
 * every player's four armor slots are read from the client's own equipment stacks (the same stacks
 * the armor model is built from), their icons are drawn above the nametag line, and each icon carries
 * the piece's remaining durability above it. Because the numbers and icons are drawn by the client,
 * it behaves the same on every server, and a piece with no durability left is still visible as a
 * number, which a texture swap can never show.
 *
 * <p><b>What the server sends is all there is - and on some servers it sends almost nothing.</b> A
 * 1.8 backend (the practice networks) only sends another player's equipment when that player first
 * starts being tracked, or again when a piece actually changes; it never re-sends the stack when only
 * its damage value moved, so the client holds the full stack forever even though the armor is really
 * breaking. Modern backends re-send it as the damage moves, which is why the numbers are exact there.
 * Two rows answer the first case, and both stay honest about what is actually known:
 *
 * <p><b>{@code Estimate}</b> keeps a running guess per piece. A hit is counted from the vanilla
 * client's own hurt animation - {@code hurtTime} on a modern backend, or the 1.8 hurt status packet
 * that this client no longer turns into {@code hurtTime} - nothing else carries a damage signal, a
 * remote player's health is never synced - and the damage is priced from the hit this client itself
 * sent: its weapon, sharpness, the crit and the cooldown, as
 * the local player knows them. Each worn piece is then charged vanilla's own {@code max(1, damage / 4)}
 * points, less the roll Unbreaking keeps on average. A real value from the server always wins and
 * replaces the guess, so a server that does send durability stays exact. Hits someone else lands are
 * never seen, so the guess runs behind in a team fight - it is a guess, and never a claim of a number
 * the server never sent.
 *
 * <p><b>{@code Stale}</b> greys out any number the server has not refreshed since that piece was last
 * hit, so "the server told me this" and "I am inferring this" never look the same. An
 * <i>unbreakable</i> piece - a practice kit's armor often is - has no durability loss to show at all
 * and reads {@code \u221E}.
 *
 * <p><b>The colours are the pack's own ramp.</b> {@link #STEP_PCT} / {@link #STEP_RGB} are the eleven
 * thresholds and the average colour of the eleven textures that ship in the pack, high durability
 * first. {@code Colors} switches them off for plain white numbers; the default is on, which is the
 * pack's look.
 *
 * <p><b>Where it sits.</b> The anchor is {@code head + 0.5} - vanilla's own nametag plane - lifted
 * another {@link #LABEL_LIFT} blocks so the whole 16 px icon plus its number clears both the vanilla
 * line and the plate this client's own Nametags module draws above the same point. The row is drawn
 * upward from that anchor, helmet first, so it reads like the pack's own top-down armor order.
 *
 * <p>Three rows shape that placement, and their defaults are the shipped look: {@code Layout} makes
 * it one line of pieces or one column of them; {@code Align} keeps the row centred on the player or
 * pins it to their left or right; and {@code Height} slides the whole row up or down in blocks,
 * negative values dropping it toward the body and feet. It is an HUD overlay (the client's
 * {@link HudListener}), so it is not occluded by walls and stays up for as long as the module is on,
 * which is what "har wakt dikhni chahiye" asks for.
 */
public final class SileStitchFeature extends Feature
        implements HudListener, TickListener, AttackListener, PacketReceiveListener {

    /** Vanilla only draws a player's nametag inside this radius, so the row follows it. */
    private static final double LABEL_RANGE = 64.0D;

    /** The four worn slots, top of the body down. */
    private static final EquipmentSlot[] WORN = {
            EquipmentSlot.HEAD,
            EquipmentSlot.CHEST,
            EquipmentSlot.LEGS,
            EquipmentSlot.FEET
    };

    /** The pack's eleven durability thresholds, highest first. */
    private static final int[] STEP_PCT = {90, 80, 70, 60, 50, 40, 30, 20, 15, 10, 5};

    /** The average colour of the pack's eleven textures, in the same order. */
    private static final int[] STEP_RGB = {
            0x00DC00, 0x43DC82, 0xE6E665, 0xEEE800, 0xFFC600,
            0xF16100, 0xEC0D14, 0xAA1D24, 0x941DAB, 0x7500EE, 0x0808EB
    };

    private static final int PLAIN = 0xFFFFFFFF;

    /** The colour of a number the server has not refreshed since that piece was last hit. */
    private static final int DIM = 0xFF9A9A9A;
    private static final int ICON = 16;
    private static final int LABEL_GAP = 10;

    /** The gap between the player's own column and a row pinned to their left or right. */
    private static final int EDGE_GAP = 2;

    /** What an unbreakable piece shows: it has durability points, but they are never spent. */
    private static final String ENDLESS = "\u221E";

    /** {@code head + 0.5} is the nametag plane; this clears the line and the Nametags plate above it. */
    private static final double LABEL_LIFT = 0.65D;

    /** The damage a single hit does to each worn piece, before Unbreaking, exactly like vanilla. */
    private static final float WEAR_DIVISOR = 4.0F;

    /** The entity-status token a 1.8 backend uses for the hurt animation. */
    private static final byte SILE_TOKEN = 2;

    /** The row's direction: one line of pieces, or one column of them. */
    private enum Axis {
        Horizontal, Vertical
    }

    /** Where the row sits across the player's own column. */
    private enum Align {
        Center, Left, Right
    }

    /**
     * What the client knows about one opponent: the stacks the server has sent, the damage value each
     * carried, the guess taken off it since, and when each of the two was last right.
     */
    private static final class Track {
        private final ItemStack[] stacks = new ItemStack[WORN.length];
        private final double[] wear = new double[WORN.length];
        private final int[] seen = new int[WORN.length];
        private final long[] refreshed = new long[WORN.length];
        private long hurt = Long.MIN_VALUE;
    }

    private final BooleanSettingEntry tint = new BooleanSettingEntry(
            ProtectedText.fromInts(new int[]{0x5D, 0x78, 0x60, 0x6A, 0x70, 0x48}), true)
            .setDescription(ProtectedText.fromInts(new int[]{0x4A, 0x7E, 0x62, 0x71, 0x71, 0x1B, 0x44, 0x41,
                    0x43, 0x7F, 0x30, 0x38, 0x38, 0x22, 0x1A, 0x18, 0x02, 0x0E, 0xE8, 0xEC, 0xB2, 0xE5, 0xF5,
                    0xD4, 0xD4, 0xCA, 0xD6, 0xAE, 0xFA, 0xB1, 0xB1, 0xE1, 0x96, 0x98, 0x9B, 0xC5, 0x8F, 0x6E, 0x73,
                    0x61, 0x26, 0x56, 0x47, 0x0D, 0x46, 0x46, 0x3E, 0x25}));

    private final ModeSettingEntry<Axis> layout = new ModeSettingEntry<>(
            ProtectedText.fromInts(new int[]{0x52, 0x76, 0x75, 0x6A, 0x77, 0x4F}), Axis.Horizontal, Axis.class)
            .setDescription(ProtectedText.fromInts(new int[]{0x5A, 0x65, 0x6D, 0x72, 0x22, 0x4F, 0x58, 0x4C, 0x06,
                    0x2F, 0x3D, 0x28, 0x29, 0x26, 0x0B, 0x51, 0x07, 0x09, 0xBC, 0xF4, 0xB2, 0xF9, 0xEF, 0xCE, 0x96,
                    0xC0, 0xD6, 0xFD, 0xB3, 0xBD, 0xE8, 0xA0, 0xDE, 0x94, 0x83, 0x89, 0x97, 0x76, 0x7E}));

    private final ModeSettingEntry<Align> align = new ModeSettingEntry<>(
            ProtectedText.fromInts(new int[]{0x5F, 0x7B, 0x65, 0x62, 0x6C}), Align.Center, Align.class)
            .setDescription(ProtectedText.fromInts(new int[]{0x5D, 0x72, 0x62, 0x71, 0x70, 0x5E, 0x54, 0x09, 0x49,
                    0x31, 0x74, 0x39, 0x22, 0x26, 0x58, 0x01, 0x02, 0x06, 0xE5, 0xF0, 0xE0, 0xA7, 0xA0, 0xD6, 0xC4,
                    0x8F, 0xCB, 0xBB, 0xBC, 0xF3, 0xBC, 0xAE, 0xDE, 0x83, 0x84, 0x80, 0x8B, 0x69, 0x30, 0x65, 0x63, 0x59,
                    0x40, 0x0D, 0x45, 0x51, 0x78, 0x23, 0x27, 0x20, 0x14, 0x01}));

    private final NumberSettingEntry height = new NumberSettingEntry(
            ProtectedText.fromInts(new int[]{0x56, 0x72, 0x65, 0x62, 0x6A, 0x4F}), -3.0, 3.0, 0.0, 0.05)
            .setDescription(ProtectedText.fromInts(new int[]{0x56, 0x78, 0x7B, 0x25, 0x64, 0x5A, 0x42, 0x09, 0x47,
                    0x3D, 0x3B, 0x3B, 0x2F, 0x63, 0x0C, 0x19, 0x0B, 0x47, 0xF2, 0xF4, 0xFF, 0xEE, 0xF4, 0xD8, 0xD1,
                    0x8F, 0xD0, 0xB5, 0xBF, 0xF3, 0xB8, 0xA8, 0x9B, 0x94, 0x89, 0x96, 0xC2, 0x68, 0x79, 0x7D, 0x26, 0x12,
                    0x14, 0x43, 0x4F, 0x44, 0x39, 0x25, 0x27, 0x31, 0x19, 0x55, 0x1F, 0x04, 0x16, 0xFC, 0xE5, 0xAF, 0xF0,
                    0xD5, 0xDF, 0xDE, 0x88, 0xC5, 0xB1, 0xA0, 0xA2}));

    private final BooleanSettingEntry estimate = new BooleanSettingEntry(
            ProtectedText.fromInts(new int[]{0x5B, 0x64, 0x78, 0x6C, 0x6F, 0x5A, 0x44, 0x4C}), true)
            .setDescription(ProtectedText.fromInts(new int[]{0x5B, 0x64, 0x78, 0x6C, 0x6F, 0x5A, 0x44, 0x4C, 0x55,
                    0x7F, 0x20, 0x25, 0x2F, 0x63, 0x1C, 0x04, 0x1C, 0x06, 0xFE, 0xFC, 0xFE, 0xE2, 0xF4, 0xC0, 0x96,
                    0xC9, 0xD6, 0xB2, 0xB7, 0xF3, 0xAC, 0xA0, 0x93, 0x96, 0x8B, 0x80, 0xC2, 0x6F, 0x71, 0x62, 0x63, 0x51,
                    0x14, 0x5A, 0x42, 0x46, 0x36, 0x71, 0x3A, 0x2F, 0x19, 0x55, 0x01, 0x0E, 0x12, 0xEF, 0xF3, 0xFD, 0xA4,
                    0xD9, 0xD5, 0xD6, 0xDB, 0x81, 0xB0, 0xB8, 0xB8, 0xE5, 0xB1, 0x9E, 0x9E, 0x8D, 0xC6, 0x76, 0x60}));

    private final BooleanSettingEntry dim = new BooleanSettingEntry(
            ProtectedText.fromInts(new int[]{0x4D, 0x63, 0x6D, 0x69, 0x67}), true)
            .setDescription(ProtectedText.fromInts(new int[]{0x59, 0x65, 0x69, 0x7C, 0x22, 0x54, 0x45, 0x5D, 0x06,
                    0x3E, 0x74, 0x23, 0x3F, 0x2E, 0x1A, 0x14, 0x1C, 0x47, 0xE8, 0xFD, 0xF7, 0xAB, 0xF3, 0xDC, 0xC4, 0xD9,
                    0xC1, 0xAF, 0xFA, 0xBB, 0xA9, 0xB2, 0xDE, 0x99, 0x83, 0x91, 0xC2, 0x69, 0x75, 0x6F, 0x74, 0x5A, 0x47,
                    0x45, 0x4F, 0x47, 0x78, 0x22, 0x27, 0x29, 0x1F, 0x10, 0x52, 0x1F, 0x08, 0xF8, 0xE2, 0xAF, 0xF4, 0xD4,
                    0xDF, 0xD0, 0xCD, 0x81, 0xA9, 0xB6, 0xBF, 0xE5, 0xAE, 0x9A, 0x83, 0x9D, 0xC6, 0x77, 0x7D, 0x79}));

    /** The inferred wear of every tracked player; empty whenever the module is off. */
    private final Map<UUID, Track> tracks = new HashMap<>();

    /** Hurt pulses seen on the network thread, drained on the client thread. */
    private final Queue<EntityStatusS2CPacket> pulses = new ConcurrentLinkedQueue<>();

    /** The last hit this client sent: who it was aimed at, and how hard it should have landed. */
    private PlayerEntity struck;
    private long struckTick = Long.MIN_VALUE;
    private float struckPower;

    public SileStitchFeature() {
        super(
                ProtectedText.fromInts(new int[]{0x5F, 0x65, 0x61, 0x6A, 0x70, 0x1B, 0x74, 0x5C, 0x54, 0x3E,
                        0x36, 0x24, 0x26, 0x2A, 0x0C, 0x08}),
                ProtectedText.fromInts(new int[]{0x4D, 0x7F, 0x63, 0x72, 0x71, 0x1B, 0x44, 0x41, 0x43, 0x7F,
                        0x35, 0x3F, 0x27, 0x2C, 0x0A, 0x51, 0x0B, 0x06, 0xFF, 0xFD, 0xB2, 0xFB, 0xEC, 0xD8, 0xCF,
                        0xCA, 0xD6, 0xFD, 0xAD, 0xB6, 0xA9, 0xB3, 0x8D, 0xD7, 0x8D, 0x8B, 0x86, 0x3B, 0x79, 0x7D,
                        0x75, 0x1F, 0x46, 0x48, 0x47, 0x42, 0x31, 0x3F, 0x27, 0x29, 0x1B, 0x55, 0x16, 0x1E, 0x12,
                        0xF8, 0xF4, 0xE6, 0xE8, 0xD4, 0xCE, 0xCA, 0x88, 0xC0, 0xBC, 0xB8, 0xBA, 0xA0, 0xE2, 0x8F,
                        0x98, 0x8C, 0x8F, 0x6D, 0x34, 0x63, 0x6B, 0x6E, 0x5D, 0x45, 0x4F, 0x40}),
                -1,
                FeatureCategory.VISUAL
        );
        addSettings(tint, layout, align, height, estimate, dim);
    }

    @Override
    public void onEnable() {
        eventBus.add(HudListener.class, this);
        eventBus.add(TickListener.class, this);
        eventBus.add(AttackListener.class, this);
        eventBus.add(PacketReceiveListener.class, this);
        super.onEnable();
    }

    @Override
    public void onDisable() {
        eventBus.remove(HudListener.class, this);
        eventBus.remove(TickListener.class, this);
        eventBus.remove(AttackListener.class, this);
        eventBus.remove(PacketReceiveListener.class, this);
        tracks.clear();
        pulses.clear();
        struck = null;
        super.onDisable();
    }

    /**
     * The hit is remembered here, not spent: a hurt animation on that same player a tick or two later
     * is what says the server accepted it, and only then is its wear charged to the estimate.
     */
    @Override
    public void onAttack(AttackListener.AttackEvent event) {
        if (mc.player == null || !(event.getTarget() instanceof PlayerEntity player)) {
            return;
        }
        struck = player;
        struckTick = mc.world == null ? Long.MIN_VALUE : mc.world.getTime();
        struckPower = power();
    }

    /**
     * A 1.8 backend sends the hurt animation as entity status 2, which this client no longer turns
     * into {@code hurtTime}. The packet arrives off the client thread, so it is only queued here and
     * resolved in {@link #onTick()}.
     */
    @Override
    public void onPacketReceive(PacketReceiveListener.PacketReceiveEvent event) {
        if (event.packet instanceof EntityStatusS2CPacket packet
                && packet.getStatus() == SILE_TOKEN) {
            pulses.add(packet);
        }
    }

    /**
     * Watches one opponent once a tick. The server's own value is read first and always wins; a hurt
     * animation the client is told about is the only damage signal a server reliably sends, so it is
     * what the estimate is built from when the armor's own damage value stays frozen.
     */
    @Override
    public void onTick() {
        if (mc.player == null || mc.world == null) {
            tracks.clear();
            pulses.clear();
            return;
        }

        double range = LABEL_RANGE * LABEL_RANGE;
        Set<UUID> live = new HashSet<>();
        for (PlayerEntity player : mc.world.getPlayers()) {
            if (player == mc.player || !player.isAlive()) {
                continue;
            }
            if (mc.player.squaredDistanceTo(player) > range) {
                continue;
            }
            live.add(player.getUuid());
            observe(tracks.computeIfAbsent(player.getUuid(), id -> new Track()), player);
        }
        tracks.keySet().retainAll(live);
        sileDrain(range);
    }

    private void observe(Track track, PlayerEntity player) {
        long now = mc.world.getTime();

        // The client is told a player was damaged by an EntityDamage packet, and the vanilla handler
        // answers it with hurtTime = 10. Nine or above is that reset, at most once a client tick: one
        // hurt animation, one hit.
        if (player.hurtTime >= 9) {
            hurt(track, player, now);
            return;
        }
        adopt(track, player, now);
    }

    private void sileDrain(double range) {
        EntityStatusS2CPacket pulse;
        while ((pulse = pulses.poll()) != null) {
            Entity entity = pulse.getEntity(mc.world);
            if (!(entity instanceof PlayerEntity player) || player == mc.player || !player.isAlive()) {
                continue;
            }
            if (mc.player.squaredDistanceTo(player) > range) {
                continue;
            }
            if (player.hurtTime >= 9) {
                continue;
            }
            hurt(tracks.computeIfAbsent(player.getUuid(), id -> new Track()), player,
                    mc.world.getTime());
        }
    }

    private void hurt(Track track, PlayerEntity player, long now) {
        boolean[] answered = adopt(track, player, now);
        if (track.hurt == now) {
            return;
        }
        track.hurt = now;
        if (!estimate.getValue() || player != struck || now - struckTick > 3L) {
            return;
        }

        // Vanilla takes the same hit on every worn piece: max(1, damage / 4), and Unbreaking gives
        // each point a 1 / (level + 1) chance of not being spent. Averaged, because the roll is the
        // server's and it is never sent.
        double spent = (int) Math.max(1.0F, struckPower / WEAR_DIVISOR);
        for (int i = 0; i < WORN.length; i++) {
            if (answered[i]) {
                continue;
            }
            ItemStack stack = player.getEquippedStack(WORN[i]);
            if (stack.isEmpty() || isEndless(stack) || stack.getMaxDamage() <= 0) {
                continue;
            }
            track.wear[i] = Math.min(stack.getMaxDamage(),
                    track.wear[i] + spent / (double) (unbreaking(stack) + 1));
        }
    }

    /**
     * Takes the server's own damage values. A different piece, or a damage value that moved, is the
     * truth and replaces the guess, which is what keeps a server that does send durability exact -
     * and answers that slot, so nothing is charged on top of a value the server has just given. A
     * backend that re-sends the same frozen stack is not an answer and must not reset the guess.
     */
    private boolean[] adopt(Track track, PlayerEntity player, long now) {
        boolean[] answered = new boolean[WORN.length];
        for (int i = 0; i < WORN.length; i++) {
            ItemStack stack = player.getEquippedStack(WORN[i]);
            if (stack.isEmpty()) {
                track.stacks[i] = null;
                track.seen[i] = 0;
                track.wear[i] = 0.0D;
                track.refreshed[i] = now;
                continue;
            }

            ItemStack previous = track.stacks[i];
            int real = stack.getDamage();
            track.stacks[i] = stack;

            // A backend that re-sends the same frozen stack is not answering anything. Only a
            // different piece, or a damage value that actually moved, may replace the guess.
            boolean fresh = previous == null
                    || !ItemStack.areItemsAndComponentsEqual(previous, stack);
            if (!fresh && real == track.seen[i]) {
                continue;
            }
            track.seen[i] = real;
            track.wear[i] = real;
            track.refreshed[i] = now;
            answered[i] = true;
        }
        return answered;
    }

    /** How hard the last hit should have landed, from the client's own weapon as the client knows it. */
    private float power() {
        if (mc.player == null) {
            return 0.0F;
        }
        float damage = (float) mc.player.getAttributeValue(EntityAttributes.ATTACK_DAMAGE);
        ItemStack hand = mc.player.getMainHandStack();
        var enchantments = hand.getEnchantments();
        for (RegistryEntry<Enchantment> enchantment : enchantments.getEnchantments()) {
            if (enchantment.matchesKey(Enchantments.SHARPNESS)) {
                damage += 0.5F * enchantments.getLevel(enchantment) + 0.5F;
            }
        }
        boolean crit = !mc.player.isOnGround() && mc.player.fallDistance > 0.0D && !mc.player.isClimbing();
        if (crit) {
            damage *= 1.5F;
        }
        float strength = mc.player.getAttackCooldownProgress(0.5F);
        return damage * (0.2F + strength * strength * 0.8F);
    }

    @Override
    public void onRenderHud(HudListener.HudEvent event) {
        // DrawContext: stays in the game's framebuffer, so it hides locally in both modes.
        if (VeilHush.mutesNativeHud()) return;
        if (mc.player == null || mc.world == null) {
            return;
        }

        DrawContext context = event.context;
        float delta = event.delta;
        double range = LABEL_RANGE * LABEL_RANGE;

        for (PlayerEntity player : mc.world.getPlayers()) {
            if (player == mc.player || !player.isAlive()) {
                continue;
            }
            if (mc.player.squaredDistanceTo(player) > range) {
                continue;
            }

            ItemStack[] worn = new ItemStack[WORN.length];
            int[] slots = new int[WORN.length];
            int count = 0;
            for (int slot = 0; slot < WORN.length; slot++) {
                ItemStack stack = player.getEquippedStack(WORN[slot]);
                if (!stack.isEmpty()) {
                    worn[count] = stack;
                    slots[count] = slot;
                    count++;
                }
            }
            if (count == 0) {
                continue;
            }

            // The nametag plane, interpolated like every other render position this frame, lifted
            // clear of the label itself; the row grows upward from here. Height moves that anchor,
            // so a negative value drops the row toward the body and the feet.
            double x = MathHelper.lerp(delta, player.lastRenderX, player.getX());
            double y = MathHelper.lerp(delta, player.lastRenderY, player.getY())
                    + player.getHeight() + 0.5D + LABEL_LIFT + height.getValue();
            double z = MathHelper.lerp(delta, player.lastRenderZ, player.getZ());

            ProjectionUtils.ProjectedPoint point = ProjectionUtils.project(new Vec3d(x, y, z));
            if (point == null) {
                continue;
            }

            // A cell is as wide as its number needs; the icon stays centred in it, so a four-digit
            // pair never writes over its neighbour. In a column every cell takes the widest one.
            String[] labels = new String[count];
            int[] widths = new int[count];
            double[] wear = new double[count];
            for (int i = 0; i < count; i++) {
                wear[i] = wearOf(player, worn[i], slots[i]);
                labels[i] = labelOf(worn[i], wear[i]);
                widths[i] = Math.max(ICON, mc.textRenderer.getWidth(labels[i]) + 3);
            }

            boolean horizontal = layout.getMode() == Axis.Horizontal;
            int span;
            int rowTop;
            if (horizontal) {
                int total = 0;
                for (int width : widths) {
                    total += width;
                }
                span = total;
                rowTop = Math.round(point.y()) - ICON - LABEL_GAP;
            } else {
                int widest = 0;
                for (int width : widths) {
                    widest = Math.max(widest, width);
                }
                span = widest;
                rowTop = Math.round(point.y()) - count * (ICON + LABEL_GAP);
            }

            int cursor = startX(point.x(), span);
            Track track = tracks.get(player.getUuid());
            for (int i = 0; i < count; i++) {
                int colour = shadeOf(worn[i], wear[i], stale(track, slots[i]));
                if (horizontal) {
                    drawPiece(context, worn[i], labels[i], colour, cursor, rowTop, widths[i]);
                    cursor += widths[i];
                } else {
                    drawPiece(context, worn[i], labels[i], colour, cursor, rowTop + i * (ICON + LABEL_GAP),
                            span);
                }
            }
        }
    }

    /** Where the row starts across the player: centred on them, or pinned to their left or right. */
    private int startX(float centre, int span) {
        int column = Math.round(centre);
        return switch (align.getMode()) {
            case Left -> column - span - EDGE_GAP;
            case Right -> column + EDGE_GAP;
            case Center -> column - span / 2;
        };
    }

    /** One piece: its icon, and its number above it. */
    private void drawPiece(DrawContext context, ItemStack stack, String label, int colour, int cellLeft,
            int cellTop, int width) {
        context.drawItemWithoutEntity(stack, cellLeft + (width - ICON) / 2, cellTop + LABEL_GAP);
        if (!label.isEmpty()) {
            context.drawText(mc.textRenderer, label,
                    cellLeft + width / 2 - mc.textRenderer.getWidth(label) / 2, cellTop, colour, true);
        }
    }

    /** The damage this piece is showing: the server's value, or the estimate when it never moves. */
    private double wearOf(PlayerEntity player, ItemStack stack, int slot) {
        int real = stack.getDamage();
        if (!estimate.getValue()) {
            return real;
        }
        Track track = tracks.get(player.getUuid());
        if (track == null) {
            return real;
        }
        return Math.min(stack.getMaxDamage(), Math.max(real, track.wear[slot]));
    }

    /**
     * The piece's remaining durability, or nothing for a piece that has none to lose. An unbreakable
     * piece is not the same thing: it has durability points, the server simply never spends them, so
     * it reads as endless instead of a number that would never move.
     */
    private String labelOf(ItemStack stack, double wear) {
        if (isEndless(stack)) {
            return ENDLESS;
        }
        int peak = stack.getMaxDamage();
        if (peak <= 0) {
            return "";
        }
        return Integer.toString(Math.max(0, peak - (int) Math.floor(wear)));
    }

    /** True for a piece the server has marked unbreakable. */
    private boolean isEndless(ItemStack stack) {
        return stack.getComponents().contains(DataComponentTypes.UNBREAKABLE);
    }

    /** The Unbreaking level the piece carries, which is the only roll the estimate can price in. */
    private int unbreaking(ItemStack stack) {
        var enchantments = stack.getEnchantments();
        if (enchantments.isEmpty()) {
            return 0;
        }
        for (RegistryEntry<Enchantment> enchantment : enchantments.getEnchantments()) {
            if (enchantment.matchesKey(Enchantments.UNBREAKING)) {
                return enchantments.getLevel(enchantment);
            }
        }
        return 0;
    }

    /** A number the server has not refreshed since this piece was last hit is a guess, not a fact. */
    private boolean stale(Track track, int slot) {
        return track != null && track.hurt > track.refreshed[slot];
    }

    /** The pack's step for this piece, plain white when Colors is off, grey when it is only a guess. */
    private int shadeOf(ItemStack stack, double wear, boolean stale) {
        if (stale && dim.getValue()) {
            return DIM;
        }
        int peak = stack.getMaxDamage();
        if (!tint.getValue() || isEndless(stack) || peak <= 0) {
            return PLAIN;
        }

        double left = 100.0D * Math.max(0.0D, peak - wear) / peak;
        for (int i = 0; i < STEP_PCT.length; i++) {
            if (left >= STEP_PCT[i]) {
                return 0xFF000000 | STEP_RGB[i];
            }
        }
        return 0xFF000000 | STEP_RGB[STEP_RGB.length - 1];
    }
}
