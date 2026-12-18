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
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.passive.AnimalEntity;
import net.minecraft.entity.vehicle.ChestMinecartEntity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

import java.awt.*;
import java.util.ArrayList;
import java.util.List;

public class EntityGlowRenderer extends Feature implements GameRenderListener, TickListener {

    public final BooleanSettingEntry mobs = new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x56,0x78,0x7F,0x71,0x6B,0x57,0x55,0x09,0x6B,0x30,0x36,0x3E}), true);
    public final BooleanSettingEntry animals = new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x5F,0x79,0x65,0x68,0x63,0x57,0x43}), true);
    public final BooleanSettingEntry vehicles = new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x48,0x72,0x64,0x6C,0x61,0x57,0x55,0x5A}), false);
    public final BooleanSettingEntry filled = new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x58,0x7E,0x60,0x69,0x67,0x5F}), true);
    public final BooleanSettingEntry outline = new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x51,0x62,0x78,0x69,0x6B,0x55,0x55}), true);
    public final NumberSettingEntry fillAlpha = new NumberSettingEntry(ProtectedText.fromInts(new int[]{0x58,0x7E,0x60,0x69,0x22,0x7A,0x5C,0x59,0x4E,0x3E}), 0, 255, 40, 1);
    public final NumberSettingEntry outlineAlpha = new NumberSettingEntry(ProtectedText.fromInts(new int[]{0x51,0x62,0x78,0x69,0x6B,0x55,0x55,0x09,0x67,0x33,0x24,0x25,0x2B}), 0, 255, 200, 1);

    private static class CachedEntity {
        Entity entity;
        Color color;
        CachedEntity(Entity e, Color c) { entity = e; color = c; }
    }

    private final List<CachedEntity> cachedEntities = new ArrayList<>();

    public EntityGlowRenderer() {
        super(ProtectedText.fromInts(new int[]{0x5B,0x79,0x78,0x6C,0x76,0x42,0x10,0x6C,0x75,0x0F}),
                ProtectedText.fromInts(new int[]{0x56,0x7E,0x6B,0x6D,0x6E,0x52,0x57,0x41,0x52,0x2C,0x74,0x20,0x25,0x21,0x0B,0x51,0x0F,0x09,0xF8,0xB5,0xF3,0xE5,0xE9,0xD4,0xD7,0xC3,0xD7}),
                -1,
                FeatureCategory.ARCHIVE);
        mobs.setDescription("Draw boxes around hostile mobs.");
        animals.setDescription("Draw boxes around animals.");
        vehicles.setDescription("Draw boxes around vehicles such as boats and minecarts.");
        filled.setDescription("Fill the inside of each entity box.");
        outline.setDescription("Draw an outline around each entity box.");
        fillAlpha.setDescription("Set the opacity of the box fill.");
        outlineAlpha.setDescription("Set the opacity of the box outline.");
        addSettings(mobs, animals, vehicles, filled, outline, fillAlpha, outlineAlpha);
    }

    @Override
    public void onEnable() {
        eventBus.add(GameRenderListener.class, this);
        eventBus.add(TickListener.class, this);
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
        cachedEntities.clear();
        for (Entity entity : mc.world.getEntities()) {
            Color color = getColor(entity);
            if (color != null) cachedEntities.add(new CachedEntity(entity, color));
        }
    }

    @Override
    public void onGameRender(GameRenderListener.GameRenderEvent event) {
        if (VeilHush.mutesVista()) return;
        if (mc.player == null || mc.world == null) return;
        if (cachedEntities.isEmpty()) return;

        float delta = event.delta;

        for (CachedEntity ce : cachedEntities) {
            Entity entity = ce.entity;
            if (!entity.isAlive()) continue;

            Color fillColor = new Color(ce.color.getRed(), ce.color.getGreen(), ce.color.getBlue(), fillAlpha.getValueInt());
            Color outColor = new Color(ce.color.getRed(), ce.color.getGreen(), ce.color.getBlue(), outlineAlpha.getValueInt());

            double x = MathHelper.lerp(delta, entity.lastRenderX, entity.getX());
            double y = MathHelper.lerp(delta, entity.lastRenderY, entity.getY());
            double z = MathHelper.lerp(delta, entity.lastRenderZ, entity.getZ());

            MatrixStack matrices = RenderUtils.matrixFrom(x, y, z);
            double hw = entity.getWidth() / 2.0;
            double h = entity.getHeight();

            if (filled.getValue()) {
                RenderUtils.renderFilledBox(matrices,
                        (float)-hw, 0f, (float)-hw,
                        (float)hw, (float)h, (float)hw,
                        fillColor);
            }

            if (outline.getValue()) {
                renderBoxOutline(matrices, hw, h, outColor);
            }
        }
    }

    private Color getColor(Entity entity) {
        if (entity instanceof HostileEntity)
            return mobs.getValue() ? new Color(255, 50, 50) : null;
        if (entity instanceof AnimalEntity || entity instanceof net.minecraft.entity.passive.TameableEntity || entity instanceof net.minecraft.entity.passive.FishEntity)
            return animals.getValue() ? new Color(50, 255, 100) : null;
        if (entity instanceof ChestMinecartEntity)
            return vehicles.getValue() ? new Color(255, 255, 0) : null;
        return null;
    }

    private void renderBoxOutline(MatrixStack matrices, double hw, double h, Color color) {
        RenderUtils.renderLine(matrices, color, new Vec3d(-hw, 0, -hw), new Vec3d(hw, 0, -hw));
        RenderUtils.renderLine(matrices, color, new Vec3d(hw, 0, -hw), new Vec3d(hw, 0, hw));
        RenderUtils.renderLine(matrices, color, new Vec3d(hw, 0, hw), new Vec3d(-hw, 0, hw));
        RenderUtils.renderLine(matrices, color, new Vec3d(-hw, 0, hw), new Vec3d(-hw, 0, -hw));
        RenderUtils.renderLine(matrices, color, new Vec3d(-hw, h, -hw), new Vec3d(hw, h, -hw));
        RenderUtils.renderLine(matrices, color, new Vec3d(hw, h, -hw), new Vec3d(hw, h, hw));
        RenderUtils.renderLine(matrices, color, new Vec3d(hw, h, hw), new Vec3d(-hw, h, hw));
        RenderUtils.renderLine(matrices, color, new Vec3d(-hw, h, hw), new Vec3d(-hw, h, -hw));
        RenderUtils.renderLine(matrices, color, new Vec3d(-hw, 0, -hw), new Vec3d(-hw, h, -hw));
        RenderUtils.renderLine(matrices, color, new Vec3d(hw, 0, -hw), new Vec3d(hw, h, -hw));
        RenderUtils.renderLine(matrices, color, new Vec3d(hw, 0, hw), new Vec3d(hw, h, hw));
        RenderUtils.renderLine(matrices, color, new Vec3d(-hw, 0, hw), new Vec3d(-hw, h, hw));
    }
}

