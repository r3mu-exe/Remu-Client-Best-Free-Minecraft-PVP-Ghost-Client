package dev.renderbridge.feature.visual;

import dev.renderbridge.gui.zxzx.client.ui.theme.basic.CrimsonTheme;

import dev.renderbridge.config.BooleanSettingEntry;
import dev.renderbridge.config.ColorSettingEntry;
import dev.renderbridge.config.NumberSettingEntry;
import dev.renderbridge.event.events.AttackListener;
import dev.renderbridge.event.events.GameRenderListener;
import dev.renderbridge.event.events.HudListener;
import dev.renderbridge.feature.Feature;
import dev.renderbridge.feature.FeatureCategory;
import dev.renderbridge.gui.GuiText;
import dev.renderbridge.util.ProtectedText;
import dev.renderbridge.util.VeilHush;
import net.minecraft.block.BlockState;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.shape.VoxelShape;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Queue;

/**
 * The single hit-effect module: the ground shockwave plus the crosshair hit marker and
 * damage numbers that used to live in a second module. Both halves share one toggle,
 * one keybind and one place in the GUI.
 */
public final class ImpactEffectFeature extends Feature implements AttackListener, GameRenderListener, HudListener {
    /* ── Settings ── */
    private final NumberSettingEntry red = color(ProtectedText.fromInts(new int[]{0x4C,0x72,0x68}), CrimsonTheme.PRIMARY.getRed())
            .setVisible(ColorSettingEntry.channelsVisible());
    private final NumberSettingEntry green = color(ProtectedText.fromInts(new int[]{0x59,0x65,0x69,0x60,0x6C}), CrimsonTheme.PRIMARY.getGreen())
            .setVisible(ColorSettingEntry.channelsVisible());
    private final NumberSettingEntry blue = color(ProtectedText.fromInts(new int[]{0x5C,0x7B,0x79,0x60}), CrimsonTheme.PRIMARY.getBlue())
            .setVisible(ColorSettingEntry.channelsVisible());

    /** The source's own red trio as one picker row - the channels above are its storage. */
    private final ColorSettingEntry color = new ColorSettingEntry(GuiText.COLOR, red, green, blue);
    private final BooleanSettingEntry hitMarker = new BooleanSettingEntry(
            ProtectedText.fromInts(new int[]{0x56,0x7E,0x78,0x25,0x4F,0x5A,0x42,0x42,0x43,0x2D}), true);
    private final NumberSettingEntry markerSize = new NumberSettingEntry(
            ProtectedText.fromInts(new int[]{0x53,0x76,0x7E,0x6E,0x67,0x49,0x10,0x7A,0x4F,0x25,0x31}), 2.0, 20.0, 8.0, 0.5);
    private final BooleanSettingEntry damageNumbersEnabled = new BooleanSettingEntry(
            ProtectedText.fromInts(new int[]{0x5A,0x76,0x61,0x64,0x65,0x5E,0x10,0x67,0x53,0x32,0x36,0x28,0x38,0x30}), true);
    private final NumberSettingEntry numberScale = new NumberSettingEntry(
            ProtectedText.fromInts(new int[]{0x50,0x62,0x61,0x67,0x67,0x49,0x10,0x7A,0x45,0x3E,0x38,0x28}), 0.5, 3.0, 1.5, 0.1);
    private final BooleanSettingEntry hitSound = new BooleanSettingEntry(
            ProtectedText.fromInts(new int[]{0x56,0x7E,0x78,0x25,0x51,0x54,0x45,0x47,0x42}), false);

    /* ── State ── */
    private final List<Wave> waves = new ArrayList<>();
    private final List<HitMarkerEntry> hitMarkers = new ArrayList<>();
    private final List<DamageNumberEntry> damageNumbersList = new ArrayList<>();

    private static final long WAVE_LIFETIME = 475L;
    private static final long HIT_MARKER_LIFETIME = 400L;
    private static final long DAMAGE_NUMBER_LIFETIME = 1200L;

    public ImpactEffectFeature() {
        super(
                ProtectedText.fromInts(new int[]{0x56,0x7E,0x78,0x40,0x64,0x5D,0x55,0x4A,0x52}),
                ProtectedText.fromInts(new int[]{0x56,0x7E,0x78,0x25,0x6F,0x5A,0x42,0x42,0x43,0x2D,0x27,0x61,0x6A,0x27,0x19,0x1C,0x0F,0x00,0xF9,0xB5,0xFC,0xFE,0xED,0xDB,0xD3,0xDD,0xD7,0xFD,0xBB,0xBD,0xAC,0xE1,0x97,0x9A,0x9C,0x84,0x81,0x6F,0x30,0x7E,0x67,0x49,0x51,0x5E}),
                -1,
                FeatureCategory.VISUAL
        );
        // New settings are appended last: the legacy config format keys settings by
        // position, so inserting one in the middle would shift the stored colours.
        color.setDescription("Choose the color used for the hit marker and damage numbers.");
        hitMarker.setDescription("Show a marker when a hit lands.");
        markerSize.setDescription("Set the size of the on-hit marker.");
        damageNumbersEnabled.setDescription("Show floating numbers when damage is dealt.");
        numberScale.setDescription("Set the size of floating damage numbers.");
        hitSound.setDescription("Play a sound when a hit lands.");
        addSettings(red, green, blue, hitMarker, markerSize, damageNumbersEnabled, numberScale, hitSound,
                color);
    }

    @Override
    public void onEnable() {
        eventBus.add(AttackListener.class, this);
        eventBus.add(GameRenderListener.class, this);
        eventBus.add(HudListener.class, this);
        super.onEnable();
    }

    @Override
    public void onDisable() {
        eventBus.remove(AttackListener.class, this);
        eventBus.remove(GameRenderListener.class, this);
        eventBus.remove(HudListener.class, this);
        waves.clear();
        hitMarkers.clear();
        damageNumbersList.clear();
        super.onDisable();
    }

    @Override
    public void onAttack(AttackListener.AttackEvent event) {
        if (mc.world == null) return;
        // doAttack fires this event for every swing, including air/block swings
        // where there is no entity in the crosshair (target == null). Both halves
        // of this module need a real hit, so bail out before touching the target.
        if (event.getTarget() == null) return;
        BlockPos ground = findGround(event.getTarget().getBlockPos());
        if (ground != null) waves.add(new Wave(ground));

        if (event.getTarget() instanceof LivingEntity living) {
            if (hitMarker.getValue()) {
                hitMarkers.add(new HitMarkerEntry(System.currentTimeMillis(), living.getHealth() <= 0));
            }
            if (damageNumbersEnabled.getValue()) {
                damageNumbersList.add(new DamageNumberEntry(System.currentTimeMillis(),
                        living.getX(), living.getY() + living.getHeight() + 0.5, living.getZ(),
                        living.getHealth(), living.getHealth()));
            }
        }
    }

    @Override
    public void onGameRender(GameRenderEvent event) {
        if (VeilHush.mutesVista()) return;
        if (mc.world == null || waves.isEmpty()) return;
        Iterator<Wave> iterator = waves.iterator();
        while (iterator.hasNext()) {
            Wave wave = iterator.next();
            if (wave.expired()) {
                iterator.remove();
                continue;
            }
            wave.render();
        }
    }

    @Override
    public void onRenderHud(HudListener.HudEvent event) {
        // DrawContext: stays in the game's framebuffer, so it hides locally in both modes.
        if (VeilHush.mutesNativeHud()) return;
        long now = System.currentTimeMillis();
        hitMarkers.removeIf(marker -> (now - marker.startTime) > HIT_MARKER_LIFETIME);
        damageNumbersList.removeIf(number -> (now - number.startTime) > DAMAGE_NUMBER_LIFETIME);
        if (hitMarkers.isEmpty() && damageNumbersList.isEmpty()) return;

        DrawContext context = event.context;
        if (!hitMarkers.isEmpty() && hitMarker.getValue()) {
            renderHitMarkers(context, now);
        }
        if (!damageNumbersList.isEmpty() && damageNumbersEnabled.getValue()) {
            renderDamageNumbers(context, now);
        }
    }

    /* ── Crosshair hit marker ── */

    private void renderHitMarkers(DrawContext context, long now) {
        int centerX = context.getScaledWindowWidth() / 2;
        int centerY = context.getScaledWindowHeight() / 2;
        float size = markerSize.getValueFloat();

        for (HitMarkerEntry entry : hitMarkers) {
            float age = (float) (now - entry.startTime) / HIT_MARKER_LIFETIME;
            float alpha = 1.0f - age;
            if (alpha <= 0) continue;

            int color = (Math.min(255, (int) (alpha * 255)) << 24) | 0x00FF4444;
            float gap = size * 0.3f;
            float length = size * alpha;
            float thickness = 2.0f;

            drawDiagonal(context, centerX - gap, centerY - gap, centerX - gap - length, centerY - gap - length, color, thickness);
            drawDiagonal(context, centerX + gap, centerY - gap, centerX + gap + length, centerY - gap - length, color, thickness);
            drawDiagonal(context, centerX - gap, centerY + gap, centerX - gap - length, centerY + gap + length, color, thickness);
            drawDiagonal(context, centerX + gap, centerY + gap, centerX + gap + length, centerY + gap + length, color, thickness);
        }
    }

    /** Draw a diagonal line using stepped filled rectangles. */
    private void drawDiagonal(DrawContext context, float x1, float y1, float x2, float y2, int color, float thickness) {
        float dx = x2 - x1;
        float dy = y2 - y1;
        float length = (float) Math.sqrt(dx * dx + dy * dy);
        int steps = Math.max(1, (int) Math.ceil(length));
        int t = Math.max(1, (int) thickness);
        for (int i = 0; i < steps; i++) {
            float fraction = (float) i / steps;
            int px = (int) (x1 + dx * fraction);
            int py = (int) (y1 + dy * fraction);
            context.fill(px, py, px + t, py + t, color);
        }
    }

    /* ── Damage numbers ── */

    private void renderDamageNumbers(DrawContext context, long now) {
        int scaledWidth = context.getScaledWindowWidth();
        int scaledHeight = context.getScaledWindowHeight();

        for (DamageNumberEntry entry : damageNumbersList) {
            float age = (float) (now - entry.startTime) / DAMAGE_NUMBER_LIFETIME;
            if (age >= 1.0f) continue;
            float alpha = 1.0f - age * age;
            float yOffset = age * 40.0f;

            float screenX = scaledWidth / 2.0f;
            float screenY = scaledHeight / 2.0f - 30.0f - yOffset;

            float damage = entry.prevHealth - entry.health;
            if (damage <= 0) damage = 0;

            String text = damage > 0 ? String.format("%.1f", damage) : "0";
            int a = Math.min(255, (int) (alpha * 255));

            int r;
            int g;
            int b;
            if (damage >= 10) {
                r = 255; g = 51; b = 51;
            } else if (damage >= 5) {
                r = 255; g = 153; b = 26;
            } else {
                r = 255; g = 255; b = 255;
            }

            int color = (a << 24) | (r << 16) | (g << 8) | b;
            int textX = (int) screenX - mc.textRenderer.getWidth(text) / 2;
            int textY = (int) screenY - 4;

            context.drawText(mc.textRenderer, text, textX + 1, textY + 1, 0x80000000, false);
            context.drawText(mc.textRenderer, text, textX, textY, color, false);
        }
    }

    /* ── Ground shockwave ── */

    private BlockPos findGround(BlockPos pos) {
        for (int y = 0; y <= 10; y++) {
            BlockPos down = pos.down(y);
            if (mc.world.isInBuildLimit(down) && !mc.world.getBlockState(down).isAir()) return down;
        }
        return pos;
    }

    private final class Wave {
        private final BlockPos center;
        private final long started = System.currentTimeMillis();
        private Map<Long, Integer> reachable;

        Wave(BlockPos center) {
            this.center = center;
        }

        boolean expired() {
            return System.currentTimeMillis() - started > WAVE_LIFETIME;
        }

        private void calculate() {
            if (reachable != null) return;
            reachable = new HashMap<>();
            Queue<BlockPos> queue = new ArrayDeque<>();
            Map<Long, Integer> visited = new HashMap<>();
            BlockPos start = center;
            if (mc.world.getBlockState(start).isAir()) {
                for (int y = 1; y <= 5; y++) {
                    BlockPos down = start.down(y);
                    if (!mc.world.getBlockState(down).isAir()) {
                        start = down;
                        break;
                    }
                }
            }
            queue.add(start);
            visited.put(start.asLong(), 0);

            while (!queue.isEmpty()) {
                BlockPos current = queue.remove();
                int distance = visited.get(current.asLong());
                if (distance > 8) continue;
                BlockState state = mc.world.getBlockState(current);
                if (!state.isAir() && !state.getOutlineShape(mc.world, current).isEmpty()) {
                    reachable.put(current.asLong(), distance);
                }
                for (Direction direction : Direction.values()) {
                    BlockPos neighbor = current.offset(direction);
                    if (!mc.world.isInBuildLimit(neighbor)) continue;
                    long key = neighbor.asLong();
                    int next = distance + 1;
                    if (next > 8 || (visited.containsKey(key) && visited.get(key) <= next)) continue;
                    BlockState neighborState = mc.world.getBlockState(neighbor);
                    if (!neighborState.isAir()) {
                        visited.put(key, next);
                        queue.add(neighbor);
                    } else {
                        BlockPos below = neighbor.down();
                        BlockPos above = neighbor.up();
                        if (mc.world.isInBuildLimit(below) && !mc.world.getBlockState(below).isAir()
                                && (!visited.containsKey(below.asLong()) || visited.get(below.asLong()) > next)) {
                            visited.put(below.asLong(), next);
                            queue.add(below);
                        }
                        if (mc.world.isInBuildLimit(above) && !mc.world.getBlockState(above).isAir()
                                && (!visited.containsKey(above.asLong()) || visited.get(above.asLong()) > next)) {
                            visited.put(above.asLong(), next);
                            queue.add(above);
                        }
                    }
                }
            }
        }

        void render() {
            calculate();
            if (reachable.isEmpty()) return;
            float progress = (System.currentTimeMillis() - started) / (float) WAVE_LIFETIME;
            float currentRadius = progress * 8f;
            float waveWidth = 2.5f;
            float globalAlpha = (float) Math.sqrt(Math.max(0f, 1f - progress));
            int rendered = 0;
            for (Map.Entry<Long, Integer> entry : reachable.entrySet()) {
                if (rendered >= 500) break;
                int distance = entry.getValue();
                if (distance < currentRadius - waveWidth || distance > currentRadius + 0.5f) continue;
                BlockPos pos = BlockPos.fromLong(entry.getKey());
                BlockState state = mc.world.getBlockState(pos);
                if (state.isAir()) continue;
                VoxelShape shape = state.getOutlineShape(mc.world, pos);
                if (shape.isEmpty()) continue;
                float local = 1f - Math.abs(distance - currentRadius) / waveWidth;
                local = Math.max(0f, Math.min(1f, local)) * globalAlpha;
                if (local > 0.02f) {
                    int alpha = Math.max(0, Math.min(255, (int) (local * 75)));
                    AuroraRenderUtil.shape(pos, shape, (alpha << 24) | red.getValueInt() << 16 | green.getValueInt() << 8 | blue.getValueInt());
                    rendered++;
                }
            }
        }
    }

    /* ── Inner classes ── */

    private static final class HitMarkerEntry {
        final long startTime;
        final boolean isKill;

        HitMarkerEntry(long startTime, boolean isKill) {
            this.startTime = startTime;
            this.isKill = isKill;
        }
    }

    private static final class DamageNumberEntry {
        final long startTime;
        final double x;
        final double y;
        final double z;
        final float health;
        final float prevHealth;

        DamageNumberEntry(long startTime, double x, double y, double z, float health, float prevHealth) {
            this.startTime = startTime;
            this.x = x;
            this.y = y;
            this.z = z;
            this.health = health;
            this.prevHealth = prevHealth;
        }
    }

    private static NumberSettingEntry color(ProtectedText name, int value) {
        return new NumberSettingEntry(name, 0, 255, value, 1);
    }
}
