package dev.renderbridge.feature.visual;

import dev.renderbridge.event.events.GameRenderListener;
import dev.renderbridge.event.events.TickListener;
import dev.renderbridge.feature.FeatureCategory;
import dev.renderbridge.feature.Feature;
import dev.renderbridge.config.BooleanSettingEntry;
import dev.renderbridge.config.NumberSettingEntry;
import dev.renderbridge.util.ProtectedText;
import dev.renderbridge.util.RenderUtils;
import dev.renderbridge.util.VeilHush;
import net.minecraft.block.entity.*;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.chunk.WorldChunk;

import java.awt.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class StorageGlowRenderer extends Feature implements GameRenderListener, TickListener {

    public final BooleanSettingEntry chests = new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x5D,0x7F,0x69,0x76,0x76,0x48}), true);
    public final BooleanSettingEntry trappedChests = new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x4A,0x65,0x6D,0x75,0x72,0x5E,0x54,0x09,0x65,0x37,0x31,0x3E,0x3E,0x30}), true);
    public final BooleanSettingEntry enderChests = new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x5B,0x79,0x68,0x60,0x70,0x1B,0x73,0x41,0x43,0x2C,0x20,0x3E}), true);
    public final BooleanSettingEntry shulkers = new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x4D,0x7F,0x79,0x69,0x69,0x5E,0x42,0x09,0x64,0x30,0x2C,0x28,0x39}), true);
    public final BooleanSettingEntry furnaces = new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x58,0x62,0x7E,0x6B,0x63,0x58,0x55,0x5A}), true);
    public final BooleanSettingEntry spawners = new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x4D,0x67,0x6D,0x72,0x6C,0x5E,0x42,0x5A}), true);
    public final BooleanSettingEntry barrels = new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x5C,0x76,0x7E,0x77,0x67,0x57,0x43}), true);
    public final BooleanSettingEntry hoppers = new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x56,0x78,0x7C,0x75,0x67,0x49,0x43}), true);
    public final BooleanSettingEntry dispensers = new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x5A,0x7E,0x7F,0x75,0x67,0x55,0x43,0x4C,0x54,0x2C}), true);
    public final BooleanSettingEntry droppers = new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x5A,0x65,0x63,0x75,0x72,0x5E,0x42,0x5A}), true);
    public final BooleanSettingEntry filled = new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x58,0x7E,0x60,0x69,0x67,0x5F}), true);
    public final BooleanSettingEntry outline = new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x51,0x62,0x78,0x69,0x6B,0x55,0x55}), true);
    public final NumberSettingEntry fillAlpha = new NumberSettingEntry(ProtectedText.fromInts(new int[]{0x58,0x7E,0x60,0x69,0x22,0x7A,0x5C,0x59,0x4E,0x3E}), 0, 255, 40, 1);
    public final NumberSettingEntry outlineAlpha = new NumberSettingEntry(ProtectedText.fromInts(new int[]{0x51,0x62,0x78,0x69,0x6B,0x55,0x55,0x09,0x67,0x33,0x24,0x25,0x2B}), 0, 255, 200, 1);
    public final NumberSettingEntry range = new NumberSettingEntry(ProtectedText.fromInts(new int[]{0x4C,0x76,0x62,0x62,0x67}), 1, 16, 6, 1);

    // Cached block entities Ã¢â‚¬â€ only rebuild when chunk changes
    private final Map<BlockPos, Color> cachedEntities = new ConcurrentHashMap<>();
    private ChunkPos lastChunkPos = null;
    private int tickCounter = 0;

    public StorageGlowRenderer() {
        super(ProtectedText.fromInts(new int[]{0x4D,0x63,0x63,0x77,0x63,0x5C,0x55,0x09,0x63,0x0C,0x04}),
                ProtectedText.fromInts(new int[]{0x56,0x7E,0x6B,0x6D,0x6E,0x52,0x57,0x41,0x52,0x2C,0x74,0x3E,0x3E,0x2C,0x0A,0x10,0x09,0x02,0xBC,0xF7,0xFE,0xE4,0xE3,0xD2,0xC5}),
                -1,
                FeatureCategory.ARCHIVE);
        chests.setDescription("Highlight ordinary chests.");
        trappedChests.setDescription("Highlight trapped chests.");
        enderChests.setDescription("Highlight ender chests.");
        shulkers.setDescription("Highlight shulker boxes.");
        furnaces.setDescription("Highlight furnaces.");
        spawners.setDescription("Highlight mob spawners.");
        barrels.setDescription("Highlight barrels.");
        hoppers.setDescription("Highlight hoppers.");
        dispensers.setDescription("Highlight dispensers.");
        droppers.setDescription("Highlight droppers.");
        filled.setDescription("Fill the inside of each storage box.");
        outline.setDescription("Draw outlines around highlighted blocks.");
        fillAlpha.setDescription("Set the opacity of the storage box fill.");
        outlineAlpha.setDescription("Set the opacity of the storage box outline.");
        range.setDescription("Limit how far away storage blocks are highlighted.");
        addSettings(chests, trappedChests, enderChests, shulkers, furnaces, spawners,
                barrels, hoppers, dispensers, droppers, filled, outline, fillAlpha, outlineAlpha, range);
    }

    @Override
    public void onEnable() {
        eventBus.add(GameRenderListener.class, this);
        eventBus.add(TickListener.class, this);
        cachedEntities.clear();
        lastChunkPos = null;
        super.onEnable();
    }

    @Override
    public void onDisable() {
        eventBus.remove(GameRenderListener.class, this);
        eventBus.remove(TickListener.class, this);
        cachedEntities.clear();
        super.onDisable();
    }

    @Override
    public void onTick() {
        if (mc.player == null || mc.world == null) return;

        ChunkPos currentChunk = mc.player.getChunkPos();
        tickCounter++;

        // Sirf jab chunk badla ho ya har 40 ticks pe rebuild
        if (!currentChunk.equals(lastChunkPos) || tickCounter >= 40) {
            tickCounter = 0;
            lastChunkPos = currentChunk;
            rebuildCache(currentChunk);
        }
    }

    private void rebuildCache(ChunkPos center) {
        Map<BlockPos, Color> newCache = new ConcurrentHashMap<>();
        int r = (int) range.getValue();
        net.minecraft.client.world.ClientChunkManager chunkManager = mc.world.getChunkManager();

        for (int cx = -r; cx <= r; cx++) {
            for (int cz = -r; cz <= r; cz++) {
                WorldChunk chunk = chunkManager.getWorldChunk(center.x + cx, center.z + cz);
                if (chunk == null) continue;
                for (BlockEntity be : new ArrayList<>(chunk.getBlockEntities().values())) {
                    Color color = getColor(be);
                    if (color != null) {
                        newCache.put(be.getPos(), color);
                    }
                }
            }
        }

        cachedEntities.clear();
        cachedEntities.putAll(newCache);
    }

    @Override
    public void onGameRender(GameRenderListener.GameRenderEvent event) {
        if (VeilHush.mutesVista()) return;
        if (mc.player == null || mc.world == null) return;

        for (Map.Entry<BlockPos, Color> entry : cachedEntities.entrySet()) {
            BlockPos pos = entry.getKey();
            Color color = entry.getValue();

            MatrixStack matrices = RenderUtils.matrixFrom(pos.getX(), pos.getY(), pos.getZ());

            Color fillColor = new Color(color.getRed(), color.getGreen(), color.getBlue(), fillAlpha.getValueInt());
            Color outColor = new Color(color.getRed(), color.getGreen(), color.getBlue(), outlineAlpha.getValueInt());

            if (filled.getValue()) {
                RenderUtils.renderFilledBox(matrices, 0, 0, 0, 1, 1, 1, fillColor);
            }

            if (outline.getValue()) {
                renderBoxOutline(matrices, outColor);
            }
        }
    }

    private Color getColor(BlockEntity be) {
        if (be instanceof ChestBlockEntity && !(be instanceof TrappedChestBlockEntity))
            return chests.getValue() ? new Color(255, 165, 0) : null;
        if (be instanceof TrappedChestBlockEntity)
            return trappedChests.getValue() ? new Color(255, 0, 0) : null;
        if (be instanceof EnderChestBlockEntity)
            return enderChests.getValue() ? new Color(128, 0, 128) : null;
        if (be instanceof ShulkerBoxBlockEntity)
            return shulkers.getValue() ? new Color(255, 100, 255) : null;
        if (be instanceof FurnaceBlockEntity || be instanceof BlastFurnaceBlockEntity || be instanceof SmokerBlockEntity)
            return furnaces.getValue() ? new Color(255, 50, 50) : null;
        if (be instanceof MobSpawnerBlockEntity)
            return spawners.getValue() ? new Color(0, 255, 100) : null;
        if (be instanceof BarrelBlockEntity)
            return barrels.getValue() ? new Color(139, 90, 43) : null;
        if (be instanceof HopperBlockEntity)
            return hoppers.getValue() ? new Color(100, 100, 100) : null;
        if (be instanceof DispenserBlockEntity && !(be instanceof DropperBlockEntity))
            return dispensers.getValue() ? new Color(100, 200, 255) : null;
        if (be instanceof DropperBlockEntity)
            return droppers.getValue() ? new Color(50, 150, 255) : null;
        return null;
    }

    private void renderBoxOutline(MatrixStack matrices, Color color) {
        RenderUtils.renderLine(matrices, color, new Vec3d(0, 0, 0), new Vec3d(1, 0, 0));
        RenderUtils.renderLine(matrices, color, new Vec3d(1, 0, 0), new Vec3d(1, 0, 1));
        RenderUtils.renderLine(matrices, color, new Vec3d(1, 0, 1), new Vec3d(0, 0, 1));
        RenderUtils.renderLine(matrices, color, new Vec3d(0, 0, 1), new Vec3d(0, 0, 0));
        RenderUtils.renderLine(matrices, color, new Vec3d(0, 1, 0), new Vec3d(1, 1, 0));
        RenderUtils.renderLine(matrices, color, new Vec3d(1, 1, 0), new Vec3d(1, 1, 1));
        RenderUtils.renderLine(matrices, color, new Vec3d(1, 1, 1), new Vec3d(0, 1, 1));
        RenderUtils.renderLine(matrices, color, new Vec3d(0, 1, 1), new Vec3d(0, 1, 0));
        RenderUtils.renderLine(matrices, color, new Vec3d(0, 0, 0), new Vec3d(0, 1, 0));
        RenderUtils.renderLine(matrices, color, new Vec3d(1, 0, 0), new Vec3d(1, 1, 0));
        RenderUtils.renderLine(matrices, color, new Vec3d(1, 0, 1), new Vec3d(1, 1, 1));
        RenderUtils.renderLine(matrices, color, new Vec3d(0, 0, 1), new Vec3d(0, 1, 1));
    }
}

