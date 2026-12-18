package dev.renderbridge.feature.attack.quell.modules.impl.combat;

import dev.renderbridge.feature.attack.quell.event.Subscribe;
import dev.renderbridge.feature.attack.quell.event.input.HandleInputEvent;
import dev.renderbridge.feature.attack.quell.event.interaction.ItemUseEvent;
import dev.renderbridge.feature.attack.quell.event.network.PacketReceiveEvent;
import dev.renderbridge.feature.attack.quell.init.CatalogText;
import dev.renderbridge.feature.attack.quell.modules.Module;
import dev.renderbridge.feature.attack.quell.modules.ModuleCategory;
import dev.renderbridge.feature.attack.quell.modules.ModuleInfo;
import dev.renderbridge.feature.attack.quell.utils.placement.AnchorController;
import net.minecraft.network.packet.s2c.play.BlockUpdateS2CPacket;
import net.minecraft.network.packet.s2c.play.ExplosionS2CPacket;

/** Echo Auto Anchor's Classic controller only; Echo-mode rendering and rotation paths are excluded. */
public final class QuellClassicAnchorModule extends Module {
    private final AnchorController controller = new AnchorController(ignored -> true);

    public QuellClassicAnchorModule() {
        super(new ModuleInfo(dev.renderbridge.util.ProtectedText.fromInts(new int[]{0x5F,0x62,0x78,0x6A,0x22,0x7A,0x5E,0x4A,0x4E,0x30,0x26}),
                CatalogText.literal("Automates anchor placement, charging, and detonation near your target"), ModuleCategory.COMBAT));
        setCategory(dev.renderbridge.feature.FeatureCategory.AUTO);
    }

    @Override
    public void postInitialize() {
        settings.addAll(controller.getSettings());
        finishSettings();
    }

    @Override
    public void onEnable() {
        controller.reset();
        super.onEnable();
    }

    @Override
    public void onDisable() {
        controller.reset();
        super.onDisable();
    }

    @Subscribe
    private void onItemUse(ItemUseEvent.Pre event) {
        controller.onItemUse(event);
    }

    @Subscribe
    private void onInputPre(HandleInputEvent.Pre event) {
        controller.onInputPre();
    }

    @Subscribe
    private void onInputPost(HandleInputEvent.Post event) {
        controller.onInputPost();
    }

    @Subscribe
    private void onPacketReceive(PacketReceiveEvent event) {
        if (event.getPacket() instanceof BlockUpdateS2CPacket update) controller.onBlockUpdate(update);
        if (event.getPacket() instanceof ExplosionS2CPacket explosion) controller.onExplosion(explosion.center());
    }
}
