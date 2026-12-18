package z0;

import com.lambyvals.lumenpulse.emit.PulseGuard;
import dev.renderbridge.compat.CompatFacade;
import dev.renderbridge.compat.CoreBridge;
import dev.renderbridge.engine.DynamicLightingEngine;
import dev.renderbridge.feature.FeatureRegistry;
import dev.renderbridge.feature.attack.DriftCompensator;
import dev.renderbridge.feature.attack.LightEdgeDetector;
import dev.renderbridge.feature.visual.FirstPersonRenderFeature;
import dev.renderbridge.feature.visual.GlassLayerFeature;
import dev.renderbridge.feature.visual.HandMotionFeature;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.network.packet.s2c.play.EntityVelocityUpdateS2CPacket;
import net.minecraft.network.packet.s2c.play.ExplosionS2CPacket;
import net.minecraft.util.Hand;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The single core-side bridge the loader is allowed to know about.
 *
 * <p>This class keeps its name and its method names through obfuscation (see
 * {@code tools/grunteon/BuildCoreObfConfig.java}); every other core class is renamed. The bodies
 * below are compiled against the real classes, so the obfuscator rewrites those references with
 * the rest of the core while this entry point stays callable by the loader.
 */
public final class Bridge implements CoreBridge {
    private final DynamicLightingEngine engine;

    public Bridge(DynamicLightingEngine engine) {
        this.engine = engine;
    }

    /** Loads and starts the core, then publishes the bridge to the loader. */
    public static void boot(ClassLoader coreClassLoader) throws Exception {
        DynamicLightingEngine.init(coreClassLoader);
        DynamicLightingEngine instance = DynamicLightingEngine.INSTANCE;
        if (instance != null) {
            CompatFacade.bridge = new Bridge(instance);
        }
    }

    @Override
    public void zxSave() {
        engine.getProfileManager().saveProfile();
    }

    @Override
    public Object zxRegistry() {
        return engine.getFeatureRegistry();
    }

    @Override
    public Object zxScreen() {
        return engine.getSettingsScreen();
    }

    @Override
    public Object zxProfile() {
        return engine.getProfileManager();
    }

    @Override
    public void zxLock(Object target) {
        if (target instanceof PlayerEntity player) {
            LightEdgeDetector.lock(player);
        }
    }

    @Override
    public void zxDrift(Object packet, Object callback) {
        if (!(packet instanceof EntityVelocityUpdateS2CPacket velocity)
                || !(callback instanceof CallbackInfo ci)) {
            return;
        }
        DriftCompensator module = driftModule();
        if (module != null) {
            module.applyPacket(velocity, ci);
        }
    }

    @Override
    public void zxBoom(Object packet, Object callback) {
        if (!(packet instanceof ExplosionS2CPacket explosion)
                || !(callback instanceof CallbackInfo ci)) {
            return;
        }
        DriftCompensator module = driftModule();
        if (module != null) {
            module.applyBoom(explosion, ci);
        }
    }

    private DriftCompensator driftModule() {
        FeatureRegistry registry = engine.getFeatureRegistry();
        if (registry == null) {
            return null;
        }
        DriftCompensator module = registry.getModule(DriftCompensator.class);
        return module != null && module.isEnabled() ? module : null;
    }

    @Override
    public void zxGlassPre() {
        GlassLayerFeature.preRender();
    }

    @Override
    public void zxGlassPost() {
        GlassLayerFeature.postRender();
    }

    @Override
    public void zxView(Object matrices, Object stack, Object hand) {
        if (matrices instanceof MatrixStack matrixStack
                && stack instanceof ItemStack itemStack
                && hand instanceof Hand renderHand) {
            FirstPersonRenderFeature.apply(matrixStack, itemStack, renderHand);
        }
    }

    @Override
    public boolean zxSwing(Object matrices, Object hand, float progress) {
        if (matrices instanceof MatrixStack matrixStack && hand instanceof Hand renderHand) {
            return HandMotionFeature.apply(matrixStack, renderHand, progress);
        }
        return false;
    }

    @Override
    public boolean zxSwingOverrides() {
        return HandMotionFeature.overridesDuration();
    }

    @Override
    public int zxSwingTicks() {
        return HandMotionFeature.swingDurationTicks();
    }

    @Override
    public boolean zxSuppress() {
        return PulseGuard.shouldSuppressVanillaAction();
    }

    @Override
    public boolean zxInjecting() {
        return PulseGuard.isInjectingInput();
    }
}
