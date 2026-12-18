package dev.renderbridge.feature.visual;

import dev.renderbridge.config.ModeSettingEntry;
import dev.renderbridge.compat.CompatFacade;
import dev.renderbridge.config.NumberSettingEntry;
import dev.renderbridge.event.events.GameRenderListener;
import dev.renderbridge.event.events.TickListener;
import dev.renderbridge.feature.Feature;
import dev.renderbridge.feature.FeatureCategory;
import dev.renderbridge.util.ProtectedText;
import dev.renderbridge.gui.zxzx.api.utils.color.UIColors;
import dev.renderbridge.util.RenderUtils;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.List;

public final class CrimsonJumpFeature extends Feature implements TickListener, GameRenderListener {
    private enum Texture { Lean, Glow }
    private enum Exit { In, None }
    private final ModeSettingEntry<Texture> texture = new ModeSettingEntry<>("Texture", Texture.Glow, Texture.class);
    private final ModeSettingEntry<Exit> exit = new ModeSettingEntry<>("Out animation", Exit.None, Exit.class);
    private final NumberSettingEntry size = new NumberSettingEntry("Size", 0.1, 3, 2, 0.1);
    private final NumberSettingEntry lifetime = new NumberSettingEntry("Life time", 1, 30, 10, 1);
    private final NumberSettingEntry spawn = new NumberSettingEntry("Spawn duration", 1, 30, 6, 1);
    private final NumberSettingEntry dying = new NumberSettingEntry("Dying duration", 1, 30, 4, 1);
    private final List<Circle> circles = new ArrayList<>();
    private ClientWorld world;
    private long lastJump;

    public CrimsonJumpFeature() {
        super(
                // "Jump Circles"
                ProtectedText.fromInts(new int[]{0x54,0x62,0x61,0x75,0x22,0x78,0x59,0x5B,0x45,0x33,0x31,0x3E}),
                "Draws rotating textured circles when you jump.", -1, FeatureCategory.VISUAL);
        texture.setDescription("Choose a thin ring or a softer, glowing ring.");
        exit.setDescription("Shrink the ring as it fades, or let it fade at full size.");
        size.setDescription("Set the ring's maximum radius in blocks.");
        lifetime.setDescription("Set how many ticks the ring stays at full size.");
        spawn.setDescription("Set how many ticks the ring takes to expand.");
        dying.setDescription("Set how many ticks the ring takes to fade out.");
        addSettings(texture, exit, size, lifetime, spawn, dying);
    }

    @Override public void onEnable() {
        world = mc.world;
        lastJump = CompatFacade.visualJumpSequence;
        eventBus.add(TickListener.class, this);
        eventBus.add(GameRenderListener.class, this);
        super.onEnable();
    }

    @Override public void onDisable() {
        eventBus.remove(TickListener.class, this);
        eventBus.remove(GameRenderListener.class, this);
        circles.clear();
        world = null;
        super.onDisable();
    }

    @Override public void onTick() {
        if (world != mc.world || mc.player == null) {
            circles.clear();
            world = mc.world;
            lastJump = CompatFacade.visualJumpSequence;
            return;
        }
        long jump = CompatFacade.visualJumpSequence;
        if (jump != lastJump && CompatFacade.visualJumpOrigin != null) {
            circles.add(new Circle(CompatFacade.visualJumpOrigin.add(0, 0.15, 0),
                System.nanoTime(), size.getValueFloat(), circles.size() * 9,
                spawn.getValueInt() * 50, lifetime.getValueInt() * 50, dying.getValueInt() * 50,
                exit.isMode(Exit.In)));
        }
        lastJump = jump;
    }

    @Override public void onGameRender(GameRenderEvent event) {
        if (world == null || world != mc.world) return;
        long now = System.nanoTime();
        circles.removeIf(circle -> circle.age(now) >= circle.spawn + circle.life + circle.dying);
        var atlas = CrimsonQuads.texture(texture.isMode(Texture.Lean) ? "circle/lean" : "circle/glow_fat");
        for (Circle circle : circles) {
            float age = circle.age(now);
            float entry = sine(age / circle.spawn);
            float leave = sine((age - circle.spawn - circle.life) / circle.dying);
            float opacity = entry * (1 - leave);
            float radius = circle.size * entry * (circle.shrink ? 1 - leave : 1);
            var position = circle.position;
            var matrices = RenderUtils.matrixFrom(position.x, position.y, position.z);
            matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(90));
            matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(age % 360));
            int alpha = Math.round(opacity * 255);
            CrimsonQuads.draw(matrices, atlas, radius,
                UIColors.gradient(circle.index + 240, alpha).getRGB(),
                UIColors.gradient(circle.index, alpha).getRGB(),
                UIColors.gradient(circle.index + 90, alpha).getRGB(),
                UIColors.gradient(circle.index + 180, alpha).getRGB());
        }
    }

    static float sine(float value) {
        return (float) Math.sin(Math.clamp(value, 0f, 1f) * Math.PI / 2);
    }

    private record Circle(Vec3d position, long started, float size, int index,
                          int spawn, int life, int dying, boolean shrink) {
        float age(long now) { return (now - started) / 1_000_000f; }
    }
}
